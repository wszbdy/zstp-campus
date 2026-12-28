package com.zstp.campus.widget

import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceModifier
import androidx.glance.background
import androidx.glance.appwidget.cornerRadius
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import com.zstp.campus.data.jw.PlannedCourse
import com.zstp.campus.data.jw.SemesterPhase
import com.zstp.campus.data.jw.WidgetCourseStatus

/** Shared semester-level block used by both widgets (课上完了 / 下学期见). */
@Composable
internal fun SemesterBlock(
    phase: SemesterPhase,
    modifier: GlanceModifier = GlanceModifier,
    radius: Dp = 24.dp,
) {
    val finished = phase == SemesterPhase.FINISHED
    val palette = if (finished) WidgetColors.semesterFinished else WidgetColors.semesterVacation
    val label = if (finished) "本学期" else "假期中"
    val big = if (finished) "课上完了" else "下学期\n见"
    val bottom = if (finished) "考试安排请看\n教务系统" else "导入新课表后\n自动恢复"

    Column(
        modifier = modifier
            .background(palette.bg)
            .cornerRadius(radius)
            .padding(18.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = GlanceModifier
                    .size(7.dp)
                    .background(palette.dot)
                    .cornerRadius(4.dp),
            ) { }
            Spacer(modifier = GlanceModifier.width(6.dp))
            Text(
                text = label,
                style = TextStyle(color = palette.label, fontSize = 12.sp, fontWeight = FontWeight.Bold),
                maxLines = 1,
            )
        }
        Spacer(modifier = GlanceModifier.height(18.dp))
        Text(
            text = big,
            style = TextStyle(color = palette.primary, fontSize = 26.sp, fontWeight = FontWeight.Bold),
            maxLines = 2,
        )
        Spacer(modifier = GlanceModifier.defaultWeight())
        Text(
            text = bottom,
            style = TextStyle(color = palette.bottom, fontSize = 12.sp, fontWeight = FontWeight.Normal),
            maxLines = 2,
        )
    }
}

/** One course row in the Today timeline widget. */
@Composable
internal fun TimelineCourseCard(course: PlannedCourse) {
    val palette = if (course.status == WidgetCourseStatus.ONGOING) {
        WidgetColors.courseOngoing
    } else {
        WidgetColors.coursePalettes[course.colorIndex.coerceIn(0, WidgetColors.coursePalettes.lastIndex)]
    }
    val location = course.slot.location.trim()
    val suffix = when (course.status) {
        WidgetCourseStatus.ONGOING -> "上课中"
        WidgetCourseStatus.NEXT -> "下一节"
        WidgetCourseStatus.LATER -> null
    }
    val subtitle = listOfNotNull(location.takeIf { it.isNotEmpty() }, suffix).joinToString(" · ")

    Row(
        modifier = GlanceModifier
            .fillMaxWidth()
            .background(palette.bg)
            .cornerRadius(18.dp)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = GlanceModifier.width(42.dp)) {
            Text(
                text = course.startText,
                style = TextStyle(color = palette.primary, fontSize = 14.sp, fontWeight = FontWeight.Bold),
                maxLines = 1,
            )
            Text(
                text = course.endText,
                style = TextStyle(color = palette.sub, fontSize = 12.sp, fontWeight = FontWeight.Normal),
                maxLines = 1,
            )
        }
        Box(
            modifier = GlanceModifier
                .width(4.dp)
                .height(38.dp)
                .background(palette.bar)
                .cornerRadius(2.dp),
        ) { }
        Spacer(modifier = GlanceModifier.width(12.dp))
        Column(modifier = GlanceModifier.defaultWeight()) {
            Text(
                text = course.slot.name,
                style = TextStyle(color = palette.primary, fontSize = 16.sp, fontWeight = FontWeight.Bold),
                maxLines = 1,
            )
            Text(
                text = subtitle,
                style = TextStyle(color = palette.sub, fontSize = 12.sp, fontWeight = FontWeight.Normal),
                maxLines = 1,
            )
        }
    }
}
