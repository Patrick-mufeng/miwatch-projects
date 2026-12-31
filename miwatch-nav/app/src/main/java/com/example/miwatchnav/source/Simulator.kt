package com.example.miwatchnav.source

import android.os.Handler
import android.os.SystemClock
import java.util.Calendar
import java.util.TimeZone
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/** Anything that feeds the engine the packets the phone app would send over BLE. */
interface DataSource {
    val name: String
    fun start()
    fun stop()
    /** Screen → phone events (bulk acks "K,type,id", nacks "N,type,id"). */
    fun onEvent(text: String)
    /** Sends a text command as if it came from the phone (used by gestures). */
    fun sendText(text: String)
}

private class Turn(val s: Double, val dir: String, val angle: Int)

/** The driven path, sampled every 5 m, with rounded 90° corners. */
private class SimPath {
    val x = ArrayList<Double>()
    val y = ArrayList<Double>()
    val hdg = ArrayList<Int>()
    val turns = ArrayList<Turn>()

    fun add(px: Double, py: Double, h: Int) {
        x.add(px)
        y.add(py)
        hdg.add(h)
    }

    val total get() = (x.size - 1) * STEP

    fun nearestIndex(px: Double, py: Double): Int {
        var best = 0
        var bd = Double.MAX_VALUE
        for (i in x.indices) {
            val d = (x[i] - px) * (x[i] - px) + (y[i] - py) * (y[i] - py)
            if (d < bd) {
                bd = d
                best = i
            }
        }
        return best
    }
}

private const val STEP = 5.0

/** North along x=-480, east along y=-240, north along x=240, east along y=240, north to (960, 960). */
private fun buildPath(): SimPath {
    val p = SimPath()
    var x = -480.0
    var y = -960.0
    var h = 0.0                                   // radians, 0 = north (+y), clockwise
    val deg = { r: Double -> ((r * 180 / PI).mod(360.0)).roundToInt() }
    p.add(x, y, 0)

    fun straight(len: Double) {
        var d = 0.0
        while (d + STEP <= len) {
            x += STEP * sin(h)
            y += STEP * cos(h)
            d += STEP
            p.add(x, y, deg(h))
        }
        if (len - d > 0.01) {
            x += (len - d) * sin(h)
            y += (len - d) * cos(h)
            p.add(x, y, deg(h))
        }
    }

    fun turn(dir: Int) {                         // +1 right, -1 left, radius 15 m
        val n = ceil(PI / 2 * 15 / STEP).toInt()
        val stepLen = PI / 2 * 15 / n
        val dth = dir * (PI / 2) / n
        val s0 = p.total
        for (i in 0 until n) {
            val hm = h + dth / 2
            x += stepLen * sin(hm)
            y += stepLen * cos(hm)
            h += dth
            p.add(x, y, deg(h))
        }
        p.turns.add(Turn((s0 + p.total) / 2, if (dir > 0) "R" else "L", if (dir > 0) 90 else -90))
    }

    straight(720.0 - 15)
    turn(+1)
    straight(720.0 - 30)
    turn(-1)
    straight(480.0 - 30)
    turn(+1)
    straight(720.0 - 30)
    turn(-1)
    straight(720.0 - 15)
    return p
}

/**
 * Drives the engine with a synthetic trip through a grid town (major roads every 240 m, minor
 * every 80 m, a river, parks): a 3.3 km route with four turns, traffic lights, a speed camera
 * and lane advice, all encoded exactly like the phone app (MapGeo.kt / MapFeeder.kt).
 */
class SimulatorSource(private val handler: Handler, private val deliver: (ByteArray) -> Unit) : DataSource {
    override val name = "模拟数据"

