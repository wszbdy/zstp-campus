package com.zstp.campus.widget

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.glance.appwidget.updateAll
import com.zstp.campus.data.jw.SchedulePlanner
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.time.LocalDateTime
import java.time.ZoneId

/** Triggers widget refreshes from app/repository events without blocking the caller. */
object WidgetUpdater {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun requestUpdate(context: Context) {
        val app = context.applicationContext
        scope.launch {
            if (WidgetRefreshScheduler.hasAnyWidget(app)) {
                updateWidgets(app)
            }
            WidgetRefreshScheduler.scheduleNext(app)
        }
    }

    suspend fun refreshNow(context: Context) {
        val app = context.applicationContext
        updateWidgets(app)
        WidgetRefreshScheduler.scheduleNext(app)
    }

    suspend fun updateWidgets(context: Context) {
        val app = context.applicationContext
        runCatching { NextClassWidget().updateAll(app) }
        runCatching { TodayTimelineWidget().updateAll(app) }
    }
}

/** Schedules one AlarmManager wake-up for the next class start/end or midnight. */
object WidgetRefreshScheduler {
    const val ACTION_REFRESH = "com.zstp.campus.action.REFRESH_WIDGETS"
    private const val REQUEST_CODE = 7301

    fun hasAnyWidget(context: Context): Boolean {
        val manager = AppWidgetManager.getInstance(context) ?: return false
        val nextClassIds = manager.getAppWidgetIds(ComponentName(context, NextClassWidgetReceiver::class.java))
        val timelineIds = manager.getAppWidgetIds(ComponentName(context, TodayTimelineWidgetReceiver::class.java))
        return nextClassIds.isNotEmpty() || timelineIds.isNotEmpty()
    }

    fun scheduleNext(context: Context, now: LocalDateTime = LocalDateTime.now()) {
        val app = context.applicationContext
        if (!hasAnyWidget(app)) {
            cancel(app)
            return
        }
        val manager = app.getSystemService(AlarmManager::class.java) ?: return
        val snapshot = WidgetScheduleLoader.loadSnapshot(app, now.toLocalDate())
        val next = SchedulePlanner.nextBoundary(snapshot, now)
        val triggerAt = next.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        val pendingIntent = PendingIntent.getBroadcast(
            app,
            REQUEST_CODE,
            Intent(app, WidgetRefreshReceiver::class.java).setAction(ACTION_REFRESH),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val canExact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || manager.canScheduleExactAlarms()
        if (canExact) {
            runCatching {
                manager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pendingIntent)
            }.onFailure {
                runCatching { manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pendingIntent) }
            }
        } else {
            runCatching { manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pendingIntent) }
        }
    }

    fun cancel(context: Context) {
        val app = context.applicationContext
        val manager = app.getSystemService(AlarmManager::class.java) ?: return
        val pendingIntent = PendingIntent.getBroadcast(
            app,
            REQUEST_CODE,
            Intent(app, WidgetRefreshReceiver::class.java).setAction(ACTION_REFRESH),
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE,
        ) ?: return
        manager.cancel(pendingIntent)
        pendingIntent.cancel()
    }
}

/** App-internal alarm broadcast (explicit PendingIntent). */
class WidgetRefreshReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != WidgetRefreshScheduler.ACTION_REFRESH) return
        refreshWidgetsAsync(context, goAsync())
    }
}

/** Boot / time / date / timezone / app-update broadcasts; all are protected system broadcasts. */
class WidgetSystemReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        when (intent?.action) {
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            Intent.ACTION_DATE_CHANGED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            -> refreshWidgetsAsync(context, goAsync())
        }
    }
}

private fun refreshWidgetsAsync(context: Context, pending: BroadcastReceiver.PendingResult) {
    val app = context.applicationContext
    CoroutineScope(Dispatchers.IO).launch {
        try {
            if (WidgetRefreshScheduler.hasAnyWidget(app)) {
                WidgetUpdater.refreshNow(app)
            } else {
                WidgetRefreshScheduler.cancel(app)
            }
        } finally {
            pending.finish()
        }
    }
}
