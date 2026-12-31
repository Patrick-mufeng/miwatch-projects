package com.example.miwatchnav.core

import android.graphics.Path
import kotlin.math.sqrt

/** One feature of a vector chunk. Points are metres relative to the chunk origin. */
class Feature(val cls: Int, val poly: Boolean, val x: IntArray, val y: IntArray) {
    var minX = Int.MAX_VALUE
    var minY = Int.MAX_VALUE
    var maxX = Int.MIN_VALUE
    var maxY = Int.MIN_VALUE

    init {
        for (i in x.indices) {
            if (x[i] < minX) minX = x[i]
            if (x[i] > maxX) maxX = x[i]
            if (y[i] < minY) minY = y[i]
            if (y[i] > maxY) maxY = y[i]
        }
    }

    /** 10 = park, 11 = water for polygons; 1 (highway) … 5 (ramp) for roads. */
    val kind get() = cls and 0x7F
    val path by lazy {
        Path().apply {
            moveTo(x[0].toFloat(), y[0].toFloat())
            for (i in 1 until x.size) lineTo(x[i].toFloat(), y[i].toFloat())
            if (poly) close()
        }
    }
}

/**
 * A "map chunk" (bulk type 1): features around the vehicle, all relative to the chunk origin.
 * Roads are merged per class so a frame needs a handful of draw calls instead of thousands.
 */
class VectorChunk(val frame: Int, val ox: Int, val oy: Int, val feats: List<Feature>) {
    val polygons = feats.filter { it.poly }
    private val merged = HashMap<Int, Path>()

    fun roadPath(cls: Int): Path = merged.getOrPut(cls) {
        Path().apply {
            for (f in feats) {
                if (f.poly || f.kind != cls) continue
                moveTo(f.x[0].toFloat(), f.y[0].toFloat())
                for (i in 1 until f.x.size) lineTo(f.x[i].toFloat(), f.y[i].toFloat())
            }
        }
    }
}

object VectorDecoder {
    /**
     * u16 frame, i32 origin x, i32 origin y (m), u16 count, then per feature
     * u8 class (|0x80 = polygon), u16 point count, count × (i16 dx, i16 dy).
     * Optionally wrapped as 'ZCHK' + u32 raw length + zlib.
     */
    fun decode(b: ByteArray): VectorChunk? {
        var data = b
        if (b.size >= 10 && b[0] == 'Z'.code.toByte() && b[1] == 'C'.code.toByte() &&
            b[2] == 'H'.code.toByte() && b[3] == 'K'.code.toByte()
        ) {
            val rawLen = i32(b, 4)
            if (rawLen < 12 || rawLen > BULK_CAP[1]) return null
            data = inflate(b, 8, b.size - 8, rawLen) ?: return null
        }
        if (data.size < 12) return null
        val frame = u16(data, 0)
        val ox = i32(data, 2)
        val oy = i32(data, 6)
        val n = u16(data, 10)
        var p = 12
        val feats = ArrayList<Feature>(n)
        for (i in 0 until n) {
            if (p + 3 > data.size) break
            val cls = u8(data, p)
            val np = u16(data, p + 1)
            p += 3
            if (p + np * 4 > data.size) break
            val xs = IntArray(np)
            val ys = IntArray(np)
            for (k in 0 until np) {
                xs[k] = i16(data, p + 4 * k)
                ys[k] = i16(data, p + 4 * k + 2)
            }
            p += np * 4
            feats.add(Feature(cls, (cls and 0x80) != 0, xs, ys))
        }
        return VectorChunk(frame, ox, oy, feats)
    }
}

/** A traffic light on the route: u = segment index + fraction along it. */
class Light(val x: Int, val y: Int, val u: Float)

/** Navigation route (bulk type 2) or the imported original route (bulk type 4). */
class Route(val frame: Int, val x: IntArray, val y: IntArray, val lights: List<Light>) {
    val n get() = x.size
    val cum = FloatArray(x.size)   // metres from the start

    // Coordinates relative to the first point, for drawing.
    val rx = FloatArray(x.size) { (x[it] - x[0]).toFloat() }
    val ry = FloatArray(x.size) { (y[it] - y[0]).toFloat() }
    private val blockPaths = HashMap<Int, Path>()

    init {
        for (i in 1 until x.size) {
            val dx = x[i] - x[i - 1]
            val dy = y[i] - y[i - 1]
            cum[i] = cum[i - 1] + sqrt((dx * dx + dy * dy).toDouble()).toFloat()
        }
    }

    fun pointAt(u: Float, out: FloatArray) {
        var k = u.toInt()
        if (k >= n - 1) {
            out[0] = rx[n - 1]
            out[1] = ry[n - 1]
            return
        }
        if (k < 0) k = 0
        val t = u - k
        out[0] = rx[k] + (rx[k + 1] - rx[k]) * t
        out[1] = ry[k] + (ry[k + 1] - ry[k]) * t
    }

    /** Static path for points [b·BLOCK, min(n-1, (b+1)·BLOCK)]; partial blocks are built per frame. */
    fun blockPath(b: Int): Path = blockPaths.getOrPut(b) {
        val s = b * BLOCK
        val e = minOf(n - 1, s + BLOCK)
        Path().apply {
            moveTo(rx[s], ry[s])
            for (k in s + 1..e) lineTo(rx[k], ry[k])
        }
    }

    companion object {
        const val BLOCK = 256
        const val MAX_POINTS = 24000
        const val MAX_LIGHTS = 600
    }
}