    companion object {
        const val FRAME = 4242                // the phone derives one fixed id per region
        private const val TYPE_CHUNK = 1
        private const val TYPE_ROUTE = 2
        private const val TYPE_RASTER = 3
        private const val HALF = 1200.0
        private const val MINOR = 80.0
        private const val EXTENT = 4000.0
        const val RASTER_PX = 400
        const val RASTER_M = 6.0
        private val PARKS = arrayOf(
            doubleArrayOf(-720.0, 0.0, -480.0, 240.0),
            doubleArrayOf(0.0, -720.0, 240.0, -480.0),
            doubleArrayOf(480.0, 480.0, 720.0, 600.0),
            doubleArrayOf(-240.0, -960.0, -80.0, -800.0),
            doubleArrayOf(480.0, -480.0, 720.0, -240.0),
            doubleArrayOf(-960.0, -480.0, -720.0, -240.0)
        )
        private val LIGHTS = arrayOf(
            doubleArrayOf(-480.0, -720.0), doubleArrayOf(-480.0, -480.0), doubleArrayOf(-480.0, -320.0),
            doubleArrayOf(-240.0, -240.0), doubleArrayOf(0.0, -240.0),
            doubleArrayOf(240.0, 0.0),
            doubleArrayOf(480.0, 240.0), doubleArrayOf(720.0, 240.0),
            doubleArrayOf(960.0, 480.0), doubleArrayOf(960.0, 720.0)
        )
        private val CAMERA = doubleArrayOf(-480.0, -560.0)

        private fun riverWave(x: Double) = 40 * sin(x / 400.0)
        private fun inRiver(x: Double, y: Double) = y >= 600 + riverWave(x) && y <= 680 + riverWave(x)
        private fun inPark(x: Double, y: Double) = PARKS.any { x >= it[0] && x <= it[2] && y >= it[1] && y <= it[3] }

        /** Road half-width at a grid index: majors 7 m, minors 4 m. */
        private fun halfWidth(k: Int) = if (k % 3 == 0) 7.0 else 4.0

        /** Class of the road on a grid line: 2 major, 4 minor. */
        private fun roadCls(k: Int) = if (k % 3 == 0) 2 else 4

        private fun onRoad(x: Double, y: Double): Boolean {
            val kx = (x / MINOR).roundToInt()
            if (Math.abs(x - kx * MINOR) <= halfWidth(kx)) return true
            val ky = (y / MINOR).roundToInt()
            return Math.abs(y - ky * MINOR) <= halfWidth(ky)
        }

        /** Map features within the chunk, ordered as the phone sends them: water, parks, thin → thick roads. */
        fun features(cx: Double, cy: Double, half: Double): List<Feat> {
            val out = ArrayList<Feat>()
            val x0 = cx - half
            val x1 = cx + half
            val y0 = cy - half
            val y1 = cy + half
            val rx = { v: Double -> (v - cx).roundToInt() }
            val ry = { v: Double -> (v - cy).roundToInt() }
            // River band (y 600..680 plus a wave), clipped to the chunk.
            if (y1 >= 540 && y0 <= 740) {
                val xs = ArrayList<Double>()
                var sx = maxOf(-EXTENT, Math.floor(x0 / 200) * 200)
                val ex = minOf(EXTENT, Math.ceil(x1 / 200) * 200)
                while (sx <= ex) {
                    xs.add(sx)
                    sx += 200
                }
                val n = xs.size
                val px = IntArray(n * 2)
                val py = IntArray(n * 2)
                for (i in 0 until n) {
                    px[i] = rx(xs[i])
                    py[i] = ry(680 + riverWave(xs[i]))
                    px[2 * n - 1 - i] = rx(xs[i])
                    py[2 * n - 1 - i] = ry(600 + riverWave(xs[i]))
                }
                out.add(Feat(0x80 or 11, px, py))
            }
            for (p in PARKS) {
                if (p[2] < x0 || p[0] > x1 || p[3] < y0 || p[1] > y1) continue
                out.add(Feat(0x80 or 10,
                    intArrayOf(rx(p[0]), rx(p[2]), rx(p[2]), rx(p[0]), rx(p[0])),
                    intArrayOf(ry(p[1]), ry(p[1]), ry(p[3]), ry(p[3]), ry(p[1]))))
            }
            for (cls in intArrayOf(4, 2)) {
                var k = ceil(x0 / MINOR).toInt()       // vertical roads
                while (k * MINOR <= x1) {
                    val v = k * MINOR
                    if (Math.abs(v) <= EXTENT && roadCls(k) == cls) {
                        out.add(Feat(cls, intArrayOf(rx(v), rx(v)), intArrayOf(ry(maxOf(-EXTENT, y0)), ry(minOf(EXTENT, y1)))))
                    }
                    k++
                }
                k = ceil(y0 / MINOR).toInt()            // horizontal roads
                while (k * MINOR <= y1) {
                    val v = k * MINOR
                    if (Math.abs(v) <= EXTENT && roadCls(k) == cls) {
                        out.add(Feat(cls, intArrayOf(rx(maxOf(-EXTENT, x0)), rx(minOf(EXTENT, x1))), intArrayOf(ry(v), ry(v))))
                    }
                    k++
                }
            }
            return out
        }

        /** Raster classes (0 block, 1 road, 2 park, 3 water) for the tile whose top-left corner is (x0, y0). */
        fun rasterClasses(x0: Double, y0: Double, w: Int, h: Int, mpp: Double): ByteArray {
            val px = ByteArray(w * h)
            for (v in 0 until h) {
                val wy = y0 - (v + 0.5) * mpp
                for (u in 0 until w) {
                    val wx = x0 + (u + 0.5) * mpp
                    px[v * w + u] = (when {
                        onRoad(wx, wy) -> 1
                        inRiver(wx, wy) -> 3
                        inPark(wx, wy) -> 2
                        else -> 0
                    }).toByte()
                }
            }
            return px
        }
    }

