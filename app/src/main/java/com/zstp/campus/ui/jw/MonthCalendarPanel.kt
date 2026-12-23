package com.zstp.campus.ui.jw

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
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
import java.time.LocalDate
import java.time.YearMonth

/**
 * Compact month calendar that expands below the timetable week header.
 * Picking a date maps it to the teaching week via the semester start date.
 */
@Composable
fun MonthCalendarPanel(
    startDate: LocalDate,
    today: LocalDate,
    maxWeek: Int,
    onPick: (LocalDate) -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = cdsColors
    var month by remember { mutableStateOf(YearMonth.from(today)) }
    val firstOfMonth = remember(month) { month.atDay(1) }
    val leading = remember(firstOfMonth) { firstOfMonth.dayOfWeek.value - 1 } // Monday = 0
    val daysInMonth = remember(month) { month.lengthOfMonth() }
    val rows = remember(leading, daysInMonth) { (leading + daysInMonth + 6) / 7 }

    CdsCard(
        modifier = modifier.fillMaxWidth(),
        padding = PaddingValues(CdsSpace.md),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            MonthNavButton(label = "‹", onClick = { month = month.minusMonths(1) })
            Spacer(Modifier.weight(1f))
            Text(
                text = "${month.year}年${month.monthValue}月",
                color = c.ink,
                fontSize = CdsType.body,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.weight(1f))
            MonthNavButton(label = "›", onClick = { month = month.plusMonths(1) })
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
        for (row in 0 until rows) {
            Row(Modifier.fillMaxWidth()) {
                for (col in 0..6) {
                    val dayNumber = row * 7 + col - leading + 1
                    if (dayNumber in 1..daysInMonth) {
                        val date = month.atDay(dayNumber)
                        val isToday = date == today
                        val week = currentTeachingWeek(date, startDate).coerceIn(1, maxWeek)
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(36.dp)
                                .padding(2.dp)
                                .clip(RoundedCornerShape(CdsRadius.sm))
                                .background(if (isToday) c.brand else Color.Transparent)
                                .cdsTap(onTap = { onPick(date) }),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = dayNumber.toString(),
                                color = if (isToday) c.onBrand else c.ink,
                                fontSize = 13.sp,
                                fontWeight = if (isToday) FontWeight.Bold else FontWeight.Normal,
                            )
                        }
                    } else {
                        Spacer(
                            Modifier
                                .weight(1f)
                                .height(36.dp),
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(CdsSpace.xs))
        Text(
            text = "点击日期跳到对应周的课表（第 1–$maxWeek 周）",
            color = c.muted,
            fontSize = CdsType.caption,
        )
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
