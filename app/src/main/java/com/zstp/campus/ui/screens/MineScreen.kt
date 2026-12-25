package com.zstp.campus.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.zstp.campus.ui.common.AppIcons
import com.zstp.campus.ui.common.cdsTap
import com.zstp.campus.ui.jw.JwViewModel
import com.zstp.campus.ui.power.PowerViewModel
import com.zstp.campus.ui.theme.cds.CdsCard
import com.zstp.campus.ui.theme.cds.CdsLayout
import com.zstp.campus.ui.theme.cds.CdsSpace
import com.zstp.campus.ui.theme.cds.CdsType
import com.zstp.campus.ui.theme.cds.cdsColors

private enum class PowerLoginMode { Off, ReuseJw, Independent }

@Composable
fun MineScreen(vm: JwViewModel, powerVm: PowerViewModel) {
    val c = cdsColors
    val context = LocalContext.current
    val version = remember {
        runCatching {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName
        }.getOrNull().orEmpty()
    }
    var dialog by remember { mutableStateOf<String?>(null) }
    var showPowerLoginDialog by remember { mutableStateOf(false) }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = CdsLayout.gutter),
    ) {
        Spacer(Modifier.height(CdsSpace.lg))
        Text(
            text = "我的",
            color = c.ink,
            fontSize = CdsType.display,
            fontWeight = FontWeight.Bold,
        )
        Spacer(Modifier.height(CdsSpace.xl))

        CdsCard(modifier = Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(52.dp)
                        .clip(CircleShape)
                        .background(c.s1),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = AppIcons.Person,
                        contentDescription = null,
                        tint = if (vm.loggedIn) c.brand else c.muted,
                        modifier = Modifier.size(26.dp),
                    )
                }
                Spacer(Modifier.size(CdsSpace.md))
                Column(Modifier.weight(1f)) {
                    Text(
                        text = when {
                            vm.loggedIn && vm.account.isNotBlank() -> vm.account
                            vm.loggedIn -> "已登录教务"
                            else -> "未登录"
                        },
                        color = c.ink,
                        fontSize = CdsType.titleLg,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = if (vm.loggedIn) "教务在线" else "登录后可导入课表、查成绩",
                        color = c.inkSecondary,
                        fontSize = CdsType.bodySm,
                    )
                }
                Text(
                    text = if (vm.loggedIn) "退出" else "登录",
                    color = c.brand,
                    fontSize = CdsType.bodySm,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier
                        .cdsTap(onTap = {
                            if (vm.loggedIn) dialog = "logout" else vm.openLogin()
                        })
                        .padding(horizontal = CdsSpace.sm, vertical = CdsSpace.xs),
                )
            }
        }

        Spacer(Modifier.height(CdsSpace.lg))
        CdsCard(
            modifier = Modifier.fillMaxWidth(),
            padding = androidx.compose.foundation.layout.PaddingValues(vertical = CdsSpace.xs),
        ) {
            AutoLoginRow(
                title = "教务自动登录",
                subtitle = when {
                    !vm.autoLoginEnabled -> "已关闭 · 关闭会清除已保存的教务密码"
                    vm.hasSavedCredentials -> "登录失效时自动重新登录并继续导入课表"
                    else -> "已开启 · 登录教务时勾选「记住密码并自动登录」即可保存凭据"
                },
                checked = vm.autoLoginEnabled,
                onCheckedChange = { vm.updateAutoLoginEnabled(it) },
            )
            AutoLoginRow(
                title = "电费自动登录",
                subtitle = when {
                    !powerVm.autoLoginEnabled -> "已关闭 · 关闭会清除已保存的电费密码"
                    powerVm.reuseJwCredentials -> "复用教务账号密码 · 点击切换登录方式"
                    powerVm.hasPowerCredentials ->
                        "独立账号 ${powerVm.savedPowerUsername.orEmpty()} · 点击切换登录方式"
                    else -> "未设置 · 点击选择登录方式"
                },
                checked = powerVm.autoLoginEnabled,
                onCheckedChange = { powerVm.updateAutoLoginEnabled(it) },
                onClick = { showPowerLoginDialog = true },
            )
        }

        Spacer(Modifier.height(CdsSpace.lg))
        CdsCard(
            modifier = Modifier.fillMaxWidth(),
            padding = androidx.compose.foundation.layout.PaddingValues(vertical = CdsSpace.xs),
        ) {
            MineRow(
                icon = AppIcons.Info,
                title = "关于",
                subtitle = "TorchCat",
                trailing = if (version.isBlank()) null else "v$version",
                onClick = { dialog = "about" },
            )
            MineRow(
                icon = AppIcons.Info,
                title = "免责声明",
                subtitle = "学生自制，与学校官方无关",
                onClick = { dialog = "disclaimer" },
            )
        }
        Spacer(Modifier.height(CdsSpace.xxl))
    }

    when (dialog) {
        "logout" -> AlertDialog(
            onDismissRequest = { dialog = null },
            title = { Text("退出教务登录") },
            text = { Text("将清除本机保存的正方教务登录会话和已保存的教务密码，不影响学校账号；已导入的课表与已查询的成绩缓存仍可离线查看。") },
            confirmButton = {
                TextButton(onClick = {
                    vm.logout()
                    dialog = null
                }) { Text("退出") }
            },
            dismissButton = {
                TextButton(onClick = { dialog = null }) { Text("取消") }
            },
        )

        "about" -> AlertDialog(
            onDismissRequest = { dialog = null },
            title = { Text("TorchCat") },
            text = {
                Text(
                    "版本 ${if (version.isBlank()) "—" else version}\n" +
                        "学生自制的校园助手：课表、成绩、电费、蓝牙水控、四六级。\n" +
                        "数据只保存在本机，无广告、无第三方统计。",
                )
            },
            confirmButton = {
                TextButton(onClick = { dialog = null }) { Text("好") }
            },
        )

        "disclaimer" -> AlertDialog(
            onDismissRequest = { dialog = null },
            title = { Text("免责声明") },
            text = {
                Text(
                    "本应用为学生自制的非官方工具，与中山火炬职业技术学院官方无关。\n\n" +
                        "仅用于查询本人账号的本机数据；教务与电费账号密码经系统密钥库加密后仅保存在本机，用于登录失效时自动重新登录，不会上传；" +
                        "电费查询由系统 WebView 完成登录；只读查询，不提供充值、选课、修改数据功能。\n\n" +
                        "蓝牙水控直接连接宿舍水控器开启/结束用水，按学校水控计费规则实时扣费；" +
                        "离开页面不会自动结束用水，用完请务必点「结束用水」。\n\n" +
                        "参考了 SchedR、design-system-layouts-skill 与 waterctl（均为 MIT 许可）的设计、架构或协议实现。",
                )
            },
            confirmButton = {
                TextButton(onClick = { dialog = null }) { Text("知道了") }
            },
        )
    }

    if (showPowerLoginDialog) {
        PowerLoginDialog(powerVm) { showPowerLoginDialog = false }
    }
}

