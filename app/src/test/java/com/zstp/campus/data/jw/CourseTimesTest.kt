package com.zstp.campus.data.jw

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime

class CourseTimesTest {
    private fun slot(start: Int, end: Int) = CourseSlot(
        name = "测试课",
        teacher = "",
        location = "",
        weekday = 1,
        startPeriod = start,
        endPeriod = end,
        weeks = setOf(1),
        weekText = "1周",
        courseId = "",
        className = "",
    )

    @Test
    fun mapsPeriodsToClockTimes() {
        assertEquals("08:30-09:15", courseTimeLabel(slot(1, 1)))
        assertEquals("10:25-12:00", courseTimeLabel(slot(3, 4)))
        assertEquals("19:00-20:35", courseTimeLabel(slot(9, 10)))
        assertNull(courseTimeRange(slot(11, 11)))
        assertEquals("第11-11节", courseTimeLabel(slot(11, 11)))
    }

    @Test
    fun classifiesCourseAgainstClock() {
        val s = slot(3, 4) // 10:25-12:00
        assertEquals(CourseTimeState.UPCOMING, courseTimeState(s, LocalTime.of(10, 24)))
        assertEquals(CourseTimeState.ONGOING, courseTimeState(s, LocalTime.of(10, 25)))
        assertEquals(CourseTimeState.ONGOING, courseTimeState(s, LocalTime.of(11, 59)))
        assertEquals(CourseTimeState.ENDED, courseTimeState(s, LocalTime.of(12, 0)))
    }

    @Test
    fun computesProgressAndDurations() {
        val s = slot(3, 4) // 95 minutes
        val progress = courseProgress(s, LocalTime.of(11, 12, 30))!!
        assertEquals(0.5f, progress, 0.01f)
        assertNull(courseProgress(s, LocalTime.of(12, 1)))
        assertEquals("7 小时 9 分", formatDurationMinutes(7 * 60 + 9))
        assertEquals("25 分钟", formatDurationMinutes(25))
        assertEquals(7L, minutesUntil(LocalTime.of(8, 30), LocalTime.of(8, 23, 30)))
    }

    @Test
    fun parsesPeriodTimesFromApi() {
        val json = """
            {"data":[
              {"jcdm":"1","qssj":"08:30","jssj":"09:15"},
              {"jcmc":"2","qssj":"09:20:00","jssj":"10:05:00"},
              {"jcdm":"bad","qssj":"00:00","jssj":"00:01"}
            ]}
        """.trimIndent()
        val times = parsePeriodTimes(json)
        assertEquals(2, times.size)
        assertEquals(LocalTime.of(8, 30), times[1]!!.start)
        assertEquals(LocalTime.of(9, 15), times[1]!!.end)
        assertEquals(LocalTime.of(10, 5), times[2]!!.end)
    }

    @Test
    fun parsesSemesterCalendarAndComputesCurrentWeek() {
        val json = """
            [
              {"zs":"2","zcrq":"2026-09-08"},
              {"zs":"1","zcrq":"2026-09-01"},
              {"zs":"19","zcrq":"2027-01-12"}
            ]
        """.trimIndent()
        val calendar = parseSemesterCalendar(json)
        assertEquals(LocalDate.of(2026, 9, 1), calendar.startDate)
        assertEquals(19, calendar.totalWeeks)
        assertEquals(1, currentTeachingWeek(LocalDate.of(2026, 9, 1), LocalDate.of(2026, 9, 1)))
        assertEquals(2, currentTeachingWeek(LocalDate.of(2026, 9, 8), LocalDate.of(2026, 9, 1)))
        assertEquals(17, currentTeachingWeek(LocalDate.of(2026, 12, 23), LocalDate.of(2026, 9, 1)))
        // Too few rows -> totalWeeks rejected, start date still parsed
        val short = parseSemesterCalendar("""[{"zs":"1","rq":"2026/09/01"}]""")
        assertEquals(LocalDate.of(2026, 9, 1), short.startDate)
        assertNull(short.totalWeeks)
        // rq range "start/end" and alternate week keys
        val range = parseSemesterCalendar("""[{"zc":"1","rq":"2026-09-01/2026-09-07"},{"zc":"18","rq":"2026-12-29/2027-01-04"}]""")
        assertEquals(LocalDate.of(2026, 9, 1), range.startDate)
        assertEquals(18, range.totalWeeks)
    }

    @Test
    fun parsesStartDateFallbackFromSchedule() {
        assertEquals(
            LocalDate.of(2026, 9, 1),
            parseStartDateFromSchedule("""{"kbList":[],"xsxx":{"XH":"1","XQKSRQ":"2026-09-01 00:00:00"}}"""),
        )
        assertNull(parseStartDateFromSchedule("""{"kbList":[],"xsxx":{"XH":"1"}}"""))
        assertNull(parseStartDateFromSchedule("""{"kbList":[]}"""))
    }

    @Test
    fun picksDefaultWeekPerTerm() {
        val slots = listOf(
            CourseSlot("测试课", "", "", 1, 1, 1, emptySet(), "", "", ""),
        )
        val today = LocalDate.of(2026, 12, 23)
        val current = JwTerm(2026, 3)
        val currentCal = SemesterCalendar(LocalDate.of(2026, 9, 1), 20)
        assertEquals(17, defaultWeekForTerm(current, current, slots, currentCal, today, null))
        assertEquals(9, defaultWeekForTerm(current, current, slots, currentCal, today, 9))
        val oldTerm = JwTerm(2025, 12)
        val oldCal = SemesterCalendar(LocalDate.of(2025, 9, 1), 20)
        assertEquals(1, defaultWeekForTerm(oldTerm, current, slots, oldCal, today, 9))
        assertEquals(1, defaultWeekForTerm(oldTerm, current, slots, SemesterCalendar(null, null), today, null))
    }
}
