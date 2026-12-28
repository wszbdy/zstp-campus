package com.zstp.campus.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zstp.campus.data.jw.CourseSlot
import com.zstp.campus.data.jw.CourseTimeState
import com.zstp.campus.data.jw.PeriodTime
import com.zstp.campus.data.jw.SchedulePlanner
import com.zstp.campus.data.jw.ScheduleSnapshot
import com.zstp.campus.data.jw.courseProgress
import com.zstp.campus.data.jw.courseTimeRange
import com.zstp.campus.data.jw.courseTimeState
import com.zstp.campus.data.jw.formatClock
import com.zstp.campus.data.jw.formatDurationMinutes
import com.zstp.campus.data.jw.minutesUntil
import com.zstp.campus.data.jw.ongoingCourse
import com.zstp.campus.data.jw.periodTimes
import com.zstp.campus.data.jw.upcomingCourse
import com.zstp.campus.ui.common.cdsTap
import com.zstp.campus.ui.jw.JwPrimaryPill
import com.zstp.campus.ui.jw.JwViewModel
import com.zstp.campus.ui.jw.ScheduleUiState
import com.zstp.campus.ui.theme.cds.CdsCard
import com.zstp.campus.ui.theme.cds.CdsLayout
import com.zstp.campus.ui.theme.cds.CdsPill
import com.zstp.campus.ui.theme.cds.CdsRadius
import com.zstp.campus.ui.theme.cds.CdsSpace
import com.zstp.campus.ui.theme.cds.CdsType
import com.zstp.campus.ui.theme.cds.cdsColors
import kotlinx.coroutines.delay
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import kotlin.math.roundToInt

