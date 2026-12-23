package com.zstp.campus.ui.jw

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zstp.campus.data.jw.CourseSlot
import com.zstp.campus.ui.theme.cds.CdsRadius
import com.zstp.campus.ui.theme.cds.cdsColors

private val paletteLight = listOf(
    Color(0xFFF9E3DC) to Color(0xFF8A3B1F),
    Color(0xFFFBE3EE) to Color(0xFF8A2E52),
    Color(0xFFE8E2FA) to Color(0xFF4A3A8F),
    Color(0xFFDDEFE3) to Color(0xFF1F5D3A),
    Color(0xFFD9ECF7) to Color(0xFF1F4E73),
    Color(0xFFF6EBCB) to Color(0xFF6E5314),
    Color(0xFFF1E2FB) to Color(0xFF6B2D8E),
)

private val paletteDark = listOf(
    Color(0xFF3B2A24) to Color(0xFFF2D5C8),
    Color(0xFF3B2430) to Color(0xFFF5D3E2),
    Color(0xFF2C2844) to Color(0xFFDCD4FF),
    Color(0xFF1F3328) to Color(0xFFC9EBD5),
    Color(0xFF1E2F3A) to Color(0xFFCBE4F5),
    Color(0xFF39301B) to Color(0xFFF2E2B0),
    Color(0xFF31243A) to Color(0xFFE9D0F5),
)

private fun colorFor(slot: CourseSlot, dark: Boolean): Pair<Color, Color> {
    val palette = if (dark) paletteDark else paletteLight
    val index = ((slot.name.hashCode() % palette.size) + palette.size) % palette.size
    return palette[index]
}

/**
 * Week timetable grid: period numbers on the left, 7 day columns, courses placed by
 * weekday/period and faded when they are not active in [week].
 */
@Composable
fun ScheduleGrid(slots: List<CourseSlot>, week: Int, modifier: Modifier = Modifier) {
    val c = cdsColors
    val maxPeriod = (slots.maxOfOrNull { it.endPeriod } ?: 0).coerceIn(8, 14)
    val cellHeight = 58.dp
    val timeWidth = 22.dp

    Row(modifier) {
        Column(Modifier.width(timeWidth)) {
            repeat(maxPeriod) { index ->
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(cellHeight),
                    contentAlignment = Alignment.TopCenter,
                ) {
                    Text(
                        text = "${index + 1}",
                        color = c.muted,
                        fontSize = 10.sp,
                    )
                }
            }
        }
        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .height(cellHeight * maxPeriod),
        ) {
            val colWidth = maxWidth / 7
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .drawBehind {
                        val cw = size.width / 7f
                        for (i in 1..6) {
                            drawLine(
                                color = c.hairline,
                                start = Offset(cw * i, 0f),
                                end = Offset(cw * i, size.height),
                                strokeWidth = 1f,
                            )
                        }
                        val rh = cellHeight.toPx()
                        for (r in 1 until maxPeriod) {
                            drawLine(
                                color = c.hairline.copy(alpha = 0.45f),
                                start = Offset(0f, rh * r),
                                end = Offset(size.width, rh * r),
                                strokeWidth = 1f,
                            )
                        }
                    },
            )
            slots.filter { it.weekday in 1..7 }.forEach { slot ->
                val active = slot.weeks.isEmpty() || week in slot.weeks
                val (bg, ink) = colorFor(slot, c.isDark)
                val span = (slot.endPeriod - slot.startPeriod + 1).coerceAtLeast(1)
                Box(
                    modifier = Modifier
                        .offset(
                            x = colWidth * (slot.weekday - 1) + 1.dp,
                            y = cellHeight * (slot.startPeriod - 1) + 1.dp,
                        )
                        .width(colWidth - 2.dp)
                        .height(cellHeight * span - 2.dp)
                        .graphicsLayer { alpha = if (active) 1f else 0.2f }
                        .clip(RoundedCornerShape(CdsRadius.courseCell))
                        .background(bg)
                        .padding(horizontal = 3.dp, vertical = 3.dp),
                ) {
                    Column {
                        Text(
                            text = slot.name,
                            color = ink,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            lineHeight = 12.sp,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (slot.location.isNotBlank()) {
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = slot.location,
                                color = ink.copy(alpha = 0.78f),
                                fontSize = 8.sp,
                                lineHeight = 10.sp,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }
}
