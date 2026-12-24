import XCTest
@testable import TorchCat

final class CourseTimesTests: XCTestCase {
    private func slot(_ start: Int, _ end: Int) -> CourseSlot {
        CourseSlot(
            name: "测试课",
            teacher: "",
            location: "",
            weekday: 1,
            startPeriod: start,
            endPeriod: end,
            weeks: [1],
            weekText: "1周",
            courseId: "",
            className: ""
        )
    }

    func testMapsPeriodsToClockTimes() {
        XCTAssertEqual(courseTimeLabel(slot(1, 1)), "08:30-09:15")
        XCTAssertEqual(courseTimeLabel(slot(3, 4)), "10:25-12:00")
        XCTAssertEqual(courseTimeLabel(slot(9, 10)), "19:00-20:35")
        XCTAssertNil(courseTimeRange(slot(11, 11)))
        XCTAssertEqual(courseTimeLabel(slot(11, 11)), "第11-11节")
    }

    func testClassifiesCourseAgainstClock() {
        let course = slot(3, 4) // 10:25-12:00
        XCTAssertEqual(courseTimeState(course, nowMinutes: 10 * 60 + 24), .upcoming)
        XCTAssertEqual(courseTimeState(course, nowMinutes: 10 * 60 + 25), .ongoing)
        XCTAssertEqual(courseTimeState(course, nowMinutes: 11 * 60 + 59), .ongoing)
        XCTAssertEqual(courseTimeState(course, nowMinutes: 12 * 60), .ended)
    }

    func testComputesProgressAndDurations() {
        let course = slot(3, 4) // 95 minutes
        let progress = courseProgress(course, nowMinutes: 11 * 60 + 12) ?? 0
        XCTAssertEqual(progress, 0.5, accuracy: 0.01)
        XCTAssertNil(courseProgress(course, nowMinutes: 12 * 60 + 1))
        XCTAssertEqual(formatDurationMinutes(7 * 60 + 9), "7 小时 9 分")
        XCTAssertEqual(formatDurationMinutes(25), "25 分钟")
        XCTAssertEqual(minutesUntil(start: 8 * 60 + 30, now: 8 * 60 + 23), 7)
    }

    func testParsesPeriodTimesFromApi() {
        let json = """
            {"data":[
              {"jcdm":"1","qssj":"08:30","jssj":"09:15"},
              {"jcmc":"2","qssj":"09:20:00","jssj":"10:05:00"},
              {"jcdm":"bad","qssj":"00:00","jssj":"00:01"}
            ]}
        """
        let times = parsePeriodTimes(json)
        XCTAssertEqual(times.count, 2)
        XCTAssertEqual(times[1], PeriodTime(startMin: 8 * 60 + 30, endMin: 9 * 60 + 15))
        XCTAssertEqual(times[2]?.endMin, 10 * 60 + 5)
    }

    func testParsesSemesterCalendarAndComputesCurrentWeek() {
        let json = """
            [
              {"zs":"2","zcrq":"2026-09-08"},
              {"zs":"1","zcrq":"2026-09-01"},
              {"zs":"19","zcrq":"2027-01-12"}
            ]
        """
        let calendar = parseSemesterCalendar(json)
        let expectedStart = DateUtil.date(year: 2026, month: 9, day: 1)!
        XCTAssertEqual(calendar.startDate.map { DateUtil.startOfDay($0) }, DateUtil.startOfDay(expectedStart))
        XCTAssertEqual(calendar.totalWeeks, 19)
        XCTAssertEqual(currentTeachingWeek(expectedStart, expectedStart), 1)
        XCTAssertEqual(currentTeachingWeek(DateUtil.date(year: 2026, month: 9, day: 8)!, expectedStart), 2)
        XCTAssertEqual(currentTeachingWeek(DateUtil.date(year: 2026, month: 12, day: 23)!, expectedStart), 17)

        let short = parseSemesterCalendar("[{\"zs\":\"1\",\"rq\":\"2026/09/01\"}]")
        XCTAssertEqual(short.startDate.map { DateUtil.startOfDay($0) }, DateUtil.startOfDay(expectedStart))
        XCTAssertNil(short.totalWeeks)

        let range = parseSemesterCalendar("[{\"zc\":\"1\",\"rq\":\"2026-09-01/2026-09-07\"},{\"zc\":\"18\",\"rq\":\"2026-12-29/2027-01-04\"}]")
        XCTAssertEqual(range.startDate.map { DateUtil.startOfDay($0) }, DateUtil.startOfDay(expectedStart))
        XCTAssertEqual(range.totalWeeks, 18)
    }

    func testParsesStartDateFallbackFromSchedule() {
        let date = parseStartDateFromSchedule("{\"kbList\":[],\"xsxx\":{\"XH\":\"1\",\"XQKSRQ\":\"2026-09-01 00:00:00\"}}")
        XCTAssertEqual(date.map { DateUtil.startOfDay($0) }, DateUtil.startOfDay(DateUtil.date(year: 2026, month: 9, day: 1)!))
        XCTAssertNil(parseStartDateFromSchedule("{\"kbList\":[],\"xsxx\":{\"XH\":\"1\"}}"))
        XCTAssertNil(parseStartDateFromSchedule("{\"kbList\":[]}"))
    }
}
