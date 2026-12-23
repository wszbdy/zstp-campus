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
import com.zstp.campus.data.jw.CourseSlot
import com.zstp.campus.ui.common.cdsTap
import com.zstp.campus.ui.jw.JwPrimaryPill
import com.zstp.campus.ui.jw.JwViewModel
import com.zstp.campus.ui.jw.ScheduleUiState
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
fun TodayScreen(vm: JwViewModel) {
    val c = cdsColors
    val today = remember { LocalDate.now() }
    val state = vm.scheduleState
    val todaySlots = remember(state, vm.week, today) {
        if (state is ScheduleUiState.Success) {
            state.slots
                .filter { it.weekday == today.dayOfWeek.value && (it.weeks.isEmpty() || vm.week in it.weeks) }
                .sortedBy { it.startPeriod }
        } else {
            emptyList()
        }
    }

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
                    .cdsTap(onTap = { vm.importSchedule() }),
                contentAlignment = Alignment.Center,
            ) {
                Text("+", color = c.brand, fontSize = 24.sp, fontWeight = FontWeight.Medium)
            }
        }

        Spacer(Modifier.height(CdsSpace.xl))
        CdsSectionTitle(
            text = "接下来",
            trailing = if (state is ScheduleUiState.Success) "第 ${vm.week} 周" else "导入课表",
            onTrailingClick = if (state is ScheduleUiState.Success) null else ({ vm.importSchedule() }),
        )
        Spacer(Modifier.height(CdsSpace.sm))

        when (state) {
            is ScheduleUiState.Success -> {
                CdsCard(modifier = Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "今日 ${todaySlots.size} 节课",
                            color = c.ink,
                            fontSize = CdsType.titleLg,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f),
                        )
                        CdsPill(text = state.term.termLabel, color = c.brand)
                    }
                    Spacer(Modifier.height(CdsSpace.xs))
                    Text(
                        text = "按课表第 ${vm.week} 周显示，可在「课表」页切换周次。",
                        color = c.muted,
                        fontSize = CdsType.bodySm,
                    )
                }
                Spacer(Modifier.height(CdsSpace.sm))
                if (todaySlots.isEmpty()) {
                    CdsCard(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = "今天没有课程",
                            color = c.inkSecondary,
                            fontSize = CdsType.body,
                        )
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(CdsSpace.sm)) {
                        todaySlots.forEach { TodayCourseCard(it) }
                    }
                }
            }

            ScheduleUiState.Empty -> ImportCard(
                title = "尚未导入课表",
                message = "导入正方教务课表后，这里会显示今天要上的课、地点和节次。",
                button = "导入课表",
                onClick = { vm.importSchedule() },
            )

            ScheduleUiState.Loading -> CdsCard(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "正在从正方教务导入全学期课表…",
                    color = c.inkSecondary,
                    fontSize = CdsType.body,
                )
            }

            ScheduleUiState.NeedsLogin -> ImportCard(
                title = "登录状态已失效",
                message = "重新登录教务后重新导入课表。",
                button = "登录教务",
                onClick = { vm.openLogin { vm.importSchedule() } },
            )

            is ScheduleUiState.Error -> ImportCard(
                title = "导入失败",
                message = state.message,
                button = "重试",
                onClick = { vm.importSchedule() },
            )
        }

        Spacer(Modifier.height(CdsSpace.xxl))
    }
}

@Composable
private fun ImportCard(title: String, message: String, button: String, onClick: () -> Unit) {
    val c = cdsColors
    CdsCard(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = title,
            color = c.ink,
            fontSize = CdsType.titleLg,
            fontWeight = FontWeight.SemiBold,
        )
        Spacer(Modifier.height(CdsSpace.sm))
        Text(
            text = message,
            color = c.inkSecondary,
            fontSize = CdsType.body,
            lineHeight = 20.sp,
        )
        Spacer(Modifier.height(CdsSpace.lg))
        JwPrimaryPill(text = button, onClick = onClick)
    }
}

@Composable
private fun TodayCourseCard(slot: CourseSlot) {
    val c = cdsColors
    CdsCard(
        modifier = Modifier.fillMaxWidth(),
        padding = androidx.compose.foundation.layout.PaddingValues(
            horizontal = CdsSpace.lg,
            vertical = CdsSpace.md,
        ),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = slot.name,
                    color = c.ink,
                    fontSize = CdsType.title,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(Modifier.height(2.dp))
                val sub = listOf(slot.location, slot.teacher).filter { it.isNotBlank() }.joinToString(" · ")
                if (sub.isNotBlank()) {
                    Text(
                        text = sub,
                        color = c.inkSecondary,
                        fontSize = CdsType.bodySm,
                    )
                }
            }
            CdsPill(
                text = "第${slot.startPeriod}-${slot.endPeriod}节",
                color = c.brand,
            )
        }
    }
}
