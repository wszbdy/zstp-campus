package com.zstp.campus.data.jw

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime

class SchedulePlannerTest {
    private val semesterStart = LocalDate.of(2026, 3, 2) // Monday of week 1

    private fun slot(
        name: String,
        weekday: Int,
        startPeriod: Int,
        endPeriod: Int,
        weeks: Set<Int> = emptySet(),
        location: String = "A201",
    ) = CourseSlot(
        name = name,
        teacher = "",
        location = location,
        weekday = weekday,
        startPeriod = startPeriod,
        endPeriod = endPeriod,
        weeks = weeks,
        weekText = "",
        courseId = name,
        className = "",
    )

    private fun snapshot(
        slots: List<CourseSlot>,
        totalWeeks: Int? = 2,
        calendar: SemesterCalendar? = SemesterCalendar(semesterStart, totalWeeks),
        fallbackWeek: Int = 1,
    ) = ScheduleSnapshot(slots, periodTimes, calendar, fallbackWeek)

    private fun at(date: LocalDate, hour: Int, minute: Int = 0): LocalDateTime =
        LocalDateTime.of(date, java.time.LocalTime.of(hour, minute))

    // 2026-03-02 Monday week 1; 2026-03-06 Friday week 1; 2026-03-09 Monday week 2.

    @Test
    fun nextClassBeforeDuringAndAfterClass() {
        val monday = slot("网页设计", weekday = 1, startPeriod = 3, endPeriod = 4, weeks = setOf(1, 2))
        val tuesday = slot("高等数学", weekday = 2, startPeriod = 1, endPeriod = 2, weeks = setOf(1, 2), location = "B105")
        val snap = snapshot(listOf(monday, tuesday))
        val day = LocalDate.of(2026, 3, 2)

        val before = SchedulePlanner.nextClassState(snap, at(day, 9, 0)) as NextClassState.Class
        assertEquals("下一节", before.info.label)
        assertEquals("10:25", before.info.timeText)
        assertEquals("网页设计", before.info.courseName)
        assertFalse(before.info.ongoing)

        val atStart = SchedulePlanner.nextClassState(snap, at(day, 10, 25)) as NextClassState.Class
        assertEquals("上课中 · 下课", atStart.info.label)
        assertEquals("12:00", atStart.info.timeText)
        assertTrue(atStart.info.ongoing)

        val during = SchedulePlanner.nextClassState(snap, at(day, 11, 0)) as NextClassState.Class
        assertEquals("上课中 · 下课", during.info.label)

        val atEnd = SchedulePlanner.nextClassState(snap, at(day, 12, 0)) as NextClassState.Class
        assertEquals("明天第一节", atEnd.info.label)
        assertEquals("08:30", atEnd.info.timeText)
        assertEquals("高等数学", atEnd.info.courseName)
        assertEquals("B105", atEnd.info.location)
        assertFalse(atEnd.info.ongoing)
    }

    @Test
    fun nextClassSkipsDaysAndCrossesWeeks() {
        val friday = slot("体育", weekday = 5, startPeriod = 5, endPeriod = 6, weeks = setOf(1, 2), location = "操场")
        val monday = slot("网页设计", weekday = 1, startPeriod = 3, endPeriod = 4, weeks = setOf(1, 2), location = "实训楼 302")
        val snap = snapshot(listOf(friday, monday))

        // Friday after class -> next Monday is week 2.
        val crossWeek = SchedulePlanner.nextClassState(snap, at(LocalDate.of(2026, 3, 6), 18, 0)) as NextClassState.Class
        assertEquals("下周一第一节", crossWeek.info.label)
        assertEquals("10:25", crossWeek.info.timeText)

        // Monday after class -> Wednesday two days later in the same week.
        val wednesday = slot("大学英语", weekday = 3, startPeriod = 5, endPeriod = 6, weeks = setOf(1, 2), location = "B105")
        val snap2 = snapshot(listOf(monday, wednesday))
        val sameWeek = SchedulePlanner.nextClassState(snap2, at(LocalDate.of(2026, 3, 2), 12, 30)) as NextClassState.Class
        assertEquals("周三第一节", sameWeek.info.label)
        assertEquals("14:00", sameWeek.info.timeText)
    }

