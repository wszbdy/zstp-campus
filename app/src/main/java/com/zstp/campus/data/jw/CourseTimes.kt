package com.zstp.campus.data.jw

import androidx.compose.runtime.Immutable
import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

/** One period's start/end time. */
@Immutable
data class PeriodTime(val start: LocalTime, val end: LocalTime)

/**
 * Default school timetable periods (editable fallback when the 节次作息 API is unavailable).
 * Periods 1-10 cover day and evening sessions; later periods have no mapped time.
 */
val periodTimes: Map<Int, PeriodTime> = mapOf(
    1 to PeriodTime(LocalTime.of(8, 30), LocalTime.of(9, 15)),
    2 to PeriodTime(LocalTime.of(9, 20), LocalTime.of(10, 5)),
    3 to PeriodTime(LocalTime.of(10, 25), LocalTime.of(11, 10)),
    4 to PeriodTime(LocalTime.of(11, 15), LocalTime.of(12, 0)),
    5 to PeriodTime(LocalTime.of(14, 0), LocalTime.of(14, 45)),
    6 to PeriodTime(LocalTime.of(14, 50), LocalTime.of(15, 35)),
    7 to PeriodTime(LocalTime.of(15, 55), LocalTime.of(16, 40)),
    8 to PeriodTime(LocalTime.of(16, 45), LocalTime.of(17, 30)),
    9 to PeriodTime(LocalTime.of(19, 0), LocalTime.of(19, 45)),
    10 to PeriodTime(LocalTime.of(19, 50), LocalTime.of(20, 35)),
)

/** Semester calendar derived from the 校历 endpoint: week-1 date plus total weeks. */
@Immutable
data class SemesterCalendar(val startDate: LocalDate?, val totalWeeks: Int?)

enum class CourseTimeState { UPCOMING, ONGOING, ENDED }

private val timeFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")

fun formatClock(time: LocalTime): String = timeFormatter.format(time)

private fun parseClockTime(text: String): LocalTime? {
    val s = text.trim()
    if (s.isBlank()) return null
    for (fmt in listOf("H:mm", "HH:mm", "H:mm:ss", "HH:mm:ss")) {
        val t = runCatching { LocalTime.parse(s, DateTimeFormatter.ofPattern(fmt)) }.getOrNull()
        if (t != null) return t
    }
    return null
}

/** Resolves the real clock range for a course using [times], or null when periods are outside the table. */
fun courseTimeRange(slot: CourseSlot, times: Map<Int, PeriodTime> = periodTimes): Pair<LocalTime, LocalTime>? {
    val start = times[slot.startPeriod]?.start ?: return null
    val end = times[slot.endPeriod]?.end ?: return null
    return if (end.isAfter(start)) start to end else null
}

fun courseTimeLabel(slot: CourseSlot, times: Map<Int, PeriodTime> = periodTimes): String {
    val range = courseTimeRange(slot, times) ?: return "第${slot.startPeriod}-${slot.endPeriod}节"
    return "${formatClock(range.first)}-${formatClock(range.second)}"
}

/** Classifies a course against [now]; null when its period times are unknown. */
fun courseTimeState(slot: CourseSlot, now: LocalTime, times: Map<Int, PeriodTime> = periodTimes): CourseTimeState? {
    val (start, end) = courseTimeRange(slot, times) ?: return null
    return when {
        now.isBefore(start) -> CourseTimeState.UPCOMING
        now.isBefore(end) -> CourseTimeState.ONGOING
        else -> CourseTimeState.ENDED
    }
}

/** First course in [slots] that is ongoing at [now]; used by TodayScreen and the widgets. */
fun ongoingCourse(
    slots: List<CourseSlot>,
    now: LocalTime,
    times: Map<Int, PeriodTime> = periodTimes,
): CourseSlot? = slots.firstOrNull { courseTimeState(it, now, times) == CourseTimeState.ONGOING }

/** First course in [slots] that has not started at [now]; used by TodayScreen and the widgets. */
fun upcomingCourse(
    slots: List<CourseSlot>,
    now: LocalTime,
    times: Map<Int, PeriodTime> = periodTimes,
): CourseSlot? = slots.firstOrNull { courseTimeState(it, now, times) == CourseTimeState.UPCOMING }

/** 0f..1f progress through an ongoing course; null if not ongoing or time unknown. */
fun courseProgress(slot: CourseSlot, now: LocalTime, times: Map<Int, PeriodTime> = periodTimes): Float? {
    val (start, end) = courseTimeRange(slot, times) ?: return null
    if (now.isBefore(start) || !now.isBefore(end)) return null
    val total = java.time.Duration.between(start, end).seconds.toFloat()
    if (total <= 0f) return null
    return (java.time.Duration.between(start, now).seconds / total).coerceIn(0f, 1f)
}

/** "7 小时 9 分" / "25 分钟" style duration text. */
fun formatDurationMinutes(totalMinutes: Long): String {
    val m = totalMinutes.coerceAtLeast(0)
    val h = m / 60
    val min = m % 60
    return if (h > 0) "$h 小时 $min 分" else "$min 分钟"
}

fun minutesUntil(start: LocalTime, now: LocalTime): Long {
    val seconds = java.time.Duration.between(now, start).seconds
    return if (seconds <= 0) 0 else (seconds + 59) / 60
}

