package com.example.miwatchnav.render

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import com.example.miwatchnav.core.rgb565
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.tan

/**
 * Antialiased vector icons made of the firmware's three primitives (thick line with a flat start
 * and round end, arrow-head triangle, disc), NavWidgets.h. An icon is recorded in local
 * coordinates, then scaled down to fit a box and centred, exactly like iconFitAt().
 */
class Icon {
    private class Seg(val x0: Float, val y0: Float, val x1: Float, val y1: Float, val r: Float, val c: Int)
    private class Tri(val ax: Float, val ay: Float, val bx: Float, val by: Float, val cx: Float, val cy: Float, val s: Float, val c: Int)
    private class Disc(val x: Float, val y: Float, val r: Float, val c: Int)

    private val segs = ArrayList<Seg>()
    private val tris = ArrayList<Tri>()
    private val discs = ArrayList<Disc>()
    private val byColour = LinkedHashMap<Long, MutableList<Seg>>()
    private val strokePath = Path()
    private val fillPath = Path()

    var minX = Float.MAX_VALUE
        private set
    var minY = Float.MAX_VALUE
        private set
    var maxX = -Float.MAX_VALUE
        private set
    var maxY = -Float.MAX_VALUE
        private set

    val isEmpty get() = segs.isEmpty() && tris.isEmpty() && discs.isEmpty()

    /** Bounds inset by one pixel, as iconFitAt() measures them. */
    fun bounds(out: FloatArray) {
        out[0] = minX + 1
        out[1] = minY + 1
        out[2] = maxX - 1
        out[3] = maxY - 1
    }

    private fun expand(x0: Float, y0: Float, x1: Float, y1: Float) {
        minX = min(minX, x0)
        minY = min(minY, y0)
        maxX = max(maxX, x1)
        maxY = max(maxY, y1)
    }

    /** thickLine(): flat start, round end. */
    fun line(x0: Float, y0: Float, x1: Float, y1: Float, w: Float, c: Int) {
        val r = w / 2
        segs.add(Seg(x0, y0, x1, y1, r, c))
        byColour.getOrPut(key(c, r)) { ArrayList() }.add(segs.last())
        expand(min(x0, x1) - r - 1, min(y0, y1) - r - 1, max(x0, x1) + r + 1, max(y0, y1) + r + 1)
    }

    /** arrowHead(): deg 0 = up, -90 = left, 90 = right, 180 = down. [s] = length. */
    fun arrow(x: Float, y: Float, deg: Float, s: Float, c: Int) {
        val a = deg * PI.toFloat() / 180f
        val dx = sin(a)
        val dy = -cos(a)
        val px = cos(a)
        val py = sin(a)
        tris.add(Tri(x + dx * s, y + dy * s, x + px * s * 0.8f, y + py * s * 0.8f, x - px * s * 0.8f, y - py * s * 0.8f, s, c))
        expand(min(min(x + dx * s, x + px * s * 0.8f), x - px * s * 0.8f) - 1,
               min(min(y + dy * s, y + py * s * 0.8f), y - py * s * 0.8f) - 1,
               max(max(x + dx * s, x + px * s * 0.8f), x - px * s * 0.8f) + 1,
               max(max(y + dy * s, y + py * s * 0.8f), y - py * s * 0.8f) + 1)
    }

    fun disc(x: Float, y: Float, r: Float, c: Int) {
        discs.add(Disc(x, y, r, c))
        expand(x - r - 1, y - r - 1, x + r + 1, y + r + 1)
    }

    /** Draws the icon at its recorded coordinates. With [halo], a near-black outline of HALO_R px is drawn first. */
    fun render(c: Canvas, p: Paints, halo: Boolean) {
        val s = p.stroke
        if (halo) {
            s.strokeCap = Paint.Cap.ROUND
            s.strokeJoin = Paint.Join.ROUND
            s.color = HALO
            for (list in byColour.values) {
                strokePath.reset()
                for (g in list) {
                    strokePath.moveTo(g.x0, g.y0)
                    strokePath.lineTo(g.x1, g.y1)
                }
                s.strokeWidth = 2 * list[0].r + 2 * HALO_R
                c.drawPath(strokePath, s)
            }
            for (t in tris) triangle(t, 1f + HALO_R / (INRADIUS * t.s), HALO, c, p)
            for (d in discs) c.drawCircle(d.x, d.y, d.r + HALO_R, p.fill.apply { color = HALO })
        }
        s.strokeCap = Paint.Cap.BUTT
        s.strokeJoin = Paint.Join.ROUND
        for (list in byColour.values) {
            strokePath.reset()
            fillPath.reset()
            for (g in list) {
                strokePath.moveTo(g.x0, g.y0)
                strokePath.lineTo(g.x1, g.y1)
                fillPath.addCircle(g.x1, g.y1, g.r, Path.Direction.CW)
            }
            s.strokeWidth = 2 * list[0].r
            s.color = list[0].c
            c.drawPath(strokePath, s)
            c.drawPath(fillPath, p.fill.apply { color = list[0].c })
        }
        for (t in tris) triangle(t, 1f, t.c, c, p)
        for (d in discs) c.drawCircle(d.x, d.y, d.r, p.fill.apply { color = d.c })
    }

