package com.example.miwatchnav.core

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.sin

/**
 * Screen geometry in a 466×567 space that scales to the watch's 368×448 display (0.79). The
 * firmware drew in a 466×466 square with a circular screen; here the map fills the rectangle,
 * the vehicle sits below the middle to show more road ahead.
 */
const val CX = 233f                   // horizontal centre; everything is 2·CX wide
const val VIEW_H = 567f
const val MAP_PY = 330f               // vehicle marker y
const val STAGE_FAR_M = 500           // turn ring appears inside this range
const val STAGE_NEAR_M = 100          // turn icon turns orange inside this range
const val MAP_NEAR_M = 150            // lanes are shown inside this range

/** Everything the text commands set, mirroring the firmware's globals. */
class NavState {
    var inNav = false
    var navDir = ""
    var navDist = 0
    var navAngle = Float.NaN
    var lastRxMs = 0L
    var speedKmh = -1
    var hasCam = false
    var camLimit = 0
    var camDist = 0
    var laneN = 0
    val laneBg = ByteArray(8)
    val laneFr = ByteArray(8)
    var tripOn = false
    var cruiseOn = false
    var tripRemainM = 0
    var tripEta = 0
    var tripLights = 0
    var progOn = true
    var progDone = 0L
    var progLastRm = -1
    var progLastAt = 0L
    var lightDist = -1
    var cleanOn = false
    var mapOn = true
    var themeIdx = 1
    var nightOn = false
    var curveOn = false
    var trailMode = 1
    var rerouteAt = 0L
    var fasterAt = 0L
    var fasterMin = 0
    var gpsWeak = false
    var vehicleMode = 0            // 0 car, 1 motorcycle, 2 bicycle, 3 walking
    var clockText = ""

    // Position, metres in the phone's flat frame; heading in degrees clockwise from north.
    var posFrame = -1
    var posX = 0f
    var posY = 0f
    var posHdg = 0f
    var posKmh = 0f
    var posAt = 0L
    var hdgRate = 0f               // turn rate, deg/s clockwise
    var corrX = 0f
    var corrY = 0f
    var corrAt = 0L
    var leadMs = 300
    var userMapScale = 1f

    /** Extrapolate where the vehicle is at [nowMs] (+ [lead] s), along the current turn arc. */
    fun predictPose(nowMs: Long, lead: Float, out: FloatArray) {
        val tau = ((nowMs - posAt) / 1000f + lead).coerceIn(0f, 1.5f)
        val v = posKmh / 3.6f
        val rate = if (nowMs - posAt > 2500) 0f else hdgRate
        val hEnd = posHdg + rate * tau
        val hMid = (posHdg + hEnd) * 0.5f * PI.toFloat() / 180f
        out[0] = posX + sin(hMid) * v * tau
        out[1] = posY + cos(hMid) * v * tau
        out[2] = hEnd
    }
}

/** Interpolates only toward a received distance; never extrapolates motion. */
class TurnRingMotion {
    private var from = 0f
    private var target = 0f
    private var started = 0L
    private var duration = 0L
    private var lastPacket = 0L
    private var cadence = 1000L
    private var received = false

    fun value(now: Long): Float {
        val elapsed = now - started
        if (duration == 0L || elapsed >= duration) return target
        return from + (target - from) * elapsed / duration
    }

    fun update(shown: Float, next: Float, reset: Boolean, now: Long) {
        val gap = now - lastPacket
        if (received && gap in 150..3000) cadence = gap.coerceIn(200, 2000)
        var rst = reset || !received || gap > 3000
        lastPacket = now
        received = true
        val bounded = next.coerceIn(0f, 1f)
        if (!rst && bounded == target) return
        if (bounded < target - 0.04f) rst = true   // distance jumped up: a new approach
        from = if (rst) bounded else shown.coerceIn(0f, 1f)
        target = bounded
        started = now
        duration = if (rst) 0 else cadence
    }
}

/** Smooths the displayed trip-ring fraction. */
class TripProgress {
    private var from = 0f
    private var target = 0f
    private var at = 0L
    private var sampleAt = 0L
    private var duration = 0L
    private var valid = false

    fun reset() {
        valid = false
        from = 0f
        target = 0f
        duration = 0
    }