@Composable
fun TodayScreen(vm: JwViewModel) {
    val c = cdsColors
    var today by remember { mutableStateOf(LocalDate.now()) }
    val state = vm.todayScheduleState
    val todaySlots = remember(state, vm.todayWeek, today) {
        if (state is ScheduleUiState.Success) {
            SchedulePlanner.slotsForDay(state.slots, today.dayOfWeek.value, vm.todayWeek)
        } else {
            emptyList()
        }
    }

    // Refresh the clock every 20 seconds so "ended / ongoing / next" stays current.
    var now by remember { mutableStateOf(LocalTime.now()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = LocalTime.now()
            val latestDate = LocalDate.now()
            if (latestDate != today) today = latestDate
            delay(20_000L)
        }
    }

    val semesterOver = remember(state, today, now) {
        val success = state as? ScheduleUiState.Success
        if (success == null) {
            false
        } else {
            SchedulePlanner.isSemesterOver(
                ScheduleSnapshot(
                    slots = success.slots,
                    times = success.periodTimes.ifEmpty { periodTimes },
                    calendar = success.calendar,
                    fallbackWeek = vm.todayWeek,
                ),
                LocalDateTime.of(today, now),
            )
        }
    }

    val times: Map<Int, PeriodTime> =
        (state as? ScheduleUiState.Success)?.periodTimes?.takeIf { it.isNotEmpty() } ?: periodTimes
    val current = ongoingCourse(todaySlots, now, times)
    val next = upcomingCourse(todaySlots, now, times)
    val hero = current ?: next
    val timeSpan = todaySlots.mapNotNull { courseTimeRange(it, times) }.let { ranges ->
        if (ranges.isEmpty()) null else ranges.minOf { it.first } to ranges.maxOf { it.second }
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
            if (state is ScheduleUiState.Success && !semesterOver) {
                val notCurrent = vm.todayCurrentWeek != null && vm.todayWeek != vm.todayCurrentWeek
                val label = when {
                    notCurrent -> "非本周 · 第 ${vm.todayWeek} 周"
                    vm.todayCurrentWeek != null -> "本周 · 第 ${vm.todayWeek} 周"
                    else -> "第 ${vm.todayWeek} 周"
                }
                CdsPill(text = label, color = if (notCurrent) c.warning else c.brand)
            }
            Spacer(Modifier.size(CdsSpace.sm))
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(CdsRadius.pill))
                    .background(c.s2)
                    .cdsTap(onTap = { vm.importSchedule() }),
                contentAlignment = Alignment.Center,
            ) {
                Text("+", color = c.brand, fontSize = 22.sp, fontWeight = FontWeight.Medium)
            }
        }

        when (state) {
            is ScheduleUiState.Success -> {
                if (semesterOver) {
                    Spacer(Modifier.height(CdsSpace.sm))
                    CdsCard(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = "本学期所有课程已结束，尽情享受假期吧",
                            color = c.ink,
                            fontSize = CdsType.titleLg,
                            fontWeight = FontWeight.SemiBold,
                            lineHeight = 24.sp,
                        )
                    }
                } else {
                    Spacer(Modifier.height(CdsSpace.sm))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "${todaySlots.size} 节课",
                            color = c.inkSecondary,
                            fontSize = CdsType.bodySm,
                            modifier = Modifier.weight(1f),
                        )
                        if (timeSpan != null) {
                            Text(
                                text = "${formatClock(timeSpan.first)} - ${formatClock(timeSpan.second)}",
                                color = c.inkSecondary,
                                fontSize = CdsType.bodySm,
                            )
                        }
                    }
                    Spacer(Modifier.height(CdsSpace.lg))

                    when {
                        todaySlots.isEmpty() -> {
                            CdsCard(modifier = Modifier.fillMaxWidth()) {
                                Text(
                                    text = "今天没有课程",
                                    color = c.ink,
                                    fontSize = CdsType.titleLg,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Spacer(Modifier.height(CdsSpace.xs))
                                Text(
                                    text = "按课表第 ${vm.todayWeek} 周显示，可在「课表」页左右滑动切换周次。",
                                    color = c.muted,
                                    fontSize = CdsType.bodySm,
                                )
                            }
                        }

                        hero != null -> {
                            val heroState = if (hero == current) CourseTimeState.ONGOING else CourseTimeState.UPCOMING
                            HeroCourseCard(hero, heroState, now, times)
                        }

                        else -> {
                            CdsCard(modifier = Modifier.fillMaxWidth()) {
                                Text(
                                    text = "今日课程已结束",
                                    color = c.ink,
                                    fontSize = CdsType.titleLg,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Spacer(Modifier.height(CdsSpace.xs))
                                Text(
                                    text = "今天 ${todaySlots.size} 节课都上完了，早点休息。",
                                    color = c.muted,
                                    fontSize = CdsType.bodySm,
                                )
                            }
                        }
                    }

                    if (todaySlots.isNotEmpty()) {
                        Spacer(Modifier.height(CdsSpace.xl))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                Modifier
                                    .weight(1f)
                                    .height(1.dp)
                                    .background(c.hairline),
                            )
                            Text(
                                text = "现在",
                                color = c.ink,
                                fontSize = CdsType.bodySm,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = CdsSpace.md),
                            )
                            Box(
                                Modifier
                                    .weight(1f)
                                    .height(1.dp)
                                    .background(c.hairline),
                            )
                        }
                        Spacer(Modifier.height(CdsSpace.md))
                        Column(verticalArrangement = Arrangement.spacedBy(CdsSpace.sm)) {
                            todaySlots.forEach { slot ->
                                val slotState = courseTimeState(slot, now, times)
                                TodayCourseRow(
                                    slot = slot,
                                    state = slotState,
                                    isNext = next != null && slot == next && slotState == CourseTimeState.UPCOMING,
                                    times = times,
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(CdsSpace.sm))
                    Text(
                        text = "课程状态按当前时间自动判断（每 20 秒刷新）；课表数据来自正方教务本地缓存。",
                        color = c.muted,
                        fontSize = CdsType.caption,
                    )
                }
            }
            ScheduleUiState.Empty -> ImportCard(
                title = "尚未导入课表",
                message = "导入正方教务课表后，这里会按当前时间显示正在上的课、下一节提醒和今日时间线。",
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
private fun HeroCourseCard(
    slot: CourseSlot,
    state: CourseTimeState,
    now: LocalTime,
    times: Map<Int, PeriodTime>,
) {
    val c = cdsColors
    val range = courseTimeRange(slot, times)
    val ongoing = state == CourseTimeState.ONGOING
    val statusText = if (ongoing) "正在上课" else "即将开始"
    val countdown = if (range == null) {
        null
    } else if (ongoing) {
        "还剩 ${formatDurationMinutes(minutesUntil(range.second, now))} 下课"
    } else {
        "还有 ${formatDurationMinutes(minutesUntil(range.first, now))} 上课"
    }
    val progress = if (ongoing) courseProgress(slot, now, times) else null
    val shape = RoundedCornerShape(CdsRadius.composer)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Brush.verticalGradient(listOf(c.brand, c.brand.copy(alpha = 0.86f))))
            .padding(CdsSpace.xl),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(RoundedCornerShape(CdsRadius.pill))
                    .background(Color.White.copy(alpha = 0.9f)),
            )
            Spacer(Modifier.size(CdsSpace.sm))
            Text(
                text = statusText,
                color = Color.White,
                fontSize = CdsType.body,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f),
            )
            if (countdown != null) {
                Text(
                    text = countdown,
                    color = Color.White.copy(alpha = 0.9f),
                    fontSize = CdsType.bodySm,
                )
            }
        }
        Spacer(Modifier.height(CdsSpace.lg))
        Text(
            text = slot.name,
            color = Color.White,
            fontSize = 24.sp,
            fontWeight = FontWeight.Bold,
            lineHeight = 30.sp,
        )
        Spacer(Modifier.height(CdsSpace.md))
        Row(verticalAlignment = Alignment.CenterVertically) {
            val timeLabel = range?.let { "${formatClock(it.first)}-${formatClock(it.second)}" }
                ?: "第${slot.startPeriod}-${slot.endPeriod}节"
            Text(
                text = timeLabel,
                color = Color.White.copy(alpha = 0.92f),
                fontSize = CdsType.body,
            )
            Spacer(Modifier.size(CdsSpace.sm))
            Text(
                text = "第${slot.startPeriod}-${slot.endPeriod}节",
                color = Color.White,
                fontSize = CdsType.caption,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier
                    .clip(RoundedCornerShape(CdsRadius.pill))
                    .background(Color.White.copy(alpha = 0.18f))
                    .padding(horizontal = CdsSpace.sm, vertical = 3.dp),
            )
        }
        val sub = listOf(slot.location, slot.teacher).filter { it.isNotBlank() }.joinToString(" · ")
        if (sub.isNotBlank()) {
            Spacer(Modifier.height(CdsSpace.sm))
            Text(
                text = sub,
                color = Color.White.copy(alpha = 0.88f),
                fontSize = CdsType.bodySm,
            )
        }
        if (progress != null) {
            Spacer(Modifier.height(CdsSpace.lg))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(5.dp)
                        .clip(RoundedCornerShape(CdsRadius.pill))
                        .background(Color.White.copy(alpha = 0.28f)),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(progress)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(CdsRadius.pill))
                            .background(Color.White),
                    )
                }
                Spacer(Modifier.size(CdsSpace.sm))
                Text(
                    text = "${(progress * 100).roundToInt()}%",
                    color = Color.White,
                    fontSize = CdsType.caption,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}

