package com.zstp.campus.widget

import android.appwidget.AppWidgetManager
import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.LocalContext
import androidx.glance.action.Action
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import com.zstp.campus.data.jw.NextClassState
import com.zstp.campus.data.jw.SchedulePlanner
import java.time.LocalDateTime

/** 2x2 "下一节" widget: shows the ongoing class, next class today, or the next day with classes. */
class NextClassWidget : GlanceAppWidget() {
    override val sizeMode: SizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val snapshot = WidgetScheduleLoader.loadSnapshot(context)
        val state = SchedulePlanner.nextClassState(snapshot, LocalDateTime.now())
        provideContent { NextClassWidgetContent(state) }
    }
}

class NextClassWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = NextClassWidget()

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        WidgetUpdater.requestUpdate(context)
    }

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        super.onUpdate(context, appWidgetManager, appWidgetIds)
        WidgetRefreshScheduler.scheduleNext(context)
    }

    override fun onDisabled(context: Context) {
        super.onDisabled(context)
        WidgetRefreshScheduler.scheduleNext(context)
    }
}

@Composable
internal fun NextClassWidgetContent(state: NextClassState) {
    val context = LocalContext.current
    val open = actionStartActivity(openTodayIntent(context))
    when (state) {
        NextClassState.NoSchedule -> NextClassCard(
            colors = WidgetColors.aFuture,
            label = "下一节",
            time = "--:--",
            location = "",
            course = "暂无课表",
            open = open,
        )

        is NextClassState.Semester -> SemesterCard(state, open)

        is NextClassState.Class -> {
            val info = state.info
            val colors = when {
                info.ongoing -> WidgetColors.aOngoing
                info.label == "下一节" -> WidgetColors.aNext
                else -> WidgetColors.aFuture
            }
            NextClassCard(
                colors = colors,
                label = info.label,
                time = info.timeText,
                location = info.location,
                course = info.courseName,
                open = open,
            )
        }
    }
}

@Composable
private fun NextClassCard(
    colors: WidgetAColors,
    label: String,
    time: String,
    location: String,
    course: String,
    open: Action,
) {
    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(colors.cardBg)
            .cornerRadius(28.dp)
            .clickable(open)
            .padding(16.dp),
    ) {
        Box(
            modifier = GlanceModifier
                .background(colors.pillBg)
                .cornerRadius(12.dp)
                .padding(horizontal = 10.dp, vertical = 4.dp),
        ) {
            Text(
                text = label,
                style = TextStyle(
                    color = colors.pillText,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                ),
                maxLines = 1,
            )
        }
        Spacer(modifier = GlanceModifier.height(12.dp))
        Text(
            text = time,
            style = TextStyle(
                color = colors.primary,
                fontSize = 36.sp,
                fontWeight = FontWeight.Medium,
            ),
            maxLines = 1,
        )
        Spacer(modifier = GlanceModifier.defaultWeight())
        Text(
            text = location,
            style = TextStyle(
                color = colors.primary,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
            ),
            maxLines = 1,
        )
        Text(
            text = course,
            style = TextStyle(
                color = colors.primary,
                fontSize = 12.sp,
                fontWeight = FontWeight.Normal,
            ),
            maxLines = 1,
        )
    }
}

@Composable
private fun SemesterCard(state: NextClassState.Semester, open: Action) {
    SemesterBlock(
        phase = state.phase,
        modifier = GlanceModifier
            .fillMaxSize()
            .clickable(open),
        radius = 24.dp,
    )
}
