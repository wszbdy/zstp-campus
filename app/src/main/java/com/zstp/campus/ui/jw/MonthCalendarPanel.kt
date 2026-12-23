package com.zstp.campus.ui.jw

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zstp.campus.data.jw.currentTeachingWeek
import com.zstp.campus.ui.common.cdsTap
import com.zstp.campus.ui.theme.cds.CdsCard
import com.zstp.campus.ui.theme.cds.CdsRadius
import com.zstp.campus.ui.theme.cds.CdsSpace
import com.zstp.campus.ui.theme.cds.CdsType
import com.zstp.campus.ui.theme.cds.cdsColors
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.YearMonth

private const val CELL_HEIGHT_DP = 36
private const val CAL_ROWS = 6

/**
 * Compact month calendar that expands below the timetable week header.
 * Months are swipeable left/right (HorizontalPager); tapping an in-range date
 * maps it to the teaching week via the semester start date.
 */
@Composable
fun MonthCalendarPanel(
    startDate: LocalDate,
    today: LocalDate,
    maxWeek: Int,
    selectedWeek: Int,
    onPick: (LocalDate) -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = cdsColors
    val months = remember(startDate) {
        val base = YearMonth.from(startDate)
        (0 until 24).map { base.plusMonths(it.toLong()) }
    }
    val initialIndex = remember(months, today) {
        val target = YearMonth.from(today)
        months.indexOf(target)
            .let { if (it >= 0) it else (today.year - startDate.year) * 12 + today.monthValue - startDate.monthValue }
            .coerceIn(0, months.lastIndex)
    }
    val pagerState = rememberPagerState(initialPage = initialIndex, pageCount = { months.size })
    val scope = rememberCoroutineScope()
    val currentMonth = months[pagerState.currentPage.coerceIn(0, months.lastIndex)]
    var notice by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(pagerState.currentPage) {
        notice = null
    }

    CdsCard(
        modifier = modifier.fillMaxWidth(),
        padding = PaddingValues(CdsSpace.md),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            MonthNavButton(label = "‹") {
                scope.launch {
                    if (pagerState.currentPage > 0) pagerState.animateScrollToPage(pagerState.currentPage - 1)
                }
            }
            Spacer(Modifier.weight(1f))
            Text(
                text = "${currentMonth.year}年${currentMonth.monthValue}月",
                color = c.ink,
                fontSize = CdsType.body,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.weight(1f))
            MonthNavButton(label = "›") {
                scope.launch {
                    if (pagerState.currentPage < months.lastIndex) {
                        pagerState.animateScrollToPage(pagerState.currentPage + 1)
                    }
                }
            }
        }
        Spacer(Modifier.height(CdsSpace.sm))
        Row(Modifier.fillMaxWidth()) {
            listOf("一", "二", "三", "四", "五", "六", "日").forEach { label ->
                Text(
                    text = label,
                    color = c.muted,
                    fontSize = CdsType.caption,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f),
                )
            }
        }
        Spacer(Modifier.height(CdsSpace.xs))
        HorizontalPager(
            state = pagerState,
            modifier = Modifier
                .fillMaxWidth()
                .height(CELL_HEIGHT_DP.dp * CAL_ROWS),
            beyondViewportPageCount = 1,
        ) { page ->
            MonthGrid(
                month = months[page],
                startDate = startDate,
                today = today,
                maxWeek = maxWeek,
                selectedWeek = selectedWeek,
                onPick = onPick,
                onOutOfRange = { notice = "该日期不在第 1–$maxWeek 周内" },
            )
        }
        Spacer(Modifier.height(CdsSpace.xs))
        Text(
            text = "左右滑动切换月份 · 浅色行是当前第 $selectedWeek 周 · 点其他日期跳周",
            color = c.muted,
            fontSize = CdsType.caption,
        )
        val message = notice
        if (message != null) {
            Spacer(Modifier.height(CdsSpace.xs))
            Text(
                text = message,
                color = c.warning,
                fontSize = CdsType.caption,
                fontWeight = FontWeight.Medium,
            )
        }
    }
}

@Composable
private fun MonthGrid(
    month: YearMonth,
    startDate: LocalDate,
    today: LocalDate,
    maxWeek: Int,
    selectedWeek: Int,
    onPick: (LocalDate) -> Unit,
    onOutOfRange: () -> Unit,
) {
    val c = cdsColors
    val firstOfMonth = remember(month) { month.atDay(1) }
    val leading = remember(firstOfMonth) { firstOfMonth.dayOfWeek.value - 1 } // Monday = 0
    val daysInMonth = remember(month) { month.lengthOfMonth() }

    Column(Modifier.fillMaxWidth()) {
        for (row in 0 until CAL_ROWS) {
            Row(Modifier.fillMaxWidth()) {
                for (col in 0..6) {
                    val dayNumber = row * 7 + col - leading + 1
                    if (dayNumber in 1..daysInMonth) {
                        val date = month.atDay(dayNumber)
                        val isToday = date == today
                        val rawWeek = currentTeachingWeek(date, startDate)
                        val inRange = rawWeek in 1..maxWeek
                        val inSelectedWeek = inRange && rawWeek == selectedWeek && !isToday
                        // Use clickable (not cdsTap): reliable inside the nested HorizontalPager.
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(CELL_HEIGHT_DP.dp)
                                .padding(2.dp)
                                .clip(RoundedCornerShape(CdsRadius.sm))
                                .background(
                                    when {
                                        isToday -> c.brand
                                        inSelectedWeek -> c.brand.copy(alpha = 0.12f)
                                        else -> Color.Transparent
                                    },
                                )
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null,
                                ) {
                                    if (inRange) onPick(date) else onOutOfRange()
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = dayNumber.toString(),
                                color = when {
                                    isToday -> c.onBrand
                                    !inRange -> c.muted.copy(alpha = 0.45f)
                                    inSelectedWeek -> c.brand
                                    else -> c.ink
                                },
                                fontSize = 13.sp,
                                fontWeight = if (isToday || inSelectedWeek) FontWeight.Bold else FontWeight.Normal,
                            )
                        }
                    } else {
                        Spacer(
                            Modifier
                                .weight(1f)
                                .height(CELL_HEIGHT_DP.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MonthNavButton(label: String, onClick: () -> Unit) {
    val c = cdsColors
    Box(
        modifier = Modifier
            .size(30.dp)
            .clip(RoundedCornerShape(CdsRadius.pill))
            .background(c.s1)
            .cdsTap(onTap = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(text = label, color = c.brand, fontSize = 18.sp, fontWeight = FontWeight.Bold)
    }
}