    @Test
    fun semesterFinishedAndVacationStates() {
        val monday = slot("网页设计", weekday = 1, startPeriod = 3, endPeriod = 4, weeks = setOf(1, 2))
        val snap = snapshot(listOf(monday), totalWeeks = 2)

        val finished = SchedulePlanner.nextClassState(snap, at(LocalDate.of(2026, 3, 13), 18, 0))
        assertEquals(NextClassState.Semester(SemesterPhase.FINISHED), finished)
        assertEquals(
            TodayTimelineState.Semester(SemesterPhase.FINISHED, 2),
            SchedulePlanner.todayTimelineState(snap, at(LocalDate.of(2026, 3, 13), 18, 0)),
        )

        val beforeStart = SchedulePlanner.nextClassState(snap, at(LocalDate.of(2026, 2, 27), 12, 0))
        assertEquals(NextClassState.Semester(SemesterPhase.VACATION), beforeStart)

        val afterEnd = SchedulePlanner.nextClassState(snap, at(LocalDate.of(2026, 3, 23), 12, 0))
        assertEquals(NextClassState.Semester(SemesterPhase.VACATION), afterEnd)

        assertNull(SchedulePlanner.semesterPhase(null, at(LocalDate.of(2026, 3, 2), 12, 0)))
        assertEquals(NextClassState.NoSchedule, SchedulePlanner.nextClassState(null, at(LocalDate.of(2026, 3, 2), 12, 0)))
    }

    @Test
    fun emptyWeeksUseTotalWeeksFallbackSoSemesterCanEnd() {
        val weekly = slot("自习", weekday = 1, startPeriod = 1, endPeriod = 2, weeks = emptySet())
        val snap = snapshot(listOf(weekly), totalWeeks = 2)

        // Week 2 Monday has class.
        val inWeek2 = SchedulePlanner.nextClassState(snap, at(LocalDate.of(2026, 3, 9), 7, 0)) as NextClassState.Class
        assertEquals("下一节", inWeek2.info.label)

        // After week 2 Monday ends there are no later classes, so the term is finished instead of looping forever.
        val finished = SchedulePlanner.nextClassState(snap, at(LocalDate.of(2026, 3, 9), 12, 0))
        assertEquals(NextClassState.Semester(SemesterPhase.FINISHED), finished)
    }

    @Test
    fun missingCalendarFallsBackToSelectedWeek() {
        val monday = slot("网页设计", weekday = 1, startPeriod = 3, endPeriod = 4, weeks = setOf(2))
        val snap = snapshot(listOf(monday), calendar = null, fallbackWeek = 2)
        val day = LocalDate.of(2026, 3, 2)
        val state = SchedulePlanner.nextClassState(snap, at(day, 9, 0)) as NextClassState.Class
        assertEquals("下一节", state.info.label)
        assertEquals("网页设计", state.info.courseName)
    }

    @Test
    fun unknownPeriodTimeStillProducesDisplayableState() {
        val late = slot("晚自习", weekday = 1, startPeriod = 11, endPeriod = 12, weeks = setOf(1))
        val snap = snapshot(listOf(late))
        val day = LocalDate.of(2026, 3, 2)
        val next = SchedulePlanner.nextClassState(snap, at(day, 9, 0)) as NextClassState.Class
        assertEquals("下一节", next.info.label)
        assertEquals("第11节", next.info.timeText)

        val timeline = SchedulePlanner.todayTimelineState(snap, at(day, 9, 0)) as TodayTimelineState.Day
        assertEquals(1, timeline.courses.size)
        assertEquals(WidgetCourseStatus.NEXT, timeline.courses[0].status)
        assertEquals("第11节", timeline.courses[0].startText)
        assertEquals("第12节", timeline.courses[0].endText)
    }

