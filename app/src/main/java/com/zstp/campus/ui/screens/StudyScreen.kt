package com.zstp.campus.ui.screens

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.EventNote
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.EmojiEvents
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zstp.campus.ui.common.CdsRoute
import com.zstp.campus.ui.jw.CetScreen
import com.zstp.campus.ui.jw.ExamsScreen
import com.zstp.campus.ui.jw.GradesScreen
import com.zstp.campus.ui.jw.JwViewModel
import com.zstp.campus.ui.theme.cds.CdsCard
import com.zstp.campus.ui.theme.cds.CdsLayout
import com.zstp.campus.ui.theme.cds.CdsRadius
import com.zstp.campus.ui.theme.cds.CdsSpace
import com.zstp.campus.ui.theme.cds.CdsType
import com.zstp.campus.ui.theme.cds.cdsColors

private const val ROUTE_GRADES = "grades"
private const val ROUTE_EXAMS = "exams"
private const val ROUTE_CET = "cet"

@Composable
fun StudyScreen(vm: JwViewModel) {
    // Kept above the tab content so the overlay can cover the whole content area.
    var route by remember { mutableStateOf<String?>(null) }
    BackHandler(enabled = route != null) { route = null }

    if (route != null) {
        CdsRoute(key = route) {
            when (route) {
                ROUTE_GRADES -> GradesScreen(vm) { route = null }
                ROUTE_EXAMS -> ExamsScreen(vm) { route = null }
                ROUTE_CET -> CetScreen { route = null }
            }
        }
        return
    }

    val c = cdsColors
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = CdsLayout.gutter),
    ) {
        Spacer(Modifier.height(CdsSpace.lg))
        Text(
            text = "学习",
            color = c.ink,
            fontSize = CdsType.display,
            fontWeight = FontWeight.Bold,
        )
        Spacer(Modifier.height(CdsSpace.xs))
        Text(
            text = "成绩、考试与四六级",
            color = c.inkSecondary,
            fontSize = CdsType.bodySm,
        )

        Spacer(Modifier.height(CdsSpace.xl))
        StudyEntry(
            icon = Icons.Outlined.EmojiEvents,
            tint = c.brand,
            title = "成绩绩点",
            subtitle = "学期成绩 · 加权均分 · 绩点",
            onClick = { route = ROUTE_GRADES },
        )
        Spacer(Modifier.height(CdsSpace.md))
        StudyEntry(
            icon = Icons.AutoMirrored.Outlined.EventNote,
            tint = c.success,
            title = "考试安排",
            subtitle = "考试时间 · 地点 · 座位",
            onClick = { route = ROUTE_EXAMS },
        )
        Spacer(Modifier.height(CdsSpace.md))
        StudyEntry(
            icon = Icons.Outlined.Translate,
            tint = c.accent,
            title = "四六级",
            subtitle = "中国教育考试网官方查询",
            onClick = { route = ROUTE_CET },
        )

        Spacer(Modifier.height(CdsSpace.xl))
        Text(
            text = "成绩与考试走正方教务同一登录态；四六级走官方网页查询，只保存准考证号。",
            color = c.muted,
            fontSize = CdsType.bodySm,
            lineHeight = 18.sp,
        )
        Spacer(Modifier.height(CdsSpace.xxl))
    }
}

@Composable
private fun StudyEntry(
    icon: ImageVector,
    tint: Color,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    val c = cdsColors
    CdsCard(
        modifier = Modifier.fillMaxWidth(),
        padding = androidx.compose.foundation.layout.PaddingValues(CdsSpace.lg),
        onClick = onClick,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(CdsRadius.lg))
                    .background(tint.copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, contentDescription = title, tint = tint, modifier = Modifier.size(22.dp))
            }
            Spacer(Modifier.size(CdsSpace.md))
            Column(Modifier.weight(1f)) {
                Text(
                    text = title,
                    color = c.ink,
                    fontSize = CdsType.title,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    color = c.inkSecondary,
                    fontSize = CdsType.bodySm,
                )
            }
            Icon(
                imageVector = Icons.Outlined.ChevronRight,
                contentDescription = null,
                tint = c.muted,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}
