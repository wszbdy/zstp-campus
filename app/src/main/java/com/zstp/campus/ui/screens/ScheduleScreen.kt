package com.zstp.campus.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zstp.campus.ui.common.cdsTap
import com.zstp.campus.ui.jw.JwPrimaryPill
import com.zstp.campus.ui.jw.JwViewModel
import com.zstp.campus.ui.jw.ScheduleGrid
import com.zstp.campus.ui.jw.ScheduleUiState
import com.zstp.campus.ui.theme.cds.CdsCard
import com.zstp.campus.ui.theme.cds.CdsLayout
import com.zstp.campus.ui.theme.cds.CdsPill
import com.zstp.campus.ui.theme.cds.CdsRadius
import com.zstp.campus.ui.theme.cds.CdsSpace
import com.zstp.campus.ui.theme.cds.CdsType
import com.zstp.campus.ui.theme.cds.cdsColors
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters

private val weekLabels = listOf("一", "二", "三", "四", "五", "六", "日")

@Composable
fun ScheduleScreen(vm: JwViewModel) {
    val c = cdsColors
    val today = remember { LocalDate.now() }
    val monday = remember(today) {
        today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
    }
    val days = remember(monday) { (0..6).map { monday.plusDays(it.toLong()) } }
    val monthAbbr = listOf(
        "JAN", "FEB", "MAR", "APR", "MAY", "JUN",
        "JUL", "AUG", "SEP", "OCT", "NOV", "DEC",
    )[today.monthValue - 1]
    val state = vm.scheduleState

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = CdsLayout.gutter),
    ) {
        Spacer(Modifier.height(CdsSpace.lg))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "课表",
                color = c.ink,
                fontSize = CdsType.display,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f),
            )
            when (state) {
                is ScheduleUiState.Success -> {
                    val notCurrent = vm.currentWeek != null && vm.week != vm.currentWeek
                    val label = when {
                        notCurrent -> "非本周 · 第 ${vm.week} 周"
                        vm.currentWeek != null -> "本周 · 第 ${vm.week} 周"
                        else -> "第 ${vm.week} 周"
                    }
                    CdsPill(text = label, color = if (notCurrent) c.warning else c.brand)
                }
                ScheduleUiState.Loading -> CdsPill(text = "导入中", color = c.warning)
                else -> CdsPill(text = "未导入", color = c.warning)
            }
        }
        Spacer(Modifier.height(CdsSpace.xs))
        Text(
            text = when (state) {
                is ScheduleUiState.Success -> "${state.term.label} · ${state.slots.size} 条课程"
                else -> "整学期课表 · 正方教务"
            },
            color = c.inkSecondary,
            fontSize = CdsType.bodySm,
        )

        Spacer(Modifier.height(CdsSpace.lg))
        CdsCard(
            modifier = Modifier.fillMaxWidth(),
            padding = androidx.compose.foundation.layout.PaddingValues(
                horizontal = CdsSpace.md,
                vertical = CdsSpace.lg,
            ),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                // Leftmost month block, matching the week header rhythm.
                Column(
                    modifier = Modifier.size(width = 44.dp, height = 44.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Text(
                        text = today.monthValue.toString(),
                        color = c.ink,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = monthAbbr,
                        color = c.muted,
                        fontSize = CdsType.caption,
                    )
                }
                days.forEachIndexed { index, day ->
                    val isToday = day == today
                    Column(
                        modifier = Modifier.weight(1f),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            text = if (isToday) "今" else weekLabels[index],
                            color = if (isToday) c.brand else c.inkSecondary,
                            fontSize = CdsType.caption,
                            fontWeight = if (isToday) FontWeight.Bold else FontWeight.Normal,
                        )
                        Spacer(Modifier.height(CdsSpace.xs))
                        Box(
                            modifier = Modifier
                                .size(24.dp)
                                .clip(RoundedCornerShape(CdsRadius.pill))
                                .background(if (isToday) c.brand else c.s0),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = day.dayOfMonth.toString(),
                                color = if (isToday) c.onBrand else c.inkSecondary,
                                fontSize = CdsType.caption,
                                fontWeight = if (isToday) FontWeight.Bold else FontWeight.Normal,
                            )
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(CdsSpace.lg))
        when (state) {
            ScheduleUiState.Empty -> CdsCard(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "尚未导入课表",
                    color = c.ink,
                    fontSize = CdsType.titleLg,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(Modifier.height(CdsSpace.sm))
                Text(
                    text = "从正方教务一次导入全学期课程，之后按周查看，不再重复请求教务。",
                    color = c.inkSecondary,
                    fontSize = CdsType.body,
                    lineHeight = 20.sp,
                )
                Spacer(Modifier.height(CdsSpace.lg))
                JwPrimaryPill(text = "导入教务课表", onClick = { vm.importSchedule() })
            }

            ScheduleUiState.Loading -> CdsCard(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "正在从正方教务导入全学期课表…",
                    color = c.inkSecondary,
                    fontSize = CdsType.body,
                )
            }

            ScheduleUiState.NeedsLogin -> CdsCard(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "登录状态已失效",
                    color = c.ink,
                    fontSize = CdsType.titleLg,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(Modifier.height(CdsSpace.sm))
                Text(
                    text = "重新登录教务后重新导入课表。",
                    color = c.inkSecondary,
                    fontSize = CdsType.body,
                )
                Spacer(Modifier.height(CdsSpace.lg))
                JwPrimaryPill(text = "登录教务", onClick = { vm.openLogin { vm.importSchedule() } })
            }

            is ScheduleUiState.Error -> CdsCard(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "导入失败",
                    color = c.ink,
                    fontSize = CdsType.titleLg,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(Modifier.height(CdsSpace.sm))
                Text(
                    text = state.message,
                    color = c.inkSecondary,
                    fontSize = CdsType.body,
                )
                Spacer(Modifier.height(CdsSpace.lg))
                JwPrimaryPill(text = "重试", onClick = { vm.importSchedule() })
            }

            is ScheduleUiState.Success -> {
                val maxWeek = remember(state.slots) {
                    state.slots.flatMap { it.weeks }.maxOrNull() ?: 16
                }.coerceAtLeast(1)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    WeekStepButton(label = "−", enabled = vm.week > 1) { vm.selectWeek(vm.week - 1) }
                    Spacer(Modifier.size(CdsSpace.sm))
                    Text(
                        text = "第 ${vm.week}/$maxWeek 周",
                        color = c.ink,
                        fontSize = CdsType.body,
                        fontWeight = FontWeight.Medium,
                    )
                    Spacer(Modifier.size(CdsSpace.sm))
                    WeekStepButton(label = "+", enabled = vm.week < maxWeek) { vm.selectWeek(vm.week + 1) }
                    if (vm.currentWeek != null && vm.week != vm.currentWeek) {
                        Spacer(Modifier.size(CdsSpace.sm))
                        Text(
                            text = "回到本周",
                            color = c.brand,
                            fontSize = CdsType.bodySm,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier
                                .clip(RoundedCornerShape(CdsRadius.pill))
                                .cdsTap(onTap = { vm.selectWeek(vm.currentWeek ?: 1) })
                                .padding(horizontal = CdsSpace.sm, vertical = CdsSpace.xs),
                        )
                    }
                    Spacer(Modifier.weight(1f))
                    Text(
                        text = "重新导入",
                        color = c.brand,
                        fontSize = CdsType.bodySm,
                        modifier = Modifier
                            .clip(RoundedCornerShape(CdsRadius.pill))
                            .cdsTap(onTap = { vm.importSchedule() })
                            .padding(horizontal = CdsSpace.sm, vertical = CdsSpace.xs),
                    )
                }
                Spacer(Modifier.height(CdsSpace.sm))
                if (state.slots.isEmpty()) {
                    CdsCard(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = "这个学期还没有课表数据",
                            color = c.inkSecondary,
                            fontSize = CdsType.body,
                        )
                    }
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .pointerInput(state.slots.size, maxWeek, vm.week) {
                                val threshold = 64.dp.toPx()
                                var total = 0f
                                detectHorizontalDragGestures(
                                    onDragStart = { total = 0f },
                                    onDragCancel = { total = 0f },
                                    onHorizontalDrag = { change, dragAmount ->
                                        total += dragAmount
                                        change.consume()
                                    },
                                    onDragEnd = {
                                        if (total <= -threshold) {
                                            vm.selectWeek((vm.week + 1).coerceAtMost(maxWeek))
                                        } else if (total >= threshold) {
                                            vm.selectWeek((vm.week - 1).coerceAtLeast(1))
                                        }
                                    },
                                )
                            },
                    ) {
                        AnimatedContent(
                            targetState = vm.week,
                            transitionSpec = {
                                if (targetState > initialState) {
                                    (slideInHorizontally { it / 2 } + fadeIn()) togetherWith
                                        (slideOutHorizontally { -it / 2 } + fadeOut())
                                } else {
                                    (slideInHorizontally { -it / 2 } + fadeIn()) togetherWith
                                        (slideOutHorizontally { it / 2 } + fadeOut())
                                }
                            },
                            label = "week-grid",
                        ) { week ->
                            ScheduleGrid(
                                slots = state.slots,
                                week = week,
                                times = state.periodTimes,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                    Spacer(Modifier.height(CdsSpace.sm))
                    val hint = if (vm.currentWeek != null && vm.week != vm.currentWeek) {
                        "当前查看第 ${vm.week} 周（非本周，本周为第 ${vm.currentWeek} 周）；左右滑动切换周次，只显示当周课程。"
                    } else {
                        "左右滑动切换上一周 / 下一周，只显示当周课程；切换周次只读本地缓存，不重复请求教务。"
                    }
                    Text(
                        text = hint,
                        color = if (vm.currentWeek != null && vm.week != vm.currentWeek) c.warning else c.muted,
                        fontSize = CdsType.caption,
                    )
                }
            }
        }
        Spacer(Modifier.height(CdsSpace.xxl))
    }
}

@Composable
private fun WeekStepButton(label: String, enabled: Boolean, onClick: () -> Unit) {
    val c = cdsColors
    Box(
        modifier = Modifier
            .size(30.dp)
            .clip(RoundedCornerShape(CdsRadius.pill))
            .background(if (enabled) c.s2 else c.s1)
            .cdsTap(enabled = enabled, onTap = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            color = if (enabled) c.brand else c.muted,
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold,
        )
    }
}
