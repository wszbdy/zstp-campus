package com.zstp.campus.data.jw

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters

enum class SemesterPhase { NORMAL, FINISHED, VACATION }

enum class WidgetCourseStatus { ONGOING, NEXT, LATER }

data class PlannedCourse(
    val slot: CourseSlot,
    val startText: String,
    val endText: String,
    val status: WidgetCourseStatus,
    val colorIndex: Int,
)

data class NextClassUi(
    val label: String,
    val timeText: String,
    val location: String,
    val courseName: String,
    val ongoing: Boolean,
)

sealed interface NextClassState {
    data class Class(val info: NextClassUi) : NextClassState
    data class Semester(val phase: SemesterPhase) : NextClassState
    data object NoSchedule : NextClassState
}

sealed interface TodayTimelineState {
    data class Day(
        val weekdayTitle: String,
        val subtitle: String,
        val courses: List<PlannedCourse>,
        val isNextDayPreview: Boolean,
    ) : TodayTimelineState

    data class Semester(val phase: SemesterPhase, val week: Int?) : TodayTimelineState
    data object NoSchedule : TodayTimelineState
}

/** Everything the widget planner needs, derived from the local timetable cache only. */
data class ScheduleSnapshot(
    val slots: List<CourseSlot>,
    val times: Map<Int, PeriodTime>,
    val calendar: SemesterCalendar?,
    val fallbackWeek: Int = 1,
)

/**
 * Pure schedule planner shared by the Android widgets (and the repeated day filtering in TodayScreen).
 * No Android dependencies, so every state transition is unit tested on the JVM.
 */
object SchedulePlanner {
    const val DEFAULT_TOTAL_WEEKS = 20

    private val weekdayNames = listOf("周一", "周二", "周三", "周四", "周五", "周六", "周日")

    fun weekdayName(date: LocalDate): String = weekdayNames[date.dayOfWeek.value - 1]

    /** Slots active on a weekday in a given teaching week, ordered by period. */
    fun slotsForDay(slots: List<CourseSlot>, weekday: Int, week: Int): List<CourseSlot> =
        slots.filter { it.weekday == weekday && (it.weeks.isEmpty() || week in it.weeks) }
            .sortedWith(compareBy({ it.startPeriod }, { it.endPeriod }))

    /**
     * Semester length: calendar total weeks, then the largest parsed course week, else a safe 20.
     * Empty `weeks` sets are treated as active during every week 1..totalWeeks.
     */
    fun totalWeeks(snapshot: ScheduleSnapshot): Int {
        val calendarWeeks = snapshot.calendar?.totalWeeks ?: 0
        val maxSlotWeek = snapshot.slots.flatMap { it.weeks }.maxOrNull() ?: 0
        return maxOf(calendarWeeks, maxSlotWeek).takeIf { it > 0 } ?: DEFAULT_TOTAL_WEEKS
    }

    /**
     * True after finals week or once no course remains from now until the end of the term.
     * Requires a calendar start date so pre-term dates are never mistaken for "semester over".
     */
    fun isSemesterOver(snapshot: ScheduleSnapshot?, now: LocalDateTime): Boolean {
        if (snapshot == null || snapshot.slots.isEmpty()) return false
        if (snapshot.calendar?.startDate == null) return false
        val resolver = WeekResolver(snapshot, now.toLocalDate())
        if (resolver.rawWeek(now.toLocalDate()) < 1) return false
        return phaseInternal(snapshot, resolver, now) != SemesterPhase.NORMAL
    }

    /** Null when there is no usable timetable cache. */
    fun semesterPhase(snapshot: ScheduleSnapshot?, now: LocalDateTime): SemesterPhase? {
        if (snapshot == null || snapshot.slots.isEmpty()) return null
        val resolver = WeekResolver(snapshot, now.toLocalDate())
        return phaseInternal(snapshot, resolver, now)
    }

