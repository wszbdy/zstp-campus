import Foundation

func jwString(_ dict: [String: Any], _ key: String) -> String {
    guard let value = dict[key], !(value is NSNull) else { return "" }
    if let string = value as? String { return string }
    if let number = value as? NSNumber { return number.stringValue }
    return "\(value)"
}

func parseWeeks(_ text: String) -> Set<Int> {
    if text.trimmingCharacters(in: .whitespaces).isEmpty { return [] }
    let normalized = text
        .replacingOccurrences(of: "（", with: "(")
        .replacingOccurrences(of: "）", with: ")")
        .replacingOccurrences(of: " ", with: "")
    var result = Set<Int>()
    let parts = normalized.components(separatedBy: CharacterSet(charactersIn: ",，、")).filter { !$0.isEmpty }
    for part in parts {
        let oddOnly = part.contains("单")
        let evenOnly = part.contains("双")
        guard let groups = regexGroups("(\\d+)(?:\\s*[-~至]\\s*(\\d+))?", part),
              let start = Int(groups[1])
        else { continue }
        let end = Int(groups[2]) ?? start
        for week in min(start, end)...max(start, end) {
            if oddOnly && week % 2 == 0 { continue }
            if evenOnly && week % 2 == 1 { continue }
            result.insert(week)
        }
    }
    return result
}

func parsePeriods(_ text: String) -> (start: Int, end: Int) {
    guard let groups = regexGroups("(\\d+)(?:\\s*[-~至]\\s*(\\d+))?", text),
          let start = Int(groups[1])
    else { return (0, 0) }
    let end = Int(groups[2]) ?? start
    return (min(start, end), max(start, end))
}

func parsePassed(_ scoreText: String) -> Bool? {
    let s = scoreText.trimmingCharacters(in: .whitespacesAndNewlines)
    if let score = Double(s) { return score >= 60.0 }
    if s.contains("不及格") || s.contains("未通过") || s.contains("不合格") { return false }
    if s.contains("优秀") || s.contains("良好") || s.contains("中等")
        || s.contains("及格") || s.contains("合格") || s.contains("通过") {
        return true
    }
    return nil
}

func parseTimetable(_ json: String) -> [CourseSlot] {
    guard let data = json.data(using: .utf8),
          let rootObject = try? JSONSerialization.jsonObject(with: data),
          let root = rootObject as? [String: Any],
          let list = root["kbList"] as? [[String: Any]]
    else { return [] }
    var slots: [CourseSlot] = []
    for item in list {
        let name = jwString(item, "kcmc").trimmingCharacters(in: .whitespaces)
        guard let weekday = Int(jwString(item, "xqj").trimmingCharacters(in: .whitespaces)) else { continue }
        let periods = parsePeriods(jwString(item, "jcs"))
        if name.isEmpty || !(1...7).contains(weekday) || periods.start <= 0 { continue }
        let weekText = jwString(item, "zcd").trimmingCharacters(in: .whitespaces)
        slots.append(
            CourseSlot(
                name: name,
                teacher: jwString(item, "xm").trimmingCharacters(in: .whitespaces),
                location: jwString(item, "cdmc").trimmingCharacters(in: .whitespaces),
                weekday: weekday,
                startPeriod: periods.start,
                endPeriod: periods.end,
                weeks: parseWeeks(weekText),
                weekText: weekText,
                courseId: jwString(item, "kch_id").trimmingCharacters(in: .whitespaces),
                className: jwString(item, "jxbmc").trimmingCharacters(in: .whitespaces)
            )
        )
    }
    return slots
}

func parseGrades(_ json: String) -> [GradeItem] {
    guard let data = json.data(using: .utf8),
          let rootObject = try? JSONSerialization.jsonObject(with: data),
          let root = rootObject as? [String: Any],
          let items = root["items"] as? [[String: Any]]
    else { return [] }
    var result: [GradeItem] = []
    for item in items {
        let name = jwString(item, "kcmc").trimmingCharacters(in: .whitespaces)
        if name.isEmpty { continue }
        let score = jwString(item, "cj").trimmingCharacters(in: .whitespaces)
        let term = (jwString(item, "xnm").trimmingCharacters(in: .whitespaces) + " " + jwString(item, "xqm").trimmingCharacters(in: .whitespaces)).trimmingCharacters(in: .whitespaces)
        result.append(
            GradeItem(
                courseId: jwString(item, "kch_id").trimmingCharacters(in: .whitespaces),
                name: name,
                teacher: jwString(item, "jsxm").trimmingCharacters(in: .whitespaces),
                creditText: jwString(item, "xf").trimmingCharacters(in: .whitespaces),
                scoreText: score,
                gradePointText: jwString(item, "jd").trimmingCharacters(in: .whitespaces),
                nature: jwString(item, "kcxzmc").trimmingCharacters(in: .whitespaces),
                category: jwString(item, "kclbmc").trimmingCharacters(in: .whitespaces),
                term: term,
                examType: jwString(item, "ksxz").trimmingCharacters(in: .whitespaces),
                className: jwString(item, "jxbmc").trimmingCharacters(in: .whitespaces),
                passed: parsePassed(score)
            )
        )
    }
    return result
}

/// Credit totals, weighted average, and required-course GPA (falls back to all numeric courses).
func summarizeGrades(_ items: [GradeItem]) -> GradeSummary {
    let totalCredits = items.compactMap { $0.credit }.reduce(0, +)
    let required = items.filter { $0.nature.contains("必修") }
    let gpaPool = (required.isEmpty ? items : required).filter {
        $0.gradePoint != nil && ($0.credit ?? 0) > 0
    }
    var gpa: Double? = nil
    let gpaCredits = gpaPool.compactMap { $0.credit }.reduce(0, +)
    if gpaCredits > 0 {
        let weighted = gpaPool.reduce(0.0) { $0 + ($1.gradePoint ?? 0) * ($1.credit ?? 0) }
        gpa = weighted / gpaCredits
    }
    let scorePool = items.filter { $0.score != nil && ($0.credit ?? 0) > 0 }
    let scoreCredits = scorePool.compactMap { $0.credit }.reduce(0, +)
    var weightedAverage: Double? = nil
    if scoreCredits > 0 {
        let weighted = scorePool.reduce(0.0) { $0 + ($1.score ?? 0) * ($1.credit ?? 0) }
        weightedAverage = weighted / scoreCredits
    }
    return GradeSummary(
        totalCredits: totalCredits,
        weightedAverage: weightedAverage,
        gpa: gpa,
        requiredCredits: required.compactMap { $0.credit }.reduce(0, +),
        courseCount: items.count
    )
}
