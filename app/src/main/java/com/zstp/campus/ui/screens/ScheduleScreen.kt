package com.zstp.campus.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zstp.campus.data.jw.currentTeachingWeek
import kotlinx.coroutines.flow.distinctUntilChanged
import com.zstp.campus.ui.common.cdsTap
import com.zstp.campus.ui.jw.JwPrimaryPill
import com.zstp.campus.ui.jw.JwViewModel
import com.zstp.campus.ui.jw.MonthCalendarPanel
import com.zstp.campus.ui.jw.ScheduleGrid
import com.zstp.campus.ui.jw.ScheduleUiState
import com.zstp.campus.ui.jw.TermPickerPanel
import com.zstp.campus.ui.theme.cds.CdsCard
import com.zstp.campus.ui.theme.cds.CdsLayout
import com.zstp.campus.ui.theme.cds.CdsMotion
import com.zstp.campus.ui.theme.cds.CdsPill
import com.zstp.campus.ui.theme.cds.CdsRadius
import com.zstp.campus.ui.theme.cds.CdsSpace
import com.zstp.campus.ui.theme.cds.CdsType
import com.zstp.campus.ui.theme.cds.cdsColors
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAdjusters

private val weekLabels = listOf("一", "二", "三", "四", "五", "六", "日")
private val monthAbbrs = listOf(
    "JAN", "FEB", "MAR", "APR", "MAY", "JUN",
    "JUL", "AUG", "SEP", "OCT", "NOV", "DEC",
)
private val savedTimeFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("MM-dd HH:mm")