    @Test
    fun todayTimelineRemovesEndedAndMarksOngoingNextLater() {
        val ended = slot("高等数学", weekday = 1, startPeriod = 1, endPeriod = 2, weeks = setOf(1), location = "A201")
        val ongoing = slot("网页设计", weekday = 1, startPeriod = 3, endPeriod = 4, weeks = setOf(1), location = "实训楼 302")
        val next = slot("大学英语", weekday = 1, startPeriod = 5, endPeriod = 6, weeks = setOf(1), location = "B105")
        val later = slot("体育", weekday = 1, startPeriod = 7, endPeriod = 8, weeks = setOf(1), location = "操场")
        val snap = snapshot(listOf(later, next, ongoing, ended))
        val day = LocalDate.of(2026, 3, 2)

        val morning = SchedulePlanner.todayTimelineState(snap, at(day, 10, 30)) as TodayTimelineState.Day
        assertEquals("周一", morning.weekdayTitle)
        assertEquals("第 1 周 · 还剩 3 节", morning.subtitle)
        assertFalse(morning.isNextDayPreview)
        assertEquals(listOf("网页设计", "大学英语", "体育"), morning.courses.map { it.slot.name })
        assertEquals(
            listOf(WidgetCourseStatus.ONGOING, WidgetCourseStatus.NEXT, WidgetCourseStatus.LATER),
            morning.courses.map { it.status },
        )
        assertEquals("10:25", morning.courses[0].startText)
        assertEquals("12:00", morning.courses[0].endText)

        // At 12:00 the ongoing course has ended and is removed immediately.
        val noon = SchedulePlanner.todayTimelineState(snap, at(day, 12, 0)) as TodayTimelineState.Day
        assertEquals("第 1 周 · 还剩 2 节", noon.subtitle)
        assertEquals(listOf("大学英语", "体育"), noon.courses.map { it.slot.name })
        assertEquals(
            listOf(WidgetCourseStatus.NEXT, WidgetCourseStatus.LATER),
            noon.courses.map { it.status },
        )
    }

    @Test
    fun todayTimelineNoClassShowsNextClassDay() {
        val saturday = LocalDate.of(2026, 3, 7)
        val monday = slot("高等数学", weekday = 1, startPeriod = 1, endPeriod = 2, weeks = setOf(2), location = "A201")
        val monday2 = slot("网页设计", weekday = 1, startPeriod = 3, endPeriod = 4, weeks = setOf(2), location = "实训楼 302")
        val snap = snapshot(listOf(monday2, monday))

        val state = SchedulePlanner.todayTimelineState(snap, at(saturday, 12, 0)) as TodayTimelineState.Day
        assertEquals("周六没课", state.weekdayTitle)
        assertEquals("下次上课 · 周一", state.subtitle)
        assertTrue(state.isNextDayPreview)
        assertEquals(listOf("高等数学", "网页设计"), state.courses.map { it.slot.name })
        assertTrue(state.courses.all { it.status == WidgetCourseStatus.LATER })

        // Monday after the final class behaves like a no-class day and previews Tuesday.
        val mondaySnap = snapshot(
            listOf(
                slot("高等数学", weekday = 1, startPeriod = 1, endPeriod = 2, weeks = setOf(1)),
                slot("大学英语", weekday = 2, startPeriod = 1, endPeriod = 2, weeks = setOf(1)),
            ),
        )
        val afterLast = SchedulePlanner.todayTimelineState(mondaySnap, at(LocalDate.of(2026, 3, 2), 12, 0)) as TodayTimelineState.Day
        assertEquals("周一没课", afterLast.weekdayTitle)
        assertEquals("下次上课 · 周二", afterLast.subtitle)
        assertEquals(listOf("大学英语"), afterLast.courses.map { it.slot.name })
    }

    @Test
    fun timelineShowsMoreThanThreeCourses() {
        val slots = (1..5).map { i ->
            slot("课程$i", weekday = 1, startPeriod = i * 2 - 1, endPeriod = i * 2, weeks = setOf(1))
        }
        val snap = snapshot(slots)
        val state = SchedulePlanner.todayTimelineState(snap, at(LocalDate.of(2026, 3, 2), 8, 0)) as TodayTimelineState.Day
        assertEquals(5, state.courses.size)
        assertEquals("第 1 周 · 还剩 5 节", state.subtitle)
        assertEquals("课程1", state.courses.first().slot.name)
        assertEquals("课程5", state.courses.last().slot.name)
    }

    @Test
    fun courseColorsAreStable() {
        val a = SchedulePlanner.courseColorIndex("大学英语")
        val b = SchedulePlanner.courseColorIndex("大学英语")
        assertEquals(a, b)
        assertTrue(a in 0..2)
        assertTrue(SchedulePlanner.courseColorIndex(" 大学英语 ") == a)
        listOf("高等数学", "网页设计", "体育", "职业规划").forEach {
            assertTrue(SchedulePlanner.courseColorIndex(it) in 0..2)
        }
    }