    fun value(now: Long): Float {
        if (!valid) return 0f
        val elapsed = now - at
        if (duration == 0L || elapsed >= duration) return target
        return from + (target - from) * elapsed / duration
    }

    fun sample(fraction: Float, now: Long) {
        val t = fraction.coerceIn(0f, 1f)
        if (!valid) {
            valid = true
            from = t
            target = t
            at = now
            sampleAt = now
            duration = 0
            return
        }
        if (t == target) return
        val interval = now - sampleAt
        from = value(now)
        target = t
        at = now
        sampleAt = now
        duration = interval.coerceIn(200, 2000)
    }
}

/** Per-frame camera: where the vehicle is, which way the view points, how zoomed it is. */
class FrameView {
    var cx = 0f
    var cy = 0f
    var hdg = 0f
    var sc = 1f
    var cs = 1f
    var sn = 0f
    var viewR = 300f
    var split = 0f
}

/**
 * The display-side brain: takes the byte stream the phone sends (text commands, 'B' bitmaps,
 * 'M' bulk blocks) and keeps everything the renderer needs. It is the Kotlin counterpart of the
 * round-screen firmware's state + command handler.
 */
class NavEngine(val now: () -> Long = { android.os.SystemClock.uptimeMillis() }) {

    val st = NavState()
    val bulk = BulkReceiver(::decodeBulk)

    /** Screen → phone: acks ("K,2,7"), requests ("T,M,Q"), touch events. */
    var onEvent: ((String) -> Unit)? = null

    var vector: VectorChunk? = null
    var vectorAt = 0L
    var raster: RasterTile? = null
    var rasterAt = 0L
    var route: Route? = null
    var ghost: Route? = null
    var bitmaps = 0
    var texts = 0

    val view = FrameView()
    private var viewHdg = 0f
    private val viewHdgVel = FloatArray(1)
    private var viewInit = false
    private var lastViewAt = 0L
    private var viewScale = 0.7f
    private var currentSpeedZone = -1
    private var userZoomOverridden = false
    private var routeProg = -1f
    private var routeSearchAt = 0L
    private val turnRing = TurnRingMotion()
    private val tripProgress = TripProgress()
    var ringShown = 0f
    var ringActive = false
    private var ringDir = ""
    private val pose = FloatArray(3)

    init {
        bulk.onAck = { emit(it) }
        bulk.onNack = { emit(it) }
    }

    fun emit(text: String) {
        onEvent?.invoke(text)
    }

    /** Feed one packet exactly as it arrived from the phone (or the simulator). */
    fun onPacket(d: ByteArray) {
        if (d.isNotEmpty()) Protocol.handle(this, d)
    }

    private fun decodeBulk(type: Int, b: ByteArray): Boolean = when (type) {
        1 -> VectorDecoder.decode(b)?.let { vector = it; vectorAt = now() } != null
        2 -> RouteDecoder.decode(b)?.let { route = it; routeProg = -1f; routeSearchAt = 0 } != null
        3 -> RasterDecoder.decode(b, raster)?.let { raster = it; rasterAt = now() } != null
        4 -> RouteDecoder.decode(b)?.let { ghost = it } != null
        5, 6, 7 -> true          // junction picture, cover, 3D buildings: not drawn yet, but acknowledge
        else -> false
    }

    // ------------------------------------------------------------------ view

