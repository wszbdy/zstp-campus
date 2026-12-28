import XCTest
@testable import TorchCat

final class SchedulePlannerTests: XCTestCase {
    private func day(_ year: Int, _ month: Int, _ date: Int) -> Date {
        DateUtil.date(year: year, month: month, day: date)!
    }

    private func at(_ date: Date, _ hour: Int, _ minute: Int = 0) -> Date {
        DateUtil.calendar.date(bySettingHour: hour, minute: minute, second: 0, of: date)!
    }

    private func slot(
        _ name: String,
        weekday: Int,
        start: Int,
        end: Int,
        weeks: Set<Int> = [],
        location: String = "A201"
    ) -> CourseSlot {
        CourseSlot(
            name: name,
            teacher: "",
            location: location,
            weekday: weekday,
            startPeriod: start,
            endPeriod: end,
            weeks: weeks,
            weekText: "",
            courseId: name,
            className: ""
        )
    }

    private func snapshot(
        _ slots: [CourseSlot],
        totalWeeks: Int? = 2,
        calendar: SemesterCalendar? = nil,
        fallbackWeek: Int = 1
    ) -> ScheduleSnapshot {
        let cal = calendar ?? SemesterCalendar(startDate: day(2026, 3, 2), totalWeeks: totalWeeks)
        return ScheduleSnapshot(slots: slots, times: periodTimes, calendar: cal, fallbackWeek: fallbackWeek)
    }

    func testNextClassBeforeDuringAndAfterClass() {
        let monday = slot("网页设计", weekday: 1, start: 3, end: 4, weeks: [1, 2])
        let tuesday = slot("高等数学", weekday: 2, start: 1, end: 2, weeks: [1, 2], location: "B105")
        let snap = snapshot([monday, tuesday])
        let mondayDate = day(2026, 3, 2)

        guard case .classInfo(let before) = SchedulePlanner.nextClassState(snap, now: at(mondayDate, 9)) else {
            return XCTFail("expected class state")
        }
        XCTAssertEqual(before.label, "下一节")
        XCTAssertEqual(before.timeText, "10:25")
        XCTAssertEqual(before.courseName, "网页设计")
        XCTAssertFalse(before.ongoing)

        guard case .classInfo(let ongoing) = SchedulePlanner.nextClassState(snap, now: at(mondayDate, 10, 25)) else {
            return XCTFail("expected ongoing")
        }
        XCTAssertEqual(ongoing.label, "上课中 · 下课")
        XCTAssertEqual(ongoing.timeText, "12:00")
        XCTAssertTrue(ongoing.ongoing)

        guard case .classInfo(let after) = SchedulePlanner.nextClassState(snap, now: at(mondayDate, 12)) else {
            return XCTFail("expected tomorrow")
        }
        XCTAssertEqual(after.label, "明天第一节")
        XCTAssertEqual(after.timeText, "08:30")
        XCTAssertEqual(after.courseName, "高等数学")
        XCTAssertEqual(after.location, "B105")
    }

    func testNextClassSkipsDaysAndCrossesWeeks() {
        let monday = slot("网页设计", weekday: 1, start: 3, end: 4, weeks: [1, 2], location: "实训楼 302")
        let friday = slot("体育", weekday: 5, start: 5, end: 6, weeks: [1, 2], location: "操场")
        let snap = snapshot([friday, monday])
        guard case .classInfo(let cross) = SchedulePlanner.nextClassState(snap, now: at(day(2026, 3, 6), 18)) else {
            return XCTFail("expected next monday")
        }
        XCTAssertEqual(cross.label, "下周一第一节")
        XCTAssertEqual(cross.timeText, "10:25")

        let wednesday = slot("大学英语", weekday: 3, start: 5, end: 6, weeks: [1, 2], location: "B105")
        let snap2 = snapshot([monday, wednesday])
        guard case .classInfo(let sameWeek) = SchedulePlanner.nextClassState(snap2, now: at(day(2026, 3, 2), 12, 30)) else {
            return XCTFail("expected wednesday")
        }
        XCTAssertEqual(sameWeek.label, "周三第一节")
        XCTAssertEqual(sameWeek.timeText, "14:00")
    }

    func testSemesterFinishedAndVacationStates() {
        let monday = slot("网页设计", weekday: 1, start: 3, end: 4, weeks: [1, 2])
        let snap = snapshot([monday], totalWeeks: 2)

        XCTAssertEqual(SchedulePlanner.nextClassState(snap, now: at(day(2026, 3, 13), 18)), .semester(.finished))
        XCTAssertEqual(
            SchedulePlanner.todayTimelineState(snap, now: at(day(2026, 3, 13), 18)),
            .semester(phase: .finished, week: 2)
        )
        XCTAssertEqual(SchedulePlanner.nextClassState(snap, now: at(day(2026, 2, 27), 12)), .semester(.vacation))
        XCTAssertEqual(SchedulePlanner.nextClassState(snap, now: at(day(2026, 3, 23), 12)), .semester(.vacation))
        XCTAssertNil(SchedulePlanner.semesterPhase(nil, now: at(day(2026, 3, 2), 12)))
        XCTAssertEqual(SchedulePlanner.nextClassState(nil, now: at(day(2026, 3, 2), 12)), .noSchedule)
    }

