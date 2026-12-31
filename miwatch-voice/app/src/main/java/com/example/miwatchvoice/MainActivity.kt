package com.example.miwatchvoice

import android.app.Activity
import android.content.Context
import android.graphics.Color
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.net.wifi.WifiManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.view.MotionEvent
import android.view.WindowManager
import android.widget.FrameLayout
import com.example.miwatchvoice.net.PcLink
import com.example.miwatchvoice.ui.VoiceView
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.atomic.AtomicBoolean

/**
 * miwatch-voice M1: hold the round pad (direction-B gauge UI) to talk; PCM
 * (16 kHz / mono / 16-bit) streams to the PC over TCP (PcLink), where
 * voice_ime.py --tcp-listen runs the exact hotkey record state machine.
 * RELEASE ends the utterance; the recognized text is injected at the PC's
 * cursor and a FINAL event comes back for the dial readout.
 */
class MainActivity : Activity(), PcLink.Listener {
    companion object { private const val TAG = "miwatch-voice" }

    private val handler = Handler(Looper.getMainLooper())
    private lateinit var view: VoiceView
    private lateinit var link: PcLink
    private var recorder: AudioRecord? = null
    private var recThread: Thread? = null
    private val pressing = AtomicBoolean(false)
    private var pressT0 = 0L
    private var lastDownT = 0L
    private var lastFinal = ""
    private var downActive = false
    private var pendingFull = false
    private var lastTouchY = 0f
    private var downT = 0L
    private var wifiLock: WifiManager.WifiLock? = null
    private val sampleRate = 16000

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val dm = resources.displayMetrics
        val root = android.widget.FrameLayout(this)
        root.setBackgroundColor(Color.parseColor("#0F1214"))
        view = VoiceView(this)
        root.addView(view, FrameLayout.LayoutParams(dm.widthPixels, dm.heightPixels))
        // ROM 容器不解析 MATCH_PARENT：root 必须显式像素尺寸
        setContentView(root, FrameLayout.LayoutParams(dm.widthPixels, dm.heightPixels))

