package com.zstp.campus.ui.water

import android.Manifest
import android.bluetooth.BluetoothAdapter
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.zstp.campus.data.water.WaterSession
import com.zstp.campus.ui.common.cdsTap
import com.zstp.campus.ui.jw.JwPrimaryPill
import com.zstp.campus.ui.theme.cds.CdsCard
import com.zstp.campus.ui.theme.cds.CdsPill
import com.zstp.campus.ui.theme.cds.CdsRadius
import com.zstp.campus.ui.theme.cds.CdsSpace
import com.zstp.campus.ui.theme.cds.CdsType
import com.zstp.campus.ui.theme.cds.cdsColors
import kotlinx.coroutines.delay
import java.util.Locale

@Composable
fun WaterCard(vm: WaterViewModel) {
    val c = cdsColors
    val context = LocalContext.current

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { result ->
        if (result.isNotEmpty() && result.values.all { it }) vm.startScan() else vm.onPermissionDenied()
    }
    val enableBluetoothLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { vm.startScan() }

    fun requestScan() {
        val permissions = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            arrayOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT)
        } else {
            arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
        }
        val missing = permissions.filter {
            ContextCompat.checkSelfPermission(context, it) != PackageManager.PERMISSION_GRANTED
        }
        if (missing.isEmpty()) vm.startScan() else permissionLauncher.launch(missing.toTypedArray())
    }

    fun enableBluetooth() {
        try {
            enableBluetoothLauncher.launch(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE))
        } catch (_: Exception) {
            runCatching { context.startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS)) }
        }
    }

    val state = vm.state
    val pill: Pair<String, Color> = when (state) {
        WaterSession.Idle -> "未连接" to c.muted
        WaterSession.BluetoothOff -> "蓝牙未开启" to c.warning
        is WaterSession.Scanning -> if (state.finished) "扫描完成" to c.muted else "正在扫描" to c.accent
        is WaterSession.Connecting -> "连接中" to c.brand
        is WaterSession.Starting -> "启动中" to c.brand
        is WaterSession.Running -> "用水中" to c.success
        is WaterSession.Stopping -> "结束中" to c.brand
        is WaterSession.Error -> "未连接" to c.danger
    }

    CdsCard(modifier = Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "宿舍用水",
                color = c.inkSecondary,
                fontSize = CdsType.body,
                modifier = Modifier.weight(1f),
            )
            CdsPill(text = pill.first, color = pill.second)
        }
        Spacer(Modifier.height(CdsSpace.sm))

        when (state) {
            WaterSession.Idle -> {
                Text(
                    text = "连接宿舍蓝牙水控器（常工电子）后可直接开启、结束用水，不经过微信。",
                    color = c.inkSecondary,
                    fontSize = CdsType.bodySm,
                    lineHeight = 18.sp,
                )
                Spacer(Modifier.height(CdsSpace.lg))
                JwPrimaryPill(text = "扫描水控器", onClick = { requestScan() })
            }

            WaterSession.BluetoothOff -> {
                Text(
                    text = "请先打开手机蓝牙，再扫描附近的水控器。",
                    color = c.inkSecondary,
                    fontSize = CdsType.bodySm,
                    lineHeight = 18.sp,
                )
                Spacer(Modifier.height(CdsSpace.lg))
                JwPrimaryPill(text = "打开蓝牙", onClick = { enableBluetooth() })
            }

            is WaterSession.Scanning -> {
                if (state.devices.isEmpty()) {
                    Text(
                        text = if (state.finished) {
                            "没有扫描到已命名的蓝牙设备。请确认水控器已通电、手机靠近水控器，然后重试。"
                        } else {
                            "正在搜索附近的蓝牙水控器…"
                        },
                        color = c.inkSecondary,
                        fontSize = CdsType.bodySm,
                        lineHeight = 18.sp,
                    )
                } else {
                    Text(
                        text = "点选你的水控器，连接成功后会自动开启用水（计时计费）。",
                        color = c.inkSecondary,
                        fontSize = CdsType.bodySm,
                        lineHeight = 18.sp,
                    )
                    Spacer(Modifier.height(CdsSpace.xs))
                    state.devices.forEachIndexed { index, device ->
                        if (index > 0) {
                            Box(
                                Modifier
                                    .fillMaxWidth()
                                    .height(1.dp)
                                    .background(c.hairline),
                            )
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .cdsTap(onTap = { vm.connect(device) })
                                .padding(vertical = CdsSpace.sm),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    text = device.name,
                                    color = c.ink,
                                    fontSize = CdsType.body,
                                    fontWeight = FontWeight.Medium,
                                )
                                Text(
                                    text = signalLabel(device.rssi),
                                    color = c.muted,
                                    fontSize = CdsType.caption,
                                )
                            }
                            Text(
                                text = "连接",
                                color = c.brand,
                                fontSize = CdsType.bodySm,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                }
                Spacer(Modifier.height(CdsSpace.md))
                if (state.finished) {
                    JwPrimaryPill(text = "重新扫描", onClick = { requestScan() })
                } else {
                    Text(
                        text = "停止扫描",
                        color = c.brand,
                        fontSize = CdsType.bodySm,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier
                            .cdsTap(onTap = { vm.stopScan() })
                            .padding(horizontal = CdsSpace.sm, vertical = CdsSpace.xs),
                    )
                }
            }

            is WaterSession.Connecting -> {
                Text(
                    text = "正在连接 ${state.deviceName}…",
                    color = c.ink,
                    fontSize = CdsType.body,
                )
                Spacer(Modifier.height(CdsSpace.xs))
                Text(
                    text = "连接成功后会自动开启用水。",
                    color = c.muted,
                    fontSize = CdsType.bodySm,
                )
            }

            is WaterSession.Starting -> {
                Text(
                    text = "正在启动用水（${state.deviceName}）…",
                    color = c.ink,
                    fontSize = CdsType.body,
                )
                Spacer(Modifier.height(CdsSpace.xs))
                Text(
                    text = "正在进行水控器握手与密钥校验，通常 1–2 秒。",
                    color = c.muted,
                    fontSize = CdsType.bodySm,
                )
            }

            is WaterSession.Running -> {
                WaterRunningContent(
                    deviceName = state.deviceName,
                    startedAt = state.startedAt,
                    onEnd = { vm.endSession() },
                )
            }

            is WaterSession.Stopping -> {
                Text(
                    text = "正在结束用水…",
                    color = c.ink,
                    fontSize = CdsType.body,
                )
                Spacer(Modifier.height(CdsSpace.xs))
                Text(
                    text = "等待水控器确认后会自动断开蓝牙。",
                    color = c.muted,
                    fontSize = CdsType.bodySm,
                )
            }

            is WaterSession.Error -> {
                Text(
                    text = state.message,
                    color = c.inkSecondary,
                    fontSize = CdsType.bodySm,
                    lineHeight = 18.sp,
                )
                Spacer(Modifier.height(CdsSpace.lg))
                JwPrimaryPill(text = "重新扫描", onClick = { requestScan() })
            }
        }
    }
}

