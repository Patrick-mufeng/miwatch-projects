package com.example.miwatchnav.source

import java.io.ByteArrayOutputStream
import java.util.zip.Deflater

/** Little-endian writer for the wire format. */
internal class Writer(cap: Int = 256) {
    private var buf = ByteArray(cap)
    var n = 0
        private set

    private fun need(extra: Int) {
        if (n + extra > buf.size) buf = buf.copyOf(maxOf(buf.size * 2, n + extra))
    }

    fun u8(v: Int) { need(1); buf[n++] = v.toByte() }
    fun u16(v: Int) { need(2); buf[n++] = v.toByte(); buf[n++] = (v shr 8).toByte() }
    fun i16(v: Int) = u16(v and 0xFFFF)
    fun i32(v: Int) { u16(v and 0xFFFF); u16((v shr 16) and 0xFFFF) }
    fun bytes(b: ByteArray, off: Int = 0, len: Int = b.size - off) { need(len); System.arraycopy(b, off, buf, n, len); n += len }
    fun ascii(s: String) { bytes(s.toByteArray(Charsets.US_ASCII)) }
    fun toByteArray() = buf.copyOf(n)
}

internal fun zlib(raw: ByteArray, level: Int = 6): ByteArray {
    val d = Deflater(level)
    try {
        d.setInput(raw)
        d.finish()
        val out = ByteArrayOutputStream(raw.size / 2 + 64)
        val tmp = ByteArray(8192)
        while (!d.finished()) {
            val c = d.deflate(tmp)
            if (c == 0) break
            out.write(tmp, 0, c)
        }
        return out.toByteArray()
    } finally {
        d.end()
    }
}

/** Splits a block into 'M' packets: 'M', u8 type, u8 id, u16 parts, u16 seq, u32 total, u32 off, payload. */
internal fun bulkPackets(type: Int, id: Int, data: ByteArray, payload: Int = 480): ArrayList<ByteArray> {
    val parts = (data.size + payload - 1) / payload
    val out = ArrayList<ByteArray>(parts)
    for (seq in 0 until parts) {
        val off = seq * payload
        val len = minOf(payload, data.size - off)
        val w = Writer(15 + len)
        w.ascii("M")
        w.u8(type)
        w.u8(id)
        w.u16(parts)
        w.u16(seq)
        w.i32(data.size)
        w.i32(off)
        w.bytes(data, off, len)
        out.add(w.toByteArray())
    }
    return out
}

/** One map feature: cls (|0x80 = polygon), points relative to the chunk origin in metres. */
class Feat(val cls: Int, val x: IntArray, val y: IntArray)

/** Bulk type 1: a vector chunk, optionally zlib-wrapped as 'ZCHK' + u32 raw length. */
internal fun encodeChunk(frame: Int, ox: Int, oy: Int, feats: List<Feat>, compress: Boolean): ByteArray {
    val w = Writer(64)
    w.u16(frame)
    w.i32(ox)
    w.i32(oy)
    w.u16(feats.size)
    for (f in feats) {
        w.u8(f.cls)
        w.u16(f.x.size)
        for (i in f.x.indices) {
            w.i16(f.x[i])
            w.i16(f.y[i])
        }
    }
    val raw = w.toByteArray()
    if (!compress) return raw
    val z = zlib(raw)
    val o = Writer(z.size + 8)
    o.ascii("ZCHK")
    o.i32(raw.size)
    o.bytes(z)
    return o.toByteArray()
}

/** Bulk type 2: the route with its traffic lights (x, y, segment, fraction 0..255). */
internal fun encodeRoute(frame: Int, xs: IntArray, ys: IntArray, lights: List<RouteLight>): ByteArray {
    val w = Writer(16 + xs.size * 4)
    w.u16(frame)
    w.i32(xs[0])
    w.i32(ys[0])
    w.u16(xs.size)
    for (i in 1 until xs.size) {
        w.i16(xs[i] - xs[i - 1])
        w.i16(ys[i] - ys[i - 1])
    }
    w.u16(lights.size)
    for (l in lights) {
        w.i32(l.x)
        w.i32(l.y)
        w.u16(l.seg)
        w.u8(l.frac)
    }
    return w.toByteArray()
}

internal class RouteLight(val x: Int, val y: Int, val seg: Int, val frac: Int)

/** A previously sent raster the next one can be XOR-differenced against. */
internal class RasterRef(val x0: Int, val y0: Int, val w: Int, val h: Int, val px: ByteArray)

/**
 * Bulk type 3: 16-byte header (u16 frame, i32 x0, i32 y0, u16 w, u16 h, u16 flags), then the
 * 4-bit RLE. Flags: 0x2000 = zlib (u32 raw length first), 0x1000 = XOR delta against [ref]
 * (i32 ref x0, ref y0 before the length); low 12 bits = mm/px (×1/10 when above 999).
 */
internal fun encodeRaster(frame: Int, x0: Int, y0: Int, w: Int, h: Int, mm: Int, px: ByteArray, ref: RasterRef?, compress: Boolean): ByteArray {
    var data = px
    // Phone rule (MapGeo.encodeRaster): mm/px above 4000 travels as mm/10, plus the palette bit.
    var flags = (mm and 0xC000) or (if (mm > 4000) mm / 10 else mm)
    var ox = 0
    var oy = 0
    if (ref != null) {
        require(ref.w == w && ref.h == h)
        ox = ((x0 - ref.x0) * 1000 / mm)
        oy = ((ref.y0 - y0) * 1000 / mm)
        data = ByteArray(w * h)
        // New pixel (xx, yy) = ref pixel (xx + ox, yy + oy) XOR raw; outside the overlap it is the raw value.
        for (yy in 0 until h) {
            val ry = yy + oy
            for (xx in 0 until w) {
                val rx = xx + ox
                val r = if (rx in 0 until w && ry in 0 until h) ref.px[ry * w + rx].toInt() else 0
                data[yy * w + xx] = (px[yy * w + xx].toInt() xor r).toByte()
            }
        }
        flags = flags or 0x1000
    }
    val rle = rleEncode(data)
    val w0 = Writer(rle.size / 2 + 64)
    w0.u16(frame)
    w0.i32(x0)
    w0.i32(y0)
    w0.u16(w)
    w0.u16(h)
    if (compress) flags = flags or 0x2000
    w0.u16(flags)
    if (ref != null) {
        w0.i32(ref.x0)
        w0.i32(ref.y0)
    }
    if (compress) {
        w0.i32(rle.size)
        w0.bytes(zlib(rle))
    } else {
        w0.bytes(rle)
    }
    return w0.toByteArray()
}

/** 4-bit RLE: low nibble class, high nibble run-1; runs of 16+ add one byte (run-16). */
internal fun rleEncode(px: ByteArray): ByteArray {
    val out = ByteArrayOutputStream(px.size / 2)
    var i = 0
    while (i < px.size) {
        val c = px[i].toInt() and 15
        var run = 1
        while (i + run < px.size && (px[i + run].toInt() and 15) == c && run < 271) run++
        if (run <= 15) {
            out.write(((run - 1) shl 4) or c)
        } else {
            out.write(0xF0 or c)
            out.write(run - 16)
        }
        i += run
    }
    return out.toByteArray()
}