        view.setOnTouchListener { _, ev ->
            val now = SystemClock.elapsedRealtime()
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downActive = true
                    when (view.kind) {
                        VoiceView.Kind.FULLTEXT -> {
                            if (lastDownT > 0 && now - lastDownT < 400) {
                                lastDownT = 0
                                view.kind = VoiceView.Kind.IDLE      // 双击退出全文页
                            } else {
                                lastDownT = now
                            }
                            lastTouchY = ev.y
                        }
                        VoiceView.Kind.DONE, VoiceView.Kind.SMART -> {
                            // 轻点(<250ms) = 全文页；按住(≥250ms) = 新的 PTT
                            lastDownT = now
                            downT = now
                            pendingFull = true
                            handler.postDelayed({
                                if (downActive && pendingFull && !pressing.get() &&
                                    (view.kind == VoiceView.Kind.DONE || view.kind == VoiceView.Kind.SMART)
                                ) {
                                    pendingFull = false
                                    beginPress()
                                }
                            }, 250)
                        }
                        VoiceView.Kind.IDLE -> {
                            if (lastDownT > 0 && now - lastDownT < 700) {
                                lastDownT = 0
                                link.sendCtrl("ENGINE_NEXT")   // 双击：循环切换识别引擎
                                view.status = "切换识别引擎…"
                                clearStatusLater()
                            } else {
                                lastDownT = now
                                beginPress()
                            }
                        }
                        else -> lastDownT = now
                    }
                }
                MotionEvent.ACTION_MOVE -> {
                    if (view.kind == VoiceView.Kind.FULLTEXT) {
                        view.dragScroll(lastTouchY - ev.y)
                        lastTouchY = ev.y
                    }
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    downActive = false
                    when {
                        view.kind == VoiceView.Kind.FULLTEXT -> { /* 双击退出已在 DOWN 处理 */ }
                        pendingFull && !pressing.get() &&
                            (view.kind == VoiceView.Kind.DONE || view.kind == VoiceView.Kind.SMART) -> {
                            pendingFull = false
                            view.enterFullText()       // 轻点 → 全文页
                        }
                        pressing.get() -> endPress()
                    }
                    pendingFull = false
                }
            }
            true
        }

        link = PcLink(getExternalFilesDir(null)!!, this)
        link.start()
        // UI 调试入口：am start --es text "长文本" 直接触发完成态，便于截屏验证排版
        intent?.getStringExtra("text")?.let { dbg ->
            view.kind = VoiceView.Kind.SMART
            view.finalText = dbg
            view.finalChars = dbg.length
        }
        Log.d(TAG, "M1 ui ready ${dm.widthPixels}x${dm.heightPixels}")
    }

    override fun onStart() {
        super.onStart()
        // ROM 忽略 manifest keepScreenOn；代码里加 flags 有效（已实测）
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val wm = applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
        wifiLock = wm.createWifiLock(WifiManager.WIFI_MODE_FULL_HIGH_PERF, "miwatch-voice").apply {
            setReferenceCounted(false)
            acquire()
        }
    }

    override fun onStop() {
        wifiLock?.release()
        super.onStop()
    }

    override fun onDestroy() {
        link.stopLink()
        super.onDestroy()
    }

    // ---------------- PTT ----------------

    private fun beginPress() {
        pressing.set(true)
        pressT0 = SystemClock.elapsedRealtime()
        view.kind = VoiceView.Kind.REC
        view.setPressStart()

        val minBuf = AudioRecord.getMinBufferSize(
            sampleRate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT
        )
        if (minBuf <= 0) { abortPress("getMinBufferSize 失败"); return }
        val rec: AudioRecord = try {
            AudioRecord(
                MediaRecorder.AudioSource.VOICE_RECOGNITION,
                sampleRate, AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT, minBuf * 4
            )
        } catch (e: Exception) {
            abortPress("AudioRecord: ${e.message}")
            return
        }
        if (rec.state != AudioRecord.STATE_INITIALIZED) {
            rec.release()
            abortPress("AudioRecord 未初始化")
            return
        }
        recorder = rec
        rec.startRecording()
        link.sendCtrl("PRESS")          // 录音真正开始后才发 PRESS
        Log.d(TAG, "PRESS sent t=$pressT0")

        val buf = ByteArray(3200)       // 100 ms 帧
        val t = Thread {
            while (pressing.get()) {
                val n = rec.read(buf, 0, buf.size)
                if (n > 0) {
                    link.sendPcm(buf, n)
                    handler.post { view.pushLevel(peakOf(buf, n)) }
                }
            }
            try { rec.stop() } catch (_: Exception) {}
            rec.release()
            Log.d(TAG, "recorder loop exit")
        }
        recThread = t
        t.start()
    }

    private fun endPress() {
        pressing.set(false)             // 录音线程随即退出
        val held = SystemClock.elapsedRealtime() - pressT0
        Thread {
            try { recThread?.join(1000) } catch (_: InterruptedException) {}
            if (held < 250) {
                link.sendCtrl("CANCEL")  // 误触：走上游 on_cancel
                handler.post {
                    view.kind = VoiceView.Kind.IDLE
                    view.status = "按住太短，已忽略"
                    clearStatusLater()
                }
                Log.d(TAG, "CANCEL sent held=$held")
            } else {
                link.sendCtrl("RELEASE")
                handler.post {
                    view.kind = VoiceView.Kind.WAIT
                    Log.d(TAG, "RELEASE sent held=$held")
                }
            }
        }.start()
    }

    private fun abortPress(msg: String) {
        pressing.set(false)
        handler.post {
            view.kind = VoiceView.Kind.IDLE
            view.status = msg
            clearStatusLater()
        }
        Log.d(TAG, "abort: $msg")
    }

    private fun clearStatusLater() {
        handler.postDelayed({ view.status = "" }, 3000)
    }

    private fun engineName(kind: String) = when (kind) {
        "doubao" -> "豆包本地"
        "doubao_api" -> "豆包云端"
        "qwen" -> "千问"
        "wetype" -> "微信输入法"
        "baidu" -> "百度输入法"
        "ifly" -> "讯飞"
        else -> kind
    }

    private fun peakOf(buf: ByteArray, n: Int): Float {
        val sb = ByteBuffer.wrap(buf, 0, n).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
        var peak = 0
        for (i in 0 until sb.remaining()) {
            val v = Math.abs(sb.get(i).toInt())
            if (v > peak) peak = v
        }
        return peak / 32768f
    }

    // ---------------- PcLink.Listener ----------------

    override fun onConnected() {
        handler.post {
            view.connected = true
            Log.d(TAG, "pc connected")
        }
    }

    override fun onDisconnected() {
        handler.post {
            view.connected = false
            if (pressing.get()) {
                pressing.set(false)
                view.kind = VoiceView.Kind.IDLE
                view.status = "与电脑断开"
                clearStatusLater()
            }
        }
    }

    override fun onEvent(line: String) {
        Log.d(TAG, "evt<- $line")
        handler.post {
            when {
                line.startsWith("ENGINE ") -> {
                    view.status = "引擎已切换：" + engineName(line.removePrefix("ENGINE ").trim())
                    clearStatusLater()
                }
                line == "S" -> {
                    // PC 弹选择卡前：原文已注入，AI 润色进行中（方向B 第 04 屏）
                    view.kind = VoiceView.Kind.POLISH
                }
                line.startsWith("D ") -> {
                    val payload = line.removePrefix("D ").trim()
                    if (payload == "SKIP") {
                        // 保留原文（用户选了原文 / 超时 / 润色未生效）→ 回「已输入」读数
                        view.kind = VoiceView.Kind.DONE
                        view.finalText = lastFinal
                        view.finalChars = lastFinal.length
                    } else {
                        view.kind = VoiceView.Kind.SMART
                        view.finalText = payload
                        view.finalChars = payload.length
                    }
                    view.status = ""
                    handler.postDelayed({
                        if (view.kind == VoiceView.Kind.SMART ||
                            (view.kind == VoiceView.Kind.DONE && view.finalText == lastFinal)
                        ) view.kind = VoiceView.Kind.IDLE
                    }, 4000)
                }
                line.startsWith("FINAL") -> {
                    val text = line.removePrefix("FINAL").trim()
                    lastFinal = text
                    view.kind = VoiceView.Kind.DONE
                    view.finalText = text
                    view.finalChars = text.length
                    view.status = ""
                    handler.postDelayed({
                        if (view.kind == VoiceView.Kind.DONE) view.kind = VoiceView.Kind.IDLE
                    }, 4000)
                }
                line.startsWith("ERR") -> {
                    view.kind = VoiceView.Kind.DONE
                    view.finalText = line.removePrefix("ERR").trim().ifEmpty { "识别出错" }
                    view.finalChars = 0
                    handler.postDelayed({
                        if (view.kind == VoiceView.Kind.DONE) view.kind = VoiceView.Kind.IDLE
                    }, 3000)
                }
                // PARTIAL：方向 B 聆听态不铺文字（仪表定位），忽略
            }
        }
    }
}
