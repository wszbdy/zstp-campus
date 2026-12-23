package com.zstp.campus.ui.power

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zstp.campus.data.power.PowerHistorySummary
import com.zstp.campus.data.power.PowerPoint
import com.zstp.campus.data.power.formatKwhShort
import com.zstp.campus.ui.theme.cds.CdsCard
import com.zstp.campus.ui.theme.cds.CdsPill
import com.zstp.campus.ui.theme.cds.CdsSpace
import com.zstp.campus.ui.theme.cds.CdsType
import com.zstp.campus.ui.theme.cds.cdsColors
import java.util.Locale

@Composable
fun PowerTrendCard(
    history: List<PowerPoint>,
    summary: PowerHistorySummary,
    modifier: Modifier = Modifier,
) {
    val c = cdsColors
    CdsCard(modifier = modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            androidx.compose.material3.Text(
                text = "用电趋势",
                color = c.inkSecondary,
                fontSize = CdsType.bodySm,
                modifier = Modifier.weight(1f),
            )
            summary.daysLeft?.let { days ->
                CdsPill(text = "预计可用 ${formatDays(days)} 天", color = c.brand)
            }
        }
        Spacer(Modifier.height(CdsSpace.sm))
        if (history.size >= 2) {
            val points = remember(history) { history.sortedBy { it.epochDay } }
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(96.dp),
            ) {
                val pad = 6.dp.toPx()
                val minK = points.minOf { it.kwh }
                val maxK = points.maxOf { it.kwh }
                val span = (maxK - minK).takeIf { it > 0.01 } ?: 1.0
                val stepX = (size.width - 2 * pad) / (points.size - 1).coerceAtLeast(1)
                val pts = points.mapIndexed { index, p ->
                    val x = pad + stepX * index
                    val y = pad + (1f - ((p.kwh - minK) / span).toFloat()) * (size.height - 2 * pad)
                    Offset(x, y)
                }
                drawLine(
                    color = c.hairline,
                    start = Offset(0f, size.height - pad),
                    end = Offset(size.width, size.height - pad),
                    strokeWidth = 1f,
                )
                val path = Path().apply {
                    moveTo(pts.first().x, pts.first().y)
                    for (i in 1 until pts.size) lineTo(pts[i].x, pts[i].y)
                }
                drawPath(
                    path = path,
                    color = c.brand,
                    style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
                )
                pts.forEach { drawCircle(color = c.brand, radius = 2.5.dp.toPx(), center = it) }
            }
            Spacer(Modifier.height(CdsSpace.xs))
            Row(verticalAlignment = Alignment.CenterVertically) {
                androidx.compose.material3.Text(
                    text = "已记录 ${summary.recordedDays} 天",
                    color = c.muted,
                    fontSize = CdsType.caption,
                )
                Spacer(Modifier.weight(1f))
                summary.averageDaily?.let { avg ->
                    androidx.compose.material3.Text(
                        text = "日均 ${formatKwhShort(avg)} 度",
                        color = c.muted,
                        fontSize = CdsType.caption,
                        fontWeight = FontWeight.Medium,
                    )
                }
            }
        } else {
            androidx.compose.material3.Text(
                text = "每天查询一次电费后开始累积记录；满 2 天后显示趋势曲线、日均用电和预计可用天数。",
                color = c.muted,
                fontSize = CdsType.bodySm,
                lineHeight = 18.sp,
            )
        }
    }
}

private fun formatDays(days: Double): String =
    if (days >= 10) String.format(Locale.US, "%.0f", days) else String.format(Locale.US, "%.1f", days)
