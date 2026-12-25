import Foundation

enum DateUtil {
    static let calendar: Calendar = {
        var cal = Calendar(identifier: .gregorian)
        cal.timeZone = TimeZone.current
        return cal
    }()

    static func startOfDay(_ date: Date) -> Date {
        calendar.startOfDay(for: date)
    }

    static func date(year: Int, month: Int, day: Int) -> Date? {
        var comps = DateComponents()
        comps.year = year
        comps.month = month
        comps.day = day
        return calendar.date(from: comps)
    }

    static func addDays(_ date: Date, _ days: Int) -> Date {
        calendar.date(byAdding: .day, value: days, to: startOfDay(date)) ?? date
    }

    static func daysBetween(_ start: Date, _ end: Date) -> Int {
        calendar.dateComponents([.day], from: startOfDay(start), to: startOfDay(end)).day ?? 0
    }

    /// 1 = Monday ... 7 = Sunday
    static func weekdayMondayFirst(_ date: Date) -> Int {
        let weekday = calendar.component(.weekday, from: date)
        return weekday == 1 ? 7 : weekday - 1
    }

    static func year(_ date: Date) -> Int { calendar.component(.year, from: date) }
    static func month(_ date: Date) -> Int { calendar.component(.month, from: date) }
    static func day(_ date: Date) -> Int { calendar.component(.day, from: date) }

    static func daysInMonth(year: Int, month: Int) -> Int {
        guard let first = date(year: year, month: month, day: 1) else { return 30 }
        return calendar.range(of: .day, in: .month, for: first)?.count ?? 30
    }

    static func isSameDay(_ a: Date, _ b: Date) -> Bool {
        calendar.isDate(a, inSameDayAs: b)
    }

    static func mondayOfWeek(containing date: Date) -> Date {
        addDays(date, -(weekdayMondayFirst(date) - 1))
    }
}

func regexGroups(_ pattern: String, _ text: String) -> [String]? {
    guard let regex = try? NSRegularExpression(pattern: pattern, options: [.dotMatchesLineSeparators]) else { return nil }
    let ns = text as NSString
    guard let match = regex.firstMatch(in: text, options: [], range: NSRange(location: 0, length: ns.length)) else {
        return nil
    }
    var groups: [String] = []
    for index in 0..<match.numberOfRanges {
        let range = match.range(at: index)
        groups.append(range.location == NSNotFound ? "" : ns.substring(with: range))
    }
    return groups
}

/// Default school timetable periods (fallback when the 节次作息 API is unavailable).
let periodTimes: [Int: PeriodTime] = [
    1: PeriodTime(startMin: 8 * 60 + 30, endMin: 9 * 60 + 15),
    2: PeriodTime(startMin: 9 * 60 + 20, endMin: 10 * 60 + 5),
    3: PeriodTime(startMin: 10 * 60 + 25, endMin: 11 * 60 + 10),
    4: PeriodTime(startMin: 11 * 60 + 15, endMin: 12 * 60 + 0),
    5: PeriodTime(startMin: 14 * 60 + 0, endMin: 14 * 60 + 45),
    6: PeriodTime(startMin: 14 * 60 + 50, endMin: 15 * 60 + 35),
    7: PeriodTime(startMin: 15 * 60 + 55, endMin: 16 * 60 + 40),
    8: PeriodTime(startMin: 16 * 60 + 45, endMin: 17 * 60 + 30),
    9: PeriodTime(startMin: 19 * 60 + 0, endMin: 19 * 60 + 45),
    10: PeriodTime(startMin: 19 * 60 + 50, endMin: 20 * 60 + 35),
]

func formatClock(_ minutes: Int) -> String {
    String(format: "%02d:%02d", minutes / 60, minutes % 60)
}