    private fun key(c: Int, r: Float) = (c.toLong() shl 32) or (r.toRawBits().toLong() and 0xFFFFFFFFL)

    private fun triangle(t: Tri, f: Float, col: Int, c: Canvas, p: Paints) {
        val gx = (t.ax + t.bx + t.cx) / 3
        val gy = (t.ay + t.by + t.cy) / 3
        fillPath.reset()
        fillPath.moveTo(gx + (t.ax - gx) * f, gy + (t.ay - gy) * f)
        fillPath.lineTo(gx + (t.bx - gx) * f, gy + (t.by - gy) * f)
        fillPath.lineTo(gx + (t.cx - gx) * f, gy + (t.cy - gy) * f)
        fillPath.close()
        c.drawPath(fillPath, p.fill.apply { color = col })
    }

    companion object {
        /** Halo colour 0x0841 (pure black is "transparent" on the firmware). */
        val HALO = rgb565(0x0841)
        const val HALO_R = 3f
        private const val INRADIUS = 0.3846f      // arrowHead(): inradius / s
    }
}

internal object TurnIcons {
    private val WHITE = rgb565(Theme.C_WHITE)
    private val BLACK = rgb565(Theme.C_BLACK)
    private val GREEN = rgb565(Theme.C_GREEN)
    private val RED = rgb565(Theme.C_RED)
    private val SEP = rgb565(Theme.C_SEP)
    private val DIM = rgb565(Theme.C_DIM)
    private val box = FloatArray(4)

    /** Angle to draw for a direction, or null when it is not a turn. */
    fun dirAngle(dir: String, navAngle: Float): Float? {
        if (!navAngle.isNaN() && (dir == "L" || dir == "R" || dir == "SL" || dir == "SR")) {
            val left = dir == "L" || dir == "SL"
            if ((left && navAngle < 0) || (!left && navAngle > 0)) return navAngle.coerceIn(-150f, 150f)
        }
        return when (dir) {
            "L" -> -90f
            "R" -> 90f
            "SL" -> -45f
            "SR" -> 45f
            else -> null
        }
    }

    /** Records a turn arrow (drawTurn) centred on the origin. */
    private fun turn(ic: Icon, deg: Float, col: Int, k: Float) {
        val sv = ((abs(deg) - 90f) / 60f).coerceIn(0f, 1f)
        val w = (42f - 6f * sv) * k
        val stem = (86f + 40f * sv) * k
        val arm = (78f + 30f * sv) * k
        val head = (62f - 6f * sv) * k
        val a = deg * PI.toFloat() / 180f
        val dx = sin(a)
        val dy = -cos(a)
        val px = cos(a)
        val py = sin(a)
        val ex = dx * arm
        val ey = dy * arm
        val tx = ex + dx * head
        val ty = ey + dy * head
        val c1x = ex + px * head * 0.8f
        val c1y = ey + py * head * 0.8f
        val c2x = ex - px * head * 0.8f
        val c2y = ey - py * head * 0.8f
        val minX = min(min(-w / 2, ex - w / 2), min(tx, c1x))
        val maxX = max(max(w / 2, ex + w / 2), max(tx, c1x))
        val minY = min(min(-w / 2, ey - w / 2), min(ty, c1y))
        val maxY = max(max(stem, ey + w / 2), max(ty, c1y))
        val ox = -(minX + maxX) / 2
        val oy = -(minY + maxY) / 2
        val end = bentStroke(ic, ox, oy, stem, arm, deg, 40f * k, w, col, (40f - 28f * sv) * k)
        ic.arrow(end[0], end[1], deg, head, col)
    }