@Composable
fun ScheduleScreen(vm: JwViewModel) {
    val c = cdsColors
    val today = remember { LocalDate.now() }
    val state = vm.scheduleState
    val success = state as? ScheduleUiState.Success
    val isCurrentTerm = vm.selectedScheduleTerm == vm.currentTerm
    val calendarStart = success?.calendar?.startDate
    // Header dates follow the viewed week when the term's 校历 start date is known.
    val weekStart = remember(today, calendarStart, vm.scheduleWeek, success?.term) {
        calendarStart?.plusDays(((vm.scheduleWeek - 1) * 7).toLong())
    }
    val days = remember(weekStart) { weekStart?.let { ws -> (0..6).map { ws.plusDays(it.toLong()) } } ?: emptyList() }
    val monthAbbr = weekStart?.let { monthAbbrs[it.monthValue - 1] }
    var showCalendar by remember { mutableStateOf(false) }
    var showTermPicker by remember { mutableStateOf(false) }
    var pickedDate by remember { mutableStateOf<LocalDate?>(null) }
    val highlightDate = pickedDate?.takeIf { d -> days.any { it == d } }
        ?: today.takeIf { isCurrentTerm && days.any { it == today } }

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
            val pill = statusPill(state, isCurrentTerm, vm)
            CdsPill(text = pill.first, color = pill.second)
        }
        Spacer(Modifier.height(CdsSpace.xs))
        // Term subtitle doubles as the entry to the academic-year / semester picker.
        val subtitle = success?.let { "${it.term.label} · ${it.slots.size} 条课程" } ?: "整学期课表 · 正方教务"
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(CdsRadius.pill))
                .cdsTap(onTap = { showTermPicker = !showTermPicker })
                .padding(vertical = CdsSpace.xs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = subtitle,
                color = c.brand,
                fontSize = CdsType.bodySm,
                fontWeight = FontWeight.Medium,
            )
            Spacer(Modifier.size(CdsSpace.xs))
            Text(
                text = if (showTermPicker) "▴" else "▾",
                color = c.brand,
                fontSize = CdsType.caption,
            )
        }

        if (showTermPicker) {
            TermPickerPanel(
                currentTerm = vm.currentTerm,
                selectedTerm = vm.selectedScheduleTerm,
                savedTerms = vm.savedTerms,
                onSelect = { term ->
                    showTermPicker = false
                    pickedDate = null
                    vm.selectScheduleTerm(term)
                },
                modifier = Modifier.padding(top = CdsSpace.sm),
            )
        }

        Spacer(Modifier.height(CdsSpace.lg))
        weekHeaderCard(
            weekStart = weekStart,
            days = days,
            monthAbbr = monthAbbr,
            highlightDate = highlightDate,
            isCurrentTerm = isCurrentTerm,
            canOpenCalendar = calendarStart != null,
            onMonthClick = { showCalendar = !showCalendar },
        )

        // Expandable month calendar: drops out from below the week header.
        AnimatedVisibility(
            visible = showCalendar,
            enter = expandVertically(
                animationSpec = tween(CdsMotion.durSheet, easing = CdsMotion.EaseOut),
                expandFrom = Alignment.Top,
            ) + fadeIn(tween(CdsMotion.durBase, easing = CdsMotion.EaseOut)),
            exit = shrinkVertically(
                animationSpec = tween(CdsMotion.durBase, easing = CdsMotion.EaseInOut),
                shrinkTowards = Alignment.Top,
            ) + fadeOut(tween(CdsMotion.durBase * 3 / 4)),
        ) {
            val startDate = calendarStart
            if (startDate != null && success != null) {
                val maxWeekForCalendar = remember(success.slots) {
                    val fromSlots = success.slots.flatMap { it.weeks }.maxOrNull()
                    (fromSlots ?: success.calendar?.totalWeeks ?: 20).coerceAtLeast(1)
                }
                MonthCalendarPanel(
                    startDate = startDate,
                    today = today,
                    maxWeek = maxWeekForCalendar,
                    selectedWeek = vm.scheduleWeek,
                    onPick = { picked ->
                        val target = currentTeachingWeek(picked, startDate).coerceIn(1, maxWeekForCalendar)
                        pickedDate = picked
                        vm.selectScheduleWeek(target)
                        showCalendar = false
                    },
                    modifier = Modifier.padding(top = CdsSpace.sm),
                )
            } else {
                CdsCard(modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = CdsSpace.sm)) {
                    Text(
                        text = "该学期没有校历数据，无法按日期跳转周次。",
                        color = c.inkSecondary,
                        fontSize = CdsType.bodySm,
                    )
                }
            }
        }

        Spacer(Modifier.height(CdsSpace.lg))
        when (state) {
            ScheduleUiState.Empty -> CdsCard(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "尚未导入${vm.selectedScheduleTerm.label}课表",
                    color = c.ink,
                    fontSize = CdsType.titleLg,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(Modifier.height(CdsSpace.sm))
                Text(
                    text = "从正方教务一次导入该学期全部课程，之后按周查看，不再重复请求教务。",
                    color = c.inkSecondary,
                    fontSize = CdsType.body,
                    lineHeight = 20.sp,
                )
                Spacer(Modifier.height(CdsSpace.lg))
                JwPrimaryPill(text = "导入该学期课表", onClick = { vm.importSchedule(vm.selectedScheduleTerm) })
            }

            ScheduleUiState.Loading -> CdsCard(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "正在从正方教务导入${vm.selectedScheduleTerm.label}课表…",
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
                JwPrimaryPill(text = "登录教务", onClick = { vm.openLogin { vm.importSchedule(vm.selectedScheduleTerm) } })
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
                JwPrimaryPill(text = "重试", onClick = { vm.importSchedule(vm.selectedScheduleTerm) })
            }

            is ScheduleUiState.Success -> {
                val maxWeek = remember(state.slots, state.calendar) {
                    val fromSlots = state.slots.flatMap { it.weeks }.maxOrNull()
                    (fromSlots ?: state.calendar?.totalWeeks ?: 20).coerceAtLeast(1)
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    WeekStepButton(label = "−", enabled = vm.scheduleWeek > 1) { vm.selectScheduleWeek(vm.scheduleWeek - 1) }
                    Spacer(Modifier.size(CdsSpace.sm))
                    Text(
                        text = "第 ${vm.scheduleWeek}/$maxWeek 周",
                        color = c.ink,
                        fontSize = CdsType.body,
                        fontWeight = FontWeight.Medium,
                    )
                    Spacer(Modifier.size(CdsSpace.sm))
                    WeekStepButton(label = "+", enabled = vm.scheduleWeek < maxWeek) { vm.selectScheduleWeek(vm.scheduleWeek + 1) }
                    if (isCurrentTerm && vm.scheduleCurrentWeek != null && vm.scheduleWeek != vm.scheduleCurrentWeek) {
                        Spacer(Modifier.size(CdsSpace.sm))
                        Text(
                            text = "回到本周",
                            color = c.brand,
                            fontSize = CdsType.bodySm,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier
                                .clip(RoundedCornerShape(CdsRadius.pill))
                                .cdsTap(onTap = { vm.selectScheduleWeek(vm.scheduleCurrentWeek ?: 1) })
                                .padding(horizontal = CdsSpace.sm, vertical = CdsSpace.xs),
                        )
                    }
                    if (!isCurrentTerm) {
                        Spacer(Modifier.size(CdsSpace.sm))
                        Text(
                            text = "回到当前学期",
                            color = c.brand,
                            fontSize = CdsType.bodySm,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier
                                .clip(RoundedCornerShape(CdsRadius.pill))
                                .cdsTap(onTap = { vm.selectScheduleTerm(vm.currentTerm) })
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
                            .cdsTap(onTap = { vm.importSchedule(vm.selectedScheduleTerm) })
                            .padding(horizontal = CdsSpace.sm, vertical = CdsSpace.xs),
                    )
                }
                Spacer(Modifier.height(CdsSpace.sm))
                if (state.slots.isEmpty()) {
                    CdsCard(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = "${state.term.label} 暂无课表记录",
                            color = c.ink,
                            fontSize = CdsType.title,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Spacer(Modifier.height(CdsSpace.xs))
                        Text(
                            text = "可以切换其他学年 / 学期查看，或稍后重新导入。",
                            color = c.inkSecondary,
                            fontSize = CdsType.bodySm,
                        )
                    }
                } else {
                    val gridPeriods = (maxOf(10, state.slots.maxOfOrNull { it.endPeriod } ?: 10)).coerceAtMost(12)
                    val gridHeight = 58.dp * gridPeriods
                    key(state.term) {
                        val pagerState = rememberPagerState(
                            initialPage = (vm.scheduleWeek - 1).coerceIn(0, maxWeek - 1),
                            pageCount = { maxWeek },
                        )
                        LaunchedEffect(pagerState) {
                            snapshotFlow { pagerState.settledPage }
                                .distinctUntilChanged()
                                .collect { page -> vm.selectScheduleWeek(page + 1) }
                        }
                        LaunchedEffect(vm.scheduleWeek, maxWeek) {
                            val target = (vm.scheduleWeek - 1).coerceIn(0, maxWeek - 1)
                            if (pagerState.settledPage != target) {
                                pagerState.animateScrollToPage(target)
                            }
                        }
                        HorizontalPager(
                            state = pagerState,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(gridHeight),
                            beyondViewportPageCount = 1,
                        ) { page ->
                            ScheduleGrid(
                                slots = state.slots,
                                week = page + 1,
                                times = state.periodTimes,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(gridHeight),
                            )
                        }
                    }
                    Spacer(Modifier.height(CdsSpace.sm))
                    val hint: String
                    val hintColor: Color
                    val notCurrentWeek = isCurrentTerm && vm.scheduleCurrentWeek != null && vm.scheduleWeek != vm.scheduleCurrentWeek
                    if (!isCurrentTerm) {
                        val cachedHint = if (state.fromCache) {
                            "往期课表（已保存于 ${savedTimeFormatter.format(Instant.ofEpochMilli(state.fetchedAt).atZone(ZoneId.systemDefault()))}）· 左右滑动切换周次，离线可查。"
                        } else {
                            "往期课表 · 左右滑动切换周次，离线可查。"
                        }
                        hint = cachedHint
                        hintColor = c.muted
                    } else if (notCurrentWeek) {
                        hint = "当前查看第 ${vm.scheduleWeek} 周（非本周，本周为第 ${vm.scheduleCurrentWeek} 周）；左右滑动切换周次，只显示当周课程。"
                        hintColor = c.warning
                    } else {
                        hint = "左右滑动切换上一周 / 下一周，只显示当周课程；切换周次只读本地缓存，不重复请求教务。"
                        hintColor = c.muted
                    }
                    Text(text = hint, color = hintColor, fontSize = CdsType.caption)
                }
            }
        }
        Spacer(Modifier.height(CdsSpace.xxl))
    }
}

