package com.example.miwatchnav.core

import java.io.ByteArrayOutputStream
import java.util.zip.Inflater
import kotlin.math.min

/** Little-endian scalars — the wire format is LE throughout. */
internal fun u8(b: ByteArray, p: Int): Int = b[p].toInt() and 0xFF
internal fun u16(b: ByteArray, p: Int): Int = u8(b, p) or (u8(b, p + 1) shl 8)
internal fun i16(b: ByteArray, p: Int): Int = u16(b, p).toShort().toInt()
internal fun i32(b: ByteArray, p: Int): Int = u16(b, p) or (u16(b, p + 2) shl 16)

/** RGB565 (the firmware's colour format) → opaque ARGB. */
fun rgb565(v: Int): Int {
    val r5 = (v shr 11) and 0x1F
    val g6 = (v shr 5) and 0x3F
    val b5 = v and 0x1F
    val r = (r5 shl 3) or (r5 shr 2)
    val g = (g6 shl 2) or (g6 shr 4)
    val b = (b5 shl 3) or (b5 shr 2)
    return (0xFF shl 24) or (r shl 16) or (g shl 8) or b
}

/** Firmware-style blend in RGB565 space: t = 0..256, 256 = all of [b]. Returns RGB565. */
fun blend565(a: Int, b: Int, t: Int): Int {
    val r = ((a shr 11) * (256 - t) + (b shr 11) * t) shr 8
    val g = (((a shr 5) and 63) * (256 - t) + ((b shr 5) and 63) * t) shr 8
    val bl = ((a and 31) * (256 - t) + (b and 31) * t) shr 8
    return (r shl 11) or (g shl 5) or bl
}

/** zlib stream → exactly [expected] bytes, or null on any mismatch. */
internal fun inflate(data: ByteArray, offset: Int, length: Int, expected: Int): ByteArray? {
    return try {
        val out = ByteArrayOutputStream(min(expected, 1 shl 16))
        val inflater = Inflater()
        try {
            inflater.setInput(data, offset, length)
            val buf = ByteArray(8192)
            while (!inflater.finished()) {
                val n = inflater.inflate(buf)
                if (n == 0 && (inflater.needsInput() || inflater.needsDictionary())) break
                out.write(buf, 0, n)
                if (out.size() > expected) return null
            }
            if (inflater.finished() && out.size() == expected) out.toByteArray() else null
        } finally {
            inflater.end()
        }
    } catch (e: Exception) {
        null
    }
}