    func testEmptyWeeksUseTotalWeeksFallback() {
        let weekly = slot("自习", weekday: 1, start: 1, end: 2, weeks: [])
        let snap = snapshot([weekly], totalWeeks: 2)
        guard case .classInfo(let inWeek2) = SchedulePlanner.nextClassState(snap, now: at(day(2026, 3, 9), 7)) else {
            return XCTFail("expected class")
        }
        XCTAssertEqual(inWeek2.label, "下一节")
        XCTAssertEqual(SchedulePlanner.nextClassState(snap, now: at(day(2026, 3, 9), 12)), .semester(.finished))
    }

    func testMissingCalendarFallsBackToSelectedWeek() {
        let monday = slot("网页设计", weekday: 1, start: 3, end: 4, weeks: [2])
        let snap = snapshot([monday], calendar: SemesterCalendar(startDate: nil, totalWeeks: nil), fallbackWeek: 2)
        guard case .classInfo(let state) = SchedulePlanner.nextClassState(snap, now: at(day(2026, 3, 2), 9)) else {
            return XCTFail("expected class")
        }
        XCTAssertEqual(state.label, "下一节")
        XCTAssertEqual(state.courseName, "网页设计")
    }

    func testUnknownPeriodTimeStillDisplayable() {
        let late = slot("晚自习", weekday: 1, start: 11, end: 12, weeks: [1])
        let snap = snapshot([late])
        let date = day(2026, 3, 2)
        guard case .classInfo(let next) = SchedulePlanner.nextClassState(snap, now: at(date, 9)) else {
            return XCTFail("expected class")
        }
        XCTAssertEqual(next.label, "下一节")
        XCTAssertEqual(next.timeText, "第11节")
        guard case .day(let timeline) = SchedulePlanner.todayTimelineState(snap, now: at(date, 9)) else {
            return XCTFail("expected day")
        }
        XCTAssertEqual(timeline.courses.count, 1)
        XCTAssertEqual(timeline.courses[0].status, .next)
        XCTAssertEqual(timeline.courses[0].startText, "第11节")
        XCTAssertEqual(timeline.courses[0].endText, "第12节")
    }

    func testTodayTimelineRemovesEndedAndMarksStates() {
        let ended = slot("高等数学", weekday: 1, start: 1, end: 2, weeks: [1])
        let ongoing = slot("网页设计", weekday: 1, start: 3, end: 4, weeks: [1], location: "实训楼 302")
        let next = slot("大学英语", weekday: 1, start: 5, end: 6, weeks: [1], location: "B105")
        let later = slot("体育", weekday: 1, start: 7, end: 8, weeks: [1], location: "操场")
        let snap = snapshot([later, next, ongoing, ended])
        let date = day(2026, 3, 2)

        guard case .day(let morning) = SchedulePlanner.todayTimelineState(snap, now: at(date, 10, 30)) else {
            return XCTFail("expected day")
        }
        XCTAssertEqual(morning.weekdayTitle, "周一")
        XCTAssertEqual(morning.subtitle, "第 1 周 · 还剩 3 节")
        XCTAssertEqual(morning.courses.map { $0.slot.name }, ["网页设计", "大学英语", "体育"])
        XCTAssertEqual(morning.courses.map { $0.status }, [.ongoing, .next, .later])

        guard case .day(let noon) = SchedulePlanner.todayTimelineState(snap, now: at(date, 12)) else {
            return XCTFail("expected day")
        }
        XCTAssertEqual(noon.subtitle, "第 1 周 · 还剩 2 节")
        XCTAssertEqual(noon.courses.map { $0.slot.name }, ["大学英语", "体育"])
        XCTAssertEqual(noon.courses.map { $0.status }, [.next, .later])
    }

