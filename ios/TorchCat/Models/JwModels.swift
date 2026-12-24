import Foundation

struct JwTerm: Equatable, Hashable {
    let xn: Int
    let xq: Int

    var xnm: String { String(xn) }
    var xqm: String { String(xq) }
    var yearLabel: String { "\(xn)-\(xn + 1)学年" }
    var termLabel: String {
        switch xq {
        case 3: return "第一学期"
        case 12: return "第二学期"
        default: return "第\(xq)学期"
        }
    }
    var label: String { "\(yearLabel) \(termLabel)" }
}

func academicTerm(of date: Date) -> JwTerm {
    let comps = Calendar.current.dateComponents([.year, .month], from: date)
    let year = comps.year ?? 2026
    let month = comps.month ?? 1
    switch month {
    case 8...12: return JwTerm(xn: year, xq: 3)
    case 1...2: return JwTerm(xn: year - 1, xq: 3)
    default: return JwTerm(xn: year - 1, xq: 12)
    }
}

func previousTerm(_ term: JwTerm) -> JwTerm {
    term.xq == 3 ? JwTerm(xn: term.xn - 1, xq: 12) : JwTerm(xn: term.xn, xq: 3)
}

func nextTerm(_ term: JwTerm) -> JwTerm {
    term.xq == 3 ? JwTerm(xn: term.xn, xq: 12) : JwTerm(xn: term.xn + 1, xq: 3)
}

struct CourseSlot: Equatable, Identifiable, Hashable {
    let name: String
    let teacher: String
    let location: String
    /// 1 = Monday ... 7 = Sunday
    let weekday: Int
    let startPeriod: Int
    let endPeriod: Int
    let weeks: Set<Int>
    let weekText: String
    let courseId: String
    let className: String

    var id: String {
        "\(name)|\(teacher)|\(location)|\(weekday)|\(startPeriod)|\(endPeriod)|\(weekText)|\(courseId)|\(className)"
    }
}

struct GradeItem: Equatable, Identifiable, Hashable {
    let courseId: String
    let name: String
    let teacher: String
    let creditText: String
    let scoreText: String
    let gradePointText: String
    let nature: String
    let category: String
    let term: String
    let examType: String
    let className: String
    let passed: Bool?

    var id: String { "\(courseId)|\(name)|\(term)|\(scoreText)|\(className)" }
    var credit: Double? { Double(creditText.trimmingCharacters(in: .whitespaces)) }
    var score: Double? { Double(scoreText.trimmingCharacters(in: .whitespaces)) }
    var gradePoint: Double? { Double(gradePointText.trimmingCharacters(in: .whitespaces)) }
}

struct GradeSummary: Equatable {
    let totalCredits: Double
    let weightedAverage: Double?
    let gpa: Double?
    let requiredCredits: Double
    let courseCount: Int
}

struct PeriodTime: Equatable, Hashable {
    /// Minutes from midnight.
    let startMin: Int
    let endMin: Int
}

struct SemesterCalendar: Equatable {
    /// Start of week 1 (local midnight). nil when the calendar endpoint had no date.
    let startDate: Date?
    let totalWeeks: Int?
}

enum CourseTimeState: Equatable {
    case upcoming, ongoing, ended
}

enum JwResult<T> {
    case ok(T)
    case needsLogin
    case error(String)
}

enum LoginOutcome {
    case success
    case needCaptcha(Data?, String)
    case error(String)
}