@Composable
private fun WaterRunningContent(deviceName: String, startedAt: Long, onEnd: () -> Unit) {
    val c = cdsColors
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(startedAt) {
        while (true) {
            now = System.currentTimeMillis()
            delay(500)
        }
    }
    val seconds = ((now - startedAt).coerceAtLeast(0L)) / 1000L
    val elapsed = String.format(Locale.US, "%02d:%02d", seconds / 60, seconds % 60)
    Row(verticalAlignment = Alignment.Bottom) {
        Text(
            text = elapsed,
            style = TextStyle(
                fontFeatureSettings = "tnum",
                fontSize = CdsType.numLg,
                fontWeight = FontWeight.Bold,
                color = c.ink,
            ),
        )
        Spacer(Modifier.width(CdsSpace.sm))
        Text(
            text = "用水中 · $deviceName",
            color = c.inkSecondary,
            fontSize = CdsType.bodySm,
            modifier = Modifier.padding(bottom = 3.dp),
        )
    }
    Spacer(Modifier.height(CdsSpace.sm))
    Text(
        text = "离开本页不会自动结束用水，用完请点下方按钮，否则会持续计费。",
        color = c.muted,
        fontSize = CdsType.bodySm,
        lineHeight = 18.sp,
    )
    Spacer(Modifier.height(CdsSpace.lg))
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(CdsRadius.pill))
            .background(c.danger.copy(alpha = 0.14f))
            .cdsTap(onTap = onEnd)
            .padding(horizontal = CdsSpace.xl, vertical = CdsSpace.md),
    ) {
        Text(
            text = "结束用水",
            color = c.danger,
            fontSize = CdsType.label,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

private fun signalLabel(rssi: Int): String = when {
    rssi >= -60 -> "信号很强"
    rssi >= -75 -> "信号良好"
    rssi >= -90 -> "信号较弱"
    else -> "信号很弱"
}
