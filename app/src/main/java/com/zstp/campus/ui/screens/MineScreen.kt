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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zstp.campus.ui.theme.cds.CdsCard
import com.zstp.campus.ui.theme.cds.CdsLayout
import com.zstp.campus.ui.theme.cds.CdsPill
import com.zstp.campus.ui.theme.cds.CdsSpace
import com.zstp.campus.ui.theme.cds.CdsType
import com.zstp.campus.ui.theme.cds.cdsColors

@Composable
fun MineScreen() {
    val c = cdsColors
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
                        imageVector = Icons.Outlined.Person,
                        contentDescription = null,
                        tint = c.muted,
                        modifier = Modifier.size(26.dp),
                    )
                }
                Spacer(Modifier.size(CdsSpace.md))
                Column(Modifier.weight(1f)) {
                    Text(
                        text = "未登录",
                        color = c.ink,
                        fontSize = CdsType.titleLg,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "登录教务与一卡通后显示学号信息",
                        color = c.inkSecondary,
                        fontSize = CdsType.bodySm,
                    )
                }
                CdsPill(text = "未登录", color = c.muted)
            }
        }

        Spacer(Modifier.height(CdsSpace.lg))
        CdsCard(modifier = Modifier.fillMaxWidth(), padding = androidx.compose.foundation.layout.PaddingValues(vertical = CdsSpace.xs)) {
            MineRow(Icons.Outlined.Lock, "账号与会话", "教务 / 统一认证登录态")
            MineRow(Icons.Outlined.Settings, "设置", "提醒、主题、缓存")
            MineRow(Icons.Outlined.Info, "关于", "火大校园 v0.1.0")
            MineRow(Icons.Outlined.Info, "免责声明", "学生自制，与学校官方无关")
        }
        Spacer(Modifier.height(CdsSpace.xl))
        Text(
            text = "数据只保存在本机，不接入广告或第三方统计。",
            color = c.muted,
            fontSize = CdsType.bodySm,
            modifier = Modifier.padding(horizontal = CdsSpace.xs),
        )
        Spacer(Modifier.height(CdsSpace.xxl))
    }
}

@Composable
private fun MineRow(icon: ImageVector, title: String, subtitle: String) {
    val c = cdsColors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = CdsLayout.cardPadding, vertical = CdsSpace.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = title, tint = c.inkSecondary, modifier = Modifier.size(20.dp))
        Spacer(Modifier.size(CdsSpace.md))
        Column(Modifier.weight(1f)) {
            Text(text = title, color = c.ink, fontSize = CdsType.body, fontWeight = FontWeight.Medium)
            Text(text = subtitle, color = c.muted, fontSize = CdsType.caption)
        }
        Icon(
            imageVector = Icons.Outlined.ChevronRight,
            contentDescription = null,
            tint = c.muted,
            modifier = Modifier.size(18.dp),
        )
    }
}