    fun beginFrame(now: Long): FrameView {
        val s = st
        val v = view
        s.predictPose(now, s.leadMs / 1000f, pose)
        var cx = pose[0]
        var cy = pose[1]
        val hPred = pose[2]
        if (s.corrAt != 0L) {
            val f = (1 - (now - s.corrAt) / 400f).coerceAtLeast(0f)
            cx += s.corrX * f
            cy += s.corrY * f
        }
        if (!viewInit) {
            viewHdg = hPred
            viewInit = true
        }
        val vdt = if (lastViewAt != 0L) ((now - lastViewAt) / 1000f).coerceIn(0.005f, 0.5f) else 0.04f
        lastViewAt = now

        // Turn fast while the heading error is large, filter gently on straights.
        val err = abs(wrapDelta(hPred - viewHdg))
        val k = ((err - 5f) / 20f).coerceIn(0f, 1f)
        viewHdg = smoothAngleDamp(viewHdg, hPred, 0.16f - 0.08f * k, 120f + 180f * k, vdt, viewHdgVel)

        val zone = speedZone(s.posKmh, currentSpeedZone)
        if (zone != currentSpeedZone) {
            currentSpeedZone = zone
            userZoomOverridden = false
            s.userMapScale = speedZoneScale(zone)
        }
        val target = s.userMapScale.coerceIn(0.10f, 1.40f)
        viewScale += (target - viewScale) * (1 - exp(-vdt / 0.22f))

        v.cx = cx
        v.cy = cy
        v.hdg = viewHdg
        v.sc = viewScale
        val hs = viewHdg * PI.toFloat() / 180f
        v.cs = cos(hs)
        v.sn = sin(hs)
        // Furthest visible corner from the vehicle marker, plus a margin.
        v.viewR = (maxOf(CX, MAP_PY, VIEW_H - MAP_PY) + 30f) / viewScale

        val r = route
        if (!s.cruiseOn && r != null && r.n > 1 && r.frame == s.posFrame) {
            updateRouteProgress(r, cx, cy, now)
            v.split = max(0f, routeProg)
        } else {
            v.split = 0f
        }
        ringShown = turnRing.value(now)
        return v
    }

    /** Progress along the route as a float segment index (u), or -1 until the route is found. */
    val routeProgress: Float get() = routeProg

    /** Fraction of the whole trip already driven, or -1 when the trip ring is hidden. */
    fun tripFrac(now: Long): Float {
        val s = st
        if (!s.progOn || !s.tripOn || s.cruiseOn || s.progLastRm < 0) return -1f
        val total = s.progDone + s.tripRemainM
        if (total < 300) return -1f
        return tripProgress.value(now)
    }

    /** Recompute the turn-ring target; called when a new "dir,dist" command arrives. */
    fun updateRingTarget(now: Long) {
        val s = st
        val hasRing = s.navDir != "S" && s.navDist <= STAGE_FAR_M
        val target = if (hasRing) (STAGE_FAR_M - s.navDist).toFloat() / STAGE_FAR_M else 0f
        turnRing.update(ringShown, target, s.navDir != ringDir || !ringActive || !hasRing, now)
        ringShown = turnRing.value(now)
        ringActive = hasRing
        ringDir = s.navDir
    }

    fun onTripUpdate(now: Long) {
        val s = st
        val total = s.progDone + s.tripRemainM
        if (total > 0) tripProgress.sample(s.progDone.toFloat() / total, now)
    }

    fun resetTripProgress() {
        tripProgress.reset()
    }

    private fun updateRouteProgress(r: Route, cx: Float, cy: Float, now: Long) {
        if (r.n < 2) return
        if (routeProg < 0) {
            if (routeSearchAt != 0L && now - routeSearchAt < 1000) return
            routeSearchAt = now
            val (best, bestU) = nearest(r, cx, cy, 0, r.n - 2)
            if (best <= 60f * 60f) routeProg = bestU
            return
        }
        // Normally look 30 m back and 300 m ahead only, so a U-turn does not jump ahead.
        val base = routeProg.toInt().coerceIn(0, r.n - 2)
        var k0 = base
        var acc = 0f
        while (k0 > 0 && acc < 30) {
            acc += r.cum[k0] - r.cum[k0 - 1]
            k0--
        }
        var k1 = base
        acc = 0f
        while (k1 < r.n - 2 && acc < 300) {
            acc += r.cum[k1 + 1] - r.cum[k1]
            k1++
        }
        val (best, bestU) = nearest(r, cx, cy, k0, k1)
        if (best <= 50f * 50f) {
            routeProg = bestU
            return
        }
        // Far from the window: long tunnel, highway jump, or rejoining after a detour.
        if (now - routeSearchAt >= 1000 || routeSearchAt == 0L) {
            routeSearchAt = now
            val (fwdBest, fwdBestU) = nearest(r, cx, cy, max(0, base - 5), r.n - 2)
            if (fwdBest <= 60f * 60f) {
                routeProg = fwdBestU
                return
            }
            val (allBest, allBestU) = nearest(r, cx, cy, 0, max(0, base - 5))
            if (allBest <= 60f * 60f) routeProg = allBestU
        }
    }