    private val path = buildPath()
    private val lightIdx = LIGHTS.map { path.nearestIndex(it[0], it[1]) }
    private val camIdx = path.nearestIndex(CAMERA[0], CAMERA[1])
    private val routeBytes by lazy {
        val xs = IntArray(path.x.size) { path.x[it].roundToInt() }
        val ys = IntArray(path.y.size) { path.y[it].roundToInt() }
        encodeRoute(FRAME, xs, ys, lightIdx.map { RouteLight(xs[it], ys[it], it, 0) })
    }

    private val running = AtomicBoolean(false)
    private var thread: Thread? = null
    private val queue = ConcurrentLinkedQueue<ByteArray>()
    private val poseBuf = DoubleArray(3)
    private var s = 0.0                     // distance along the path
    private var v = 0.0                     // m/s
    private var arrivedAt = 0L
    private var theme = 1
    private var night = false
    var rasterMode = false
        private set
    private var chunkId = 0
    private var chunkAcked = true
    private var chunkSentAt = 0L
    private var chunkBytes: ByteArray? = null
    private var routeAcked = false
    private var routeSentAt = 0L
    private var rasterRef: RasterRef? = null
    private var laneOn = false
    private var camOn = false
    private var lightOn = false
    private var navCmdSent = ""

    override fun start() {
        if (!running.compareAndSet(false, true)) return
        s = 0.0
        v = 0.0
        arrivedAt = 0L
        routeAcked = false
        rasterRef = null
        thread = Thread({
            initSession()
            var lastTick = SystemClock.uptimeMillis()
            var lastSec = 0L
            var lastChunk = 0L
            var lastBeat = 0L
            while (running.get()) {
                val t = SystemClock.uptimeMillis()
                val dt = ((t - lastTick) / 1000.0).coerceIn(0.0, 0.5)
                lastTick = t
                step(dt)
                if (t - lastSec >= 1000) {
                    lastSec = t
                    emitSecond(t)
                }
                if (t - lastChunk >= 650) {
                    lastChunk = t
                    emitChunk()
                }
                if (t - lastBeat >= 2000) {
                    lastBeat = t
                    text("P")
                }
                flush()
                resend(t)
                try {
                    Thread.sleep(50)
                } catch (e: InterruptedException) {
                    break
                }
            }
        }, "nav-sim").apply {
            isDaemon = true
            start()
        }
    }

    override fun stop() {
        running.set(false)
        thread?.interrupt()
        thread = null
    }