@Composable
private fun statusPill(state: ScheduleUiState, isCurrentTerm: Boolean, vm: JwViewModel): Pair<String, Color> {
    val c = cdsColors
    return when (state) {
        ScheduleUiState.Loading -> "导入中" to c.warning
        is ScheduleUiState.Success -> when {
            !isCurrentTerm -> "往期 · 第 ${vm.scheduleWeek} 周" to c.muted
            vm.scheduleCurrentWeek != null && vm.scheduleWeek != vm.scheduleCurrentWeek ->
                "非本周 · 第 ${vm.scheduleWeek} 周" to c.warning
            vm.scheduleCurrentWeek != null -> "本周 · 第 ${vm.scheduleWeek} 周" to c.brand
            else -> "第 ${vm.scheduleWeek} 周" to c.brand
        }
        else -> "未导入" to c.warning
    }
}

@Composable
private fun weekHeaderCard(
    weekStart: LocalDate?,
    days: List<LocalDate>,
    monthAbbr: String?,
    highlightDate: LocalDate?,
    isCurrentTerm: Boolean,
    canOpenCalendar: Boolean,
    onMonthClick: () -> Unit,
) {
    val c = cdsColors
    val today = remember { LocalDate.now() }
    CdsCard(
        modifier = Modifier.fillMaxWidth(),
        padding = androidx.compose.foundation.layout.PaddingValues(
            horizontal = CdsSpace.md,
            vertical = CdsSpace.lg,
        ),
    ) {
        if (weekStart != null && days.isNotEmpty() && monthAbbr != null) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(CdsRadius.lg))
                        .background(if (canOpenCalendar) c.brand.copy(alpha = 0.08f) else Color.Transparent)
                        .cdsTap(enabled = canOpenCalendar, onTap = onMonthClick)
                        .padding(vertical = 2.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Text(
                        text = weekStart.monthValue.toString(),
                        color = c.ink,
                        fontSize = 18.sp,
                        lineHeight = 20.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = monthAbbr,
                        color = c.muted,
                        fontSize = 10.sp,
                        lineHeight = 12.sp,
                    )
                }
                days.forEachIndexed { index, day ->
                    val isToday = isCurrentTerm && day == today
                    val isHighlight = highlightDate == day
                    Column(
                        modifier = Modifier.weight(1f),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            text = if (isToday) "今" else weekLabels[index],
                            color = if (isHighlight) c.brand else c.inkSecondary,
                            fontSize = CdsType.caption,
                            fontWeight = if (isHighlight) FontWeight.Bold else FontWeight.Normal,
                        )
                        Spacer(Modifier.height(CdsSpace.xs))
                        Box(
                            modifier = Modifier
                                .size(24.dp)
                                .clip(RoundedCornerShape(CdsRadius.pill))
                                .background(if (isHighlight) c.brand else c.s0),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = day.dayOfMonth.toString(),
                                color = if (isHighlight) c.onBrand else c.inkSecondary,
                                fontSize = CdsType.caption,
                                fontWeight = if (isHighlight) FontWeight.Bold else FontWeight.Normal,
                            )
                        }
                    }
                }
            }
        } else {
            Row(modifier = Modifier.fillMaxWidth()) {
                weekLabels.forEach { label ->
                    Text(
                        text = label,
                        color = c.inkSecondary,
                        fontSize = CdsType.caption,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            Spacer(Modifier.height(CdsSpace.xs))
            Text(
                text = "该学期没有校历数据，仅显示周次标题",
                color = c.muted,
                fontSize = CdsType.caption,
                modifier = Modifier.fillMaxWidth(),
                textAlign = TextAlign.Center,
            )
        }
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
