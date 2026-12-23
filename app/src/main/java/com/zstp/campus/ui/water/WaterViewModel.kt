package com.zstp.campus.ui.water

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import com.zstp.campus.data.water.WaterBleManager
import com.zstp.campus.data.water.WaterDevice
import com.zstp.campus.data.water.WaterSession

/** Owns the BLE water controller session for the Life tab. */
class WaterViewModel(app: Application) : AndroidViewModel(app) {
    private val manager = WaterBleManager(app.applicationContext) { state = it }

    var state by mutableStateOf<WaterSession>(WaterSession.Idle)
        private set

    fun startScan() = manager.startScan()

    fun stopScan() = manager.stopScan()

    fun connect(device: WaterDevice) = manager.connect(device)

    fun endSession() = manager.endSession()

    fun onPermissionDenied() {
        state = WaterSession.Error("需要「附近设备」蓝牙权限才能扫描水控器，请到系统设置中授权后重试。")
    }

    override fun onCleared() {
        manager.close()
    }
}
