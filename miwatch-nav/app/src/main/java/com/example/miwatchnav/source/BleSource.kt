package com.example.miwatchnav.source

import android.annotation.SuppressLint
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
import android.os.Handler
import android.os.SystemClock
import android.os.ParcelUuid
import com.example.miwatchnav.core.u16
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

/**
 * The watch pretends to be the round screen: a Nordic UART Service GATT server (the same UUIDs
 * as the firmware) that advertises itself so the phone app connects to it. Everything the phone
 * writes to RX is handed to the engine; engine events ("K,1,7" acks) go back as notifications.
 */
class BleSource(private val context: Context, private val handler: Handler, private val deliver: (ByteArray) -> Unit) : DataSource {
    override val name = "蓝牙"

    companion object {
        private val NUS_SERVICE: UUID = UUID.fromString("6e400001-b5a3-f393-e0a9-e50e24dcca9e")
        private val NUS_RX: UUID = UUID.fromString("6e400002-b5a3-f393-e0a9-e50e24dcca9e")   // phone → watch
        private val NUS_TX: UUID = UUID.fromString("6e400003-b5a3-f393-e0a9-e50e24dcca9e")   // watch → phone
        private val CCCD: UUID = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")
    }

    private var server: BluetoothGattServer? = null
    private var txChar: BluetoothGattCharacteristic? = null
    @Volatile private var peer: BluetoothDevice? = null
    private val cccdOn = AtomicBoolean(false)
    private val rxBytes = AtomicLong(0)
    private var advAttempt = 0
    private var lastBulkAt = 0L
    private var rateAt = 0L
    private var ratePkts = 0
    private var rateBytes = 0L
    private var progressPkts = 0

    var status: String = "未启动"
        private set
    var onStatus: ((String) -> Unit)? = null

    /** The phone subscribed to notifications (it is ready to receive), and went away. */
    var onSubscribed: (() -> Unit)? = null
    var onLost: (() -> Unit)? = null

    val connected: Boolean get() = cccdOn.get()
    val receivedBytes: Long get() = rxBytes.get()

    override fun start() {
        val m = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
        val ad = m?.adapter
        if (m == null || ad == null || !ad.isEnabled) {
            setStatus("蓝牙未开启")
            return
        }
        gattServer(m)
        advertise(ad.bluetoothLeAdvertiser)
    }

    override fun stop() {
        cccdOn.set(false)
        batteryLoop++
        peer = null
        runCatching { server?.close() }
        server = null
        txChar = null
        runCatching {
            val ad = (context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager)?.adapter
            ad?.bluetoothLeAdvertiser?.stopAdvertising(advCallback)
        }
        setStatus("已停止")
    }

    override fun onEvent(text: String) = notify(text)

    /** Gestures on the watch can't change what the phone sends; they only tweak local display state. */
    override fun sendText(text: String) = deliver(text.toByteArray(Charsets.US_ASCII))

    private fun setStatus(s: String) {
        status = s
        onStatus?.let { handler.post { it(s) } }
    }

    private fun manager() = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager

    @SuppressLint("MissingPermission")
    private fun gattServer(m: BluetoothManager) {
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
        server = m.openGattServer(context, gattCallback)
        txChar = tx
        server?.addService(service)
    }