@Composable
private fun PowerLoginDialog(vm: PowerViewModel, onDismiss: () -> Unit) {
    val c = cdsColors
    val saved = remember { vm.loadPowerCredentials() }
    var mode by remember {
        mutableStateOf(
            when {
                !vm.autoLoginEnabled -> PowerLoginMode.Off
                vm.reuseJwCredentials -> PowerLoginMode.ReuseJw
                else -> PowerLoginMode.Independent
            }
        )
    }
    var username by remember { mutableStateOf(saved?.first.orEmpty()) }
    var password by remember { mutableStateOf(saved?.second.orEmpty()) }
    val canSave = mode != PowerLoginMode.Independent || (username.isNotBlank() && password.isNotBlank())

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("电费自动登录") },
        text = {
            Column {
                ModeRow(
                    title = "关闭",
                    subtitle = "停止自动刷新电量，并清除已保存的电费密码",
                    selected = mode == PowerLoginMode.Off,
                    onSelect = { mode = PowerLoginMode.Off },
                )
                ModeRow(
                    title = "复用教务账号",
                    subtitle = "使用教务自动登录保存的学号和密码",
                    selected = mode == PowerLoginMode.ReuseJw,
                    onSelect = { mode = PowerLoginMode.ReuseJw },
                )
                ModeRow(
                    title = "独立账号",
                    subtitle = "单独保存统一认证学号和密码",
                    selected = mode == PowerLoginMode.Independent,
                    onSelect = { mode = PowerLoginMode.Independent },
                )
                if (mode == PowerLoginMode.Independent) {
                    Spacer(Modifier.height(CdsSpace.sm))
                    OutlinedTextField(
                        value = username,
                        onValueChange = { username = it },
                        label = { Text("统一认证账号") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(CdsSpace.sm))
                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it },
                        label = { Text("密码") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = canSave,
                onClick = {
                    when (mode) {
                        PowerLoginMode.Off -> vm.updateAutoLoginEnabled(false)
                        PowerLoginMode.ReuseJw -> {
                            vm.updateReuseJwCredentials(true)
                            vm.updateAutoLoginEnabled(true)
                        }
                        PowerLoginMode.Independent -> {
                            vm.updateReuseJwCredentials(false)
                            vm.savePowerCredentials(username, password)
                        }
                    }
                    onDismiss()
                },
            ) { Text("保存") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        },
    )
}

@Composable
private fun ModeRow(title: String, subtitle: String, selected: Boolean, onSelect: () -> Unit) {
    val c = cdsColors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .cdsTap(onTap = onSelect)
            .padding(vertical = CdsSpace.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = onSelect)
        Column(Modifier.weight(1f)) {
            Text(text = title, color = c.ink, fontSize = CdsType.body, fontWeight = FontWeight.Medium)
            Text(text = subtitle, color = c.muted, fontSize = CdsType.caption)
        }
    }
}

@Composable
private fun AutoLoginRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    onClick: (() -> Unit)? = null,
) {
    val c = cdsColors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.cdsTap(onTap = onClick) else Modifier)
            .padding(horizontal = CdsLayout.cardPadding, vertical = CdsSpace.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(text = title, color = c.ink, fontSize = CdsType.body, fontWeight = FontWeight.Medium)
            Text(text = subtitle, color = c.muted, fontSize = CdsType.caption)
        }
        Spacer(Modifier.size(CdsSpace.sm))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun MineRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    trailing: String? = null,
    onClick: () -> Unit,
) {
    val c = cdsColors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .cdsTap(onTap = onClick)
            .padding(horizontal = CdsLayout.cardPadding, vertical = CdsSpace.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = title, tint = c.inkSecondary, modifier = Modifier.size(20.dp))
        Spacer(Modifier.size(CdsSpace.md))
        Column(Modifier.weight(1f)) {
            Text(text = title, color = c.ink, fontSize = CdsType.body, fontWeight = FontWeight.Medium)
            Text(text = subtitle, color = c.muted, fontSize = CdsType.caption)
        }
        if (trailing != null) {
            Text(text = trailing, color = c.muted, fontSize = CdsType.caption)
            Spacer(Modifier.size(CdsSpace.xs))
        }
        Icon(
            imageVector = AppIcons.ChevronRight,
            contentDescription = null,
            tint = c.muted,
            modifier = Modifier.size(18.dp),
        )
    }
}