    fun nextClassState(snapshot: ScheduleSnapshot?, now: LocalDateTime): NextClassState {
        if (snapshot == null || snapshot.slots.isEmpty()) return NextClassState.NoSchedule
        val today = now.toLocalDate()
        val resolver = WeekResolver(snapshot, today)
        val phase = phaseInternal(snapshot, resolver, now)
        if (phase != SemesterPhase.NORMAL) return NextClassState.Semester(phase)

        val times = timesOf(snapshot)
        val nowTime = now.toLocalTime()
        val active = resolver.activeSlots(today)

        val ongoing = active.firstOrNull { slot ->
            isOngoing(clockRange(slot, times), nowTime)
        }
        if (ongoing != null) {
            val range = clockRange(ongoing, times)!!
            return NextClassState.Class(
                NextClassUi(
                    label = "上课中 · 下课",
                    timeText = formatClock(range.second),
                    location = ongoing.location,
                    courseName = ongoing.name,
                    ongoing = true,
                ),
            )
        }

        val upcoming = active.firstOrNull { slot ->
            val range = clockRange(slot, times)
            range == null || nowTime.isBefore(range.first)
        }
        if (upcoming != null) {
            val range = clockRange(upcoming, times)
            return NextClassState.Class(
                NextClassUi(
                    label = "下一节",
                    timeText = range?.first?.let(::formatClock) ?: "第${upcoming.startPeriod}节",
                    location = upcoming.location,
                    courseName = upcoming.name,
                    ongoing = false,
                ),
            )
        }

        val nextDay = nextDayWithClasses(resolver, today.plusDays(1))
            ?: return NextClassState.Semester(SemesterPhase.FINISHED)
        val (date, daySlots) = nextDay
        val slot = daySlots.first()
        val range = clockRange(slot, times)
        val daysAway = ChronoUnit.DAYS.between(today, date).toInt()
        val sameWeek = resolver.rawWeek(date) == resolver.rawWeek(today)
        val nextWeek = resolver.rawWeek(date) == resolver.rawWeek(today) + 1
        val label = when {
            daysAway == 1 -> "明天第一节"
            sameWeek -> "${weekdayName(date)}第一节"
            nextWeek -> "下${weekdayName(date)}第一节"
            else -> "第${resolver.rawWeek(date)}周${weekdayName(date)}"
        }
        return NextClassState.Class(
            NextClassUi(
                label = label,
                timeText = range?.first?.let(::formatClock) ?: "第${slot.startPeriod}节",
                location = slot.location,
                courseName = slot.name,
                ongoing = false,
            ),
        )
    }

    fun todayTimelineState(snapshot: ScheduleSnapshot?, now: LocalDateTime): TodayTimelineState {
        if (snapshot == null || snapshot.slots.isEmpty()) return TodayTimelineState.NoSchedule
        val today = now.toLocalDate()
        val resolver = WeekResolver(snapshot, today)
        val phase = phaseInternal(snapshot, resolver, now)
        val weekToday = resolver.rawWeek(today).takeIf { it in 1..resolver.totalWeeks }
        if (phase != SemesterPhase.NORMAL) {
            return TodayTimelineState.Semester(phase, weekToday)
        }

        val times = timesOf(snapshot)
        val nowTime = now.toLocalTime()
        val active = resolver.activeSlots(today)
        val remaining = active.mapNotNull { slot ->
            val range = clockRange(slot, times)
            if (isEnded(range, nowTime)) null else Triple(slot, range, isOngoing(range, nowTime))
        }

        if (remaining.isNotEmpty()) {
            val firstUpcomingIndex = remaining.indexOfFirst { !it.third }
            val planned = remaining.mapIndexed { index, (slot, range, ongoing) ->
                val status = when {
                    ongoing -> WidgetCourseStatus.ONGOING
                    index == firstUpcomingIndex -> WidgetCourseStatus.NEXT
                    else -> WidgetCourseStatus.LATER
                }
                PlannedCourse(
                    slot = slot,
                    startText = startText(slot, range),
                    endText = endText(slot, range),
                    status = status,
                    colorIndex = courseColorIndex(slot.name),
                )
            }
            return TodayTimelineState.Day(
                weekdayTitle = weekdayName(today),
                subtitle = "第 ${resolver.rawWeek(today)} 周 · 还剩 ${planned.size} 节",
                courses = planned,
                isNextDayPreview = false,
            )
        }

        val nextDay = nextDayWithClasses(resolver, today.plusDays(1))
            ?: return TodayTimelineState.Semester(SemesterPhase.FINISHED, weekToday)
        val (date, daySlots) = nextDay
        val planned = daySlots.map { slot ->
            val range = clockRange(slot, times)
            PlannedCourse(
                slot = slot,
                startText = startText(slot, range),
                endText = endText(slot, range),
                status = WidgetCourseStatus.LATER,
                colorIndex = courseColorIndex(slot.name),
            )
        }
        return TodayTimelineState.Day(
            weekdayTitle = "${weekdayName(today)}没课",
            subtitle = "下次上课 · ${weekdayName(date)}",
            courses = planned,
            isNextDayPreview = true,
        )
    }

