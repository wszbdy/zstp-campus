package com.zstp.campus.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zstp.campus.ui.common.cdsTap
import com.zstp.campus.ui.theme.cds.CdsCard
import com.zstp.campus.ui.theme.cds.CdsLayout
import com.zstp.campus.ui.theme.cds.CdsPill
import com.zstp.campus.ui.theme.cds.CdsRadius
import com.zstp.campus.ui.theme.cds.CdsSectionTitle
import com.zstp.campus.ui.theme.cds.CdsSpace
import com.zstp.campus.ui.theme.cds.CdsType
import com.zstp.campus.ui.theme.cds.cdsColors
import java.time.LocalDate

@Composable
fun TodayScreen() {
    val c = cdsColors
    val today = remember { LocalDate.now() }
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = CdsLayout.gutter),
    ) {
        Spacer(Modifier.height(CdsSpace.lg))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = dateTitle(today),
                    color = c.inkSecondary,
                    fontSize = CdsType.bodySm,
                )
                Spacer(Modifier.height(CdsSpace.xs))
                Text(
                    text = "今日课程",
                    color = c.ink,
                    fontSize = CdsType.display,
                    fontWeight = FontWeight.Bold,
                )
            }
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(CdsRadius.pill))
                    .background(c.s2)
                    .cdsTap(onTap = {})
                    .padding(0.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text("+", color = c.brand, fontSize = 24.sp, fontWeight = FontWeight.Medium)
            }
        }

        Spacer(Modifier.height(CdsSpace.xl))
        CdsSectionTitle(text = "接下来", trailing = "导入课表")
        Spacer(Modifier.height(CdsSpace.sm))
        CdsCard(modifier = Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "尚未导入课表",
                    color = c.ink,
                    fontSize = CdsType.titleLg,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                )
                CdsPill(text = "待导入", color = c.warning)
            }
            Spacer(Modifier.height(CdsSpace.sm))
            Text(
                text = "导入正方教务课表后，这里会显示正在上的课、下一节提醒和今日时间线。",
                color = c.inkSecondary,
                fontSize = CdsType.body,
                lineHeight = 20.sp,
            )
            Spacer(Modifier.height(CdsSpace.lg))
            Row(horizontalArrangement = Arrangement.spacedBy(CdsSpace.sm)) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(CdsRadius.pill))
                        .background(c.brand)
                        .cdsTap(onTap = {})
                        .padding(horizontal = CdsSpace.lg, vertical = CdsSpace.sm),
                ) {
                    Text(
                        text = "导入课表",
                        color = c.onBrand,
                        fontSize = CdsType.label,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(CdsRadius.pill))
                        .background(c.s1)
                        .cdsTap(onTap = {})
                        .padding(horizontal = CdsSpace.lg, vertical = CdsSpace.sm),
                ) {
                    Text(
                        text = "手动添加",
                        color = c.inkSecondary,
                        fontSize = CdsType.label,
                    )
                }
            }
        }

        Spacer(Modifier.height(CdsSpace.xl))
        CdsSectionTitle(text = "今日时间线")
        Spacer(Modifier.height(CdsSpace.sm))
        CdsCard(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = "今天没有课程记录",
                color = c.inkSecondary,
                fontSize = CdsType.body,
            )
            Spacer(Modifier.height(CdsSpace.xs))
            Text(
                text = "课表导入后自动按当前日期生成。",
                color = c.muted,
                fontSize = CdsType.bodySm,
            )
        }
        Spacer(Modifier.height(CdsSpace.xxl))
    }
}