    /** bentStroke(): straight up, then a rounded corner towards [deg]. Returns the end point. */
    private fun bentStroke(ic: Icon, ox: Float, oy: Float, stem: Float, arm: Float, deg: Float, fillet: Float, w: Float, col: Int, maxT: Float): FloatArray {
        val a = deg * PI.toFloat() / 180f
        val dx = sin(a)
        val dy = -cos(a)
        var t = fillet * tan(abs(a) / 2)
        if (abs(deg) > 3) {
            val minT = min(fillet * 0.55f, maxT)
            if (t < minT) t = minT
        }
        if (t > maxT) t = maxT
        if (t > arm * 0.7f) t = arm * 0.7f
        if (t > stem * 0.7f) t = stem * 0.7f
        val p1x = ox
        val p1y = oy + t
        val p2x = ox + dx * t
        val p2y = oy + dy * t
        val endX = ox + dx * arm
        val endY = oy + dy * arm
        if (t < 0.5f && abs(deg) < 1) {                 // straight: one piece, no seam
            ic.line(ox, oy + stem, endX, endY, w, col)
            return floatArrayOf(endX, endY)
        }
        var lx = p1x
        var ly = p1y
        for (i in 1..12) {
            val u = i / 12f
            val v = 1 - u
            val x = v * v * p1x + 2 * v * u * ox + u * u * p2x
            val y = v * v * p1y + 2 * v * u * oy + u * u * p2y
            ic.line(lx, ly, x, y, w, col)
            lx = x
            ly = y
        }
        ic.line(p2x, p2y, endX, endY, w, col)
        ic.line(ox, oy + stem, p1x, p1y, w, col)
        return floatArrayOf(endX, endY)
    }

    /** drawUturn(). */
    private fun uturn(ic: Icon, col: Int, k: Float) {
        val w = 42f * k
        val r = 54f * k
        val leg = 130f * k
        val down = 44f * k
        val head = 50f * k
        val minX = -r - head * 0.8f
        val maxX = r + w / 2
        val minY = -r - w / 2
        val maxY = max(leg, down + head)
        val ox = -(minX + maxX) / 2
        val oy = -(minY + maxY) / 2
        ic.line(ox + r, oy + leg, ox + r, oy, w, col)
        var lx = ox + r
        var ly = oy
        for (i in 1..16) {
            val t = PI.toFloat() * i / 16
            val x = ox + r * cos(t)
            val y = oy - r * sin(t)
            ic.line(lx, ly, x, y, w, col)
            lx = x
            ly = y
        }
        ic.line(ox - r, oy, ox - r, oy + down, w, col)
        ic.arrow(ox - r, oy + down, 180f, head, col)
    }

    /** drawArrive(): a bullseye. */
    private fun arrive(ic: Icon, col: Int, k: Float) {
        ic.disc(0f, 0f, 88f * k, col)
        ic.disc(0f, 0f, 43f * k, BLACK)
        ic.disc(0f, 0f, 20f * k, col)
    }

    /**
     * drawBigIconAt(): the direction icon scaled down (never up) to fit the box
     * [cx - maxW/2, top, cx + maxW/2, bottom] and centred in it.
     */
    fun drawBigIcon(c: Canvas, p: Paints, dir: String, col: Int, navAngle: Float, laneK: Float,
                    cx: Float, top: Float, bottom: Float, maxW: Float, halo: Boolean = true) {
        val ic = Icon()
        val deg = dirAngle(dir, navAngle)
        when {
            dir == "U" -> uturn(ic, col, 0.70f * laneK)
            dir == "A" -> arrive(ic, if (col == WHITE) GREEN else col, 0.78f * laneK)
            deg != null -> turn(ic, deg, col, 0.78f * laneK)
            else -> turn(ic, 0f, col, 0.62f * laneK)        // straight ahead
        }
        if (ic.isEmpty) return
        ic.bounds(box)
        val w = box[2] - box[0]
        val h = box[3] - box[1]
        if (w <= 0 || h <= 0) return
        val sc = min(1f, min((bottom - top) / h, maxW / w))
        val ox = (box[0] + box[2]) / 2
        val oy = (box[1] + box[3]) / 2
        c.save()
        c.translate(cx, (top + bottom) / 2)
        c.scale(sc, sc)
        c.translate(-ox, -oy)
        ic.render(c, p, halo)
        c.restore()
    }

    // ------------------------------------------------------------------ lanes

    /** AMap lane direction code → direction bits: 1 straight, 2 left, 4 right, 8 left U-turn, 16 right U-turn. */
    fun laneFlags(code: Int): Int = when (code) {
        0 -> 1
        1 -> 2
        2 -> 3
        3 -> 4
        4 -> 5
        5 -> 8
        6 -> 6
        7 -> 7
        8 -> 16
        9 -> 9
        10 -> 17
        11 -> 10
        12 -> 20
        else -> 1
    }