/**
 * Parses the 节次作息 response from `kbcx/xskbcx_cxRjc.html?gnmkdm=N2151`.
 * Accepts either a JSON array or an object with a `data`/`rows` array, with rows
 * carrying jcdm/jcmc (period number), qssj (start), jssj (end).
 */
fun parsePeriodTimes(json: String): Map<Int, PeriodTime> {
    val root = runCatching { JSONTokener(json).nextValue() }.getOrNull() ?: return emptyMap()
    val arr: JSONArray = when (root) {
        is JSONArray -> root
        is JSONObject -> root.optJSONArray("data") ?: root.optJSONArray("rows") ?: return emptyMap()
        else -> return emptyMap()
    }
    val out = LinkedHashMap<Int, PeriodTime>()
    for (i in 0 until arr.length()) {
        val o = arr.optJSONObject(i) ?: continue
        val periodText = o.optString("jcdm").ifBlank { o.optString("jcmc") }
        val period = periodText.filter { it.isDigit() }.toIntOrNull() ?: continue
        val start = parseClockTime(o.optString("qssj")) ?: continue
        val end = parseClockTime(o.optString("jssj")) ?: continue
        if (period > 0 && end.isAfter(start)) out[period] = PeriodTime(start, end)
    }
    return out
}

/**
 * Parses the 校历 response from `kbcx/xskbcxZccx_cxZcByXnxq.html?gnmkdm=N2154`.
 * Rows carry a week number (zs/zsmc) and a date (rq/zcrq/ksrq); week 1's date is the semester start.
 */
fun parseSemesterCalendar(json: String): SemesterCalendar {
    val root = runCatching { JSONTokener(json).nextValue() }.getOrNull()
    val arr: JSONArray = when (root) {
        is JSONArray -> root
        is JSONObject -> root.optJSONArray("data") ?: root.optJSONArray("rows") ?: return SemesterCalendar(null, null)
        else -> return SemesterCalendar(null, null)
    }
    var start: LocalDate? = null
    var maxWeek = 0
    for (i in 0 until arr.length()) {
        val o = arr.optJSONObject(i) ?: continue
        val weekText = listOf("zs", "zsmc", "zc", "zcmc")
            .map { o.optString(it, "") }
            .firstOrNull { it.isNotBlank() }
            .orEmpty()
        val week = weekText.filter { it.isDigit() }.toIntOrNull() ?: continue
        if (week <= 0) continue
        if (week > maxWeek) maxWeek = week
        if (week == 1) {
            val dateText = listOf("rq", "zcrq", "ksrq", "zcsj")
                .map { o.optString(it, "") }
                .firstOrNull { it.isNotBlank() }
                .orEmpty()
            start = parseDate(dateText) ?: start
        }
    }
    return SemesterCalendar(start, maxWeek.takeIf { it in 10..30 })
}

private fun parseDate(text: String): LocalDate? {
    val s = text.trim()
    val patterns = listOf(
        Regex("(\\d{4})-(\\d{1,2})-(\\d{1,2})"),
        Regex("(\\d{4})/(\\d{1,2})/(\\d{1,2})"),
        Regex("(\\d{4})\\.(\\d{1,2})\\.(\\d{1,2})"),
        Regex("(\\d{4})(\\d{2})(\\d{2})"),
    )
    for (p in patterns) {
        val m = p.find(s) ?: continue
        val d = runCatching {
            LocalDate.of(m.groupValues[1].toInt(), m.groupValues[2].toInt(), m.groupValues[3].toInt())
        }.getOrNull()
        if (d != null) return d
    }
    return null
}

/**
 * Fallback for deployments where the timetable response's `xsxx` object carries the semester
 * start date (e.g. XQKSRQ / KSRQ). Returns null when no date field is present.
 */
fun parseStartDateFromSchedule(json: String): LocalDate? {
    val root = runCatching { JSONObject(json) }.getOrNull() ?: return null
    val xsxx = root.optJSONObject("xsxx") ?: return null
    val keys = listOf("XQKSRQ", "xqksrq", "KSRQ", "ksrq", "XQKSSJ", "xqkssj", "XQKSRSJ", "xqksrsj", "kssj")
    for (key in keys) {
        val value = xsxx.optString(key, "").trim()
        if (value.isNotBlank()) parseDate(value)?.let { return it }
    }
    return null
}

/** Teaching week number for [today] given the semester's week-1 start date. */
fun currentTeachingWeek(today: LocalDate, startDate: LocalDate): Int {
    val days = ChronoUnit.DAYS.between(startDate, today)
    if (days < 0) return 1
    return (days / 7).toInt() + 1
}

/**
 * Default week when opening a term's timetable: current term restores the last selected week
 * (or the calendar-derived week); past terms start at week 1 unless their calendar covers today.
 */
fun defaultWeekForTerm(
    term: JwTerm,
    currentTerm: JwTerm,
    slots: List<CourseSlot>,
    calendar: SemesterCalendar?,
    today: LocalDate,
    lastSelectedWeek: Int?,
): Int {
    val maxWeek = (slots.flatMap { it.weeks }.maxOrNull() ?: calendar?.totalWeeks ?: 20).coerceAtLeast(1)
    if (term == currentTerm) {
        val computed = calendar?.startDate?.let { currentTeachingWeek(today, it) }
        return (lastSelectedWeek ?: computed ?: 1).coerceIn(1, maxWeek)
    }
    val start = calendar?.startDate ?: return 1
    val computed = currentTeachingWeek(today, start)
    return if (computed in 1..maxWeek) computed else 1
}

