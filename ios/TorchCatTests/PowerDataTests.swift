import XCTest
@testable import TorchCat

final class PowerDataTests: XCTestCase {
    func testParsesBalanceAndRoomFromPageText() {
        let text = """
            常工
            自己充值    代人充值
            房间号：
            6栋 6-101
            剩余电量：102.97度
            已绑定该房间 解绑
        """
        let reading = parsePowerReading(text)
        XCTAssertNotNil(reading)
        XCTAssertEqual(reading?.kwh ?? 0, 102.97, accuracy: 1e-6)
        XCTAssertEqual(reading?.room, "6栋 6-101")
        XCTAssertEqual(parsePowerReading("剩余电量: 5.5 度")?.kwh ?? 0, 5.5, accuracy: 1e-6)
        XCTAssertNil(parsePowerReading("这里没有电量"))
        XCTAssertNil(parsePowerReading(""))
    }

    func testKeepsOnePointPerDay() {
        var points: [PowerPoint] = []
        points = addPowerPoint(points, epochDay: 100, kwh: 50.0)
        points = addPowerPoint(points, epochDay: 100, kwh: 48.0)
        points = addPowerPoint(points, epochDay: 101, kwh: 47.0)
        XCTAssertEqual(points.count, 2)
        XCTAssertEqual(points[0].kwh, 48.0, accuracy: 1e-6)
        XCTAssertEqual(points[1].kwh, 47.0, accuracy: 1e-6)
    }

    func testAveragesUsageAndIgnoresRecharges() {
        let usage = [
            PowerPoint(epochDay: 1, kwh: 100.0),
            PowerPoint(epochDay: 2, kwh: 98.0),
            PowerPoint(epochDay: 3, kwh: 148.0),
            PowerPoint(epochDay: 5, kwh: 140.0),
        ]
        let avg = averageDailyUsage(usage)
        XCTAssertNotNil(avg)
        XCTAssertEqual(avg ?? 0, (2.0 + 8.0) / 3.0, accuracy: 1e-6)
        XCTAssertEqual(estimateDaysLeft(kwh: 48.0, averageDaily: avg) ?? 0, 48.0 / (avg ?? 1), accuracy: 1e-6)
        XCTAssertNil(averageDailyUsage([PowerPoint(epochDay: 1, kwh: 10.0)]))
        XCTAssertNil(estimateDaysLeft(kwh: 10.0, averageDaily: 0.0))
    }

    func testSummarizesLowBalance() {
        let summary = summarizePowerHistory(
            [PowerPoint(epochDay: 1, kwh: 20.0), PowerPoint(epochDay: 2, kwh: 18.0)],
            currentKwh: 9.5
        )
        XCTAssertTrue(summary.low)
        XCTAssertEqual(summary.averageDaily ?? 0, 2.0, accuracy: 1e-6)
        XCTAssertEqual(summary.daysLeft ?? 0, 4.75, accuracy: 1e-6)
        XCTAssertFalse(isLowBalance(10.0))
    }

    func testFormatsKwh() {
        XCTAssertEqual(formatKwh(102.97), "102.97")
        XCTAssertEqual(formatKwh(0.0), "0.00")
        XCTAssertEqual(formatKwhShort(102.94), "102.9")
    }
}

final class CetParserTests: XCTestCase {
    func testParsesScoreAndOralGrade() {
        let text = """
            全国大学英语四、六级考试（含口试）成绩查询
            姓名  张三
            学校  中山火炬职业技术学院
            笔试总分
            425
            口试等级
            A
        """
        let parsed = parseCetResultText(text)
        XCTAssertEqual(parsed?.totalScore, 425)
        XCTAssertEqual(parsed?.oralGrade, "A")

        let inline = parseCetResultText("笔试总分：500 口试等级：B")
        XCTAssertEqual(inline?.totalScore, 500)
        XCTAssertEqual(inline?.oralGrade, "B")
    }

    func testIgnoresQueryFormPage() {
        XCTAssertNil(parseCetResultText("请输入姓名 证件号码 验证码 查询"))
        XCTAssertNil(parseCetResultText(""))
        XCTAssertNil(parseCetResultText("笔试总分"))
    }
}
