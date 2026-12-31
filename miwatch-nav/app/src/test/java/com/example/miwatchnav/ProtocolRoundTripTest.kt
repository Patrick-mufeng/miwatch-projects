package com.example.miwatchnav

import com.example.miwatchnav.core.BulkReceiver
import com.example.miwatchnav.core.NavEngine
import com.example.miwatchnav.core.RasterDecoder
import com.example.miwatchnav.core.RouteDecoder
import com.example.miwatchnav.core.VectorDecoder
import com.example.miwatchnav.core.rgb565
import com.example.miwatchnav.core.blend565
import com.example.miwatchnav.source.SimulatorSource
import com.example.miwatchnav.source.bulkPackets
import com.example.miwatchnav.source.encodeChunk
import com.example.miwatchnav.source.encodeRaster
import com.example.miwatchnav.source.encodeRoute
import com.example.miwatchnav.source.rleEncode
import com.example.miwatchnav.source.RasterRef
import com.example.miwatchnav.source.RouteLight
import com.example.miwatchnav.source.Writer
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Phone-side encoders (simulator) must round-trip through the watch-side decoders. */
class ProtocolRoundTripTest {
    private val frame = 4242

    /** Reassembles 'M' packets like the engine does and returns the completed block. */
    private fun reassemble(type: Int, id: Int, data: ByteArray, drop: Int = -1): Pair<ByteArray?, List<String>> {
        var out: ByteArray? = null
        val events = ArrayList<String>()
        val rx = BulkReceiver { t, bytes -> if (t == type) { out = bytes; true } else false }
        rx.onAck = { events.add(it) }
        rx.onNack = { events.add(it) }
        val pkts = bulkPackets(type, id, data)
        pkts.forEachIndexed { i, p -> if (i != drop) rx.onPacket(p) }
        return out to events
    }

    @Test
    fun vectorChunkRoundTrips() {
        val feats = SimulatorSource.features(0.0, 0.0, 1200.0)
        assertTrue(feats.size > 40)
        val wire = encodeChunk(frame, 0, 0, feats, true)
        assertTrue(wire.copyOfRange(0, 4).toString(Charsets.US_ASCII) == "ZCHK")
        val (block, events) = reassemble(1, 7, wire)
        assertNotNull(block)
        assertEquals(listOf("K,1,7"), events)
        val chunk = VectorDecoder.decode(block!!)
        assertNotNull(chunk)
        chunk!!
        assertEquals(frame, chunk.frame)
        assertEquals(feats.size, chunk.feats.size)
        for (i in feats.indices) {
            assertEquals(feats[i].cls, chunk.feats[i].cls)
            assertArrayEquals(feats[i].x, chunk.feats[i].x)
            assertArrayEquals(feats[i].y, chunk.feats[i].y)
        }
        // Water first, then parks, then thin roads before thick ones.
        val kinds = chunk.feats.map { it.cls }
        assertEquals(0x80 or 11, kinds[0])
        assertTrue(kinds.indexOf(4) < kinds.indexOf(2))
    }

    @Test
    fun routeRoundTripsWithLights() {
        val xs = IntArray(200) { it * 7 - 500 }
        val ys = IntArray(200) { it * 3 - 900 }
        val lights = listOf(RouteLight(xs[10], ys[10], 10, 0), RouteLight(xs[77], ys[77], 77, 128))
        val (block, _) = reassemble(2, 1, encodeRoute(frame, xs, ys, lights))
        val r = RouteDecoder.decode(block!!)
        assertNotNull(r)
        r!!
        assertEquals(200, r.n)
        assertArrayEquals(xs, r.x)
        assertArrayEquals(ys, r.y)
        assertEquals(2, r.lights.size)
        assertEquals(77.5f, r.lights[1].u, 0.01f)
        assertEquals(0f, r.cum[0], 0f)
        assertEquals(199f * Math.sqrt(58.0).toFloat(), r.cum[199], 0.01f)   // 7 m east, 3 m north per point
        // pointAt interpolates inside a segment.
        val out = FloatArray(2)
        r.pointAt(10.5f, out)
        assertEquals(r.rx[10] + 3.5f, out[0], 0.001f)
        assertEquals(r.ry[10] + 1.5f, out[1], 0.001f)
    }

