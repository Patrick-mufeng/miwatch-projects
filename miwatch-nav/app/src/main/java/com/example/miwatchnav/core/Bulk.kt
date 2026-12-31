package com.example.miwatchnav.core

/** Size limits per bulk kind (index = type), matching the firmware's buffers. */
val BULK_CAP = intArrayOf(0, 200 * 1024, 96 * 1024, 500 * 1024, 24 * 1024, 128 * 1024, 64 * 1024, 64 * 1024)

/**
 * Reassembles 'M' bulk blocks (map chunk, route, raster, ...).
 *
 * Wire header, 15 bytes: 'M', u8 type, u8 id, u16 parts, u16 seq, u32 total, u32 off.
 * A finished block goes to [onComplete]; `true` → ack "K,type,id", `false` → the slot is
 * reset and "N,type,id" is sent so the phone falls back to a full resend.
 */
class BulkReceiver(private val onComplete: (type: Int, bytes: ByteArray) -> Boolean) {

    private class Slot {
        var id = -1
        var total = 0
        var parts = 0
        var got = 0
        var done = false
        val mask = ByteArray(512)
        var buf = ByteArray(0)
    }

    private val slots = Array(8) { Slot() }

    var onAck: ((String) -> Unit)? = null
    var onNack: ((String) -> Unit)? = null

    fun onPacket(d: ByteArray) {
        if (d.size < 15) return
        val type = u8(d, 1)
        val id = u8(d, 2)
        val parts = u16(d, 3)
        val seq = u16(d, 5)
        val total = i32(d, 7)
        val off = i32(d, 11)
        if (type !in 1..7) return
        val s = slots[type]
        if (total == 0 || total > BULK_CAP[type] || parts == 0 || parts > 4096 || seq >= parts) return
        if (id != s.id || total != s.total || parts != s.parts) {
            s.id = id
            s.total = total
            s.parts = parts
            s.got = 0
            s.done = false
            s.mask.fill(0)
            if (s.buf.size < total) s.buf = ByteArray(total)
        }
        if (s.done) {
            onAck?.invoke("K,$type,$id")   // duplicate of an already decoded block
            return
        }
        var len = d.size - 15
        if (off >= total) return
        if (off + len > total) len = total - off
        val bit = 1 shl (seq and 7)
        if ((s.mask[seq shr 3].toInt() and bit) == 0) {
            System.arraycopy(d, 15, s.buf, off, len)
            s.mask[seq shr 3] = (s.mask[seq shr 3].toInt() or bit).toByte()
            s.got++
        }
        if (s.got < s.parts) return
        s.done = true
        if (onComplete(type, s.buf.copyOf(total))) {
            onAck?.invoke("K,$type,$id")
        } else {
            s.done = false
            s.got = 0
            s.mask.fill(0)
            onNack?.invoke("N,$type,$id")
        }
    }
}