    /** Closest point on segments k0..k1 to (cx, cy): (squared distance, u). */
    private fun nearest(r: Route, cx: Float, cy: Float, k0: Int, k1: Int): Pair<Float, Float> {
        var best = 1e18f
        var bestU = -1f
        for (k in k0..k1) {
            val ax = r.x[k].toFloat()
            val ay = r.y[k].toFloat()
            val vx = r.x[k + 1] - ax
            val vy = r.y[k + 1] - ay
            val l2 = vx * vx + vy * vy
            var t = if (l2 > 0) ((cx - ax) * vx + (cy - ay) * vy) / l2 else 0f
            t = t.coerceIn(0f, 1f)
            val ex = ax + vx * t - cx
            val ey = ay + vy * t - cy
            val d2 = ex * ex + ey * ey
            if (d2 < best) {
                best = d2
                bestU = k + t
            }
        }
        return best to bestU
    }

    companion object {
        /** <40 km/h 1.0×, 40–60 0.8×, 60–80 0.6×, 80–100 0.4×, ≥100 0.2×, with 1.5 km/h hysteresis. */
        fun speedZone(kmh: Float, cur: Int): Int {
            val v = max(0f, kmh)
            if (cur < 0) {
                if (v < 40) return 0
                if (v < 60) return 1
                if (v < 80) return 2
                if (v < 100) return 3
                return 4
            }
            return when (cur) {
                0 -> if (v >= 41.5f) (if (v >= 60) speedZone(v, -1) else 1) else 0
                1 -> if (v < 38.5f) 0 else if (v >= 61.5f) (if (v >= 80) speedZone(v, -1) else 2) else 1
                2 -> if (v < 58.5f) (if (v < 40) speedZone(v, -1) else 1) else if (v >= 81.5f) (if (v >= 100) speedZone(v, -1) else 3) else 2
                3 -> if (v < 78.5f) (if (v < 60) speedZone(v, -1) else 2) else if (v >= 101.5f) 4 else 3
                else -> if (v < 98.5f) (if (v < 80) speedZone(v, -1) else 3) else 4
            }
        }

        fun speedZoneScale(zone: Int) = when (zone) {
            0 -> 1.0f
            1 -> 0.8f
            2 -> 0.6f
            3 -> 0.4f
            else -> 0.2f
        }

        /** Signed smallest difference between two headings, in (-180, 180]. */
        fun wrapDelta(d0: Float): Float {
            var d = d0
            while (d > 180f) d -= 360f
            while (d < -180f) d += 360f
            return d
        }

        /** Second-order critically damped tracking of an angle, Unity SmoothDamp style. */
        fun smoothAngleDamp(current: Float, target: Float, smoothTime: Float, maxSpeed: Float, dt: Float, vel: FloatArray): Float {
            if (dt <= 0.0001f) return current
            val st = max(0.005f, smoothTime)
            var diff = target - current
            while (diff > 180f) diff -= 360f
            while (diff < -180f) diff += 360f
            val omega = 2f / st
            val x = omega * dt
            val expFactor = 1f / (1f + x + 0.48f * x * x + 0.235f * x * x * x)
            val originalTo = current + diff
            val change = (-diff).coerceIn(-maxSpeed * st, maxSpeed * st)
            val tgt = current - change
            val temp = (vel[0] + omega * change) * dt
            vel[0] = (vel[0] - omega * temp) * expFactor
            var output = tgt + (change + temp) * expFactor
            if ((originalTo - current > 0f) == (output > originalTo)) {
                output = originalTo
                vel[0] = 0f
            }
            while (output >= 360f) output -= 360f
            while (output < 0f) output += 360f
            return output
        }
    }
}

private object Protocol {
    private val pose = FloatArray(3)

    fun handle(e: NavEngine, d: ByteArray) {
        if (d.isEmpty()) return
        e.st.lastRxMs = e.now()
        when (d[0].toInt().toChar()) {
            'B' -> e.bitmaps++      // text / cover bitmaps: not drawn yet
            'M' -> e.bulk.onPacket(d)
            else -> text(e, String(d, Charsets.UTF_8).trim())
        }
    }