    func testTimelineNoClassShowsNextClassDay() {
        let saturday = day(2026, 3, 7)
        let monday = slot("高等数学", weekday: 1, start: 1, end: 2, weeks: [2])
        let monday2 = slot("网页设计", weekday: 1, start: 3, end: 4, weeks: [2])
        let snap = snapshot([monday2, monday])
        guard case .day(let state) = SchedulePlanner.todayTimelineState(snap, now: at(saturday, 12)) else {
            return XCTFail("expected day")
        }
        XCTAssertEqual(state.weekdayTitle, "周六没课")
        XCTAssertEqual(state.subtitle, "下次上课 · 周一")
        XCTAssertTrue(state.isNextDayPreview)
        XCTAssertEqual(state.courses.map { $0.slot.name }, ["高等数学", "网页设计"])
        XCTAssertTrue(state.courses.allSatisfy { $0.status == .later })

        let mondaySnap = snapshot([
            slot("高等数学", weekday: 1, start: 1, end: 2, weeks: [1]),
            slot("大学英语", weekday: 2, start: 1, end: 2, weeks: [1]),
        ])
        guard case .day(let afterLast) = SchedulePlanner.todayTimelineState(mondaySnap, now: at(day(2026, 3, 2), 12)) else {
            return XCTFail("expected day")
        }
        XCTAssertEqual(afterLast.weekdayTitle, "周一没课")
        XCTAssertEqual(afterLast.subtitle, "下次上课 · 周二")
        XCTAssertEqual(afterLast.courses.map { $0.slot.name }, ["大学英语"])
    }

    func testTimelineShowsMoreThanThreeCourses() {
        let slots = (1...5).map { i in
            slot("课程\(i)", weekday: 1, start: i * 2 - 1, end: i * 2, weeks: [1])
        }
        let snap = snapshot(slots)
        guard case .day(let state) = SchedulePlanner.todayTimelineState(snap, now: at(day(2026, 3, 2), 8)) else {
            return XCTFail("expected day")
        }
        XCTAssertEqual(state.courses.count, 5)
        XCTAssertEqual(state.subtitle, "第 1 周 · 还剩 5 节")
    }

    func testSemesterOverRules() {
        let monday = slot("网页设计", weekday: 1, start: 3, end: 4, weeks: [1, 2])
        let snap = snapshot([monday], totalWeeks: 2)
        XCTAssertFalse(SchedulePlanner.isSemesterOver(snap, now: at(day(2026, 2, 27), 12)))
        XCTAssertFalse(SchedulePlanner.isSemesterOver(snap, now: at(day(2026, 3, 2), 9)))
        XCTAssertTrue(SchedulePlanner.isSemesterOver(snap, now: at(day(2026, 3, 9), 12)))
        XCTAssertTrue(SchedulePlanner.isSemesterOver(snap, now: at(day(2026, 3, 23), 9)))
        XCTAssertFalse(SchedulePlanner.isSemesterOver(
            snapshot([monday], calendar: SemesterCalendar(startDate: nil, totalWeeks: nil)),
            now: at(day(2026, 3, 23), 9)
        ))
        XCTAssertFalse(SchedulePlanner.isSemesterOver(snapshot([]), now: at(day(2026, 3, 23), 9)))
    }

    func testCourseColorsAreStable() {
        let a = SchedulePlanner.courseColorIndex("大学英语")
        XCTAssertEqual(a, SchedulePlanner.courseColorIndex("大学英语"))
        XCTAssertTrue((0...2).contains(a))
        XCTAssertEqual(a, SchedulePlanner.courseColorIndex(" 大学英语 "))
    }

    func testNextBoundaryUsesClassStartEndOrMidnight() {
        let snap = snapshot([
            slot("网页设计", weekday: 1, start: 3, end: 4, weeks: [1]),
            slot("大学英语", weekday: 1, start: 5, end: 6, weeks: [1]),
        ])
        let date = day(2026, 3, 2)
        let midnight = at(day(2026, 3, 3), 0)
        XCTAssertEqual(SchedulePlanner.nextBoundary(snap, now: at(date, 9)), at(date, 10, 25))
        XCTAssertEqual(SchedulePlanner.nextBoundary(snap, now: at(date, 10, 30)), at(date, 12))
        XCTAssertEqual(SchedulePlanner.nextBoundary(snap, now: at(date, 12)), at(date, 14))
        XCTAssertEqual(SchedulePlanner.nextBoundary(snap, now: at(date, 23)), midnight)
        XCTAssertEqual(SchedulePlanner.nextBoundary(nil, now: at(date, 9)), midnight)
        XCTAssertEqual(SchedulePlanner.nextBoundary(snapshot([]), now: at(date, 9)), midnight)
        XCTAssertEqual(SchedulePlanner.nextBoundary(snap, now: at(day(2026, 3, 23), 9)), at(day(2026, 3, 24), 0))
    }

    func testSlotsForDayMatchesTodayFiltering() {
        let slots = [
            slot("A", weekday: 1, start: 3, end: 4, weeks: [1]),
            slot("B", weekday: 1, start: 1, end: 2, weeks: []),
            slot("C", weekday: 1, start: 5, end: 6, weeks: [2]),
            slot("D", weekday: 2, start: 1, end: 2, weeks: [1]),
        ]
        XCTAssertEqual(SchedulePlanner.slotsForDay(slots, weekday: 1, week: 1).map { $0.name }, ["B", "A"])
        XCTAssertEqual(SchedulePlanner.slotsForDay(slots, weekday: 1, week: 2).map { $0.name }, ["B", "C"])
    }
}
