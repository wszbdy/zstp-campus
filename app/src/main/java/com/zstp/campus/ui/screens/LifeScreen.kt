package com.zstp.campus.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.zstp.campus.data.power.formatKwh
import com.zstp.campus.ui.common.cdsTap
import com.zstp.campus.ui.jw.JwPrimaryPill
import com.zstp.campus.ui.power.PowerTrendCard
import com.zstp.campus.ui.power.PowerUiState
import com.zstp.campus.ui.power.PowerViewModel
import com.zstp.campus.ui.theme.cds.CdsCard
import com.zstp.campus.ui.theme.cds.CdsLayout
import com.zstp.campus.ui.theme.cds.CdsPill
import com.zstp.campus.ui.theme.cds.CdsRadius
import com.zstp.campus.ui.theme.cds.CdsSpace
import com.zstp.campus.ui.theme.cds.CdsType
import com.zstp.campus.ui.theme.cds.cdsColors
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@Composable
fun LifeScreen(vm: PowerViewModel) {
    val c = cdsColors
    val context = LocalContext.current

    // Android 13+: ask once so low-balance notifications can appear.
    if (Build.VERSION.SDK_INT >= 33) {
        val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
        LaunchedEffect(Unit) {
            val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED
            if (!granted) launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    val state = vm.state
    // One in-app low-balance dialog per fetched reading; local notification is sent by the VM.
    var alertedAt by remember { mutableStateOf(-1L) }
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = CdsLayout.gutter),
    ) {
        Spacer(Modifier.height(CdsSpace.lg))
        Text(
            text = "生活",
            color = c.ink,
            fontSize = CdsType.display,
            fontWeight = FontWeight.Bold,
        )
        Spacer(Modifier.height(CdsSpace.xs))
        Text(
            text = "宿舍水电",
            color = c.inkSecondary,
            fontSize = CdsType.bodySm,
        )

        Spacer(Modifier.height(CdsSpace.xl))
        when (state) {
            PowerUiState.Empty -> {
                CdsCard(modifier = Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "宿舍电费",
                            color = c.inkSecondary,
                            fontSize = CdsType.body,
                            modifier = Modifier.weight(1f),
                        )
                        CdsPill(text = "未查询", color = c.warning)
                    }
                    Spacer(Modifier.height(CdsSpace.lg))
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(
                            text = "—",
                            style = TextStyle(
                                fontFeatureSettings = "tnum",
                                fontSize = CdsType.numXl,
                                fontWeight = FontWeight.Bold,
                                color = c.ink,
                                letterSpacing = (-1.5).sp,
                            ),
                        )
                        Text(
                            text = "度",
                            color = c.inkSecondary,
                            fontSize = CdsType.body,
                            modifier = Modifier.padding(start = CdsSpace.sm, bottom = CdsSpace.md),
                        )
                    }
                    Spacer(Modifier.height(CdsSpace.md))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(1.dp)
                            .background(c.hairline),
                    )
                    Spacer(Modifier.height(CdsSpace.md))
                    Text(
                        text = "通过学校统一认证打开一卡通「电费充值」页，读取剩余电量（只读，不执行充值）。低于 10 度会弹窗并发送通知提醒。",
                        color = c.inkSecondary,
                        fontSize = CdsType.bodySm,
                        lineHeight = 18.sp,
                    )
                    Spacer(Modifier.height(CdsSpace.lg))
                    JwPrimaryPill(text = "去查询", onClick = { vm.openWeb() })
                }
            }

            is PowerUiState.Error -> {
                CdsCard(modifier = Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "宿舍电费",
                            color = c.inkSecondary,
                            fontSize = CdsType.body,
                            modifier = Modifier.weight(1f),
                        )
                        CdsPill(text = "读取失败", color = c.danger)
                    }
                    Spacer(Modifier.height(CdsSpace.sm))
                    Text(
                        text = state.message,
                        color = c.inkSecondary,
                        fontSize = CdsType.bodySm,
                        lineHeight = 18.sp,
                    )
                    Spacer(Modifier.height(CdsSpace.lg))
                    JwPrimaryPill(text = "重新查询", onClick = { vm.openWeb() })
                }
            }

            is PowerUiState.Success -> {
                CdsCard(modifier = Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = state.room ?: "宿舍电费",
                            color = c.inkSecondary,
                            fontSize = CdsType.body,
                            modifier = Modifier.weight(1f),
                        )
                        if (state.summary.low) {
                            CdsPill(text = "余额偏低", color = c.danger)
                        }
                    }
                    Spacer(Modifier.height(CdsSpace.lg))
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(
                            text = formatKwh(state.kwh),
                            style = TextStyle(
                                fontFeatureSettings = "tnum",
                                fontSize = CdsType.numXl,
                                fontWeight = FontWeight.Bold,
                                color = c.ink,
                                letterSpacing = (-1.5).sp,
                            ),
                        )
                        Text(
                            text = "度",
                            color = c.inkSecondary,
                            fontSize = CdsType.body,
                            modifier = Modifier.padding(start = CdsSpace.sm, bottom = CdsSpace.md),
                        )
                    }
                    Spacer(Modifier.height(CdsSpace.md))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(1.dp)
                            .background(c.hairline),
                    )
                    Spacer(Modifier.height(CdsSpace.md))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "更新于 ${formatUpdatedAt(state.updatedAt)}",
                            color = c.muted,
                            fontSize = CdsType.caption,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            text = "重新查询",
                            color = c.brand,
                            fontSize = CdsType.bodySm,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier
                                .cdsTap(onTap = { vm.openWeb() })
                                .padding(horizontal = CdsSpace.sm, vertical = CdsSpace.xs),
                        )
                    }
                }
                Spacer(Modifier.height(CdsSpace.md))
                PowerTrendCard(history = state.history, summary = state.summary)
            }
        }

        Spacer(Modifier.height(CdsSpace.md))
        CdsCard(modifier = Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "用水",
                    color = c.inkSecondary,
                    fontSize = CdsType.body,
                    modifier = Modifier.weight(1f),
                )
                CdsPill(text = "暂无在线数据", color = c.muted)
            }
            Spacer(Modifier.height(CdsSpace.sm))
            Text(
                text = "目前没有在线用水量接口，蓝牙水控后续接入。",
                color = c.muted,
                fontSize = CdsType.bodySm,
            )
        }
        Spacer(Modifier.height(CdsSpace.xxl))
    }

    val success = state as? PowerUiState.Success
    if (success != null && success.summary.low && success.updatedAt != alertedAt) {
        AlertDialog(
            onDismissRequest = { alertedAt = success.updatedAt },
            title = { Text("电费余额偏低") },
            text = {
                Text(
                    "当前剩余 ${formatKwh(success.kwh)} 度，已低于 10 度预警线，请尽快充值，避免宿舍断电。",
                )
            },
            confirmButton = {
                TextButton(onClick = { alertedAt = success.updatedAt }) { Text("知道了") }
            },
        )
    }
}

private val updatedFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("MM-dd HH:mm")

private fun formatUpdatedAt(millis: Long): String =
    Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).format(updatedFormatter)
