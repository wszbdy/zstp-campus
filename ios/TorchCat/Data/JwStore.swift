import Foundation

struct CachedSchedule {
    let term: JwTerm
    let raw: String
    let fetchedAt: Double
    let periodRaw: String?
    let calendarRaw: String?
}

struct CachedGrades {
    let term: JwTerm
    let raw: String
    let fetchedAt: Double
}

/// Persists account name, last selected week, timetable metadata and per-term grades in UserDefaults.
final class JwStore {
    private let defaults = UserDefaults.standard

    var account: String {
        get { defaults.string(forKey: "jw.account") ?? "" }
        set { defaults.set(newValue, forKey: "jw.account") }
    }

    var lastSelectedWeek: Int? {
        get {
            let value = defaults.integer(forKey: "jw.last_week")
            return value > 0 ? value : nil
        }
        set { defaults.set(newValue ?? 0, forKey: "jw.last_week") }
    }

    func saveScheduleRaw(term: JwTerm, raw: String, fetchedAt: Double, periodRaw: String?, calendarRaw: String?) {
        defaults.set(raw, forKey: "jw.schedule_raw")
        defaults.set(term.xn, forKey: "jw.schedule_xn")
        defaults.set(term.xq, forKey: "jw.schedule_xq")
        defaults.set(fetchedAt, forKey: "jw.schedule_at")
        if let periodRaw { defaults.set(periodRaw, forKey: "jw.period_raw") }
        if let calendarRaw { defaults.set(calendarRaw, forKey: "jw.calendar_raw") }
    }

    func saveScheduleMeta(periodRaw: String?, calendarRaw: String?) {
        if let periodRaw { defaults.set(periodRaw, forKey: "jw.period_raw") }
        if let calendarRaw { defaults.set(calendarRaw, forKey: "jw.calendar_raw") }
    }

    func loadScheduleRaw() -> CachedSchedule? {
        guard let raw = defaults.string(forKey: "jw.schedule_raw") else { return nil }
        let xn = defaults.integer(forKey: "jw.schedule_xn")
        let xq = defaults.integer(forKey: "jw.schedule_xq")
        if xn <= 0 || xq <= 0 { return nil }
        return CachedSchedule(
            term: JwTerm(xn: xn, xq: xq),
            raw: raw,
            fetchedAt: defaults.double(forKey: "jw.schedule_at"),
            periodRaw: defaults.string(forKey: "jw.period_raw"),
            calendarRaw: defaults.string(forKey: "jw.calendar_raw")
        )
    }

    private func gradesKey(_ term: JwTerm) -> String { "jw.grades_raw_\(term.xn)_\(term.xq)" }
    private func gradesAtKey(_ term: JwTerm) -> String { "jw.grades_at_\(term.xn)_\(term.xq)" }

    func saveGradesRaw(term: JwTerm, raw: String, fetchedAt: Double) {
        defaults.set(raw, forKey: gradesKey(term))
        defaults.set(fetchedAt, forKey: gradesAtKey(term))
    }

    func loadGradesRaw(term: JwTerm) -> CachedGrades? {
        guard let raw = defaults.string(forKey: gradesKey(term)) else { return nil }
        return CachedGrades(
            term: term,
            raw: raw,
            fetchedAt: defaults.double(forKey: gradesAtKey(term))
        )
    }

    func clearSession() {
        // Cookies live in HTTPCookieStorage; JwClient clears them.
        defaults.removeObject(forKey: "jw.last_week")
    }
}
