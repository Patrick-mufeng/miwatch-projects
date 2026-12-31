package com.example.miwatchprobe

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.app.ActivityManager
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothGattServer
import android.bluetooth.BluetoothGattServerCallback
import android.bluetooth.BluetoothGattService
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.le.AdvertiseCallback
import android.bluetooth.le.AdvertiseData
import android.bluetooth.le.AdvertiseSettings
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Typeface
import android.hardware.Sensor
import android.hardware.SensorManager
import android.location.LocationManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.os.Bundle
import android.os.Debug
import android.os.Handler
import android.os.Looper
import android.os.ParcelUuid
import android.os.PowerManager
import android.os.Process
import android.os.SystemClock
import android.provider.Settings
import android.speech.RecognizerIntent
import android.speech.tts.TextToSpeech
import android.util.Log
import android.view.Gravity
import android.view.InputDevice
import android.view.ViewGroup
import android.view.WindowManager
import android.webkit.WebView
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.amap.api.location.AMapLocationClient
import com.amap.api.location.AMapLocationClientOption
import com.amap.api.maps.AMap
import com.amap.api.maps.CameraUpdateFactory
import com.amap.api.maps.MapsInitializer
import com.amap.api.maps.TextureMapView
import com.amap.api.maps.model.LatLng
import com.amap.api.navi.AMapNavi
import com.amap.api.navi.AMapNaviListener
import com.amap.api.navi.NaviSetting
import com.amap.api.navi.model.NaviLatLng
import com.amap.api.services.core.ServiceSettings
import java.lang.reflect.Proxy
import java.net.HttpURLConnection
import java.net.ProxySelector
import java.net.URI
import java.net.URL
import java.util.Locale
import java.util.UUID
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

/**
 * One-shot feasibility probe for the Xiaomi Mi Watch (XMWT01, Wear OS 2 / API 28).
 *
 * Answers, on the real watch, the questions that decide whether esp32_Navigation can run here:
 *  1. Can this watch act as the round screen? (BLE advertiser + GATT server on the Nordic UART
 *     service the phone app expects, MTU, what the phone actually sends.)
 *  2. Can the AMap SDK (32-bit armeabi-v7a) load and run here, and how much memory does it take?
 *  3. Network path (companion proxy), sensors, TTS, WebView, location permission.
 *
 * Results scroll on screen and also go to logcat under "MiWatchProbe".
 */
class MainActivity : Activity() {

    companion object {
        const val TAG = "MiWatchProbe"
        const val KEY_AMAP = "amap"

        // Same Nordic UART service esp32_Navigation's round screen exposes.
        val NUS_SERVICE: UUID = UUID.fromString("6e400001-b5a3-f393-e0a9-e50e24dcca9e")
        val NUS_RX: UUID = UUID.fromString("6e400002-b5a3-f393-e0a9-e50e24dcca9e")   // phone -> watch
        val NUS_TX: UUID = UUID.fromString("6e400003-b5a3-f393-e0a9-e50e24dcca9e")   // watch -> phone
        val CCCD: UUID = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")

        private const val NATIVE_LIB = "AMapSDK_NAVI_v10_1_600"
    }

    private lateinit var log: TextView
    private lateinit var scroll: ScrollView
    private lateinit var mapHost: FrameLayout

    private val ui = Handler(Looper.getMainLooper())
    private val io = Executors.newSingleThreadScheduledExecutor()
    private val rate = Executors.newSingleThreadScheduledExecutor()

    private var server: BluetoothGattServer? = null
    private var txChar: BluetoothGattCharacteristic? = null
    @Volatile private var peer: BluetoothDevice? = null
    private var advAttempt = 0

    private val rxBytes = AtomicLong()
    private val mPkts = AtomicInteger()
    private val bPkts = AtomicInteger()
    private val textCounts = LinkedHashMap<String, Int>()
    @Volatile private var lastRateAt = SystemClock.elapsedRealtime()
    @Volatile private var lastRateBytes = 0L

    private var mapView: TextureMapView? = null
    private var navi: AMapNavi? = null
    private var locationClient: AMapLocationClient? = null
    private val naviInfoCount = AtomicInteger()
    private val navTextCount = AtomicInteger()

