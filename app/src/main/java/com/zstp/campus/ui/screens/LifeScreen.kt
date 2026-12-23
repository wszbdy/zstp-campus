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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zstp.campus.ui.common.cdsTap
import com.zstp.campus.ui.theme.cds.CdsCard
import com.zstp.campus.ui.theme.cds.CdsLayout
import com.zstp.campus.ui.theme.cds.CdsPill
import com.zstp.campus.ui.theme.cds.CdsRadius
import com.zstp.campus.ui.theme.cds.CdsSpace
import com.zstp.campus.ui.theme.cds.CdsType
import com.zstp.campus.ui.theme.cds.cdsColors

@Composable
fun LifeScreen() {
    val c = cdsColors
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
        CdsCard(modifier = Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "宿舍电费",
                    color = c.inkSecondary,
                    fontSize = CdsType.body,
                    modifier = Modifier.weight(1f),
                )
                CdsPill(text = "未登录", color = c.warning)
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
                text = "登录学校统一认证后可查看剩余电量、历史趋势与低余额提醒。",
                color = c.inkSecondary,
                fontSize = CdsType.bodySm,
                lineHeight = 18.sp,
            )
            Spacer(Modifier.height(CdsSpace.lg))
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(CdsRadius.pill))
                    .background(c.brand)
                    .cdsTap(onTap = {})
                    .padding(horizontal = CdsSpace.lg, vertical = CdsSpace.sm),
            ) {
                Text(
                    text = "去登录",
                    color = c.onBrand,
                    fontSize = CdsType.label,
                    fontWeight = FontWeight.SemiBold,
                )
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
}
