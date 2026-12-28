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
import androidx.glance.appwidget.lazy.LazyColumn
import androidx.glance.appwidget.lazy.itemsIndexed
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.ColumnScope
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import com.zstp.campus.data.jw.SchedulePlanner
import com.zstp.campus.data.jw.SemesterPhase
import com.zstp.campus.data.jw.TodayTimelineState
import java.time.LocalDate
import java.time.LocalDateTime

/** 4x3 "今日时间线" widget: remaining classes today, or the next day with classes. */
class TodayTimelineWidget : GlanceAppWidget() {
    override val sizeMode: SizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val snapshot = WidgetScheduleLoader.loadSnapshot(context)
        val state = SchedulePlanner.todayTimelineState(snapshot, LocalDateTime.now())
        provideContent { TodayTimelineWidgetContent(state) }
    }
}

class TodayTimelineWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = TodayTimelineWidget()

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
internal fun TodayTimelineWidgetContent(state: TodayTimelineState) {
    val context = LocalContext.current
    val open = actionStartActivity(openTodayIntent(context))
    when (state) {
        TodayTimelineState.NoSchedule -> {
            TimelineShell(
                open = open,
                title = SchedulePlanner.weekdayName(LocalDate.now()),
                subtitle = "暂无课表",
            ) {
                Box(
                    modifier = GlanceModifier
                        .fillMaxWidth()
                        .defaultWeight()
                        .padding(10.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "打开 App 导入课表",
                        style = TextStyle(
                            color = WidgetColors.shell.mutedText,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Normal,
                        ),
                        maxLines = 1,
                    )
                }
            }
        }

        is TodayTimelineState.Semester -> {
            val subtitle = when {
                state.phase == SemesterPhase.FINISHED -> state.week?.let { "第 $it 周" } ?: "本学期"
                else -> "假期中"
            }
            TimelineShell(
                open = open,
                title = SchedulePlanner.weekdayName(LocalDate.now()),
                subtitle = subtitle,
            ) {
                Box(
                    modifier = GlanceModifier
                        .fillMaxWidth()
                        .defaultWeight()
                        .padding(10.dp),
                ) {
                    SemesterBlock(
                        phase = state.phase,
                        modifier = GlanceModifier.fillMaxSize(),
                        radius = 18.dp,
                    )
                }
            }
        }

        is TodayTimelineState.Day -> {
            TimelineShell(
                open = open,
                title = state.weekdayTitle,
                subtitle = state.subtitle,
            ) {
                if (state.courses.size > 3) {
                    // More than three classes: scrollable list inside the widget.
                    LazyColumn(
                        modifier = GlanceModifier
                            .fillMaxWidth()
                            .defaultWeight()
                            .padding(horizontal = 10.dp),
                    ) {
                        itemsIndexed(state.courses) { index, course ->
                            Box(
                                modifier = GlanceModifier
                                    .fillMaxWidth()
                                    .clickable(open)
                                    .padding(
                                        top = if (index == 0) 10.dp else 0.dp,
                                        bottom = 6.dp,
                                    ),
                            ) {
                                TimelineCourseCard(course)
                            }
                        }
                    }
                } else {
                    Column(
                        modifier = GlanceModifier
                            .fillMaxWidth()
                            .defaultWeight()
                            .padding(start = 10.dp, top = 10.dp, end = 10.dp, bottom = 10.dp),
                    ) {
                        state.courses.forEachIndexed { index, course ->
                            if (index > 0) Spacer(modifier = GlanceModifier.height(6.dp))
                            TimelineCourseCard(course)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TimelineShell(
    open: Action,
    title: String,
    subtitle: String,
    body: @Composable ColumnScope.() -> Unit,
) {
    val shell = WidgetColors.shell
    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(shell.cardBg)
            .cornerRadius(26.dp)
            .clickable(open),
    ) {
        Row(
            modifier = GlanceModifier
                .fillMaxWidth()
                .background(shell.headerBg)
                .padding(horizontal = 20.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = title,
                style = TextStyle(
                    color = shell.headerText,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold,
                ),
                maxLines = 1,
            )
            Spacer(modifier = GlanceModifier.defaultWeight())
            Text(
                text = subtitle,
                style = TextStyle(
                    color = shell.headerSub,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Normal,
                ),
                maxLines = 1,
            )
        }
        body()
    }
}