    @Test
    fun nextBoundaryUsesClassStartEndOrMidnight() {
        val snap = snapshot(
            listOf(
                slot("网页设计", weekday = 1, startPeriod = 3, endPeriod = 4, weeks = setOf(1)),
                slot("大学英语", weekday = 1, startPeriod = 5, endPeriod = 6, weeks = setOf(1)),
            ),
        )
        val day = LocalDate.of(2026, 3, 2)
        val midnight = LocalDateTime.of(2026, 3, 3, 0, 0)

        assertEquals(LocalDateTime.of(day, java.time.LocalTime.of(10, 25)), SchedulePlanner.nextBoundary(snap, at(day, 9, 0)))
        assertEquals(LocalDateTime.of(day, java.time.LocalTime.of(12, 0)), SchedulePlanner.nextBoundary(snap, at(day, 10, 30)))
        assertEquals(LocalDateTime.of(day, java.time.LocalTime.of(14, 0)), SchedulePlanner.nextBoundary(snap, at(day, 12, 0)))
        assertEquals(midnight, SchedulePlanner.nextBoundary(snap, at(day, 23, 0)))
        assertEquals(midnight, SchedulePlanner.nextBoundary(null, at(day, 9, 0)))
        assertEquals(midnight, SchedulePlanner.nextBoundary(snapshot(emptyList()), at(day, 9, 0)))
        assertEquals(
            LocalDateTime.of(2026, 3, 24, 0, 0),
            SchedulePlanner.nextBoundary(snap, at(LocalDate.of(2026, 3, 23), 9, 0)),
        )
    }

    @Test
    fun isSemesterOverOnlyAfterFinalsOrNoRemainingClasses() {
        val monday = slot("网页设计", weekday = 1, startPeriod = 3, endPeriod = 4, weeks = setOf(1, 2))
        val snap = snapshot(listOf(monday), totalWeeks = 2)

        // Before the term starts: not over.
        assertFalse(SchedulePlanner.isSemesterOver(snap, at(LocalDate.of(2026, 2, 27), 12, 0)))
        // Normal week with class still remaining today: not over.
        assertFalse(SchedulePlanner.isSemesterOver(snap, at(LocalDate.of(2026, 3, 2), 9, 0)))
        // Last class of the final week has ended: over immediately, even within the final week.
        assertTrue(SchedulePlanner.isSemesterOver(snap, at(LocalDate.of(2026, 3, 9), 12, 0)))
        // After finals week (raw week > totalWeeks): over.
        assertTrue(SchedulePlanner.isSemesterOver(snap, at(LocalDate.of(2026, 3, 23), 9, 0)))
        // No calendar start date: leave existing behavior untouched.
        assertFalse(SchedulePlanner.isSemesterOver(snapshot(listOf(monday), calendar = null), at(LocalDate.of(2026, 3, 23), 9, 0)))
        // Empty schedule never reports semester over.
        assertFalse(SchedulePlanner.isSemesterOver(snapshot(emptyList()), at(LocalDate.of(2026, 3, 23), 9, 0)))
    }

    @Test
    fun emptyWeeksCourseCanStillFinishSemester() {
        val weekly = slot("自习", weekday = 1, startPeriod = 1, endPeriod = 2, weeks = emptySet())
        val snap = snapshot(listOf(weekly), totalWeeks = 2)
        assertFalse(SchedulePlanner.isSemesterOver(snap, at(LocalDate.of(2026, 3, 9), 7, 0)))
        assertTrue(SchedulePlanner.isSemesterOver(snap, at(LocalDate.of(2026, 3, 9), 12, 0)))
        assertTrue(SchedulePlanner.isSemesterOver(snap, at(LocalDate.of(2026, 3, 16), 9, 0)))
    }

    @Test
    fun slotsForDayMatchesExistingTodayScreenFiltering() {
        val slots = listOf(
            slot("A", weekday = 1, startPeriod = 3, endPeriod = 4, weeks = setOf(1)),
            slot("B", weekday = 1, startPeriod = 1, endPeriod = 2, weeks = emptySet()),
            slot("C", weekday = 1, startPeriod = 5, endPeriod = 6, weeks = setOf(2)),
            slot("D", weekday = 2, startPeriod = 1, endPeriod = 2, weeks = setOf(1)),
        )
        assertEquals(listOf("B", "A"), SchedulePlanner.slotsForDay(slots, weekday = 1, week = 1).map { it.name })
        assertEquals(listOf("B", "C"), SchedulePlanner.slotsForDay(slots, weekday = 1, week = 2).map { it.name })
        assertNotNull(SchedulePlanner.todayTimelineState(snapshot(slots), at(LocalDate.of(2026, 3, 2), 8, 0)))
    }
}
