package com.example.miwatchvoice.net

import android.os.SystemClock
import android.util.Log
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.EOFException
import java.net.InetSocketAddress
import java.net.Socket
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/**
 * TCP link to the PC voice-bridge (voice_ime.py --tcp-listen).
 *
 * Wire format (mirrors app/voice_ime.py TcpSource):
 *   frame = [type:1][len:4 big-endian][payload:len]
 *   type 0x01 = PCM (16 kHz / mono / 16-bit LE, watch -> PC)
 *   type 0x02 = control line (watch -> PC): PRESS / RELEASE / CANCEL
 *   type 0x03 = event line (PC -> watch): PARTIAL/FINAL/ERR + PING heartbeat
 *
 * ALL outgoing frames go through one queue and are written by THIS thread only —
 * PRESS -> PCM -> RELEASE keep their order and no two threads ever share the
 * output stream (a cross-thread write race was the cause of silently dropped
 * PRESS frames). The PC sends PING every 2 s; a 6 s read timeout means the link
 * is dead (half-open adb reverse tunnel) and we reconnect.
 *
 * Target address: files/pc.txt ("host:port") if present, else 127.0.0.1:9527
 * (which works over `adb reverse tcp:9527 tcp:9527`).
 */
class PcLink(filesDir: java.io.File, private val listener: Listener) : Thread("pc-link") {

    interface Listener {
        fun onConnected()
        fun onDisconnected()
        fun onEvent(line: String)
    }

    companion object {
        private const val TAG = "miwatch-voice"
        const val TYPE_PCM = 1
        const val TYPE_CTRL = 2
        const val TYPE_EVENT = 3
        private const val MAX_QUEUE = 600
    }

    @Volatile
    var connected = false
        private set

    private val running = AtomicBoolean(true)
    private val queue = LinkedBlockingQueue<Pair<Int, ByteArray>>()
    /** pc.txt 存在 = 直连模式（"host:port"）；否则每次连接前 UDP 广播自动发现。 */
    private val direct: String?

    init {
        val cfg = java.io.File(filesDir, "pc.txt")
        var d: String? = null
        if (cfg.exists()) {
            runCatching {
                val s = cfg.readText().trim()
                if (s.contains(':')) d = s
            }
        }
        direct = d
        Log.d(TAG, "pc target ${direct ?: "(UDP discovery)"}")
    }

    override fun run() {
        while (running.get()) {
            val target = direct ?: discover()
            if (target == null) {
                if (running.get()) {
                    listener.onDisconnected()
                    try {
                        sleep(2000)
                    } catch (_: InterruptedException) {
                        return
                    }
                }
                continue
            }
            var s: Socket? = null
            try {
                s = Socket()
                val i = target.lastIndexOf(':')
                s.connect(InetSocketAddress(target.substring(0, i), target.substring(i + 1).toInt()), 3000)
                s.tcpNoDelay = true
                val out = DataOutputStream(s.getOutputStream())
                sock = s
                connected = true
                Log.d(TAG, "pc connected $target")
                listener.onConnected()

                // 读者线程：解析 PC 事件（0x03）
                Thread {
                    try {
                        readLoop(s)
                    } catch (e: Exception) {
                        if (running.get()) Log.d(TAG, "read error: ${e.javaClass.simpleName} ${e.message}")
                    } finally {
                        runCatching { s.close() }   // 读者死亡 → 关 socket 唤醒写者 → 整链重连
                    }
                }.start()

                // 写者循环（本线程）：唯一写 socket 的地方；空闲 2s 发 WPING 探测死链
                while (running.get()) {
                    val f = queue.poll(2, TimeUnit.SECONDS)
                        ?: Pair(TYPE_CTRL, "WPING".toByteArray(Charsets.UTF_8))
                    out.writeByte(f.first)
                    out.writeInt(f.second.size)
                    out.write(f.second)
                    out.flush()
                }
            } catch (e: Exception) {
                if (running.get()) Log.d(TAG, "pc link down: ${e.javaClass.simpleName} ${e.message}")
            }
            connected = false
            closeSock(s)
            queue.clear()          // 断线期间的旧帧不发给新连接
            listener.onDisconnected()
            if (!running.get()) break
            try {
                sleep(2000)
            } catch (_: InterruptedException) {
                return
            }
        }
    }

    /** UDP 广播发现 PC：广播 "MIWATCH-VOICE?" 到 9527 端口，收 "MIWATCH-VOICE <port>" 应答。 */
    private fun discover(): String? {
        var ret: String? = null
        try {
            val s = java.net.DatagramSocket()
            s.soTimeout = 1500
            s.broadcast = true
            val buf = "MIWATCH-VOICE?".toByteArray(Charsets.UTF_8)
            s.send(java.net.DatagramPacket(buf, buf.size, java.net.InetSocketAddress("255.255.255.255", 9527)))
            val rbuf = ByteArray(256)
            val end = SystemClock.elapsedRealtime() + 1500
            while (SystemClock.elapsedRealtime() < end) {
                val p = java.net.DatagramPacket(rbuf, rbuf.size)
                try {
                    s.receive(p)
                } catch (_: Exception) {
                    break
                }
                val text = String(p.data, p.offset, p.length, Charsets.UTF_8)
                if (text.startsWith("MIWATCH-VOICE ")) {
                    ret = "${p.address.hostAddress}:${text.substringAfter(' ').trim()}"
                    break
                }
            }
            s.close()
        } catch (e: Exception) {
            Log.d(TAG, "discover fail: ${e.message}")
        }
        Log.d(TAG, "discover -> $ret")
        return ret
    }

    private fun readLoop(s: Socket) {
        val inp = DataInputStream(s.getInputStream().buffered())
        s.soTimeout = 6000         // PC 每 2s 发 PING；超时 = 死链，断线重连
        while (running.get()) {
            val type = inp.readUnsignedByte()
            val len = inp.readInt()
            if (len < 0 || len > (1 shl 20)) throw EOFException("bad frame len $len")
            val payload = ByteArray(len)
            inp.readFully(payload)
            if (type == TYPE_EVENT) {
                val line = String(payload, Charsets.UTF_8)
                if (line == "PING" || line.startsWith("HELLO")) continue
                listener.onEvent(line)
            }
        }
    }

    /** 入队即返回；写失败（断线）由写者循环统一处理并清空队列。 */
    fun sendFrame(type: Int, payload: ByteArray) {
        if (!connected) {
            Log.d(TAG, "send skip type=$type: no connection")
            return
        }
        if (!queue.offer(Pair(type, payload))) {
            Log.d(TAG, "send queue full, dropped type=$type")
        }
    }

    fun sendCtrl(line: String) {
        Log.d(TAG, "ctrl-> $line")
        sendFrame(TYPE_CTRL, line.toByteArray(Charsets.UTF_8))
    }

    fun sendPcm(buf: ByteArray, n: Int) = sendFrame(TYPE_PCM, buf.copyOf(n))

    fun stopLink() {
        running.set(false)
        closeSock(sock)
    }

    @Volatile
    private var sock: Socket? = null

    private fun closeSock(s: Socket?) {
        if (s != null) {
            try {
                s.close()
            } catch (_: Exception) {
            }
        }
        sock = null
    }
}