    override fun onEvent(text: String) {
        val p = text.split(',')
        if (p.size < 3) return
        val type = p[1].toIntOrNull() ?: return
        val id = p[2].toIntOrNull() ?: return
        when (p[0]) {
            "K" -> when (type) {
                TYPE_CHUNK, TYPE_RASTER -> chunkAcked = true
                TYPE_ROUTE -> routeAcked = true
            }
            "N" -> when (type) {          // decode failed: send the whole block again
                TYPE_CHUNK, TYPE_RASTER -> { chunkAcked = false; resendChunk() }
                TYPE_ROUTE -> { routeAcked = false; queue.addAll(bulkPackets(TYPE_ROUTE, 1, routeBytes)) }
            }
        }
    }

    override fun sendText(text: String) {
        this.text(text)
    }

    /** Watch gestures: cycle the 13 themes, toggle night mode, toggle the raster basemap. */
    fun nextTheme() {
        setTheme((theme + 1) % 13)
    }

    fun setTheme(t: Int) {
        theme = t % 13
        text("#t,$theme")
    }

    fun setNight(on: Boolean) {
        night = on
        text("#n,${if (night) 1 else 0}")
    }

    fun toggleNight() = setNight(!night)

    fun toggleRaster() {
        rasterMode = !rasterMode
        rasterRef = null
        chunkAcked = true
    }

    // ------------------------------------------------------------------ session

    private fun initSession() {
        val now = System.currentTimeMillis()
        val secs = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply { timeInMillis = now }.timeInMillis / 1000
        // Same wire format as BleLink.syncScreenClock(): epoch seconds + "yyyy-MM-dd HH:mm:ss".
        val fmt = java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss", java.util.Locale.US)
        text("#TIME,$secs,${fmt.format(java.util.Date(now))}")
        text("#t,$theme")
        text("#M,0")
        text("#n,${if (night) 1 else 0}")
        text("#r,1")
        text("#Q,0")
        text("#L300")
        text("#M1")
        text("#w,0")
        emitPose()
        routeAcked = false
        routeSentAt = SystemClock.uptimeMillis()
        queue.addAll(bulkPackets(TYPE_ROUTE, 1, routeBytes))
        emitChunk()
    }

    private fun pose(out: DoubleArray) {
        val f = (s / STEP).coerceIn(0.0, path.x.size - 1.001)
        val i = f.toInt()
        val t = f - i
        out[0] = path.x[i] + (path.x[i + 1] - path.x[i]) * t
        out[1] = path.y[i] + (path.y[i + 1] - path.y[i]) * t
        var dh = path.hdg[i + 1] - path.hdg[i]
        while (dh > 180) dh -= 360
        while (dh < -180) dh += 360
        out[2] = (path.hdg[i] + dh * t).mod(360.0)
    }

    private fun step(dt: Double) {
        if (s >= path.total) {
            v = 0.0
            if (arrivedAt == 0L) arrivedAt = SystemClock.uptimeMillis()
            if (SystemClock.uptimeMillis() - arrivedAt > 6000) {     // loop the trip
                s = 0.0
                arrivedAt = 0L
                routeAcked = false
                rasterRef = null
                text("C")
            }
            return
        }
        val nt = path.turns.firstOrNull { it.s > s - 5 }
        val target = if (nt != null && nt.s - s in 0.0..70.0) 5.0 else 10.0
        v += (target - v) * (dt * 1.5).coerceAtMost(1.0)
        s = (s + v * dt).coerceAtMost(path.total)
    }

    private fun emitPose() {
        pose(poseBuf)
        text("#p,$FRAME,${(poseBuf[0] * 10).roundToInt()},${(poseBuf[1] * 10).roundToInt()},${poseBuf[2].roundToInt()},${(v * 3.6).roundToInt()}")
    }

