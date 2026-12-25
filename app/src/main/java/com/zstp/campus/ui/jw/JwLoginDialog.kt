package com.zstp.campus.ui.jw

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.zstp.campus.ui.common.cdsTap
import com.zstp.campus.ui.theme.cds.CdsRadius
import com.zstp.campus.ui.theme.cds.CdsSpace
import com.zstp.campus.ui.theme.cds.CdsType
import com.zstp.campus.ui.theme.cds.cdsColors

@Composable
fun JwLoginDialog(vm: JwViewModel) {
    val c = cdsColors
    var username by remember { mutableStateOf(vm.account) }
    var password by remember { mutableStateOf("") }
    var captcha by remember { mutableStateOf("") }
    var rememberPassword by remember { mutableStateOf(vm.autoLoginEnabled) }
    val state = vm.loginState
    val captchaState = state as? LoginUiState.NeedCaptcha
    val loading = state is LoginUiState.Loading
    val shape = RoundedCornerShape(CdsRadius.composer)

    LaunchedEffect(Unit) {
        val saved = vm.savedLoginCredential()
        if (username.isEmpty()) {
            username = saved?.first?.takeIf { it.isNotBlank() } ?: vm.account
        }
        if (password.isEmpty()) {
            password = saved?.second.orEmpty()
        }
    }

    LaunchedEffect(captchaState?.image) {
        if (captchaState != null) captcha = ""
    }

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = c.brand,
        focusedLabelColor = c.brand,
        cursorColor = c.brand,
        unfocusedBorderColor = c.hairline,
        unfocusedLabelColor = c.muted,
        focusedTextColor = c.ink,
        unfocusedTextColor = c.ink,
    )

    Dialog(
        onDismissRequest = { if (!loading) vm.dismissLogin() },
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(shape)
                    .background(c.s2)
                    .border(0.5.dp, c.hairline, shape)
                    .padding(CdsSpace.xl),
            ) {
                Text(
                    text = "登录教务",
                    color = c.ink,
                    fontSize = CdsType.titleLg,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = "正方教务 · 凭据仅加密保存在本机",
                    color = c.muted,
                    fontSize = CdsType.caption,
                )
                Spacer(Modifier.height(CdsSpace.lg))

                OutlinedTextField(
                    value = username,
                    onValueChange = {
                        username = it
                        vm.clearLoginError()
                    },
                    label = { Text("学号") },
                    singleLine = true,
                    enabled = !loading,
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(CdsSpace.sm))
                OutlinedTextField(
                    value = password,
                    onValueChange = {
                        password = it
                        vm.clearLoginError()
                    },
                    label = { Text("密码") },
                    singleLine = true,
                    enabled = !loading,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth(),
                )

                Spacer(Modifier.height(CdsSpace.sm))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "记住密码并自动登录",
                        color = c.inkSecondary,
                        fontSize = CdsType.bodySm,
                        modifier = Modifier.weight(1f),
                    )
                    Switch(
                        checked = rememberPassword,
                        onCheckedChange = { rememberPassword = it },
                        enabled = !loading,
                    )
                }

                if (captchaState != null) {
                    Spacer(Modifier.height(CdsSpace.sm))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = captcha,
                            onValueChange = {
                                captcha = it
                                vm.clearLoginError()
                            },
                            label = { Text("验证码") },
                            singleLine = true,
                            enabled = !loading,
                            colors = fieldColors,
                            modifier = Modifier.weight(1f),
                        )
                        Spacer(Modifier.size(CdsSpace.sm))
                        captchaState.image?.let { image ->
                            Image(
                                bitmap = image,
                                contentDescription = "验证码",
                                contentScale = ContentScale.Fit,
                                modifier = Modifier
                                    .size(width = 104.dp, height = 48.dp)
                                    .clip(RoundedCornerShape(CdsRadius.md))
                                    .background(c.s1),
                            )
                        }
                    }
                    if (captchaState.message.isNotBlank()) {
                        Spacer(Modifier.height(CdsSpace.xs))
                        Text(
                            text = captchaState.message,
                            color = c.inkSecondary,
                            fontSize = CdsType.caption,
                        )
                    }
                }

                val error = state as? LoginUiState.Error
                if (error != null) {
                    Spacer(Modifier.height(CdsSpace.sm))
                    Text(
                        text = error.message,
                        color = c.danger,
                        fontSize = CdsType.bodySm,
                        lineHeight = 18.sp,
                    )
                }

                Spacer(Modifier.height(CdsSpace.lg))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(CdsSpace.sm),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(CdsRadius.pill))
                            .background(if (loading) c.muted else c.brand)
                            .cdsTap(enabled = !loading, onTap = {
                                vm.submitLogin(
                                    usernameInput = username,
                                    password = password,
                                    captcha = if (captchaState != null) captcha else null,
                                    remember = rememberPassword,
                                )
                            })
                            .padding(vertical = CdsSpace.md),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = if (loading) "登录中…" else "登录",
                            color = c.onBrand,
                            fontSize = CdsType.label,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(CdsRadius.pill))
                            .background(c.s1)
                            .cdsTap(enabled = !loading, onTap = { vm.dismissLogin() })
                            .padding(horizontal = CdsSpace.lg, vertical = CdsSpace.md),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "取消",
                            color = c.inkSecondary,
                            fontSize = CdsType.label,
                        )
                    }
                }
            }
        }
    }
}