    private fun hexVal(c: Char): Int = when {
        c in '0'..'9' -> c - '0'
        c in 'a'..'f' -> c - 'a' + 10
        c in 'A'..'F' -> c - 'A' + 10
        else -> 15
    }

    private fun resetNavState(e: NavEngine) {
        val s = e.st
        s.inNav = false
        s.tripOn = false
        s.lightDist = -1
        s.cruiseOn = false
        s.rerouteAt = 0L
        s.fasterAt = 0L
        s.gpsWeak = false
        s.speedKmh = -1
        s.hasCam = false
        s.laneN = 0
        e.ringActive = false
        e.resetTripProgress()
        s.progDone = 0
        s.progLastRm = -1
    }

    private fun text(e: NavEngine, m: String) {
        val s = e.st
        val now = e.now()
        e.texts++
        when {
            m == "P" -> return                                   // heartbeat
            m == "C" -> { resetNavState(e); return }
            m.startsWith("#TIME,") -> { s.clockText = m.substring(6); return }
            m.startsWith("#M1") -> { s.progOn = true; return }
            m.startsWith("#M0") -> { s.progOn = false; return }
            m.startsWith("#M,") -> { s.vehicleMode = m.substring(3).toIntOrNull()?.coerceIn(0, 3) ?: 0; return }
            m.startsWith("#v,") -> { s.speedKmh = m.substring(3).toIntOrNull() ?: s.speedKmh; return }
            m.startsWith("#k") -> {
                val p = m.split(',')
                if (p.size >= 3) {
                    s.hasCam = true
                    s.camLimit = p[1].toIntOrNull() ?: 0
                    s.camDist = p[2].toIntOrNull() ?: 0
                } else {
                    s.hasCam = false
                }
                return
            }
            m.startsWith("#j") -> {
                s.laneN = 0
                if (m.length > 3) {
                    val hex = m.substring(3)
                    val n = minOf(hex.length / 2, 8)
                    for (i in 0 until n) {
                        s.laneBg[i] = hexVal(hex[2 * i]).toByte()
                        s.laneFr[i] = hexVal(hex[2 * i + 1]).toByte()
                    }
                    s.laneN = n
                }
                return
            }
            m.startsWith("#p,") -> { position(e, m, now); return }
            m.startsWith("#t,") -> {
                val t = m.substring(3).substringBefore(',').toIntOrNull() ?: return
                if (t in 0..12) s.themeIdx = t
                return
            }
            m.startsWith("#Q,") -> { s.curveOn = m.substring(3).toIntOrNull() != 0; return }
            m.startsWith("#R,") || m.startsWith("#D") -> return     // screen rotation: the watch is not round
            m.length >= 2 && m.startsWith("#L") && (m.length == 2 || m[2].isDigit()) -> {
                s.leadMs = m.substring(2).toIntOrNull()?.coerceIn(0, 800) ?: 300
                return
            }
            m.startsWith("#e,") -> { trip(e, m, now); return }
            m.startsWith("#g") -> { s.lightDist = m.substring(2).removePrefix(",").toIntOrNull() ?: -1; return }
            m.startsWith("#n,") -> { s.nightOn = m.substring(3).toIntOrNull() != 0; return }
            m.startsWith("#w,") -> { s.cleanOn = m.substring(3).toIntOrNull() != 0; return }
            m.startsWith("#z,") -> {
                s.cruiseOn = m.substring(3).toIntOrNull() != 0
                if (s.cruiseOn) {
                    s.inNav = true
                    s.navDir = "S"
                    s.navDist = 0
                    s.tripOn = false
                    s.laneN = 0
                }
                return
            }
            m.startsWith("#r,") -> {
                val r = m.substring(3).toIntOrNull() ?: return
                if (r == 1 || r == 2) s.trailMode = r
                return
            }
            m.startsWith("#m,") -> { s.mapOn = m.substring(3).toIntOrNull() != 0; return }
            m.startsWith("#y,") -> { s.rerouteAt = if (m.substring(3).toIntOrNull() != 0) max(1L, now) else 0L; return }
            m.startsWith("#h") -> {
                if (m.length > 3) {
                    s.fasterMin = m.substring(3).toIntOrNull() ?: 0
                    s.fasterAt = max(1L, now)
                } else {
                    s.fasterAt = 0
                }
                return
            }
            m.startsWith("#x,") -> { s.gpsWeak = m.substring(3).toIntOrNull() != 0; return }
            m.startsWith("#") -> return                          // unknown or not-yet-drawn "#..." command
            else -> navTurn(e, m, now)
        }
    }