    private fun arcLine(ic: Icon, ox: Float, oy: Float, r: Float, a0: Float, a1: Float, w: Float, col: Int) {
        var px = ox + r * cos(a0 * PI.toFloat() / 180f)
        var py = oy + r * sin(a0 * PI.toFloat() / 180f)
        for (i in 1..4) {
            val a = (a0 + (a1 - a0) * i / 4) * PI.toFloat() / 180f
            val nx = ox + r * cos(a)
            val ny = oy + r * sin(a)
            ic.line(px, py, nx, ny, w, col)
            px = nx
            py = ny
        }
    }

    /** drawLaneGlyph(): the direction symbols of one lane. */
    private fun laneGlyph(ic: Icon, cx: Float, y0: Float, h: Float, flags: Int, col: Int) {
        val k = h / 32f
        val w = 4.6f * k
        val hs = 6.8f * k
        val base = y0 + h
        val top = y0 + 3 * k
        if (flags and 1 != 0) {
            ic.line(cx, base, cx, top + hs, w, col)
            ic.arrow(cx, top + hs, 0f, hs, col)
        }
        if (flags and 6 != 0) {
            val rr = 4.5f * k
            val arm = 9f * k
            val cy = y0 + h * (if (flags and 1 != 0) 0.6f else 0.42f)
            ic.line(cx, base, cx, cy + rr, w, col)
            if (flags and 4 != 0) {
                arcLine(ic, cx + rr, cy + rr, rr, 180f, 270f, w, col)
                ic.line(cx + rr, cy, cx + arm, cy, w, col)
                ic.arrow(cx + arm, cy, 90f, hs, col)
            }
            if (flags and 2 != 0) {
                arcLine(ic, cx - rr, cy + rr, rr, 0f, -90f, w, col)
                ic.line(cx - rr, cy, cx - arm, cy, w, col)
                ic.arrow(cx - arm, cy, -90f, hs, col)
            }
        }
        if (flags and 24 != 0) {
            val u = 4.2f * k
            val ut = top + 6 * k + u
            val down = y0 + h * 0.62f
            ic.line(cx, base, cx, ut, w, col)
            if (flags and 8 != 0) {
                arcLine(ic, cx - u, ut, u, 0f, -180f, w, col)
                ic.line(cx - 2 * u, ut, cx - 2 * u, down - hs, w, col)
                ic.arrow(cx - 2 * u, down - hs, 180f, hs, col)
            }
            if (flags and 16 != 0) {
                arcLine(ic, cx + u, ut, u, 180f, 360f, w, col)
                ic.line(cx + 2 * u, ut, cx + 2 * u, down - hs, w, col)
                ic.arrow(cx + 2 * u, down - hs, 180f, hs, col)
            }
        }
        if (flags and 31 == 0) {
            ic.line(cx, base, cx, top + hs, w, col)
            ic.arrow(cx, top + hs, 0f, hs, col)
        }
    }

    /**
     * drawLanesAt(): [n] lanes side by side, centred on [centerX], tops at [y0]. Each lane shows the
     * directions it allows (separators) and, unless marked 0xF, the recommended direction in white.
     */
    fun drawLanes(c: Canvas, p: Paints, laneBg: ByteArray, laneFr: ByteArray, n: Int, centerX: Float, y0: Float, maxW: Float, h: Float) {
        val lw = min(36f * h / 32f, maxW / n)
        val x0 = centerX - lw * n / 2
        val base = Icon()
        val rec = Icon()
        for (i in 0 until n) {
            val cx = x0 + lw * (i + 0.5f)
            val isRec = laneFr[i].toInt() and 0xFF != 0xF
            laneGlyph(base, cx, y0, h, laneFlags(laneBg[i].toInt() and 0xFF), if (isRec) SEP else DIM)
            if (isRec) laneGlyph(rec, cx, y0, h, laneFlags(laneFr[i].toInt() and 0xFF), WHITE)
        }
        base.render(c, p, false)
        rec.render(c, p, false)
        // Dashed separators between lanes: 4 on, 4 off.
        p.stroke.strokeWidth = 1f
        p.stroke.strokeCap = Paint.Cap.BUTT
        for (i in 1 until n) {
            val x = Math.round(x0 + lw * i).toFloat()
            var y = y0
            while (y < y0 + h) {
                p.stroke.color = SEP
                c.drawLine(x, y, x, min(y + 4f, y0 + h), p.stroke)
                y += 8f
            }
        }
    }
}
