import XCTest
@testable import TorchCat

final class JwParsersTests: XCTestCase {
    func testParsesWeekPatterns() {
        XCTAssertEqual(parseWeeks("1-16周"), Set(1...16))
        XCTAssertEqual(parseWeeks("1-16周(单)"), Set(stride(from: 1, through: 15, by: 2)))
        XCTAssertEqual(parseWeeks("1-16周（双）"), Set(stride(from: 2, through: 16, by: 2)))
        XCTAssertEqual(parseWeeks("1-8周,10-16周"), Set(1...8).union(Set(10...16)))
        XCTAssertEqual(parseWeeks("1,3,5周"), Set([1, 3, 5]))
    }

    func testParsesPeriods() {
        XCTAssertTrue(parsePeriods("3-4") == (3, 4))
        XCTAssertTrue(parsePeriods("7") == (7, 7))
        XCTAssertTrue(parsePeriods("5~6节") == (5, 6))
    }

    func testParsesTimetable() {
        let json = """
            {"kbList":[
              {"kcmc":"离散数学","xm":"覃海燕","cdmc":"明理楼 A-305","xqj":"3","jcs":"3-4","zcd":"1-16周","kch_id":"C001","jxbmc":"离散数学1班"},
              {"kcmc":"大学英语（三）","xm":"黄晓梅","cdmc":"明理楼 B-305","xqj":"1","jcs":"3-4","zcd":"1-16周(单)","kch_id":"C002","jxbmc":"英语"},
              {"kcmc":"体育","xm":"李老师","cdmc":"运动场","xqj":"5","jcs":"7","zcd":"1-8周,10-16周","kch_id":"C003","jxbmc":"体育"}
            ]}
        """
        let slots = parseTimetable(json)
        XCTAssertEqual(slots.count, 3)
        XCTAssertEqual(slots[0].name, "离散数学")
        XCTAssertEqual(slots[0].weekday, 3)
        XCTAssertEqual(slots[0].startPeriod, 3)
        XCTAssertEqual(slots[0].endPeriod, 4)
        XCTAssertEqual(slots[0].weeks, Set(1...16))
        XCTAssertEqual(slots[1].weeks, Set(stride(from: 1, through: 15, by: 2)))
        XCTAssertEqual(slots[2].startPeriod, 7)
        XCTAssertEqual(slots[2].endPeriod, 7)
    }

    func testParsesAndSummarizesGrades() {
        let json = """
            {"items":[
              {"kcmc":"高等数学","jsxm":"陈立群","xf":"4","cj":"88","jd":"3.3","kcxzmc":"必修","kclbmc":"公共基础课","xnm":"2025","xqm":"12","ksxz":"正常考试","jxbmc":"高数1班","kch_id":"G001"},
              {"kcmc":"大学英语","jsxm":"黄晓梅","xf":"2","cj":"优秀","jd":"4.0","kcxzmc":"必修","kclbmc":"公共基础课","xnm":"2025","xqm":"12"},
              {"kcmc":"选修课","jsxm":"某老师","xf":"1.5","cj":"90","jd":"4.0","kcxzmc":"选修","kclbmc":"专业选修","xnm":"2025","xqm":"12"},
              {"kcmc":"体育","jsxm":"李老师","xf":"1","cj":"不及格","jd":"0","kcxzmc":"必修","xnm":"2025","xqm":"12"}
            ]}
        """
        let items = parseGrades(json)
        XCTAssertEqual(items.count, 4)
        XCTAssertEqual(items[0].passed, true)
        XCTAssertEqual(items[1].passed, true)
        XCTAssertEqual(items[3].passed, false)

        let summary = summarizeGrades(items)
        XCTAssertEqual(summary.totalCredits, 8.5, accuracy: 1e-6)
        XCTAssertEqual(summary.requiredCredits, 7.0, accuracy: 1e-6)
        XCTAssertNotNil(summary.gpa)
        XCTAssertEqual(summary.gpa ?? 0, 21.2 / 7.0, accuracy: 1e-6)
        XCTAssertNotNil(summary.weightedAverage)
        XCTAssertEqual(summary.weightedAverage ?? 0, (88 * 4 + 90 * 1.5) / 5.5, accuracy: 1e-6)
        XCTAssertEqual(summary.courseCount, 4)
    }

    func testComputesAcademicTerms() {
        XCTAssertEqual(academicTerm(of: DateUtil.date(year: 2026, month: 12, day: 23)!), JwTerm(xn: 2026, xq: 3))
        XCTAssertEqual(academicTerm(of: DateUtil.date(year: 2026, month: 5, day: 1)!), JwTerm(xn: 2025, xq: 12))
        XCTAssertEqual(academicTerm(of: DateUtil.date(year: 2026, month: 1, day: 10)!), JwTerm(xn: 2025, xq: 3))
        XCTAssertEqual(previousTerm(JwTerm(xn: 2026, xq: 3)), JwTerm(xn: 2025, xq: 12))
        XCTAssertEqual(previousTerm(JwTerm(xn: 2026, xq: 12)), JwTerm(xn: 2026, xq: 3))
    }

    func testExtractsLoginPageMarkers() {
        let html = """
            <form method="post" action="/jwglxt/xtgl/login_slogin.html">
              <input type="hidden" id="csrftoken" name="csrftoken" value="abc-123,abc123"/>
              <input type="text" name="yhm" id="yhm"/>
              <p id="tips">用户名或密码不正确</p>
            </form>
        """
        XCTAssertEqual(JwClient.extractCsrf(html), "abc-123,abc123")
        XCTAssertEqual(JwClient.extractTips(html), "用户名或密码不正确")
        XCTAssertTrue(JwClient.looksLikeLoginPage(html))
        XCTAssertFalse(JwClient.looksLikeLoginPage("{\"kbList\":[]}"))
        XCTAssertNil(JwClient.extractCsrf("<html></html>"))
    }
}
