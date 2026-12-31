package com.example.miwatchnav

import android.app.Activity
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.ViewGroup
import android.view.WindowManager
import com.example.miwatchnav.core.NavEngine
import com.example.miwatchnav.render.NavRenderer
import com.example.miwatchnav.render.Theme
import com.example.miwatchnav.source.BleSource
import com.example.miwatchnav.source.DataSource
import com.example.miwatchnav.source.SimulatorSource

/**
 * The watch as a navigation screen. It advertises the firmware's UART service so the phone app
 * can drive it; until the phone subscribes, a simulated trip plays so the display can be judged
 * on its own.
 *
 * Derived from nongxl/esp32_Navigation (non-commercial licence).
 */
class MainActivity : Activity() {
    private val themeNames = arrayOf("原版", "罪恶都市", "GTA5", "赛博霓虹", "复古纸地图", "极简", "蓝图", "掌机像素", "雷达", "寻宝罗盘", "卫星图", "龙珠雷达", "活点地图")

    private lateinit var engine: NavEngine
    private lateinit var renderer: NavRenderer
    private lateinit var view: NavView
    private val handler = Handler(Looper.getMainLooper())
    private var sim: SimulatorSource? = null
    private var ble: BleSource? = null
    private var theme = 1
    private var night = false
    private var phoneActive = false      // the phone is driving the display
    private var phoneOnly = false        // user asked to wait for the phone instead of the simulator

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        engine = NavEngine()
        renderer = NavRenderer(this)
        view = NavView(this, engine, renderer)
        // The ROM hosts activities in a container that does not resolve MATCH_PARENT.
        val dm = resources.displayMetrics
        setContentView(view, ViewGroup.LayoutParams(dm.widthPixels, dm.heightPixels))
        engine.onEvent = { text -> (if (phoneActive) ble else sim)?.onEvent(text) }
        view.onSingleTap = { cycleTheme() }
        view.onLongPress = { toggleNight() }
        view.onDoubleTap = {
            sim?.toggleRaster()
            view.flash(if (sim?.rasterMode == true) "栅格底图" else "矢量底图")
        }
        view.onHold = { switchSource() }
        view.calibrate = intent?.getBooleanExtra("calib", false) == true
        if (view.calibrate) {
            setContentView(view, ViewGroup.LayoutParams(dm.widthPixels, dm.heightPixels))
            view.resume()
            return
        }

        ble = BleSource(this, handler) { engine.onPacket(it) }.also { b ->
            b.onStatus = { s ->
                renderer.homeStatus = s
                renderer.homeConnected = b.connected
                if (phoneActive || engine.st.inNav) view.flash(s)
            }
            b.onSubscribed = { phoneTookOver() }
            b.onLost = { phoneLeft() }
            b.start()
        }
        startSim()
    }

    override fun onStart() {
        super.onStart()
        // The ROM drops the manifest flag when the screen dims; re-assert it every time we show.
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        view.resume()
    }

    override fun onStop() {
        view.pause()
        super.onStop()
    }

    override fun onDestroy() {
        sim?.stop()
        ble?.stop()
        super.onDestroy()
    }

    private fun startSim() {
        val s = sim ?: SimulatorSource(handler) { engine.onPacket(it) }.also { sim = it }
        s.setTheme(theme)
        s.setNight(night)
        s.start()
        view.flash("模拟数据 · 点按换主题，长按夜间，按住 1.5 秒切到手机")
    }

    private fun phoneTookOver() {
        phoneActive = true
        sim?.stop()
        resetDisplay()
        renderer.homeConnected = true
        view.flash("已切换到手机数据")
    }

    private fun phoneLeft() {
        phoneActive = false
        resetDisplay()
        renderer.homeConnected = false
        if (!phoneOnly) startSim() else view.flash("手机已断开")
    }

    /** Hold: phone ↔ simulator. */
    private fun switchSource() {
        if (phoneActive) return                 // the phone is in control until it leaves
        if (ble?.connected == true) {
            phoneOnly = true
            phoneTookOver()
        } else {
            phoneOnly = !phoneOnly
            if (phoneOnly) {
                sim?.stop()
                resetDisplay()
                view.flash("等待手机连接…")
            } else {
                startSim()
            }
        }
    }

    private fun resetDisplay() {
        engine.onPacket("C".toByteArray())
        theme = 1
        night = false
    }

    private fun cycleTheme() {
        theme = (theme + 1) % Theme.themes
        applyTheme()
    }

    private fun toggleNight() {
        night = !night
        applyTheme()
    }

    private fun applyTheme() {
        val s = sim
        if (s != null && !phoneActive) {
            s.setTheme(theme)
            s.setNight(night)
        } else {
            ble?.sendText("#t,$theme")
            ble?.sendText("#n,${if (night) 1 else 0}")
        }
        view.flash("主题 ${themeNames[theme]}" + (if (night) " · 夜间" else ""))
    }
}