    @Test
    fun rasterFullAndDeltaRoundTrip() {
        val w = SimulatorSource.RASTER_PX
        val h = SimulatorSource.RASTER_PX
        val mpp = SimulatorSource.RASTER_M
        val px1 = SimulatorSource.rasterClasses(-1200.0, 1200.0, w, h, mpp)
        val full = encodeRaster(frame, -1200, 1200, w, h, 6000, px1, null, true)
        val t1 = RasterDecoder.decode(full, null)
        assertNotNull(t1)
        t1!!
        assertEquals(6000, t1.mm)
        assertEquals(6f, t1.mpp, 0f)
        assertArrayEquals(px1, t1.idx)

        // Next tile shifted by (+12 px, -7 px): delta against the first one.
        val px2 = SimulatorSource.rasterClasses(-1200.0 + 12 * mpp, 1200.0 - 7 * mpp, w, h, mpp)
        val delta = encodeRaster(frame, -1200 + 72, 1200 - 42, w, h, 6000, px2, RasterRef(-1200, 1200, w, h, px1), true)
        assertTrue(delta.size < full.size / 2)
        val t2 = RasterDecoder.decode(delta, t1)
        assertNotNull(t2)
        assertArrayEquals(px2, t2!!.idx)
        assertEquals(-1128, t2.x0)
        assertEquals(1158, t2.y0)
        // Without the reference tile a delta must be rejected (the phone then resends in full).
        assertNull(RasterDecoder.decode(delta, null))
    }

    @Test
    fun rleMatchesDecoder() {
        val px = ByteArray(1000)
        px.fill(3, 0, 300)
        px.fill(1, 300, 302)
        px.fill(5, 500, 516)      // exactly 16 → escape form
        px.fill(2, 700, 972)      // 272 → escape + one more token
        val enc = rleEncode(px)
        val hdr = Writer(16)
        hdr.u16(frame); hdr.i32(-2000); hdr.i32(2000); hdr.u16(40); hdr.u16(25); hdr.u16(100)
        val t = RasterDecoder.decode(hdr.toByteArray() + enc, null)
        assertNotNull(t)
        assertArrayEquals(px, t!!.idx)
        assertEquals(1000, t.mm)         // raw 100 is below 1000 → ×10
    }

    @Test
    fun bulkReceiverSurvivesLossAndDuplicates() {
        val data = ByteArray(3000) { (it * 31).toByte() }
        val (missing, _) = reassemble(1, 3, data, drop = 2)
        assertNull(missing)
        // Same block again, complete this time.
        val (ok, events) = reassemble(1, 3, data)
        assertArrayEquals(data, ok)
        assertEquals(listOf("K,1,3"), events)
    }

    @Test
    fun colourHelpersMatchFirmwareMath() {
        assertEquals(0xFFFF0000.toInt(), rgb565(0xF800))     // pure red
        assertEquals(0xFF00FF00.toInt(), rgb565(0x07E0))     // pure green
        assertEquals(0xFF0000FF.toInt(), rgb565(0x001F))     // pure blue
        assertEquals(0xFFFF, blend565(0xFFFF, 0x0000, 0))
        assertEquals(0x0000, blend565(0xFFFF, 0x0000, 256))
        assertEquals(0x7BE0, blend565(0xF800, 0x07E0, 128))  // red + green halfway: r=15, g=31
        assertEquals(0x8C71, blend565(0xFFFF, 0x0000, 110))  // firmware: night satellite palette
    }

    @Test
    fun engineParsesThePhoneStream() {
        var now = 1000L
        val e = NavEngine { now }
        val events = ArrayList<String>()
        e.onEvent = { events.add(it) }
        fun send(t: String) = e.onPacket(t.toByteArray())
        send("#TIME,1700000000,28800")
        assertEquals("1700000000,28800", e.st.clockText)
        send("#M,1")
        assertEquals(1, e.st.vehicleMode)
        send("#n,1")
        assertTrue(e.st.nightOn)
        send("#p,$frame,1234,-5678,90,30")
        assertEquals(123.4f, e.st.posX, 0.001f)
        assertEquals(-567.8f, e.st.posY, 0.001f)
        assertEquals(90f, e.st.posHdg, 0f)
        assertEquals(frame, e.st.posFrame)
        send("R,120,90")
        assertTrue(e.st.inNav)
        assertTrue(e.ringActive)                       // turn ring inside 500 m
        assertEquals("R", e.st.navDir)
        send("#e,2400,1430,3")
        assertTrue(e.st.tripOn)
        assertEquals(2400, e.st.tripRemainM)
        assertEquals(1430, e.st.tripEta)
        send("#k,60,400")
        assertTrue(e.st.hasCam)
        send("#j,2f0f33")                       // hex pairs bg,fr without separators
        assertEquals(3, e.st.laneN)
        assertEquals(3, e.st.laneFr[2].toInt())
        assertEquals(15, e.st.laneFr[1].toInt())
        send("#g,180")
        assertEquals(180, e.st.lightDist)
        // A few frames later the camera settles and the turn ring has not moved (packet cadence).
        now += 500
        val v = e.beginFrame(now)
        assertEquals(30f, e.st.posKmh, 0f)
        assertTrue(v.sc in 0.5f..1.4f)
        assertEquals(0f, v.split, 0f)                  // no route yet
        send("C")
        assertEquals(false, e.st.inNav)
        assertEquals(false, e.st.tripOn)
        assertEquals(false, e.st.hasCam)
        assertEquals(0, e.st.laneN)
        assertEquals(false, e.ringActive)
    }
}
