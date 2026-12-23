package com.zstp.campus.data.water

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.BluetoothStatusCodes
import android.bluetooth.le.BluetoothLeScanner
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.Looper
import java.util.UUID

data class WaterDevice(
    val name: String,
    val address: String,
    val rssi: Int,
)

sealed interface WaterSession {
    data object Idle : WaterSession
    data object BluetoothOff : WaterSession
    data class Scanning(val devices: List<WaterDevice>, val finished: Boolean = false) : WaterSession
    data class Connecting(val deviceName: String) : WaterSession
    data class Starting(val deviceName: String) : WaterSession
    data class Running(val deviceName: String, val startedAt: Long) : WaterSession
    data class Stopping(val deviceName: String) : WaterSession
    data class Error(val message: String) : WaterSession
}

/**
 * Native Android BLE client for the Changgong water controller (service 0xf1f0).
 *
 * The handshake/state machine follows waterctl v2.x's bluetooth.ts. All GATT callbacks are
 * posted to the main thread so state, timers and the single-flight write queue are serialized.
 * Callers must hold BLUETOOTH_SCAN + BLUETOOTH_CONNECT (Android 12+) or ACCESS_FINE_LOCATION
 * (older) before calling [startScan]; [connect] also needs the permissions to still be granted.
 */
@SuppressLint("MissingPermission")
class WaterBleManager(
    context: Context,
    private val onState: (WaterSession) -> Unit,
) {
    private companion object {
        val SERVICE_UUID: UUID = UUID.fromString("0000f1f0-0000-1000-8000-00805f9b34fb")
        val TXD_UUID: UUID = UUID.fromString("0000f1f1-0000-1000-8000-00805f9b34fb")
        val RXD_UUID: UUID = UUID.fromString("0000f1f2-0000-1000-8000-00805f9b34fb")
        val CCCD_UUID: UUID = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")
        const val SCAN_TIMEOUT_MS = 15_000L
    }

    private val appContext = context.applicationContext
    private val main = Handler(Looper.getMainLooper())
    private val adapter: BluetoothAdapter? =
        (appContext.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager)?.adapter

    private var currentState: WaterSession = WaterSession.Idle
    private var closed = false

    // Scanning
    private var scanner: BluetoothLeScanner? = null
    private var scanning = false
    private var scanTimeout: Runnable? = null
    private val found = LinkedHashMap<String, WaterDevice>()

    // Connection / GATT
    private var gatt: BluetoothGatt? = null
    private var deviceName: String = ""
    private var tx: BluetoothGattCharacteristic? = null
    private var rx: BluetoothGattCharacteristic? = null
    private val writeQueue = ArrayDeque<ByteArray>()
    private var writeInFlight = false
    private var pendingStartEpilogue: Runnable? = null
    private var pendingTimeout: Runnable? = null
    private var disconnectAfterWrite = false
    private var sessionStarted = false

    private fun emit(state: WaterSession) {
        currentState = state
        if (!closed) onState(state)
    }

    fun startScan() {
        if (closed) return
        closeGattInternal()
        val a = adapter
        if (a == null) {
            emit(WaterSession.Error("此设备不支持蓝牙"))
            return
        }
        val enabled = try {
            a.isEnabled
        } catch (_: SecurityException) {
            false
        }
        if (!enabled) {
            emit(WaterSession.BluetoothOff)
            return
        }
        try {
            stopScanInternal()
            found.clear()
            val sc = a.bluetoothLeScanner
            if (sc == null) {
                emit(WaterSession.Error("无法访问蓝牙扫描器，请确认蓝牙已开启"))
                return
            }
            scanner = sc
            scanning = true
            val settings = ScanSettings.Builder()
                .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
                .build()
            sc.startScan(null, settings, scanCallback)
            emit(WaterSession.Scanning(emptyList(), finished = false))
            val timeout = Runnable {
                scanTimeout = null
                if (scanning) finishScan()
            }
            scanTimeout = timeout
            main.postDelayed(timeout, SCAN_TIMEOUT_MS)
        } catch (_: SecurityException) {
            emit(WaterSession.Error("缺少蓝牙权限，请允许「附近设备」权限后重试"))
        }
    }

    /** Stops an active scan but keeps the already discovered devices on screen. */
    fun stopScan() {
        if (scanning) finishScan()
    }

    private fun finishScan() {
        stopScanInternal()
        if (currentState is WaterSession.Scanning) {
            emit(WaterSession.Scanning(sortedDevices(), finished = true))
        }
    }

    private fun stopScanInternal() {
        scanTimeout?.let(main::removeCallbacks)
        scanTimeout = null
        if (scanning) {
            scanning = false
            try {
                scanner?.stopScan(scanCallback)
            } catch (_: Exception) {
            }
        }
        scanner = null
    }

    private val scanCallback = object : ScanCallback() {
        override fun onScanResult(callbackType: Int, result: ScanResult) {
            main.post { handleScanResult(result) }
        }

        override fun onScanFailed(errorCode: Int) {
            main.post {
                if (!scanning) return@post
                stopScanInternal()
                emit(WaterSession.Error("蓝牙扫描失败（错误码 $errorCode），请关闭再打开蓝牙后重试"))
            }
        }
    }

    private fun handleScanResult(result: ScanResult) {
        if (!scanning) return
        val device = result.device
        val address = try {
            device.address
        } catch (_: SecurityException) {
            return
        } ?: return
        val name = try {
            result.scanRecord?.deviceName ?: device.name
        } catch (_: SecurityException) {
            null
        }
        if (name.isNullOrBlank()) return
        val prev = found[address]
        if (prev == null) {
            found[address] = WaterDevice(name, address, result.rssi)
            emit(WaterSession.Scanning(sortedDevices(), finished = false))
        } else {
            found[address] = prev.copy(name = name, rssi = result.rssi)
        }
    }

    private fun sortedDevices(): List<WaterDevice> =
        found.values.sortedWith(
            compareByDescending<WaterDevice> { isLikelyWaterController(it.name) }
                .thenByDescending { it.rssi },
        )

    private fun isLikelyWaterController(name: String): Boolean {
        if (name.contains("water", ignoreCase = true)) return true
        val suffix = name.takeLast(5)
        return suffix.length == 5 && suffix.all(Char::isDigit)
    }

    fun connect(device: WaterDevice) {
        if (closed) return
        stopScanInternal()
        closeGattInternal()
        val a = adapter ?: return
        val remote: BluetoothDevice = try {
            a.getRemoteDevice(device.address)
        } catch (_: IllegalArgumentException) {
            emit(WaterSession.Error("无效的设备地址"))
            return
        }
        deviceName = device.name
        emit(WaterSession.Connecting(device.name))
        try {
            gatt = remote.connectGatt(appContext, false, gattCallback, BluetoothDevice.TRANSPORT_LE)
        } catch (_: SecurityException) {
            emit(WaterSession.Error("缺少蓝牙权限，请允许「附近设备」权限后重试"))
            return
        }
        if (gatt == null) {
            emit(WaterSession.Error("无法发起蓝牙连接，请重试"))
        }
    }

    /** Ends a running session: sends the B3 end prologue and waits for the controller's B3 reply. */
    fun endSession() {
        if (currentState !is WaterSession.Running) return
        emit(WaterSession.Stopping(deviceName))
        cancelPendingStart()
        cancelTimeout()
        enqueueWrite(WaterProtocol.END_PROLOGUE)
        scheduleTimeout()
    }

    fun close() {
        closed = true
        stopScanInternal()
        closeGattInternal()
    }

    private fun enqueueWrite(bytes: ByteArray) {
        if (closed) return
        writeQueue.addLast(bytes)
        drainWrites()
    }

    private fun drainWrites() {
        if (writeInFlight || closed) return
        val g = gatt ?: return
        val c = tx ?: return
        val next = writeQueue.removeFirstOrNull() ?: return
        writeInFlight = true
        val ok = try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                g.writeCharacteristic(c, next, BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT) ==
                    BluetoothStatusCodes.SUCCESS
            } else {
                @Suppress("DEPRECATION")
                run {
                    c.writeType = BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
                    c.value = next
                    g.writeCharacteristic(c)
                }
            }
        } catch (_: SecurityException) {
            false
        }
        if (!ok) {
            writeInFlight = false
            fail("写入水控器指令失败", disconnect = true)
        }
    }

    private fun scheduleTimeout() {
        if (pendingTimeout != null) return
        val runnable = Runnable {
            pendingTimeout = null
            fail("等待水控器响应超时，请确认手机靠近水控器后重试", disconnect = true)
        }
        pendingTimeout = runnable
        main.postDelayed(runnable, WaterProtocol.RESPONSE_TIMEOUT_MS)
    }

    private fun cancelTimeout() {
        pendingTimeout?.let(main::removeCallbacks)
        pendingTimeout = null
    }

    private fun cancelPendingStart() {
        pendingStartEpilogue?.let(main::removeCallbacks)
        pendingStartEpilogue = null
    }

    private fun closeGattInternal() {
        cancelPendingStart()
        cancelTimeout()
        writeQueue.clear()
        writeInFlight = false
        disconnectAfterWrite = false
        sessionStarted = false
        tx = null
        rx = null
        val g = gatt
        gatt = null
        if (g != null) {
            try {
                g.disconnect()
            } catch (_: Exception) {
            }
            try {
                g.close()
            } catch (_: Exception) {
            }
        }
    }

    private fun fail(message: String, disconnect: Boolean) {
        cancelPendingStart()
        cancelTimeout()
        if (disconnect) closeGattInternal()
        if (!closed) emit(WaterSession.Error(message))
    }

    private val gattCallback = object : BluetoothGattCallback() {
        override fun onConnectionStateChange(g: BluetoothGatt, status: Int, newState: Int) {
            main.post { handleConnectionStateChange(g, status, newState) }
        }

        override fun onServicesDiscovered(g: BluetoothGatt, status: Int) {
            main.post { handleServicesDiscovered(g, status) }
        }

        override fun onDescriptorWrite(g: BluetoothGatt, descriptor: BluetoothGattDescriptor, status: Int) {
            main.post { handleDescriptorWrite(g, descriptor, status) }
        }

        override fun onCharacteristicWrite(g: BluetoothGatt, characteristic: BluetoothGattCharacteristic, status: Int) {
            main.post { handleCharacteristicWrite(g, status) }
        }

        @Deprecated("Deprecated in Java")
        @Suppress("DEPRECATION")
        override fun onCharacteristicChanged(g: BluetoothGatt, characteristic: BluetoothGattCharacteristic) {
            val value = characteristic.value ?: return
            main.post { handleRxd(g, value) }
        }

        override fun onCharacteristicChanged(g: BluetoothGatt, characteristic: BluetoothGattCharacteristic, value: ByteArray) {
            main.post { handleRxd(g, value) }
        }
    }

    private fun handleConnectionStateChange(g: BluetoothGatt, status: Int, newState: Int) {
        if (g != gatt) {
            runCatching { g.close() }
            return
        }
        if (status == BluetoothGatt.GATT_SUCCESS && newState == BluetoothProfile.STATE_CONNECTED) {
            val started = try {
                g.discoverServices()
            } catch (_: SecurityException) {
                false
            }
            if (!started) fail("无法读取水控器服务", disconnect = true)
            return
        }
        val prev = currentState
        val intentional = prev is WaterSession.Stopping || disconnectAfterWrite
        closeGattInternal()
        if (closed) return
        when {
            intentional -> emit(WaterSession.Idle)
            prev is WaterSession.Connecting -> emit(
                WaterSession.Error(
                    if (status == BluetoothGatt.GATT_SUCCESS) "与水控器的连接已断开，请重新扫描连接"
                    else "连接水控器失败（状态码 $status）",
                ),
            )
            prev is WaterSession.Starting || prev is WaterSession.Running -> emit(
                WaterSession.Error("与水控器的连接已断开，请重新扫描连接"),
            )
            else -> emit(WaterSession.Idle)
        }
    }

    private fun handleServicesDiscovered(g: BluetoothGatt, status: Int) {
        if (g != gatt) return
        if (status != BluetoothGatt.GATT_SUCCESS) {
            fail("无法发现水控器服务（状态码 $status）", disconnect = true)
            return
        }
        val service = g.getService(SERVICE_UUID)
        val txChar = service?.getCharacteristic(TXD_UUID)
        val rxChar = service?.getCharacteristic(RXD_UUID)
        if (service == null || txChar == null || rxChar == null) {
            fail("该设备不是受支持的蓝牙水控器（未找到 0xf1f0 服务）", disconnect = true)
            return
        }
        tx = txChar
        rx = rxChar
        val notifySet = try {
            g.setCharacteristicNotification(rxChar, true)
        } catch (_: SecurityException) {
            false
        }
        val descriptor = rxChar.getDescriptor(CCCD_UUID)
        if (!notifySet || descriptor == null) {
            fail("无法开启水控器数据通知", disconnect = true)
            return
        }
        val ok = try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                g.writeDescriptor(descriptor, BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE) ==
                    BluetoothStatusCodes.SUCCESS
            } else {
                @Suppress("DEPRECATION")
                run {
                    descriptor.value = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
                    g.writeDescriptor(descriptor)
                }
            }
        } catch (_: SecurityException) {
            false
        }
        if (!ok) fail("无法配置水控器数据通知", disconnect = true)
    }

    private fun handleDescriptorWrite(g: BluetoothGatt, descriptor: BluetoothGattDescriptor, status: Int) {
        if (g != gatt) return
        if (descriptor.characteristic?.uuid != RXD_UUID) return
        if (status != BluetoothGatt.GATT_SUCCESS) {
            fail("无法开启水控器数据通知（状态码 $status）", disconnect = true)
            return
        }
        emit(WaterSession.Starting(deviceName))
        enqueueWrite(WaterProtocol.START_PROLOGUE)
        scheduleTimeout()
    }

    private fun handleCharacteristicWrite(g: BluetoothGatt, status: Int) {
        if (g != gatt) return
        writeInFlight = false
        if (status != BluetoothGatt.GATT_SUCCESS) {
            fail("写入水控器指令失败（状态码 $status）", disconnect = true)
            return
        }
        if (disconnectAfterWrite) {
            closeGattInternal()
            if (!closed) emit(WaterSession.Idle)
            return
        }
        drainWrites()
    }

    private fun handleRxd(g: BluetoothGatt, value: ByteArray) {
        if (g != gatt) return
        when (val action = WaterProtocol.interpretRxd(value)) {
            WaterRxdAction.Ignore, WaterRxdAction.Unknown -> Unit

            WaterRxdAction.SendStartEpilogueOld -> {
                cancelPendingStart()
                val runnable = Runnable {
                    pendingStartEpilogue = null
                    enqueueWrite(WaterProtocol.makeStartEpilogue(deviceName))
                }
                pendingStartEpilogue = runnable
                main.postDelayed(runnable, WaterProtocol.START_EPILOGUE_DELAY_MS)
            }

            is WaterRxdAction.SendUnlockResponse -> {
                cancelPendingStart()
                enqueueWrite(WaterProtocol.makeUnlockResponse(action.payload, deviceName))
            }

            WaterRxdAction.SendStartEpilogueNew -> {
                cancelPendingStart()
                enqueueWrite(WaterProtocol.makeStartEpilogue(deviceName, keyAuth = true))
            }

            WaterRxdAction.KeyAuthFailed -> fail(
                "水控器拒绝启动（密钥校验失败）。请不要反复重试，多次失败可能造成水控器锁定，断电等待约一小时可恢复。",
                disconnect = true,
            )

            WaterRxdAction.SendStartEpilogueNewAndUnknown -> {
                cancelPendingStart()
                enqueueWrite(WaterProtocol.makeStartEpilogue(deviceName, keyAuth = true))
            }

            WaterRxdAction.Started -> {
                cancelTimeout()
                if (!sessionStarted) {
                    sessionStarted = true
                    emit(WaterSession.Running(deviceName, System.currentTimeMillis()))
                }
            }

            WaterRxdAction.EndAndDisconnect -> {
                cancelPendingStart()
                cancelTimeout()
                if (!disconnectAfterWrite) {
                    disconnectAfterWrite = true
                    enqueueWrite(WaterProtocol.END_EPILOGUE)
                }
            }

            WaterRxdAction.SendBaAck -> enqueueWrite(WaterProtocol.BA_ACK)
            WaterRxdAction.SendOfflineBombFix -> enqueueWrite(WaterProtocol.OFFLINE_BOMB_FIX)
            WaterRxdAction.Refused -> fail(
                "水控器拒绝启动。当前水控器可能不受支持，请不要重试，多次失败可能造成水控器锁定，断电等待约一小时可恢复。",
                disconnect = true,
            )
        }
    }
}