    @Suppress("DEPRECATION")
    private val gattCallback = object : BluetoothGattServerCallback() {
        override fun onConnectionStateChange(device: BluetoothDevice, status: Int, newState: Int) {
            if (newState == BluetoothProfile.STATE_CONNECTED) {
                peer = device
                setStatus("手机已连接，等待订阅…")
            } else {
                val wasOn = cccdOn.getAndSet(false)
                batteryLoop++
                peer = null
                setStatus("手机已断开，等待连接…")
                if (wasOn) handler.post { onLost?.invoke() }
            }
        }

        override fun onServiceAdded(status: Int, service: BluetoothGattService) {
            // The registered copy carries the attribute handles; notify through that one.
            service.getCharacteristic(NUS_TX)?.let { txChar = it }
            setStatus(if (status == BluetoothGatt.GATT_SUCCESS) "GATT 服务已就绪，等待手机 App 连接…" else "GATT 服务注册失败 status=$status")
        }

        override fun onCharacteristicWriteRequest(
            device: BluetoothDevice, requestId: Int, characteristic: BluetoothGattCharacteristic,
            preparedWrite: Boolean, responseNeeded: Boolean, offset: Int, value: ByteArray
        ) {
            if (responseNeeded) server?.sendResponse(device, requestId, BluetoothGatt.GATT_SUCCESS, 0, null)
            if (value.isEmpty()) return
            rxBytes.addAndGet(value.size.toLong())
            // "#GB?" is the phone's read-only capability query; "U,1" confirms the link and
            // "CAP,ZMAP,1" says we decode Deflate / XOR-delta rasters, so the phone compresses maps
            // (the firmware sends the same lines).
            if (value.size <= 8 && value[0].toInt() == '#'.code && String(value, Charsets.US_ASCII).startsWith("#GB")) {
                handler.post { notify("U,1"); notify("CAP,ZMAP,1") }
                return
            }
            if (value[0].toInt() == 'M'.code && value.size >= 15) {
                // Link diagnostics: the rate actually seen on the air (bulk packets arrive back to back),
                // gaps of over a second, and one line per 16 packets / last packet of a block.
                val t = SystemClock.elapsedRealtime()
                if (lastBulkAt != 0L && t - lastBulkAt > 1000) android.util.Log.d("NavBle", "bulk gap ${t - lastBulkAt} ms")
                lastBulkAt = t
                val seq = u16(value, 5)
                val parts = u16(value, 3)
                val type = value[1].toInt() and 255
                val id = value[2].toInt() and 255
                if (ratePkts++ % 40 == 0) rateAt = t
                rateBytes += value.size - 15
                if (ratePkts % 40 == 0) {
                    android.util.Log.d("NavBle", "rate ${"%.1f".format(rateBytes / 1024.0 * 1000 / (t - rateAt))} KB/s over 40 pkts, seq=$seq/$parts")
                    rateBytes = 0
                }
                // Progress report every 16 packets ("F,type,id,seq", an extension for this watch): the
                // phone's stack queues dozens of packets, so this is the only sign a block is still on its way.
                if (++progressPkts % 16 == 0 || seq == parts - 1) {
                    handler.post { notify("F,$type,$id,$seq") }
                }
            } else if (value.size <= 48) {
                android.util.Log.d("NavBle", "rx ${String(value, Charsets.US_ASCII)}")
            }
            handler.post { deliver(value) }
        }

        override fun onMtuChanged(device: BluetoothDevice, mtu: Int) {
            setStatus("手机已连接，MTU=$mtu")
            android.util.Log.d("NavBle", "mtu=$mtu")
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
                val first = !cccdOn.getAndSet(true)
                setStatus("手机已订阅，导航开始")
                if (first) handler.post { onSubscribed?.invoke() }
                // The firmware repeats "U,1" because the phone's subscription can be late.
                for (delay in longArrayOf(300, 1500, 4000)) handler.postDelayed({ notify("U,1"); notify("CAP,ZMAP,1") }, delay)
                batteryLoop++
                sendBattery(batteryLoop)
            }
        }

        override fun onExecuteWrite(device: BluetoothDevice, requestId: Int, execute: Boolean) {
            server?.sendResponse(device, requestId, BluetoothGatt.GATT_SUCCESS, 0, null)
        }
    }

    @Suppress("DEPRECATION")
    private fun notify(text: String) {
        val srv = server
        val ch = txChar
        val dev = peer
        if (srv == null || ch == null || dev == null) return
        ch.value = text.toByteArray(Charsets.US_ASCII)
        val ok = runCatching { srv.notifyCharacteristicChanged(dev, ch, false) }.getOrDefault(false)
        if (!ok) android.util.Log.d("NavBle", "notify '$text' rejected")
        else if (text.startsWith("K,")) android.util.Log.d("NavBle", "ack $text")
    }

    /** "V,百分比,充电,USB,mV": the watch's battery, shown by the phone app as the screen battery. One loop per subscription. */
    private var batteryLoop = 0
    private fun sendBattery(loop: Int) {
        if (loop != batteryLoop || !cccdOn.get()) return
        val bm = context.getSystemService(Context.BATTERY_SERVICE) as? android.os.BatteryManager
        val pct = bm?.getIntProperty(android.os.BatteryManager.BATTERY_PROPERTY_CAPACITY) ?: -1
        val charging = bm?.isCharging == true
        notify("V,$pct,${if (charging) 1 else 0},0,0")
        handler.postDelayed({ sendBattery(loop) }, 60000)
    }

    @SuppressLint("MissingPermission")
    private fun advertise(advertiser: android.bluetooth.le.BluetoothLeAdvertiser?) {
        if (advertiser == null) {
            setStatus("拿不到 BLE 广播器")
            return
        }
        val settings = AdvertiseSettings.Builder()
            .setAdvertiseMode(AdvertiseSettings.ADVERTISE_MODE_LOW_LATENCY)
            .setTxPowerLevel(AdvertiseSettings.ADVERTISE_TX_POWER_HIGH)
            .setConnectable(true)
            .setTimeout(0)
            .build()
        val data = AdvertiseData.Builder()
            .setIncludeDeviceName(false)
            .setIncludeTxPowerLevel(false)
            .addServiceUuid(ParcelUuid(NUS_SERVICE))
            .build()
        val scanResponse = AdvertiseData.Builder().setIncludeDeviceName(true).build()
        try {
            advertiser.startAdvertising(settings, data, scanResponse, advCallback)
        } catch (t: Throwable) {
            setStatus("广播失败: $t")
        }
    }

    @Suppress("DEPRECATION")
    private val advCallback = object : AdvertiseCallback() {
        override fun onStartSuccess(settingsInEffect: AdvertiseSettings) {
            setStatus("广播中，等待手机 App 连接…")
        }

        override fun onStartFailure(errorCode: Int) {
            if (advAttempt++ == 0 && errorCode != AdvertiseCallback.ADVERTISE_FAILED_ALREADY_STARTED) {
                manager()?.adapter?.bluetoothLeAdvertiser?.let { advertise(it) }
            } else {
                setStatus("广播失败 code=$errorCode")
            }
        }
    }
}