func parseClockMinutes(_ text: String) -> Int? {
    let s = text.trimmingCharacters(in: .whitespacesAndNewlines)
    guard let groups = regexGroups("(\\d{1,2})[:：](\\d{2})", s),
          let hour = Int(groups[1]),
          let minute = Int(groups[2]),
          hour >= 0, hour <= 23, minute >= 0, minute <= 59
    else { return nil }
    return hour * 60 + minute
}

/// Real clock range (minutes from midnight) for a course, or nil when periods are outside the table.
func courseTimeRange(_ slot: CourseSlot, _ times: [Int: PeriodTime] = periodTimes) -> (start: Int, end: Int)? {
    guard let start = times[slot.startPeriod]?.startMin,
          let end = times[slot.endPeriod]?.endMin,
          end > start
    else { return nil }
    return (start, end)
}

func courseTimeLabel(_ slot: CourseSlot, _ times: [Int: PeriodTime] = periodTimes) -> String {
    guard let range = courseTimeRange(slot, times) else {
        return "第\(slot.startPeriod)-\(slot.endPeriod)节"
    }
    return "\(formatClock(range.start))-\(formatClock(range.end))"
}

func courseTimeState(_ slot: CourseSlot, nowMinutes: Int, times: [Int: PeriodTime] = periodTimes) -> CourseTimeState? {
    guard let range = courseTimeRange(slot, times) else { return nil }
    if nowMinutes < range.start { return .upcoming }
    if nowMinutes < range.end { return .ongoing }
    return .ended
}

func courseProgress(_ slot: CourseSlot, nowMinutes: Int, times: [Int: PeriodTime] = periodTimes) -> Double? {
    guard let range = courseTimeRange(slot, times) else { return nil }
    if nowMinutes < range.start || nowMinutes >= range.end { return nil }
    let total = range.end - range.start
    if total <= 0 { return nil }
    return min(1.0, max(0.0, Double(nowMinutes - range.start) / Double(total)))
}

func formatDurationMinutes(_ totalMinutes: Int) -> String {
    let m = max(0, totalMinutes)
    let h = m / 60
    let minute = m % 60
    return h > 0 ? "\(h) 小时 \(minute) 分" : "\(minute) 分钟"
}

func minutesUntil(start: Int, now: Int) -> Int {
    let diff = start - now
    return diff <= 0 ? 0 : diff
}

func minutesOfDay(_ date: Date) -> Int {
    let comps = DateUtil.calendar.dateComponents([.hour, .minute], from: date)
    return (comps.hour ?? 0) * 60 + (comps.minute ?? 0)
}

/// Parses the 节次作息 response: JSON array or object with data/rows; rows carry jcdm/jcmc, qssj, jssj.
func parsePeriodTimes(_ json: String) -> [Int: PeriodTime] {
    guard let data = json.data(using: .utf8),
          let root = try? JSONSerialization.jsonObject(with: data)
    else { return [:] }
    let rows: [[String: Any]]
    if let arr = root as? [[String: Any]] {
        rows = arr
    } else if let obj = root as? [String: Any],
              let arr = (obj["data"] as? [[String: Any]]) ?? (obj["rows"] as? [[String: Any]]) {
        rows = arr
    } else {
        return [:]
    }
    var out: [Int: PeriodTime] = [:]
    for row in rows {
        let periodText = jwString(row, "jcdm").isEmpty ? jwString(row, "jcmc") : jwString(row, "jcdm")
        let digits = periodText.filter { $0.isNumber }
        guard let period = Int(digits), period > 0,
              let start = parseClockMinutes(jwString(row, "qssj")),
              let end = parseClockMinutes(jwString(row, "jssj")),
              end > start
        else { continue }
        out[period] = PeriodTime(startMin: start, endMin: end)
    }
    return out
}