    // ---------------------------------------------------------------- UI

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        val keyEdit = EditText(this).apply {
            setSingleLine(true)
            hint = "高德 Key（可选）"
            textSize = 12f
            setText(prefs().getString(KEY_AMAP, ""))
        }
        val runButton = Button(this).apply {
            text = "保存并重测"
            setOnClickListener {
                prefs().edit().putString(KEY_AMAP, keyEdit.text.toString().trim()).apply()
                recreate()
            }
        }
        log = TextView(this).apply {
            typeface = Typeface.MONOSPACE
            textSize = 11f
        }
        scroll = ScrollView(this).apply { addView(log) }
        mapHost = FrameLayout(this)

        val screenW = resources.displayMetrics.widthPixels
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        root.addView(keyEdit, LinearLayout.LayoutParams(screenW, ViewGroup.LayoutParams.WRAP_CONTENT))
        root.addView(runButton, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        // Explicit width: this ROM hosts third-party activities in a container that does not
        // resolve MATCH_PARENT to the screen, which leaves text unwrapped and clipped.
        root.addView(scroll, LinearLayout.LayoutParams(screenW, 0, 1f))
        root.addView(mapHost, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            gravity = Gravity.CENTER_HORIZONTAL
        })
        setContentView(root)

        line("=== MiWatch 探针 ===")
        io.execute { runAll() }
        rate.scheduleAtFixedRate({ rateLine() }, 5, 5, TimeUnit.SECONDS)
    }

    override fun onDestroy() {
        runCatching { bm()?.adapter?.bluetoothLeAdvertiser?.stopAdvertising(advCallback) }
        runCatching { server?.close() }
        runCatching { navi?.stopNavi() }
        runCatching { locationClient?.stopLocation() }
        runCatching { locationClient?.onDestroy() }
        runCatching { mapView?.onPause() }
        runCatching { mapView?.onDestroy() }
        io.shutdownNow()
        rate.shutdownNow()
        super.onDestroy()
    }

    private fun prefs() = getSharedPreferences("probe", Context.MODE_PRIVATE)

    private fun line(s: String) {
        Log.i(TAG, s)
        ui.post {
            log.append(s)
            log.append("\n")
            scroll.post { scroll.fullScroll(ScrollView.FOCUS_DOWN) }
        }
    }

    private inline fun step(name: String, block: () -> Unit) {
        line("")
        line("【$name】")
        try {
            block()
        } catch (t: Throwable) {
            line("!! 失败: $t")
        }
    }

    private fun runAll() {
        step("设备") { device() }
        step("内存") { mem("基线") }
        step("系统组件") { system() }
        step("蓝牙状态") { bleState() }
        step("GATT 服务") { gattServer() }
        step("BLE 广播") { advertise(true) }
        step("网络") { network() }
        step("传感器") { sensors() }
        step("定位") { location() }
        step("高德 SDK") { amap() }
    }

    // ---------------------------------------------------------------- facts

    private fun bm(): BluetoothManager? = getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager

    private fun mask(addr: String?) = addr?.take(8)?.plus("…") ?: "?"

    private fun granted(p: String) = checkSelfPermission(p) == PackageManager.PERMISSION_GRANTED

    private fun device() {
        val m = resources.displayMetrics
        val c = resources.configuration
        val am = getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        @Suppress("DEPRECATION")
        val gles = am.deviceConfigurationInfo.reqGlEsVersion
        line("型号 ${Build.MODEL} / ${Build.PRODUCT} / ${Build.HARDWARE} / ${Build.BOARD}")
        line("系统 Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT}) 增量 ${Build.VERSION.INCREMENTAL}")
        line("ABI ${Build.SUPPORTED_ABIS.joinToString()}  64 位=${Process.is64Bit()}")
        line("屏幕 ${m.widthPixels}x${m.heightPixels}px  dpi=${m.densityDpi}  ≈${c.screenWidthDp}x${c.screenHeightDp}dp")
        line("GLES 0x${Integer.toHexString(gles)}")
    }

    private fun mem(tag: String) {
        val am = getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val mi = ActivityManager.MemoryInfo()
        am.getMemoryInfo(mi)
        val rt = Runtime.getRuntime()
        line(String.format(
            Locale.US,
            "内存[%s] 系统可用 %d/%d MB (低内存=%b) | 应用 java %d/%d MB, native %d MB",
            tag, mi.availMem shr 20, mi.totalMem shr 20, mi.lowMemory,
            (rt.totalMemory() - rt.freeMemory()) shr 20, rt.maxMemory() shr 20, Debug.getNativeHeapAllocatedSize() shr 20
        ))
    }

    private fun system() {
        val pm = packageManager
        line("TTS 引擎: " + pm.queryIntentServices(Intent(TextToSpeech.Engine.INTENT_ACTION_TTS_SERVICE), 0).map { it.serviceInfo.packageName })
        line("语音识别: " + pm.queryIntentServices(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH), 0).map { it.serviceInfo.packageName })
        val rotary = InputDevice.getDeviceIds().toList().mapNotNull { InputDevice.getDevice(it) }
            .filter { (it.sources and InputDevice.SOURCE_ROTARY_ENCODER) != 0 }
        line("旋转表冠输入: " + (if (rotary.isEmpty()) "未发现" else rotary.joinToString { "${it.name} (${it.descriptor})" }))
        val power = getSystemService(Context.POWER_SERVICE) as PowerManager
        line("省电模式=${power.isPowerSaveMode}")
        ui.post { line("WebView: ${WebView.getCurrentWebViewPackage()?.packageName ?: "无"}") }
    }

    // ---------------------------------------------------------------- BLE (watch as the round screen)

    @SuppressLint("MissingPermission")
    private fun bleState() {
        val m = bm() ?: return
        val ad = m.adapter
        if (ad == null) {
            line("没有蓝牙适配器")
            return
        }
        line("蓝牙 ${if (ad.isEnabled) "已开启" else "未开启"}  state=${ad.state}  地址=${mask(ad.address)}  名称=${ad.name}")
        line(
            "BLE 能力: advertiser=${ad.bluetoothLeAdvertiser != null}  multiple=${ad.isMultipleAdvertisementSupported}" +
                "  2M=${ad.isLe2MPhySupported}  coded=${ad.isLeCodedPhySupported}  extended=${ad.isLeExtendedAdvertisingSupported}"
        )
        val bonded = ad.bondedDevices ?: setOf()
        line("已配对 ${bonded.size} 台: " + (if (bonded.isEmpty()) "无" else bonded.joinToString { "${it.name ?: "?"} ${mask(it.address)}" }))
        line(
            "当前已连接的 GATT 设备: " +
                (if (ad.isEnabled) m.getConnectedDevices(BluetoothProfile.GATT).joinToString { "${it.name ?: "?"} ${mask(it.address)}" } else "蓝牙未开启")
        )
    }

    @SuppressLint("MissingPermission")
    private fun gattServer() {
        val m = bm() ?: return
        val service = BluetoothGattService(NUS_SERVICE, BluetoothGattService.SERVICE_TYPE_PRIMARY)
        val rx = BluetoothGattCharacteristic(
            NUS_RX,
            BluetoothGattCharacteristic.PROPERTY_WRITE or BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE,
            BluetoothGattCharacteristic.PERMISSION_WRITE
        )
        val tx = BluetoothGattCharacteristic(NUS_TX, BluetoothGattCharacteristic.PROPERTY_NOTIFY, 0)
        tx.addDescriptor(BluetoothGattDescriptor(CCCD, BluetoothGattDescriptor.PERMISSION_WRITE))
        service.addCharacteristic(rx)
        service.addCharacteristic(tx)
        server = m.openGattServer(this, gattCallback)
        txChar = tx
        line(if (server == null) "GATT 服务创建失败" else "GATT 服务已创建（导航服务 UUID），等手机 App 连入…")
        server?.addService(service)
    }

    @Suppress("DEPRECATION")
    private val gattCallback = object : BluetoothGattServerCallback() {
        override fun onConnectionStateChange(device: BluetoothDevice, status: Int, newState: Int) {
            peer = if (newState == BluetoothProfile.STATE_CONNECTED) device else null
            line(
                "GATT " + (if (newState == BluetoothProfile.STATE_CONNECTED) "已连接" else "已断开") +
                    "  status=$status  bond=${device.bondState}  ${device.name ?: "?"} ${mask(device.address)}"
            )
        }

        override fun onServiceAdded(status: Int, service: BluetoothGattService) {
            line("GATT 服务已注册 status=$status")
        }

        override fun onMtuChanged(device: BluetoothDevice, mtu: Int) {
            line("GATT MTU 协商结果 = $mtu")
        }

        override fun onCharacteristicWriteRequest(
            device: BluetoothDevice, requestId: Int, characteristic: BluetoothGattCharacteristic,
            preparedWrite: Boolean, responseNeeded: Boolean, offset: Int, value: ByteArray
        ) {
            if (responseNeeded) server?.sendResponse(device, requestId, BluetoothGatt.GATT_SUCCESS, 0, null)
            handleRx(value)
        }

        override fun onCharacteristicReadRequest(
            device: BluetoothDevice, requestId: Int, offset: Int, characteristic: BluetoothGattCharacteristic
        ) {
            server?.sendResponse(device, requestId, BluetoothGatt.GATT_SUCCESS, offset, characteristic.value ?: ByteArray(0))
        }

        override fun onDescriptorReadRequest(device: BluetoothDevice, requestId: Int, offset: Int, descriptor: BluetoothGattDescriptor) {
            server?.sendResponse(device, requestId, BluetoothGatt.GATT_SUCCESS, offset, descriptor.value ?: ByteArray(0))
        }

        override fun onDescriptorWriteRequest(
            device: BluetoothDevice, requestId: Int, descriptor: BluetoothGattDescriptor,
            preparedWrite: Boolean, responseNeeded: Boolean, offset: Int, value: ByteArray
        ) {
            if (responseNeeded) server?.sendResponse(device, requestId, BluetoothGatt.GATT_SUCCESS, 0, null)
            if (descriptor.uuid == CCCD) {
                line("手机已订阅通知 → 按固件节奏回 U,1 / CAP")
                // Firmware sends U,1 at 0.3 / 1.5 / 4 s because the phone's subscription can be late.
                for (delay in longArrayOf(300, 1500, 4000)) {
                    ui.postDelayed({
                        notify("U,1")
                        notify("CAP,ZMAP,1")
                        notify("CAP,BLD,1")
                    }, delay)
                }
            }
        }

        override fun onExecuteWrite(device: BluetoothDevice, requestId: Int, execute: Boolean) {
            server?.sendResponse(device, requestId, BluetoothGatt.GATT_SUCCESS, 0, null)
        }

        override fun onNotificationSent(device: BluetoothDevice, status: Int) {
            if (status != BluetoothGatt.GATT_SUCCESS) line("GATT 通知发送失败 status=$status")
        }
    }

    @Suppress("DEPRECATION")
    private fun notify(text: String) {
        val srv = server
        val ch = txChar
        val dev = peer
        if (srv == null || ch == null || dev == null) return
        ch.value = text.toByteArray()
        srv.notifyCharacteristicChanged(dev, ch, false)
    }

    // Guarded by synchronized(textCounts); counts are approximate but good enough.
    private fun handleRx(v: ByteArray) {
        if (v.isEmpty()) return
        rxBytes.addAndGet(v.size.toLong())
        when (v[0].toInt().toChar()) {
            'M' -> mPkts.incrementAndGet()
            'B' -> bPkts.incrementAndGet()
            else -> {
                val text = String(v, Charsets.UTF_8).trim().take(64)
                val key = text.substringBefore(',')
                val n = synchronized(textCounts) {
                    val next = (textCounts[key] ?: 0) + 1
                    textCounts[key] = next
                    next
                }
                if (n == 1) line("收到手机: $text")
                if (text == "#GB?") {
                    notify("CAP,BLD,1")
                    notify("CAP,ZMAP,1")
                }
            }
        }
    }

    private fun rateLine() {
        val now = SystemClock.elapsedRealtime()
        val bytes = rxBytes.get()
        if (bytes == lastRateBytes) return
        val seconds = ((now - lastRateAt) / 1000f).coerceAtLeast(0.001f)
        val kbps = (bytes - lastRateBytes) / 1024f / seconds
        val breakdown = synchronized(textCounts) { textCounts.entries.joinToString("  ") { "${it.key}×${it.value}" } }
        line(String.format(Locale.US, "接收 累计 %.1f KB  地图块 M=%d  位图 B=%d  速率 %.1f KB/s   %s",
            bytes / 1024f, mPkts.get(), bPkts.get(), kbps, breakdown))
        lastRateAt = now
        lastRateBytes = bytes
    }

    @SuppressLint("MissingPermission")
    private fun advertise(connectable: Boolean) {
        val ad = bm()?.adapter ?: return
        val advertiser = ad.bluetoothLeAdvertiser
        if (advertiser == null) {
            line("拿不到 BluetoothLeAdvertiser")
            return
        }
        val settings = AdvertiseSettings.Builder()
            .setAdvertiseMode(AdvertiseSettings.ADVERTISE_MODE_LOW_LATENCY)
            .setTxPowerLevel(AdvertiseSettings.ADVERTISE_TX_POWER_HIGH)
            .setConnectable(connectable)
            .setTimeout(0)
            .build()
        val data = AdvertiseData.Builder()
            .setIncludeDeviceName(false)
            .setIncludeTxPowerLevel(false)
            .addServiceUuid(ParcelUuid(NUS_SERVICE))
            .build()
        val scanResponse = AdvertiseData.Builder().setIncludeDeviceName(true).build()
        line(if (connectable) "尝试可连接广播（带导航服务 UUID）…" else "可连接广播不行，改试非连接广播…")
        try {
            advertiser.startAdvertising(settings, data, scanResponse, advCallback)
        } catch (t: Throwable) {
            line("startAdvertising 抛异常: $t")
        }
    }

    @Suppress("DEPRECATION")
    private val advCallback = object : AdvertiseCallback() {
        override fun onStartSuccess(settingsInEffect: AdvertiseSettings) {
            line("广播成功  connectable=${settingsInEffect.isConnectable}  mode=${settingsInEffect.mode}  → 手机 App 的扫描应能看到本表")
        }

        override fun onStartFailure(errorCode: Int) {
            line("广播失败  code=$errorCode  ${advError(errorCode)}")
            if (advAttempt++ == 0 && errorCode != AdvertiseCallback.ADVERTISE_FAILED_ALREADY_STARTED) {
                bm()?.adapter?.bluetoothLeAdvertiser?.let { advertise(false) }
            }
        }
    }

    private fun advError(code: Int) = when (code) {
        AdvertiseCallback.ADVERTISE_FAILED_DATA_TOO_LARGE -> "广播数据过长"
        AdvertiseCallback.ADVERTISE_FAILED_TOO_MANY_ADVERTISERS -> "广播器已用尽（系统或别的应用正占着广播）"
        AdvertiseCallback.ADVERTISE_FAILED_ALREADY_STARTED -> "已经在广播"
        AdvertiseCallback.ADVERTISE_FAILED_INTERNAL_ERROR -> "内部错误"
        AdvertiseCallback.ADVERTISE_FAILED_FEATURE_UNSUPPORTED -> "控制器不支持（常见原因：本表已作为外设连着手机，不能再做可连接广播）"
        else -> "未知"
    }

    // ---------------------------------------------------------------- network / sensors / location

    private fun network() {
        val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val net = cm.activeNetwork
        val caps = net?.let { cm.getNetworkCapabilities(it) }
        val transports = caps?.let { c ->
            listOf(
                "蜂窝" to NetworkCapabilities.TRANSPORT_CELLULAR, "Wi-Fi" to NetworkCapabilities.TRANSPORT_WIFI,
                "蓝牙" to NetworkCapabilities.TRANSPORT_BLUETOOTH, "以太网" to NetworkCapabilities.TRANSPORT_ETHERNET,
                "VPN" to NetworkCapabilities.TRANSPORT_VPN
            ).filter { c.hasTransport(it.second) }.joinToString { it.first }
        }
        line("网络: ${if (net == null) "无活动网络" else "传输=$transports  已验证=${caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)}"}")
        line(
            "系统代理 host=${System.getProperty("http.proxyHost")} port=${System.getProperty("http.proxyPort")}" +
                "  global=${Settings.Global.getString(contentResolver, "global_http_proxy_host")}"
        )
        val selected = try {
            ProxySelector.getDefault()?.select(URI("https://restapi.amap.com/"))
        } catch (t: Throwable) {
            "异常 $t"
        }
        line("ProxySelector → $selected")
        dnsTest("restapi.amap.com")
        rawSocketTest("restapi.amap.com", 443)
        rawSocketTest("restapi.amap.com", 80)
        httpTest("https://restapi.amap.com/v3/ip?output=json")
        httpTest("http://restapi.amap.com/v3/ip?output=json")
        httpTest("https://www.baidu.com/")
    }

    private fun dnsTest(host: String) {
        val t0 = SystemClock.elapsedRealtime()
        try {
            val addrs = java.net.InetAddress.getAllByName(host)
            line("DNS $host → ${addrs.joinToString { it.hostAddress ?: "?" }}  ${SystemClock.elapsedRealtime() - t0} ms")
        } catch (t: Throwable) {
            line("DNS $host 失败: $t")
        }
    }

    private fun rawSocketTest(host: String, port: Int) {
        val t0 = SystemClock.elapsedRealtime()
        var socket: java.net.Socket? = null
        try {
            socket = java.net.Socket()
            socket.connect(java.net.InetSocketAddress(host, port), 5000)
            line("TCP $host:$port 连接成功  ${SystemClock.elapsedRealtime() - t0} ms")
        } catch (t: Throwable) {
            line("TCP $host:$port 失败  ${SystemClock.elapsedRealtime() - t0} ms: $t")
            t.stackTrace.take(5).forEach { line("      at $it") }
        } finally {
            runCatching { socket?.close() }
        }
    }

    private fun httpTest(url: String) {
        val host = URL(url).host
        val t0 = SystemClock.elapsedRealtime()
        try {
            val c = URL(url).openConnection() as HttpURLConnection
            c.connectTimeout = 8000
            c.readTimeout = 8000
            val code = c.responseCode
            val body = (if (code in 200..299) c.inputStream else c.errorStream)?.bufferedReader()?.readText()?.take(110)
            line("GET $url → HTTP $code，${SystemClock.elapsedRealtime() - t0} ms  $body")
            c.disconnect()
        } catch (t: Throwable) {
            line("GET $url 失败（${SystemClock.elapsedRealtime() - t0} ms）: $t")
            t.stackTrace.take(8).forEach { line("      at $it") }
        }
    }

    private fun sensors() {
        val sm = getSystemService(Context.SENSOR_SERVICE) as SensorManager
        val all = sm.getSensorList(Sensor.TYPE_ALL)
        line("传感器 ${all.size} 个: " + all.joinToString { it.name })
        fun has(type: Int, label: String) = if (sm.getDefaultSensor(type) != null) label else null
        line(
            "关键: " + listOfNotNull(
                has(Sensor.TYPE_ACCELEROMETER, "加速度"), has(Sensor.TYPE_GYROSCOPE, "陀螺仪"),
                has(Sensor.TYPE_MAGNETIC_FIELD, "磁力计"), has(Sensor.TYPE_PRESSURE, "气压"),
                has(Sensor.TYPE_GRAVITY, "重力"), has(Sensor.TYPE_ROTATION_VECTOR, "旋转矢量"),
                has(Sensor.TYPE_STEP_COUNTER, "计步"), has(Sensor.TYPE_HEART_RATE, "心率")
            ).joinToString(" ")
        )
    }

    private fun location() {
        val granted = granted(Manifest.permission.ACCESS_FINE_LOCATION)
        val lm = getSystemService(Context.LOCATION_SERVICE) as LocationManager
        line("定位权限 已授予=$granted" + if (granted) "" else "  → 需要 adb shell pm grant $packageName android.permission.ACCESS_FINE_LOCATION")
        line("定位提供者: " + lm.allProviders.joinToString { "$it=${if (lm.isProviderEnabled(it)) "开" else "关"}" })
    }

    // ---------------------------------------------------------------- AMap SDK on the watch

    private fun amap() {
        val key = prefs().getString(KEY_AMAP, "").orEmpty()
        val hasKey = key.isNotEmpty()
        val t0 = SystemClock.elapsedRealtime()
        try {
            System.loadLibrary(NATIVE_LIB)
            line("高德原生库加载成功（$NATIVE_LIB, armeabi-v7a），${SystemClock.elapsedRealtime() - t0} ms")
        } catch (t: Throwable) {
            line("高德原生库加载失败: $t")
            return
        }
        try {
            NaviSetting.updatePrivacyShow(this, true, true)
            NaviSetting.updatePrivacyAgree(this, true)
            MapsInitializer.updatePrivacyShow(this, true, true)
            MapsInitializer.updatePrivacyAgree(this, true)
            AMapLocationClient.updatePrivacyShow(this, true, true)
            AMapLocationClient.updatePrivacyAgree(this, true)
            ServiceSettings.updatePrivacyShow(this, true, true)
            ServiceSettings.updatePrivacyAgree(this, true)
        } catch (t: Throwable) {
            line("隐私合规接口: $t")
        }
        if (hasKey) {
            AMapNavi.setApiKey(this, key)
            AMapLocationClient.setApiKey(key)
            MapsInitializer.setApiKey(key)
            ServiceSettings.getInstance().setApiKey(key)
        }
        line("Key: " + if (hasKey) "已填 ${key.take(4)}…${key.takeLast(4)}（会测算路、定位、地图）" else "未填（只测加载和内存；填 Key 后重测可验证算路/定位/地图）")

        mem("加载高德后")
        val n = try {
            AMapNavi.getInstance(this).also { line("AMapNavi 导航引擎初始化成功，累计 ${SystemClock.elapsedRealtime() - t0} ms") }
        } catch (t: Throwable) {
            line("AMapNavi 初始化失败: $t")
            null
        }
        navi = n
        mem("导航引擎初始化后")
        val loc = try {
            AMapLocationClient(this).also { line("AMapLocationClient 创建成功") }
        } catch (t: Throwable) {
            line("AMapLocationClient 创建失败: $t")
            null
        }
        locationClient = loc
        mem("定位客户端创建后")

        if (n != null && hasKey) {
            val listener = Proxy.newProxyInstance(
                AMapNaviListener::class.java.classLoader, arrayOf(AMapNaviListener::class.java)
            ) { _, m, a ->
                onNavi(m.name, a)
                null
            } as AMapNaviListener
            n.addAMapNaviListener(listener)
            val accepted = n.calculateDriveRoute(
                listOf(NaviLatLng(39.9088, 116.3974)), listOf(NaviLatLng(39.9499, 116.4275)), null, 0
            )
            line("发起驾车算路（北京两点）accepted=$accepted，等回调…")
        }
        if (loc != null && hasKey && granted(Manifest.permission.ACCESS_FINE_LOCATION)) {
            loc.setLocationListener { l ->
                if (locCount.incrementAndGet() <= 5) {
                    line(
                        "高德定位: ${l.latitude},${l.longitude}  精度=${l.accuracy}m  " +
                            "type=${l.locationType}  卫星=${l.satellites}  speed=${l.speed}m/s" +
                            if (l.errorCode != 0) "  错误 ${l.errorCode} ${l.errorInfo}" else ""
                    )
                }
            }
            val option = AMapLocationClientOption()
            option.interval = 3000L
            option.setLocationMode(AMapLocationClientOption.AMapLocationMode.Hight_Accuracy)
            loc.setLocationOption(option)
            loc.startLocation()
            line("已开始高德定位（最多打印 5 次）…")
        }
        ui.post { mapTest(hasKey) }
    }

    private val locCount = AtomicInteger()

    private fun onNavi(name: String, args: Array<Any?>?) {
        when (name) {
            "onInitNaviSuccess", "onInitNaviFailure", "onGpsOpenStatus", "onGpsSignalWeak", "onArriveDestination", "onEndEmulatorNavi" ->
                line("导航回调 $name ${args?.joinToString() ?: ""}")
            "onCalculateRouteSuccess" -> {
                val n = navi ?: return
                val paths = n.naviPaths
                line(
                    "算路成功: ${paths?.size ?: 0} 条  " + (paths?.entries?.joinToString { "${it.key}: ${it.value.allLength} m / ${it.value.allTime} s / ${it.value.stepsCount} 步" } ?: "") +
                        "  ${args?.joinToString { it?.javaClass?.simpleName ?: "null" }}"
                )
                mem("算路后")
                if (paths != null && paths.isNotEmpty()) {
                    val id = paths.keys.first()
                    line("selectRouteId($id)=${n.selectRouteId(id)}")
                    n.setEmulatorNaviSpeed(60)
                    line("模拟导航 startNavi(2)=${n.startNavi(2)}  （40 秒后自动停止）")
                    io.schedule({
                        try {
                            n.stopNavi()
                            line("模拟导航已停止")
                            mem("模拟导航停止后")
                        } catch (t: Throwable) {
                            line("stopNavi: $t")
                        }
                    }, 40, TimeUnit.SECONDS)
                }
            }
            "onCalculateRouteFailure" -> line("算路失败 ${args?.joinToString()}")
            "onNaviInfoUpdate" -> {
                val info = args?.getOrNull(0) ?: return
                if (naviInfoCount.incrementAndGet() <= 6) {
                    val road = runCatching { info.javaClass.getMethod("getNextRoadName").invoke(info) as? String }.getOrNull()
                    val remain = runCatching { info.javaClass.getMethod("getCurStepRetainDistance").invoke(info) as? Int }.getOrNull()
                    line("转向信息: 下一步 ${road ?: "?"}  剩余 ${remain ?: "?"} m")
                }
            }
            "onGetNavigationText" -> {
                val text = args?.lastOrNull() as? String ?: return
                if (navTextCount.incrementAndGet() <= 6) line("导航播报文案: $text")
            }
        }
    }

    private fun mapTest(hasKey: Boolean) {
        val t0 = SystemClock.elapsedRealtime()
        val mv = TextureMapView(this)
        mapView = mv
        mapHost.addView(mv, FrameLayout.LayoutParams(200, 200))
        mv.onCreate(Bundle())
        mv.onResume()
        val map = mv.map
        map.uiSettings.setZoomControlsEnabled(false)
        map.uiSettings.setScaleControlsEnabled(false)
        map.uiSettings.setCompassEnabled(false)
        map.uiSettings.setAllGesturesEnabled(false)
        map.moveCamera(CameraUpdateFactory.newLatLngZoom(LatLng(39.9294, 116.4125), 14f))
        map.setOnMapLoadedListener {
            line("地图渲染 onMapLoaded，${SystemClock.elapsedRealtime() - t0} ms" + if (hasKey) "" else "（没有 Key，瓦片是空的；只验证渲染管线）")
            map.getMapScreenShot(object : AMap.OnMapScreenShotListener {
                override fun onMapScreenShot(bitmap: Bitmap?) {
                    line("地图截图 ${bitmap?.width}x${bitmap?.height}，${SystemClock.elapsedRealtime() - t0} ms")
                    mem("地图截图后")
                }

                override fun onMapScreenShot(bitmap: Bitmap?, status: Int) {
                    line("地图截图(带状态) ${bitmap?.width}x${bitmap?.height} status=$status")
                    mem("地图截图后")
                }
            })
        }
        io.schedule({
            ui.post {
                runCatching { mapView?.onPause() }
                runCatching { mapView?.onDestroy() }
                mapHost.removeAllViews()
                mapView = null
                line("地图已销毁")
                mem("地图销毁后")
            }
        }, 25, TimeUnit.SECONDS)
    }
}
