import Foundation

struct ScheduleBundle {
    let slots: [CourseSlot]
    let periodTimes: [Int: PeriodTime]
    let calendar: SemesterCalendar
}

struct ScheduleMeta {
    let periodTimes: [Int: PeriodTime]?
    let calendar: SemesterCalendar?
}

final class JwRepository {
    private let store = JwStore()
    private let credentials = JwCredentials()
    private let client = JwClient()

    var account: String { store.account }
    var hasSession: Bool { client.hasSession }

    var lastSelectedWeek: Int? {
        get { store.lastSelectedWeek }
        set { store.lastSelectedWeek = newValue }
    }

    func login(username: String, password: String, captcha: String?) async -> LoginOutcome {
        let outcome = await client.login(username: username, password: password, captcha: captcha)
        if case .success = outcome {
            store.account = username
            credentials.save(username: username, password: password)
        }
        return outcome
    }

    func loadCredentials() -> (username: String, password: String)? {
        credentials.load()
    }

    func logout() {
        client.clearCookies()
        store.clearSession()
        credentials.clear()
    }

    func cachedSchedule() -> CachedSchedule? { store.loadScheduleRaw() }

    func cachedGrades(_ term: JwTerm) -> CachedGrades? { store.loadGradesRaw(term: term) }

    private func okValue(_ result: JwResult<String>) -> String? {
        if case .ok(let value) = result { return value }
        return nil
    }

    private func fetchMetaRaw(_ term: JwTerm) async -> (String?, String?) {
        let periodRaw = okValue(await client.fetchPeriodTimesRaw(term))
        let calendarRaw = okValue(await client.fetchCalendarRaw(term))
        return (periodRaw, calendarRaw)
    }

    func refreshScheduleMeta(_ term: JwTerm) async -> ScheduleMeta? {
        let (periodRaw, calendarRaw) = await fetchMetaRaw(term)
        if periodRaw == nil && calendarRaw == nil { return nil }
        store.saveScheduleMeta(periodRaw: periodRaw, calendarRaw: calendarRaw)
        let times: [Int: PeriodTime]? = periodRaw.flatMap { raw in
            let parsed = parsePeriodTimes(raw)
            return parsed.isEmpty ? nil : parsed
        }
        let calendar = calendarRaw.map { parseSemesterCalendar($0) }
        return ScheduleMeta(periodTimes: times, calendar: calendar)
    }

    func fetchSchedule(_ term: JwTerm) async -> JwResult<ScheduleBundle> {
        switch await client.fetchScheduleRaw(term) {
        case .ok(let raw):
            let slots = parseTimetable(raw)
            let (periodRaw, calendarRaw) = await fetchMetaRaw(term)
            store.saveScheduleRaw(
                term: term,
                raw: raw,
                fetchedAt: Date().timeIntervalSince1970,
                periodRaw: periodRaw,
                calendarRaw: calendarRaw
            )
            let parsedTimes = periodRaw.map { parsePeriodTimes($0) } ?? [:]
            let times = parsedTimes.isEmpty ? periodTimes : parsedTimes
            var calendar = calendarRaw.map { parseSemesterCalendar($0) }
                ?? SemesterCalendar(startDate: nil, totalWeeks: nil)
            if calendar.startDate == nil, let fallback = parseStartDateFromSchedule(raw) {
                calendar = SemesterCalendar(startDate: fallback, totalWeeks: calendar.totalWeeks)
            }
            return .ok(ScheduleBundle(slots: slots, periodTimes: times, calendar: calendar))
        case .needsLogin:
            return .needsLogin
        case .error(let message):
            return .error(message)
        }
    }

    func fetchGrades(_ term: JwTerm) async -> JwResult<[GradeItem]> {
        switch await client.fetchGradesRaw(term) {
        case .ok(let raw):
            store.saveGradesRaw(term: term, raw: raw, fetchedAt: Date().timeIntervalSince1970)
            return .ok(parseGrades(raw))
        case .needsLogin:
            return .needsLogin
        case .error(let message):
            return .error(message)
        }
    }
}
