package com.example.miwatchnav.render

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PathMeasure
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import com.example.miwatchnav.core.CX
import com.example.miwatchnav.core.MAP_NEAR_M
import com.example.miwatchnav.core.MAP_PY
import com.example.miwatchnav.core.NavEngine
import com.example.miwatchnav.core.NavState
import com.example.miwatchnav.core.FrameView
import com.example.miwatchnav.core.Route
import com.example.miwatchnav.core.RasterTile
import com.example.miwatchnav.core.STAGE_FAR_M
import com.example.miwatchnav.core.STAGE_NEAR_M
import com.example.miwatchnav.core.VIEW_H
import com.example.miwatchnav.core.VectorChunk
import com.example.miwatchnav.core.blend565
import com.example.miwatchnav.core.rgb565
import java.nio.ShortBuffer
import java.util.Calendar
import java.util.TimeZone
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Draws one navigation frame the way the round-screen firmware does (drawMapFrame), laid out for
 * the watch's rectangular display: the map fills the screen, the two progress rings are frames
 * hugging the screen edges, the HUD sits against the top and bottom edges.
 */
class NavRenderer(context: Context) {
    companion object {
        private const val W = 2 * CX                       // 466 wide
        private const val H = VIEW_H                       // 567 tall → 368×448 on the watch
        private const val BOTTOM_DY = VIEW_H - 2 * CX      // bottom HUD moves down with the screen
        // Measured on the real watch with concentric rounded-rectangle outlines the user read
        // off: the 60 px outline bends fully around the corner, 65 px is cut → radius ≈ 62 px.
        // The picture reaches the bezel on the straight edges.
        private const val SCREEN_CORNER_PX = 62f
        private const val CORNER = SCREEN_CORNER_PX * (2 * CX) / 368f   // ≈ 78.5 units
        private const val TRIP_INSET = 4f                  // outer frame: 0..8
        private const val TRIP_W = 8f
        private const val TURN_INSET = 14f                 // inner frame: 8..20
        private const val TURN_W = 12f
        private const val GLOW = 23f                       // alert glow reaches this far in

        private val WHITE = rgb565(Theme.C_WHITE)
        private val BLACK = rgb565(Theme.C_BLACK)
        private val RED = rgb565(Theme.C_RED)
        private val YELLOW = rgb565(Theme.C_YELLOW)
        private val TRACK = rgb565(Theme.C_TRACK)
        private val ORANGE = rgb565(Theme.C_ORANGE)
        private val GREEN = rgb565(Theme.C_GREEN)
        private val CYAN = rgb565(Theme.C_CYAN)
        private val SIGNRED = rgb565(Theme.C_SIGNRED)
        private val OVER_UNIT = rgb565(0xFC10)
        private val TRIP_DONE = rgb565(Theme.TRIP_DONE)
        private val TRIP_LEFT = rgb565(Theme.TRIP_LEFT)
        private val GHOST = rgb565(Theme.GHOST)
        private val GHOST_MIN = rgb565(Theme.GHOST_MINIMAL)
        private val ROAD_W = floatArrayOf(0f, 15f, 12f, 10f, 7f, 5f)

        fun distText(m: Int): String =
            if (m >= 1000) String.format("%.1fkm", m / 1000.0) else "${m}m"

        /** Rounded rectangle starting at the top centre and running clockwise. */
        private fun framePath(path: Path, inset: Float, ovals: Array<RectF>) {
            val l = inset
            val t = inset
            val r = W - inset
            val b = H - inset
            val rad = CORNER - inset
            path.reset()
            path.moveTo(CX, t)
            path.lineTo(r - rad, t)
            ovals[0].set(r - 2 * rad, t, r, t + 2 * rad)
            path.arcTo(ovals[0], -90f, 90f, false)
            path.lineTo(r, b - rad)
            ovals[1].set(r - 2 * rad, b - 2 * rad, r, b)
            path.arcTo(ovals[1], 0f, 90f, false)
            path.lineTo(l + rad, b)
            ovals[2].set(l, b - 2 * rad, l + 2 * rad, b)
            path.arcTo(ovals[2], 90f, 90f, false)
            path.lineTo(l, t + rad)
            ovals[3].set(l, t, l + 2 * rad, t + 2 * rad)
            path.arcTo(ovals[3], 180f, 90f, false)
            path.close()
        }
    }

