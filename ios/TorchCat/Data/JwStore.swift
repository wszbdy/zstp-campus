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

/// Persists account settings and per-term timetable/grades caches in UserDefaults.
final class JwStore {
    private let defaults = UserDefaults.standard

    init() {
        migrateLegacySchedule()
    }

    var account: String {
        get { defaults.string(forKey: "jw.account") ?? "" }
        set { defaults.set(newValue, forKey: "jw.account") }
    }

    var autoLoginEnabled: Bool {
        get {
            if defaults.object(forKey: "jw.auto_login_enabled") == nil { return true }
            return defaults.bool(forKey: "jw.auto_login_enabled")
        }
        set { defaults.set(newValue, forKey: "jw.auto_login_enabled") }
    }

    var lastSessionCheckAt: Double {
        get { defaults.double(forKey: "jw.last_session_check_at") }
        set { defaults.set(newValue, forKey: "jw.last_session_check_at") }
    }

    var lastSelectedWeek: Int? {
        get {
            let value = defaults.integer(forKey: "jw.last_week")
            return value > 0 ? value : nil
        }
        set { defaults.set(newValue ?? 0, forKey: "jw.last_week") }
    }

    private func scheduleRawKey(_ term: JwTerm) -> String { "jw.schedule_raw_\(term.xn)_\(term.xq)" }
    private func scheduleAtKey(_ term: JwTerm) -> String { "jw.schedule_at_\(term.xn)_\(term.xq)" }
    private func periodRawKey(_ term: JwTerm) -> String { "jw.period_raw_\(term.xn)_\(term.xq)" }
    private func calendarRawKey(_ term: JwTerm) -> String { "jw.calendar_raw_\(term.xn)_\(term.xq)" }

    private func termKey(_ term: JwTerm) -> String { "\(term.xn)_\(term.xq)" }

    func saveScheduleRaw(term: JwTerm, raw: String, fetchedAt: Double, periodRaw: String?, calendarRaw: String?) {
        defaults.set(raw, forKey: scheduleRawKey(term))
        defaults.set(fetchedAt, forKey: scheduleAtKey(term))
        if let periodRaw { defaults.set(periodRaw, forKey: periodRawKey(term)) }
        if let calendarRaw { defaults.set(calendarRaw, forKey: calendarRawKey(term)) }
        var terms = savedScheduleTerms().map { termKey($0) }
        if !terms.contains(termKey(term)) {
            terms.append(termKey(term))
            defaults.set(terms, forKey: "jw.schedule_terms")
        }
    }

    func saveScheduleMeta(term: JwTerm, periodRaw: String?, calendarRaw: String?) {
        if let periodRaw { defaults.set(periodRaw, forKey: periodRawKey(term)) }
        if let calendarRaw { defaults.set(calendarRaw, forKey: calendarRawKey(term)) }
    }

    func loadScheduleRaw(term: JwTerm) -> CachedSchedule? {
        guard let raw = defaults.string(forKey: scheduleRawKey(term)) else { return nil }
        return CachedSchedule(
            term: term,
            raw: raw,
            fetchedAt: defaults.double(forKey: scheduleAtKey(term)),
            periodRaw: defaults.string(forKey: periodRawKey(term)),
            calendarRaw: defaults.string(forKey: calendarRawKey(term))
        )
    }

    func savedScheduleTerms() -> Set<JwTerm> {
        let rawTerms = defaults.stringArray(forKey: "jw.schedule_terms") ?? []
        var out = Set<JwTerm>()
        for key in rawTerms {
            let parts = key.split(separator: "_")
            if parts.count == 2, let xn = Int(parts[0]), let xq = Int(parts[1]) {
                out.insert(JwTerm(xn: xn, xq: xq))
            }
        }
        return out
    }

    func deleteSchedule(term: JwTerm) {
        defaults.removeObject(forKey: scheduleRawKey(term))
        defaults.removeObject(forKey: scheduleAtKey(term))
        defaults.removeObject(forKey: periodRawKey(term))
        defaults.removeObject(forKey: calendarRawKey(term))
        let remaining = savedScheduleTerms().filter { $0 != term }.map { termKey($0) }
        defaults.set(remaining, forKey: "jw.schedule_terms")
    }

    /// Migrates the old single-schedule keys (v0.5.x) into per-term keys.
    private func migrateLegacySchedule() {
        guard let oldRaw = defaults.string(forKey: "jw.schedule_raw") else { return }
        let xn = defaults.integer(forKey: "jw.schedule_xn")
        let xq = defaults.integer(forKey: "jw.schedule_xq")
        if xn > 0 && xq > 0 {
            let term = JwTerm(xn: xn, xq: xq)
            if defaults.string(forKey: scheduleRawKey(term)) == nil {
                defaults.set(oldRaw, forKey: scheduleRawKey(term))
                defaults.set(defaults.double(forKey: "jw.schedule_at"), forKey: scheduleAtKey(term))
                if let period = defaults.string(forKey: "jw.period_raw") { defaults.set(period, forKey: periodRawKey(term)) }
                if let calendar = defaults.string(forKey: "jw.calendar_raw") { defaults.set(calendar, forKey: calendarRawKey(term)) }
                var terms = savedScheduleTerms().map { termKey($0) }
                if !terms.contains(termKey(term)) {
                    terms.append(termKey(term))
                    defaults.set(terms, forKey: "jw.schedule_terms")
                }
            }
        }
        for key in ["jw.schedule_raw", "jw.schedule_xn", "jw.schedule_xq", "jw.schedule_at", "jw.period_raw", "jw.calendar_raw"] {
            defaults.removeObject(forKey: key)
        }
    }

    private func gradesKey(_ term: JwTerm) -> String { "jw.grades_raw_\(term.xn)_\(term.xq)" }
    private func gradesAtKey(_ term: JwTerm) -> String { "jw.grades_at_\(term.xn)_\(term.xq)" }

    func saveGradesRaw(term: JwTerm, raw: String, fetchedAt: Double) {
        defaults.set(raw, forKey: gradesKey(term))
        defaults.set(fetchedAt, forKey: gradesAtKey(term))
    }

    func loadGradesRaw(term: JwTerm) -> CachedGrades? {
        guard let raw = defaults.string(forKey: gradesKey(term)) else { return nil }
        return CachedGrades(term: term, raw: raw, fetchedAt: defaults.double(forKey: gradesAtKey(term)))
    }

    func clearSession() {
        defaults.removeObject(forKey: "jw.last_week")
    }
}