/// Parses the 校历 response: week number (zs/zsmc/zc/zcmc) + week-1 date (rq/zcrq/ksrq/zcsj).
func parseSemesterCalendar(_ json: String) -> SemesterCalendar {
    guard let data = json.data(using: .utf8),
          let root = try? JSONSerialization.jsonObject(with: data)
    else { return SemesterCalendar(startDate: nil, totalWeeks: nil) }
    let rows: [[String: Any]]
    if let arr = root as? [[String: Any]] {
        rows = arr
    } else if let obj = root as? [String: Any],
              let arr = (obj["data"] as? [[String: Any]]) ?? (obj["rows"] as? [[String: Any]]) {
        rows = arr
    } else {
        return SemesterCalendar(startDate: nil, totalWeeks: nil)
    }
    var start: Date?
    var maxWeek = 0
    for row in rows {
        let weekText = ["zs", "zsmc", "zc", "zcmc"].map { jwString(row, $0) }.first { !$0.isEmpty } ?? ""
        let digits = weekText.filter { $0.isNumber }
        guard let week = Int(digits), week > 0 else { continue }
        if week > maxWeek { maxWeek = week }
        if week == 1 {
            let dateText = ["rq", "zcrq", "ksrq", "zcsj"].map { jwString(row, $0) }.first { !$0.isEmpty } ?? ""
            if let parsed = parseLocalDate(dateText) { start = parsed }
        }
    }
    let total = (10...30).contains(maxWeek) ? maxWeek : nil
    return SemesterCalendar(startDate: start, totalWeeks: total)
}

func parseLocalDate(_ text: String) -> Date? {
    let s = text.trimmingCharacters(in: .whitespacesAndNewlines)
    let patterns = [
        "(\\d{4})-(\\d{1,2})-(\\d{1,2})",
        "(\\d{4})/(\\d{1,2})/(\\d{1,2})",
        "(\\d{4})\\.(\\d{1,2})\\.(\\d{1,2})",
        "(\\d{4})(\\d{2})(\\d{2})",
    ]
    for pattern in patterns {
        guard let groups = regexGroups(pattern, s),
              let y = Int(groups[1]), let m = Int(groups[2]), let d = Int(groups[3]),
              (1...12).contains(m), (1...31).contains(d),
              let date = DateUtil.date(year: y, month: m, day: d)
        else { continue }
        let check = DateUtil.calendar.dateComponents([.year, .month, .day], from: date)
        if check.year == y && check.month == m && check.day == d { return date }
    }
    return nil
}

func parseStartDateFromSchedule(_ json: String) -> Date? {
    guard let data = json.data(using: .utf8),
          let object = try? JSONSerialization.jsonObject(with: data),
          let root = object as? [String: Any],
          let xsxx = root["xsxx"] as? [String: Any]
    else { return nil }
    let keys = ["XQKSRQ", "xqksrq", "KSRQ", "ksrq", "XQKSSJ", "xqkssj", "XQKSRSJ", "xqksrsj", "kssj"]
    for key in keys {
        let value = jwString(xsxx, key)
        if !value.isEmpty, let date = parseLocalDate(value) { return date }
    }
    return nil
}

func currentTeachingWeek(_ today: Date, _ startDate: Date) -> Int {
    let days = DateUtil.daysBetween(startDate, today)
    if days < 0 { return 1 }
    return days / 7 + 1
}

/**
 * Default week when opening a term's timetable: current term restores the last selected week
 * (or the calendar-derived week); past terms start at week 1 unless their calendar covers today.
 */
func defaultWeekForTerm(
    term: JwTerm,
    currentTerm: JwTerm,
    slots: [CourseSlot],
    calendar: SemesterCalendar?,
    today: Date,
    lastSelectedWeek: Int?
) -> Int {
    let maxWeek = max(1, slots.flatMap { $0.weeks }.max() ?? calendar?.totalWeeks ?? 20)
    if term == currentTerm {
        let computed = calendar?.startDate.map { currentTeachingWeek(today, $0) }
        return min(max(lastSelectedWeek ?? computed ?? 1, 1), maxWeek)
    }
    guard let start = calendar?.startDate else { return 1 }
    let computed = currentTeachingWeek(today, start)
    return (1...maxWeek).contains(computed) ? computed : 1
}

