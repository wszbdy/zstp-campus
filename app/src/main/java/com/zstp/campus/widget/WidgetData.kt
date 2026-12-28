package com.zstp.campus.widget

import android.content.Context
import com.zstp.campus.data.jw.JwStore
import com.zstp.campus.data.jw.NextClassState
import com.zstp.campus.data.jw.SchedulePlanner
import com.zstp.campus.data.jw.ScheduleSnapshot
import com.zstp.campus.data.jw.SemesterCalendar
import com.zstp.campus.data.jw.TodayTimelineState
import com.zstp.campus.data.jw.academicTermOf
import com.zstp.campus.data.jw.parsePeriodTimes
import com.zstp.campus.data.jw.parseSemesterCalendar
import com.zstp.campus.data.jw.parseStartDateFromSchedule
import com.zstp.campus.data.jw.parseTimetable
import com.zstp.campus.data.jw.periodTimes
import java.time.LocalDate
import java.time.LocalDateTime

/** Reads the current term's local timetable cache for widgets. Never touches network or credentials. */
internal object WidgetScheduleLoader {
    fun loadSnapshot(context: Context, today: LocalDate = LocalDate.now()): ScheduleSnapshot? =
        runCatching {
            val store = JwStore(context)
            val term = academicTermOf(today)
            val cached = store.loadScheduleRaw(term) ?: return@runCatching null
            val slots = parseTimetable(cached.raw)
            if (slots.isEmpty()) return@runCatching null
            val times = cached.periodRaw?.let(::parsePeriodTimes)?.takeIf { it.isNotEmpty() } ?: periodTimes
            val originalCalendar = cached.calendarRaw?.let(::parseSemesterCalendar)
            val fallbackStart = parseStartDateFromSchedule(cached.raw)
            val calendar = when {
                originalCalendar?.startDate != null -> originalCalendar
                fallbackStart != null -> SemesterCalendar(fallbackStart, originalCalendar?.totalWeeks)
                else -> originalCalendar
            }
            ScheduleSnapshot(
                slots = slots,
                times = times,
                calendar = calendar,
                fallbackWeek = store.lastSelectedWeek ?: 1,
            )
        }.getOrNull()

    fun nextClassState(context: Context, now: LocalDateTime = LocalDateTime.now()): NextClassState =
        SchedulePlanner.nextClassState(loadSnapshot(context, now.toLocalDate()), now)

    fun todayTimelineState(context: Context, now: LocalDateTime = LocalDateTime.now()): TodayTimelineState =
        SchedulePlanner.todayTimelineState(loadSnapshot(context, now.toLocalDate()), now)
}