@Composable
private fun TodayCourseRow(
    slot: CourseSlot,
    state: CourseTimeState?,
    isNext: Boolean,
    times: Map<Int, PeriodTime>,
) {
    val c = cdsColors
    val range = courseTimeRange(slot, times)
    val ended = state == CourseTimeState.ENDED
    val ongoing = state == CourseTimeState.ONGOING
    val nameColor = when {
        ended -> c.muted
        ongoing -> c.brand
        else -> c.ink
    }

    Row(verticalAlignment = Alignment.Top) {
        Column(
            modifier = Modifier.width(48.dp),
            horizontalAlignment = Alignment.Start,
        ) {
            Text(
                text = range?.let { formatClock(it.first) } ?: "${slot.startPeriod}节",
                color = if (ended) c.muted else c.ink,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
            )
            if (range != null) {
                Text(
                    text = formatClock(range.second),
                    color = c.muted,
                    fontSize = 11.sp,
                )
            }
        }
        Spacer(Modifier.size(CdsSpace.sm))
        CdsCard(
            modifier = Modifier
                .weight(1f)
                .graphicsLayer { alpha = if (ended) 0.55f else 1f },
            padding = androidx.compose.foundation.layout.PaddingValues(
                horizontal = CdsSpace.lg,
                vertical = CdsSpace.md,
            ),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        text = slot.name,
                        color = nameColor,
                        fontSize = CdsType.title,
                        fontWeight = FontWeight.SemiBold,
                        lineHeight = 19.sp,
                    )
                    Spacer(Modifier.height(3.dp))
                    val sub = listOf(slot.location, slot.teacher).filter { it.isNotBlank() }.joinToString(" · ")
                    if (sub.isNotBlank()) {
                        Text(
                            text = sub,
                            color = c.inkSecondary,
                            fontSize = CdsType.bodySm,
                        )
                    }
                    if (slot.weekText.isNotBlank()) {
                        Spacer(Modifier.height(3.dp))
                        Text(
                            text = slot.weekText,
                            color = c.muted,
                            fontSize = CdsType.caption,
                        )
                    }
                }
                val label = when {
                    ended -> "已结束" to c.muted
                    ongoing -> "进行中" to c.brand
                    isNext -> "下一节" to c.success
                    else -> null
                }
                if (label != null) {
                    Spacer(Modifier.size(CdsSpace.sm))
                    CdsPill(text = label.first, color = label.second)
                }
            }
        }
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