    /**
     * Next moment the widget content can change: a class start/end today, or the next midnight.
     * Used for the AlarmManager chain that keeps widgets in sync without opening the app.
     */
    fun nextBoundary(snapshot: ScheduleSnapshot?, now: LocalDateTime): LocalDateTime {
        val nextMidnight = now.toLocalDate().plusDays(1).atStartOfDay()
        if (snapshot == null || snapshot.slots.isEmpty()) return nextMidnight
        val today = now.toLocalDate()
        val resolver = WeekResolver(snapshot, today)
        if (phaseInternal(snapshot, resolver, now) != SemesterPhase.NORMAL) return nextMidnight

        val times = timesOf(snapshot)
        val candidates = ArrayList<LocalDateTime>()
        resolver.activeSlots(today).forEach { slot ->
            val range = clockRange(slot, times) ?: return@forEach
            val start = today.atTime(range.first)
            val end = today.atTime(range.second)
            if (start.isAfter(now)) candidates.add(start)
            if (end.isAfter(now)) candidates.add(end)
        }
        candidates.add(nextMidnight)
        return candidates.filter { it.isAfter(now) }.minOrNull() ?: nextMidnight
    }

    /** Stable palette index for a course name so the same course keeps its color. */
    fun courseColorIndex(courseName: String): Int =
        (courseName.trim().hashCode() and 0x7fffffff) % 3

    private fun timesOf(snapshot: ScheduleSnapshot): Map<Int, PeriodTime> =
        snapshot.times.ifEmpty { periodTimes }

    private fun clockRange(slot: CourseSlot, times: Map<Int, PeriodTime>): Pair<LocalTime, LocalTime>? =
        courseTimeRange(slot, times)

    private fun startText(slot: CourseSlot, range: Pair<LocalTime, LocalTime>?): String =
        range?.first?.let(::formatClock) ?: "第${slot.startPeriod}节"

    private fun endText(slot: CourseSlot, range: Pair<LocalTime, LocalTime>?): String =
        range?.second?.let(::formatClock) ?: "第${slot.endPeriod}节"

    private fun isOngoing(range: Pair<LocalTime, LocalTime>?, nowTime: LocalTime): Boolean =
        range != null && !nowTime.isBefore(range.first) && nowTime.isBefore(range.second)

    private fun isEnded(range: Pair<LocalTime, LocalTime>?, nowTime: LocalTime): Boolean =
        range != null && !nowTime.isBefore(range.second)

    private fun phaseInternal(snapshot: ScheduleSnapshot, resolver: WeekResolver, now: LocalDateTime): SemesterPhase {
        val today = now.toLocalDate()
        val startDate = snapshot.calendar?.startDate
        if (startDate != null && today.isBefore(startDate)) return SemesterPhase.VACATION
        val week = resolver.rawWeek(today)
        if (week < 1 || week > resolver.totalWeeks) return SemesterPhase.VACATION

        val times = timesOf(snapshot)
        val nowTime = now.toLocalTime()
        val remainsToday = resolver.activeSlots(today).any { slot ->
            !isEnded(clockRange(slot, times), nowTime)
        }
        if (remainsToday) return SemesterPhase.NORMAL
        val hasLaterClasses = nextDayWithClasses(resolver, today.plusDays(1)) != null
        return if (hasLaterClasses) SemesterPhase.NORMAL else SemesterPhase.FINISHED
    }

    private fun nextDayWithClasses(resolver: WeekResolver, startDate: LocalDate): Pair<LocalDate, List<CourseSlot>>? {
        var date = startDate
        val maxDays = resolver.totalWeeks * 7 + 7
        var checked = 0
        while (checked < maxDays) {
            val week = resolver.rawWeek(date)
            if (week > resolver.totalWeeks) return null
            if (week >= 1) {
                val slots = resolver.activeSlots(date)
                if (slots.isNotEmpty()) return date to slots
            }
            date = date.plusDays(1)
            checked++
        }
        return null
    }

    private class WeekResolver(private val snapshot: ScheduleSnapshot, today: LocalDate) {
        val totalWeeks: Int = SchedulePlanner.totalWeeks(snapshot)
        private val startDate: LocalDate? = snapshot.calendar?.startDate
        private val baseWeek: Int = snapshot.fallbackWeek.coerceIn(1, totalWeeks)
        private val baseMonday: LocalDate = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))

        fun rawWeek(date: LocalDate): Int =
            if (startDate != null) {
                Math.floorDiv(ChronoUnit.DAYS.between(startDate, date).toInt(), 7) + 1
            } else {
                val days = ChronoUnit.DAYS.between(baseMonday, date).toInt()
                baseWeek + Math.floorDiv(days, 7)
            }

        fun activeSlots(date: LocalDate): List<CourseSlot> {
            val week = rawWeek(date)
            if (week < 1 || week > totalWeeks) return emptyList()
            val weekday = date.dayOfWeek.value
            return snapshot.slots
                .filter { it.weekday == weekday && (it.weeks.isEmpty() || week in it.weeks) }
                .sortedWith(compareBy({ it.startPeriod }, { it.endPeriod }))
        }
    }
}