    private fun position(e: NavEngine, m: String, now: Long) {
        val s = e.st
        val p = m.split(',')
        if (p.size < 6) return
        val fr = p[1].toIntOrNull() ?: return
        val xd = p[2].toLongOrNull() ?: return
        val yd = p[3].toLongOrNull() ?: return
        val hd = p[4].toIntOrNull() ?: return
        val kmh = p[5].toIntOrNull() ?: return
        // Turn rate from the heading change since the last fix (ignored when slow or erratic).
        var newRate = 0f
        if (fr == s.posFrame && s.posAt != 0L) {
            val fdt = (now - s.posAt) / 1000f
            var dhd = hd - s.posHdg
            while (dhd > 180) dhd -= 360
            while (dhd < -180) dhd += 360
            if (fdt in 0.3f..2.5f && kmh >= 6 && abs(dhd) < 120) newRate = (dhd / fdt).coerceIn(-45f, 45f)
        }
        // Remember the gap between where the old data predicted we are and the new fix;
        // the view closes it smoothly over 0.4 s instead of jumping.
        if (fr == s.posFrame && s.posAt != 0L) {
            s.predictPose(now, 0f, pose)
            var ex = pose[0] - xd / 10f
            var ey = pose[1] - yd / 10f
            val rem = if (s.corrAt != 0L) (1 - (now - s.corrAt) / 400f).coerceAtLeast(0f) else 0f
            ex += s.corrX * rem
            ey += s.corrY * rem
            if (ex * ex + ey * ey < 60 * 60) {
                s.corrX = ex
                s.corrY = ey
                s.corrAt = now
            } else {
                s.corrX = 0f
                s.corrY = 0f
                s.corrAt = 0
            }
        }
        s.posFrame = fr
        s.posX = xd / 10f
        s.posY = yd / 10f
        s.posHdg = hd.toFloat()
        s.posKmh = kmh.toFloat()
        s.posAt = now
        s.hdgRate = s.hdgRate * 0.3f + newRate * 0.7f
    }

    private fun trip(e: NavEngine, m: String, now: Long) {
        val s = e.st
        val p = m.split(',')
        val rm = p.getOrNull(1)?.toIntOrNull()
        val eta = p.getOrNull(2)?.toIntOrNull()
        val lt = p.getOrNull(3)?.toIntOrNull()
        if (rm == null || eta == null || lt == null) {
            s.tripOn = false
            return
        }
        if (s.progLastRm >= 0) {
            val d = s.progLastRm - rm
            val cap = 200 + (now - s.progLastAt) / 1000 * 60
            if (d > 0 && d <= cap) s.progDone += d
        }
        s.progLastRm = rm
        s.progLastAt = now
        s.tripRemainM = rm
        s.tripEta = eta
        s.tripLights = lt
        s.tripOn = true
        e.onTripUpdate(now)
    }

    private fun navTurn(e: NavEngine, m: String, now: Long) {
        val s = e.st
        val comma = m.indexOf(',')
        if (comma <= 0) return
        s.navDir = m.substring(0, comma)
        val comma2 = m.indexOf(',', comma + 1)
        if (comma2 > 0) {
            s.navDist = m.substring(comma + 1, comma2).toIntOrNull() ?: 0
            s.navAngle = m.substring(comma2 + 1).toFloatOrNull() ?: Float.NaN
        } else {
            s.navDist = m.substring(comma + 1).toIntOrNull() ?: 0
            s.navAngle = Float.NaN
        }
        if (s.navDir == "A") {
            // Arrival: the phone sends "A,0" once at the end of the trip.
            e.updateRingTarget(now)
            return
        }
        s.inNav = true
        e.updateRingTarget(now)
    }
}