object RouteDecoder {
    /**
     * u16 frame, i32 start x, i32 start y (m), u16 count, then (count-1) × (i16 dx, i16 dy).
     * Optional trailer: u16 light count, each i32 x, i32 y, u16 segment, u8 fraction (0..255).
     */
    fun decode(b: ByteArray): Route? {
        if (b.size < 12) return null
        val frame = u16(b, 0)
        var px = i32(b, 2)
        var py = i32(b, 6)
        var n = u16(b, 10)
        if (n > Route.MAX_POINTS) n = Route.MAX_POINTS
        if (n < 1 || 12 + (n - 1) * 4 > b.size) return null
        val xs = IntArray(n)
        val ys = IntArray(n)
        xs[0] = px
        ys[0] = py
        for (i in 1 until n) {
            px += i16(b, 12 + 4 * (i - 1))
            py += i16(b, 14 + 4 * (i - 1))
            xs[i] = px
            ys[i] = py
        }
        val lights = ArrayList<Light>()
        var pos = 12 + (n - 1) * 4
        if (pos + 2 <= b.size) {
            val count = u16(b, pos)
            pos += 2
            for (i in 0 until count) {
                if (lights.size >= Route.MAX_LIGHTS || pos + 11 > b.size) break
                lights.add(Light(i32(b, pos), i32(b, pos + 4), u16(b, pos + 8) + u8(b, pos + 10) / 255f))
                pos += 11
            }
        }
        return Route(frame, xs, ys, lights)
    }
}

/**
 * A raster basemap tile (bulk type 3). (x0, y0) is the top-left corner in metres; row 0 is the
 * north edge. Each pixel is a 4-bit class: 0 block, 1 road, 2 park, 3 water (4..7 = buildings),
 * or an index into [palette565] when the phone sent one (satellite imagery).
 */
class RasterTile(
    val frame: Int, val x0: Int, val y0: Int, val w: Int, val h: Int,
    val mm: Int,                 // millimetres per pixel
    val palette565: IntArray?,   // 16 × RGB565, or null for class colours
    val idx: ByteArray
) {
    val mpp = mm / 1000f
}

object RasterDecoder {
    const val FLAG_PALETTE = 0x8000
    const val FLAG_BUILDINGS = 0x4000
    const val FLAG_DEFLATE = 0x2000
    const val FLAG_DELTA = 0x1000
    const val MM_MASK = 0x0FFF

    /**
     * 16-byte header: u16 frame, i32 x0, i32 y0, u16 w, u16 h, u16 flags (low 12 bits = mm/px,
     * encoded /10 when above 4000). Optional 32-byte palette, then 4-bit RLE (low nibble = class,
     * high nibble = run-1; 15 → 16 + next byte). The RLE may be zlib-compressed (u32 raw length
     * first) and XOR-differenced against [ref] (i32 ref x0, ref y0 before the length).
     */
    fun decode(b: ByteArray, ref: RasterTile?): RasterTile? {
        if (b.size < 16) return null
        val flags0 = u16(b, 14)
        val hasPalette = (flags0 and FLAG_PALETTE) != 0
        val delta = (flags0 and FLAG_DELTA) != 0
        val rleStart = when {
            delta -> 24
            hasPalette -> 48
            else -> 16
        }
        var data = b
        if ((flags0 and FLAG_DEFLATE) != 0) {
            if (b.size < rleStart + 4) return null
            val rawLen = i32(b, rleStart)
            val raw = inflate(b, rleStart + 4, b.size - rleStart - 4, rawLen) ?: return null
            data = ByteArray(rleStart + rawLen)
            System.arraycopy(b, 0, data, 0, rleStart)
            System.arraycopy(raw, 0, data, rleStart, rawLen)
        }
        if (data.size <= rleStart) return null
        val frame = u16(data, 0)
        val x0 = i32(data, 2)
        val y0 = i32(data, 6)
        val w = u16(data, 10)
        val h = u16(data, 12)
        val raw = u16(data, 14) and MM_MASK
        val mm = if (raw in 1..999) raw * 10 else raw
        if (w <= 0 || h <= 0 || w.toLong() * h > 1_690_000L || mm <= 0) return null
        val px = decodeRle(data, rleStart, w * h) ?: return null
        if (delta) {
            val r = ref ?: return null
            val refX0 = i32(data, 16)
            val refY0 = i32(data, 20)
            if (r.w != w || r.h != h || r.mm != mm) return null
            val dx = x0 - refX0
            val dy = refY0 - y0
            if ((dx.toLong() * 1000) % mm != 0L || (dy.toLong() * 1000) % mm != 0L) return null
            val ox = (dx.toLong() * 1000 / mm).toInt()
            val oy = (dy.toLong() * 1000 / mm).toInt()
            val xEnd = minOf(w, w - ox)
            val yEnd = minOf(h, h - oy)
            for (yy in maxOf(0, -oy) until yEnd) {
                var cur = yy * w + maxOf(0, -ox)
                var refRow = (yy + oy) * w + ox + maxOf(0, -ox)
                for (xx in maxOf(0, -ox) until xEnd) {
                    px[cur] = (px[cur].toInt() xor r.idx[refRow].toInt()).toByte()
                    cur++
                    refRow++
                }
            }
        }
        val palette = if (hasPalette) IntArray(16) { u16(data, 16 + 2 * it) } else null
        return RasterTile(frame, x0, y0, w, h, mm, palette, px)
    }

    private fun decodeRle(data: ByteArray, start: Int, total: Int): ByteArray? {
        val px = ByteArray(total)
        var pos = start
        var k = 0
        while (k < total) {
            if (pos >= data.size) return null
            val v = u8(data, pos++)
            var run = (v ushr 4) + 1
            if (run == 16) {
                if (pos >= data.size) return null
                run += u8(data, pos++)
            }
            if (run > total - k) return null
            val c = (v and 15).toByte()
            if (c.toInt() != 0) px.fill(c, k, k + run)
            k += run
        }
        return px
    }
}