    private val p = Paints()
    private val clockPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = Typeface.DEFAULT_BOLD; textAlign = Paint.Align.CENTER }
    private val players: Array<Bitmap?>
    private val world = Matrix()
    private val tileM = Matrix()
    private val scratch = Path()
    private val rect = RectF()
    private val tmp = FloatArray(2)
    private val ovals = Array(4) { RectF() }
    private val tripFrame = Path()
    private val turnFrame = Path()
    private val measure = PathMeasure()
    private val segment = Path()
    private val pos = FloatArray(2)
    private var rasterBmp: Bitmap? = null
    private var rasterKey = ""
    private var lastLonSpeed = -1f
    private var lastLonMs = 0L
    private var smoothAccel = 0f

    /** Shown on the waiting screen (e.g. "广播中，等待手机 App 连接…"). */
    var homeStatus = ""
    var homeConnected = false

    /** Milliseconds the last frame took to draw (debug HUD). */
    var frameMs = 0L

    init {
        val res = context.resources
        players = Array(17) { i ->
            val id = res.getIdentifier("player_$i", "drawable", context.packageName)
            if (id == 0) null else BitmapFactory.decodeResource(res, id)
        }
        framePath(tripFrame, TRIP_INSET, ovals)
        framePath(turnFrame, TURN_INSET, ovals)
    }

    /** Draws a whole frame into the [viewW]×[viewH] view and returns the camera used. */
    fun draw(canvas: Canvas, e: NavEngine, viewW: Int, viewH: Int, now: Long): FrameView {
        val k = min(viewW / W, viewH / H)
        canvas.drawColor(Color.BLACK)
        canvas.save()
        canvas.translate(viewW / 2f, (viewH - H * k) / 2f)
        canvas.scale(k, k)
        canvas.translate(-CX, 0f)
        val v = e.beginFrame(now)
        val s = e.st
        if (!s.inNav && !s.cruiseOn) {
            drawHome(canvas, e, now)
            canvas.restore()
            return v
        }
        drawMap(canvas, e, v, now)
        drawRingLayer(canvas, e, now)
        val style = Theme.style(s.themeIdx, s.nightOn)
        val plain = s.cleanOn || style == Theme.ST_DRAGON
        val hasCam = s.hasCam && !plain
        drawSpeed(canvas, e, hasCam)
        drawLanes(canvas, e, hasCam)
        drawBadge(canvas, e, style, s.tripOn && !plain)
        drawHints(canvas, e, now)
        canvas.restore()
        return v
    }

    // ------------------------------------------------------------------ home / waiting

    private fun drawHome(c: Canvas, e: NavEngine, now: Long) {
        val s = e.st
        val th = Theme.get(s.themeIdx, s.nightOn)
        c.drawRect(0f, 0f, W, H, p.fill.apply { color = th.block })
        val parts = s.clockText.split(',')
        val secs = parts.getOrNull(0)?.toLongOrNull()
        val off = parts.getOrNull(1)?.toLongOrNull()?.takeIf { it in -50400..50400 } ?: 0L
        // "#TIME,epochSeconds,offsetSeconds" (PhoneClockWire) shows the phone's local time;
        // "#TIME,epochSeconds,yyyy-MM-dd HH:mm:ss" (BleLink) has no offset → the watch's zone.
        val cal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            if (secs != null) timeInMillis = (secs + off) * 1000
            if (off == 0L) timeZone = TimeZone.getDefault()
        }
        clockPaint.color = th.hud
        clockPaint.textSize = 84f
        c.drawText("%02d:%02d".format(cal.get(Calendar.HOUR_OF_DAY), cal.get(Calendar.MINUTE)), CX, H / 2 - 40f, clockPaint)
        clockPaint.textSize = 20f
        clockPaint.color = th.route
        c.drawText(
            "%d-%02d-%02d".format(cal.get(Calendar.YEAR), cal.get(Calendar.MONTH) + 1, cal.get(Calendar.DAY_OF_MONTH)),
            CX, H / 2 - 8f, clockPaint
        )
        // A slow orbit so the idle screen shows the watch is alive.
        val a = (now % 4000L) / 4000f * 2f * PI.toFloat()
        val r = 52f
        val cy = H / 2 + 50f
        c.drawCircle(CX, cy, r, p.stroke.apply { strokeWidth = 2f; color = th.route; style = Paint.Style.STROKE })
        c.drawCircle(CX + r * sin(a), cy - r * cos(a), 6f, p.fill.apply { color = th.route })
        c.drawCircle(CX, cy, 4f, p.fill.apply { color = th.hud })
        clockPaint.textSize = 22f
        clockPaint.color = th.hud
        c.drawText(if (homeConnected) "手机已连接" else (homeStatus.ifEmpty { "等待手机连接…" }), CX, H / 2 + 160f, clockPaint)
    }

    // ------------------------------------------------------------------ map

    private fun drawMap(c: Canvas, e: NavEngine, v: FrameView, now: Long) {
        val s = e.st
        val style = Theme.style(s.themeIdx, s.nightOn)
        val th = Theme.get(s.themeIdx, s.nightOn)
        val dragon = style == Theme.ST_DRAGON
        val vec = e.vector?.takeIf { it.frame == s.posFrame }
        val ras = e.raster?.takeIf { it.frame == s.posFrame }
        val useRaster = ras != null && (vec == null || e.rasterAt >= e.vectorAt)
        val wk = v.sc / 0.6f
        if (useRaster) {
            drawRaster(c, ras!!, th, style, s.themeIdx, s.nightOn, v)
        } else {
            c.drawRect(0f, 0f, W, H, p.fill.apply { color = th.block })
        }
        if (!useRaster && !dragon && vec != null) drawVector(c, vec, th, style, s.nightOn, v, wk)

        val ghost = e.ghost?.takeIf { !dragon && !s.cruiseOn && it.n > 1 && it.frame == s.posFrame }
        if (ghost != null) {
            val w = max(3f, 5 * wk)
            val gc = if (style == Theme.ST_MINIMAL) GHOST_MIN else GHOST
            drawRouteRange(c, ghost, v, 0f, (ghost.n - 1).toFloat(), w, w, gc, gc)
        }

        val route = e.route?.takeIf { !s.cruiseOn && it.n > 1 && it.frame == s.posFrame }
        if (route != null) {
            val split = max(0f, v.split)
            val w0 = max(6f, 13 * wk)
            val w1 = max(4f, 9 * wk)
            if (split > 0 && s.trailMode == 1) drawRouteRange(c, route, v, 0f, split, w0 * 0.8f, w1 * 0.75f, th.done2, th.done)
            drawRouteRange(c, route, v, split, (route.n - 1).toFloat(), w0, w1, th.route2, th.route)
            if (!dragon && !s.cleanOn) drawLights(c, e, route, v)
        }
        if (!s.cruiseOn && route != null) drawDestBlip(c, route, v, th)
        drawPlayer(c, s, now)
        if (!dragon && style != Theme.ST_COMPASS) drawNorth(c, v.hdg)
    }

    /** World → screen for the current camera: sx = CX + sc·(dx·cs − dy·sn), sy = MAP_PY − sc·(dx·sn + dy·cs). */
    private fun setWorld(m: Matrix, originX: Float, originY: Float, v: FrameView) {
        val a = v.sc * v.cs
        val b = -v.sc * v.sn
        val cc = -v.sc * v.sn
        val d = -v.sc * v.cs
        val ox = originX - v.cx
        val oy = originY - v.cy
        m.setValues(floatArrayOf(a, b, a * ox + b * oy + CX, cc, d, cc * ox + d * oy + MAP_PY, 0f, 0f, 1f))
    }

    private fun drawVector(c: Canvas, vec: VectorChunk, th: MapTheme, style: Int, night: Boolean, v: FrameView, wk: Float) {
        setWorld(world, vec.ox.toFloat(), vec.oy.toFloat(), v)
        c.save()
        c.concat(world)
        // Cull in chunk-local metres.
        val vx0 = v.cx - vec.ox - v.viewR
        val vx1 = v.cx - vec.ox + v.viewR
        val vy0 = v.cy - vec.oy - v.viewR
        val vy1 = v.cy - vec.oy + v.viewR
        val dropRamp = v.sc < 0.25f
        val dropMinor = v.sc < 0.15f
        val fill = p.fill
        for (f in vec.polygons) {
            if (f.maxX < vx0 || f.minX > vx1 || f.maxY < vy0 || f.minY > vy1) continue
            val bw = f.maxX - f.minX
            val bh = f.maxY - f.minY
            if ((dropMinor && bw < 40 && bh < 40) || (dropRamp && bw < 18 && bh < 18)) continue
            fill.color = if (f.kind == 11) th.water else th.park
            c.drawPath(f.path, fill)
        }
        val stroke = p.stroke
        stroke.strokeCap = Paint.Cap.ROUND
        stroke.strokeJoin = Paint.Join.ROUND
        for (cls in 5 downTo 1) {
            if (dropMinor && cls >= 4) continue
            if (dropRamp && cls >= 5) continue
            if (vec.feats.none { !it.poly && it.kind == cls }) continue
            stroke.strokeWidth = max(2f, ROAD_W[cls] * wk)
            stroke.color = if (style == Theme.ST_MINIMAL && cls <= 2) Theme.minimalMajor(night) else th.road
            c.drawPath(vec.roadPath(cls), stroke)
        }
        c.restore()
    }

    private fun drawRaster(c: Canvas, ras: RasterTile, th: MapTheme, style: Int, themeIdx: Int, night: Boolean, v: FrameView) {
        val bmp = rasterBitmap(ras, th, style, themeIdx, night) ?: return
        val a = v.sc * v.cs
        val b = -v.sc * v.sn
        val cc = -v.sc * v.sn
        val d = -v.sc * v.cs
        val mpp = ras.mpp
        // Pixel (u, v) is world (x0 + u·mpp, y0 − v·mpp).
        tileM.setValues(
            floatArrayOf(
                a * mpp, -b * mpp, a * (ras.x0 - v.cx) + b * (ras.y0 - v.cy) + CX,
                cc * mpp, -d * mpp, cc * (ras.x0 - v.cx) + d * (ras.y0 - v.cy) + MAP_PY,
                0f, 0f, 1f
            )
        )
        p.bmp.isFilterBitmap = style != Theme.ST_PIXEL
        c.save()
        c.concat(tileM)
        c.drawBitmap(bmp, 0f, 0f, p.bmp)
        c.restore()
    }

    /** Decodes the 4-bit tile into an RGB_565 bitmap with the theme's palette; cached per tile + theme. */
    private fun rasterBitmap(ras: RasterTile, th: MapTheme, style: Int, themeIdx: Int, night: Boolean): Bitmap? {
        val key = "${System.identityHashCode(ras)}/${themeIdx}/$night/$style"
        if (rasterBmp != null && key == rasterKey) return rasterBmp
        val lut = ShortArray(16)
        val block5 = th.raw[0]
        val road5 = th.raw[1]
        if (ras.palette565 != null) {
            for (i in 0 until 16) {
                lut[i] = (if (themeIdx != 0 && night) Theme.darken565(ras.palette565[i]) else ras.palette565[i]).toShort()
            }
        } else {
            val pal = IntArray(16) { block5 }
            pal[1] = road5
            pal[2] = th.raw[2]
            pal[3] = th.raw[3]
            pal[4] = blend565(block5, road5, 64)
            pal[5] = blend565(block5, road5, 112)
            pal[6] = pal[4]
            pal[7] = pal[5]
            if (style == Theme.ST_MINIMAL) {
                pal.fill(block5)
                pal[1] = road5
                pal[2] = th.raw[2]
                pal[3] = if (night) Theme.MINIMAL_MAJOR_NIGHT else Theme.MINIMAL_MAJOR_DAY
            }
            for (i in 0 until 16) lut[i] = pal[i].toShort()
        }
        val n = ras.w * ras.h
        val px = ShortArray(n)
        for (i in 0 until n) px[i] = lut[ras.idx[i].toInt() and 15]
        val bmp = try {
            Bitmap.createBitmap(ras.w, ras.h, Bitmap.Config.RGB_565).also { it.copyPixelsFromBuffer(ShortBuffer.wrap(px)) }
        } catch (ex: OutOfMemoryError) {
            null
        }
        if (bmp == null) return null
        rasterBmp?.recycle()
        rasterBmp = bmp
        rasterKey = key
        return bmp
    }

    /** Strokes [a, b] (float segment indices) of the route: outline pass then core pass. */
    private fun drawRouteRange(c: Canvas, r: Route, v: FrameView, a: Float, b: Float, w0: Float, w1: Float, c0: Int, c1: Int) {
        if (b - a < 0.001f) return
        setWorld(world, r.x[0].toFloat(), r.y[0].toFloat(), v)
        c.save()
        c.concat(world)
        val stroke = p.stroke
        stroke.strokeCap = Paint.Cap.ROUND
        stroke.strokeJoin = Paint.Join.ROUND
        val nb = (r.n - 1 + Route.BLOCK - 1) / Route.BLOCK
        for (pass in 0..1) {
            stroke.strokeWidth = (if (pass == 0) w0 else w1) / v.sc
            stroke.color = if (pass == 0) c0 else c1
            for (bi in 0 until nb) {
                val s = bi * Route.BLOCK
                val e = minOf(r.n - 1, s + Route.BLOCK)
                if (e <= a || s >= b) continue
                if (a <= s && b >= e) {
                    c.drawPath(r.blockPath(bi), stroke)
                    continue
                }
                val ua = max(a, s.toFloat())
                val ub = min(b, e.toFloat())
                scratch.reset()
                r.pointAt(ua, tmp)
                scratch.moveTo(tmp[0], tmp[1])
                var k = floor(ua).toInt() + 1
                while (k < ub) {
                    scratch.lineTo(r.rx[k], r.ry[k])
                    k++
                }
                r.pointAt(ub, tmp)
                scratch.lineTo(tmp[0], tmp[1])
                c.drawPath(scratch, stroke)
            }
        }
        c.restore()
    }

    private fun drawLights(c: Canvas, e: NavEngine, route: Route, v: FrameView) {
        if (route.lights.isEmpty()) return
        val s = e.st
        val prog = e.routeProgress
        var first = true
        for (l in route.lights) {
            if (prog >= 0 && l.u <= prog + 0.02f) continue          // already passed
            val dx = l.x - v.cx
            val dy = l.y - v.cy
            val px = CX + v.sc * (dx * v.cs - dy * v.sn)
            val py = MAP_PY - v.sc * (dx * v.sn + dy * v.cs)
            val isNext = first
            first = false
            if (px < 20f || px > W - 20f || py < 50f || py > H - 70f) continue   // off the screen
            drawTrafficLight(c, px, py - 17f, 30f)
            if (isNext && s.lightDist >= 0) c.outlinedText(p, "${s.lightDist}m", px + 36f, py - 25f, 2, WHITE)
        }
    }

    private fun drawTrafficLight(c: Canvas, cx: Float, cy: Float, h: Float) {
        val w = h * 0.46f
        val r = h * 0.13f
        c.rrect(p, cx - w / 2 - 1, cy - h / 2 - 1, w + 2, h + 2, w / 2.6f, BLACK)
        c.rrect(p, cx - w / 2, cy - h / 2, w, h, w / 3, rgb565(0x2104))
        c.disc(p, cx, cy - h * 0.29f, r, rgb565(0xF8A2))
        c.disc(p, cx, cy, r, rgb565(0xFDA0))
        c.disc(p, cx, cy + h * 0.29f, r, rgb565(0x3F09))
    }

    /** Destination marker; when it is off-screen it sticks to the screen edge pointing the way. */
    private fun drawDestBlip(c: Canvas, r: Route, v: FrameView, th: MapTheme) {
        val dx = r.x[r.n - 1] - v.cx
        val dy = r.y[r.n - 1] - v.cy
        val sx = v.sc * (dx * v.cs - dy * v.sn)
        val sy = -v.sc * (dx * v.sn + dy * v.cs)
        val dist = sqrt(sx * sx + sy * sy)
        var outside = false
        val px: Float
        val py: Float
        if (dist > 1f && !insideFrame(CX + sx, MAP_PY + sy, 20f)) {
            rayToFrame(CX, MAP_PY, sx / dist, sy / dist, 20f, pos)
            px = pos[0]
            py = pos[1]
            outside = true
        } else {
            px = CX + sx
            py = MAP_PY + sy
        }
        c.disc(p, px, py, if (outside) 9f else 11f, BLACK)
        c.disc(p, px, py, if (outside) 7f else 9f, th.blip)
        if (!outside) c.disc(p, px, py, 3f, BLACK)
    }

    /** North marker riding 30 px inside the screen edge, steered clear of the speed and the badge. */
    private fun drawNorth(c: Canvas, hdg: Float) {
        val a = hdg * PI.toFloat() / 180f
        val dx = -sin(a)
        val dy = -cos(a)
        rayToFrame(CX, H / 2, dx, dy, 30f, pos)
        var nx = pos[0]
        val ny = pos[1]
        if ((ny < 100f || ny > H - 130f) && abs(nx - CX) < 80f) nx = if (nx >= CX) CX + 80f else CX - 80f
        c.disc(p, nx, ny, 13f, BLACK)
        c.disc(p, nx, ny, 11f, TRACK)
        c.plainText(p, "N", nx + 1f, ny - 7f, 2, WHITE)
    }

    /** Is the point inside the screen outline (rounded rectangle) inset by [inset]? */
    private fun insideFrame(x: Float, y: Float, inset: Float): Boolean {
        if (x < inset || x > W - inset || y < inset || y > H - inset) return false
        val rad = CORNER - inset
        val cx = if (x < CX) inset + rad else W - inset - rad
        val cy = if (y < H / 2) inset + rad else H - inset - rad
        val ex = x - cx
        val ey = y - cy
        return !(abs(ex) > rad && abs(ey) > rad) || ex * ex + ey * ey <= rad * rad
    }

    /**
     * Where the ray from (ox, oy) with unit direction (dx, dy) leaves the screen outline
     * (rounded rectangle) inset by [inset]: result in [out].
     */
    private fun rayToFrame(ox: Float, oy: Float, dx: Float, dy: Float, inset: Float, out: FloatArray) {
        val tx = if (dx == 0f) 1e9f else (if (dx > 0) (W - inset - ox) / dx else (inset - ox) / dx)
        val ty = if (dy == 0f) 1e9f else (if (dy > 0) (H - inset - oy) / dy else (inset - oy) / dy)
        var s = min(tx, ty)
        val px = ox + dx * s
        val py = oy + dy * s
        val rad = CORNER - inset
        if (rad > 0f && (px < inset + rad || px > W - inset - rad) && (py < inset + rad || py > H - inset - rad)) {
            // Inside a corner square: intersect with that corner's circle instead.
            val cx = if (px < CX) inset + rad else W - inset - rad
            val cy = if (py < H / 2) inset + rad else H - inset - rad
            val mx = ox - cx
            val my = oy - cy
            val md = mx * dx + my * dy
            val cc = mx * mx + my * my - rad * rad
            s = -md + sqrt(max(0f, md * md - cc))
        }
        out[0] = ox + dx * s
        out[1] = oy + dy * s
    }

    /** selectPlayerSprite(): car / motorcycle / bicycle / walking marker. */
    private fun drawPlayer(c: Canvas, s: NavState, now: Long) {
        val id = when (s.vehicleMode) {
            1 -> {
                val lean = s.hdgRate * 0.85f
                when {
                    lean <= -15f -> 3
                    lean <= -5f -> 4
                    lean >= 15f -> 7
                    lean >= 5f -> 6
                    else -> 5
                }
            }
            2 -> if (s.speedKmh <= 1) 8 else intArrayOf(9, 10, 11, 10)[(now / (420 - s.speedKmh * 8).coerceIn(130, 360)).toInt() and 3]
            3 -> if (s.speedKmh <= 0) 12 else intArrayOf(13, 14, 15, 16)[(now / (340 - s.speedKmh * 20).coerceIn(120, 280)).toInt() and 3]
            else -> {
                val kmh = s.speedKmh
                if (kmh >= 0 && lastLonMs > 0 && now > lastLonMs) {
                    val dt = (now - lastLonMs) / 1000f
                    if (dt >= 0.15f && dt < 3f) {
                        val inst = (kmh - lastLonSpeed) / (3.6f * 9.8f * dt)
                        smoothAccel = smoothAccel * 0.65f + inst * 0.35f
                        lastLonSpeed = kmh.toFloat()
                        lastLonMs = now
                    }
                } else if (kmh >= 0) {
                    lastLonSpeed = kmh.toFloat()
                    lastLonMs = now
                }
                when {
                    smoothAccel >= 0.07f -> 1
                    smoothAccel <= -0.07f -> 2
                    else -> 0
                }
            }
        }
        val bmp = players[id] ?: return
        c.drawBitmap(bmp, (CX - 24f).roundToInt().toFloat(), (MAP_PY - 24f).roundToInt().toFloat(), p.bmp)
    }

    // ------------------------------------------------------------------ frame rings

    /**
     * The firmware's two rings (outer = whole trip, inner = countdown to the turn) become frames
     * around the rectangular screen, still starting at the top centre and running clockwise.
     */
    private fun drawRingLayer(c: Canvas, e: NavEngine, now: Long) {
        val s = e.st
        val style = Theme.style(s.themeIdx, s.nightOn)
        val plain = s.cleanOn || style == Theme.ST_DRAGON
        val hasCam = s.hasCam && !plain
        val over = hasCam && s.camLimit > 0 && s.speedKmh > s.camLimit
        var alertCol = 0
        var alertAlpha = 0
        if (over) {
            alertCol = RED
            alertAlpha = (85 + 95 * (0.5 + 0.5 * sin(now * 0.012f))).toInt()
        } else if (hasCam && s.camDist > 0 && s.camDist <= 300) {
            alertCol = ORANGE
            alertAlpha = (65 + 75 * (0.5 + 0.5 * sin(now * 0.007f))).toInt()
        }
        if (alertAlpha > 0) edgeGlow(c, alertCol, alertAlpha)

        val stroke = p.stroke
        stroke.strokeCap = Paint.Cap.BUTT
        if (e.ringActive) {
            val prog = e.ringShown.coerceIn(0f, 1f)
            measure.setPath(turnFrame, false)
            val len = measure.length
            stroke.strokeWidth = TURN_W
            stroke.color = TRACK
            c.drawPath(turnFrame, stroke)
            if (prog < 0.998f) {
                stroke.color = YELLOW
                segment.reset()
                measure.getSegment(prog * len, len, segment, true)
                c.drawPath(segment, stroke)
            }
            if (prog > 0.002f && prog < 0.998f) {                 // round ends of the remaining arc
                measure.getPosTan(prog * len, pos, null)
                c.disc(p, pos[0], pos[1], TURN_W / 2, YELLOW)
                measure.getPosTan(0f, pos, null)
                c.disc(p, pos[0], pos[1], TURN_W / 2, YELLOW)
            }
        }
        val trip = if (plain) -1f else e.tripFrac(now)
        if (trip >= 0f) {
            measure.setPath(tripFrame, false)
            val len = measure.length
            stroke.strokeWidth = TRIP_W
            stroke.color = TRIP_LEFT
            c.drawPath(tripFrame, stroke)
            if (trip > 0.002f) {
                stroke.color = TRIP_DONE
                segment.reset()
                measure.getSegment(0f, trip * len, segment, true)
                c.drawPath(segment, stroke)
            }
            if (trip > 0.002f && trip < 0.998f) {                 // the "you are here" dot
                measure.getPosTan(trip * len, pos, null)
                c.disc(p, pos[0], pos[1], 4.5f, BLACK)
                c.disc(p, pos[0], pos[1], 3f, WHITE)
            }
        }
    }

    /** drawEdgeAlertGlow(): a band GLOW px deep along the screen edges, fading in from nothing. */
    private fun edgeGlow(c: Canvas, col: Int, alpha: Int) {
        val r = Color.red(col)
        val g = Color.green(col)
        val b = Color.blue(col)
        val c0 = Color.argb(0, r, g, b)
        val c1 = Color.argb(alpha, r, g, b)
        val fill = p.fill
        fill.shader = LinearGradient(0f, GLOW, 0f, 0f, c0, c1, Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, W, GLOW, fill)
        fill.shader = LinearGradient(0f, H - GLOW, 0f, H, c0, c1, Shader.TileMode.CLAMP)
        c.drawRect(0f, H - GLOW, W, H, fill)
        fill.shader = LinearGradient(GLOW, 0f, 0f, 0f, c0, c1, Shader.TileMode.CLAMP)
        c.drawRect(0f, GLOW, GLOW, H - GLOW, fill)
        fill.shader = LinearGradient(W - GLOW, 0f, W, 0f, c0, c1, Shader.TileMode.CLAMP)
        c.drawRect(W - GLOW, GLOW, W, H - GLOW, fill)
        fill.shader = null
    }

    // ------------------------------------------------------------------ HUD

    private fun drawSpeed(c: Canvas, e: NavEngine, hasCam: Boolean) {
        val s = e.st
        if (s.speedKmh < 0) return
        val th = Theme.get(s.themeIdx, s.nightOn)
        val over = hasCam && s.camLimit > 0 && s.speedKmh > s.camLimit
        val sx = if (hasCam) CX - 44f else CX
        c.outlinedText(p, "${s.speedKmh}", sx, 34f, 5, if (over) RED else th.hud)
        c.outlinedText(p, "km/h", sx, 76f, 1, if (over) OVER_UNIT else th.hud)
        if (hasCam) {
            val bx = CX + 56f
            val by = 60f
            c.disc(p, bx, by, 27f, BLACK)
            c.disc(p, bx, by, 25f, SIGNRED)
            c.disc(p, bx, by, 19f, WHITE)
            val lim = "${s.camLimit}"
            val sz = if (lim.length >= 3) 2 else 3
            c.plainText(p, lim, bx, by - capPx(sz) / 2, sz, BLACK)
            c.outlinedText(p, distText(s.camDist), bx, by + 31f, 2, if (over) OVER_UNIT else WHITE)
        }
    }

    private fun capPx(size: Int) = fontPx(size) * 0.711f

    private fun drawLanes(c: Canvas, e: NavEngine, hasCam: Boolean) {
        val s = e.st
        if (s.laneN <= 0 || s.navDir == "S" || s.navDist > MAP_NEAR_M) return
        val lw = (min(36f * 30 / 32, 210f / s.laneN) * s.laneN).toInt()
        val y = if (hasCam) 114 else 100
        c.dimRect(p, CX - lw / 2f - 9f, (y - 5).toFloat(), (lw + 18).toFloat(), 40f, 11f, 70)
        TurnIcons.drawLanes(c, p, s.laneBg, s.laneFr, s.laneN, CX, y.toFloat(), 210f, 30f)
    }

    /** Turn arrow + distance against the bottom edge; grows inside 150 m. */
    private fun drawBadge(c: Canvas, e: NavEngine, style: Int, tripOn: Boolean) {
        val s = e.st
        val th = Theme.get(s.themeIdx, s.nightOn)
        val marauder = style == Theme.ST_MARAUDER
        val dy = BOTTOM_DY
        if (s.cruiseOn) {
            c.outlinedText(p, "CRUISE", CX, 392f + dy, 2, if (marauder) th.hud else CYAN)
            return
        }
        if (!s.inNav) return
        val isS = s.navDir == "S"
        val far = !isS && s.navDist > STAGE_FAR_M
        val near = !isS && s.navDist <= MAP_NEAR_M
        val veryNear = !isS && s.navDist <= STAGE_NEAR_M
        val baseCol = if (marauder) th.hud else WHITE
        val col = if (veryNear) (if (marauder) th.route else ORANGE) else baseCol
        val dt = distText(s.navDist)
        if (!near) {
            val up = if (tripOn) 24 else 0
            TurnIcons.drawBigIcon(c, p, if (isS || far) "S" else s.navDir, baseCol, s.navAngle, 1f, CX - 48f, (368 - up + dy), (418 - up + dy), 60f)
            val sz = if (dt.length <= 4) 4 else 3
            c.outlinedText(p, dt, CX + 46f, ((if (sz == 4) 378 else 382) - up + dy), sz, baseCol)
            if (tripOn) drawTripLine(c, s, th, 404f + dy)
        } else {
            val top = 344f + dy
            TurnIcons.drawBigIcon(c, p, s.navDir, col, s.navAngle, 1f, CX - 58f, top, top + 60f, 84f)
            c.outlinedText(p, dt, CX + 54f, top + 14f, if (dt.length <= 4) 5 else 4, col)
        }
    }

    private fun drawTripLine(c: Canvas, s: NavState, th: MapTheme, y: Float) {
        val a = "%02d:%02d".format((s.tripEta / 100) % 24, s.tripEta % 100)
        val b = if (s.tripRemainM >= 100000) "${s.tripRemainM / 1000}km" else distText(s.tripRemainM)
        val lights = s.tripLights > 0
        val cw = 12f
        val gap = 14f
        val cnt = if (lights) "${s.tripLights}" else ""
        val w = (a.length + b.length) * cw + gap + (if (lights) gap + 13f + cnt.length * cw else 0f)
        var x = CX - w / 2f
        c.dimRect(p, x - 10f, y - 5f, w + 20f, 26f, 12f, 75)
        c.plainText(p, a, x + a.length * cw / 2f, y, 2, th.hud)
        x += a.length * cw + gap
        c.plainText(p, b, x + b.length * cw / 2f, y, 2, WHITE)
        x += b.length * cw + gap
        if (lights) {
            drawTrafficLight(c, x + 5f, y + 7f, 18f)
            x += 13f
            c.plainText(p, cnt, x + cnt.length * cw / 2f, y, 2, WHITE)
        }
    }

    private fun drawHints(c: Canvas, e: NavEngine, now: Long) {
        val s = e.st
        if (s.rerouteAt != 0L && now - s.rerouteAt > 20000) s.rerouteAt = 0
        if (s.fasterAt != 0L && now - s.fasterAt > 30000) s.fasterAt = 0
        if (s.rerouteAt != 0L) {
            val dots = "...".substring(0, (1 + now / 400 % 3).toInt())
            drawBanner(c, "REROUTING$dots", 180f, ORANGE)
        } else if (s.fasterAt != 0L) {
            drawBanner(c, "FASTER ROUTE  -${s.fasterMin}min", 180f, GREEN)
        }
        if (s.gpsWeak) {
            val gx = CX - 128f
            val gy = 150f
            c.disc(p, gx, gy, 19f, BLACK)
            c.disc(p, gx, gy, 17f, rgb565(0x4208))
            c.plainText(p, "GPS", gx + 1f, gy - 7f, 1, ORANGE)
            c.plainText(p, "GPS", gx, gy - 7f, 1, ORANGE)
            p.stroke.strokeWidth = 1f
            p.stroke.strokeCap = Paint.Cap.BUTT
            p.stroke.color = RED
            c.drawLine(gx - 11f, gy + 9f, gx + 11f, gy - 9f, p.stroke)
            c.drawLine(gx - 11f, gy + 10f, gx + 11f, gy - 8f, p.stroke)
        }
    }

    private fun drawBanner(c: Canvas, t: String, y: Float, col: Int) {
        val w = t.length * 12f + 24f
        c.dimRect(p, CX - w / 2, y - 6f, w, 28f, 13f, 60)
        c.plainText(p, t, CX, y, 2, col)
    }
}