    private fun emitSecond(now: Long) {
        emitPose()
        text("#v,${(v * 3.6).roundToInt()}")
        val nt = path.turns.firstOrNull { it.s > s - 5 }
        if (nt == null) {
            if (navCmdSent != "A,0") {
                text("A,0")
                navCmdSent = "A,0"
            }
            if (laneOn) { laneOn = false; text("#j") }
            if (camOn) { camOn = false; text("#k") }
            return
        }
        val dist = (nt.s - s).coerceAtLeast(0.0).roundToInt()
        val cmd = "${nt.dir},$dist,${nt.angle}"
        if (cmd != navCmdSent) {
            text(cmd)
            navCmdSent = cmd
        }
        // Lane advice inside 150 m of the first turn: [straight|left, straight, right], take the right lane.
        // Wire format: hex pairs bg,fr per lane; fr = f when the lane is not recommended.
        val wantLanes = nt === path.turns[0] && dist <= 150
        if (wantLanes != laneOn) {
            laneOn = wantLanes
            text(if (wantLanes) "#j,2f0f33" else "#j")
        }
        // Speed camera 60 km/h, announced 600 m ahead and cleared after passing.
        val dcam = (camIdx * STEP - s).roundToInt()
        val wantCam = dcam in 1..600
        if (wantCam != camOn) {
            camOn = wantCam
            if (!wantCam) text("#k")
        }
        if (wantCam) text("#k,60,$dcam")
        // Distance to the next traffic light (inside 300 m).
        val li = lightIdx.firstOrNull { it * STEP > s }
        val dl = if (li == null) -1 else (li * STEP - s).roundToInt()
        val wantLight = dl in 1..300
        if (wantLight != lightOn) {
            lightOn = wantLight
            if (!wantLight) text("#g")
        }
        if (wantLight) text("#g,$dl")
        // Trip line: remaining metres, ETA, lights left.
        val remain = (path.total - s).roundToInt()
        val lights = lightIdx.count { it * STEP > s }
        val eta = Calendar.getInstance().apply { timeInMillis = now + (remain / 8.0 * 1000).toLong() }
        text("#e,$remain,${eta.get(Calendar.HOUR_OF_DAY) * 100 + eta.get(Calendar.MINUTE)},$lights")
    }

    private fun emitChunk() {
        pose(poseBuf)
        val cx = Math.rint(poseBuf[0] / 2.0) * 2.0
        val cy = Math.rint(poseBuf[1] / 2.0) * 2.0
        if (rasterMode) {
            val mpp = RASTER_M
            val ix = Math.floor((cx - HALF) / mpp).toInt()
            val iy = Math.ceil((cy + HALF) / mpp).toInt()
            val px = rasterClasses(ix * mpp, iy * mpp, RASTER_PX, RASTER_PX, mpp)
            val ref = if (chunkAcked) rasterRef else null
            chunkBytes = encodeRaster(FRAME, (ix * mpp).roundToInt(), (iy * mpp).roundToInt(), RASTER_PX, RASTER_PX, (mpp * 1000).roundToInt(), px, ref, true)
            rasterRef = RasterRef((ix * mpp).roundToInt(), (iy * mpp).roundToInt(), RASTER_PX, RASTER_PX, px)
        } else {
            chunkBytes = encodeChunk(FRAME, cx.roundToInt(), cy.roundToInt(), features(cx, cy, HALF), true)
        }
        chunkId = (chunkId + 1) and 0xFF
        chunkAcked = false
        chunkSentAt = SystemClock.uptimeMillis()
        resendChunk()
    }

    private fun resendChunk() {
        val bytes = chunkBytes ?: return
        queue.addAll(bulkPackets(if (rasterMode) TYPE_RASTER else TYPE_CHUNK, chunkId, bytes))
    }

    private fun resend(now: Long) {
        if (!routeAcked && now - routeSentAt > 4500) {
            routeSentAt = now
            queue.addAll(bulkPackets(TYPE_ROUTE, 1, routeBytes))
        }
        if (!chunkAcked && now - chunkSentAt > 4500) {
            chunkSentAt = now
            resendChunk()
        }
    }

    // ------------------------------------------------------------------ pacing

    private fun text(t: String) = queue.add(t.toByteArray(Charsets.US_ASCII))

    /** ~30 KB/s like a BLE link: up to 3 packets per 50 ms tick, in order. */
    private fun flush() {
        var n = 0
        while (n < 3) {
            val pkt = queue.poll() ?: return
            handler.post { deliver(pkt) }
            n++
        }
    }
}
