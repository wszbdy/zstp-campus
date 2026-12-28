import Foundation

enum JwResult<T> {
    case ok(T)
    case needsLogin
    case needCaptcha(Data?, String)
    case badCredential(String)
    case error(String)
}

enum SessionOutcome {
    case valid
    case reloggedIn
    case noCredentials
    case needCaptcha(Data?, String)
    case badCredential(String)
    case error(String)
}

struct ScheduleBundle {
    let slots: [CourseSlot]
    let periodTimes: [Int: PeriodTime]
    let calendar: SemesterCalendar
}

struct ScheduleMeta {
    let periodTimes: [Int: PeriodTime]?
    let calendar: SemesterCalendar?
}

private enum AutoLoginResult {
    case success
    case needCaptcha(Data?, String)
    case badCredential(String)
    case noCredentials
    case networkError(String)
}

@MainActor
final class JwRepository {
    private let store = JwStore()
    private let vault = CredentialVault()
    private let client = JwClient()

    private var reloginTask: Task<AutoLoginResult, Never>?
    private var sessionGeneration = 0

    var account: String { store.account }
    var hasSession: Bool { client.hasSession }

    var autoLoginEnabled: Bool {
        get { store.autoLoginEnabled }
        set { store.autoLoginEnabled = newValue }
    }

    var lastSessionCheckAt: Double {
        get { store.lastSessionCheckAt }
        set { store.lastSessionCheckAt = newValue }
    }

    var lastSelectedWeek: Int? {
        get { store.lastSelectedWeek }
        set { store.lastSelectedWeek = newValue }
    }

    func loadCredentials() -> (username: String, password: String)? {
        vault.load(domain: .jw)
    }

    /// Keychain username read only: avoids loading the password on cold start.
    func hasStoredCredentials() -> Bool {
        vault.username(domain: .jw) != nil
    }

    func clearCredentials() {
        vault.clear(domain: .jw)
    }

    func login(username: String, password: String, captcha: String?, remember: Bool = true) async -> LoginOutcome {
        let outcome = await client.login(username: username, password: password, captcha: captcha)
        if case .success = outcome {
            store.account = username
            sessionGeneration += 1
            if remember {
                vault.save(domain: .jw, username: username, password: password)
                store.autoLoginEnabled = true
            } else {
                vault.clear(domain: .jw)
                store.autoLoginEnabled = false
            }
        }
        return outcome
    }

    func logout() {
        client.clearCookies()
        store.clearSession()
        vault.clear(domain: .jw)
        store.autoLoginEnabled = false
    }

    func cachedSchedule(term: JwTerm) -> CachedSchedule? {
        store.loadScheduleRaw(term: term)
    }

    func savedScheduleTerms() -> Set<JwTerm> {
        store.savedScheduleTerms()
    }

    func deleteSchedule(term: JwTerm) {
        store.deleteSchedule(term: term)
        WidgetSync.refreshFromCurrentTermCache()
    }

    func cachedGrades(term: JwTerm) -> CachedGrades? {
        store.loadGradesRaw(term: term)
    }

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
        store.saveScheduleMeta(term: term, periodRaw: periodRaw, calendarRaw: calendarRaw)
        WidgetSync.refreshFromCurrentTermCache()
        let times: [Int: PeriodTime]? = periodRaw.flatMap { raw in
            let parsed = parsePeriodTimes(raw)
            return parsed.isEmpty ? nil : parsed
        }
        let calendar = calendarRaw.map { parseSemesterCalendar($0) }
        return ScheduleMeta(periodTimes: times, calendar: calendar)
    }

    private func performAutoLogin() async -> AutoLoginResult {
        if !store.autoLoginEnabled { return .noCredentials }
        guard let creds = vault.load(domain: .jw) else { return .noCredentials }
        client.clearCookies()
        let outcome = await client.login(username: creds.username, password: creds.password, captcha: nil)
        switch outcome {
        case .success:
            store.account = creds.username
            sessionGeneration += 1
            return .success
        case .needCaptcha(let image, let message):
            return .needCaptcha(image, message)
        case .error(let message):
            if JwClient.isCredentialErrorMessage(message) {
                vault.clear(domain: .jw)
                store.autoLoginEnabled = false
                return .badCredential(message)
            }
            return .networkError(message)
        }
    }

    /// Single-flight auto relogin: concurrent callers await the same Task.
    private func autoLoginOnce(expectedGeneration: Int) async -> AutoLoginResult {
        if sessionGeneration != expectedGeneration { return .success }
        if let task = reloginTask {
            return await task.value
        }
        let task = Task { [weak self] in
            guard let self else { return AutoLoginResult.noCredentials }
            return await self.performAutoLogin()
        }
        reloginTask = task
        let result = await task.value
        reloginTask = nil
        return result
    }

    private func withAutoRelogin(_ call: @escaping () async -> JwResult<String>) async -> JwResult<String> {
        let generation = sessionGeneration
        switch await call() {
        case .ok(let value):
            return .ok(value)
        case .error(let message):
            return .error(message)
        case .needsLogin:
            switch await autoLoginOnce(expectedGeneration: generation) {
            case .success:
                switch await call() {
                case .ok(let value): return .ok(value)
                case .error(let message): return .error(message)
                case .needsLogin: return .needsLogin
                case .needCaptcha(let image, let message): return .needCaptcha(image, message)
                case .badCredential(let message): return .badCredential(message)
                }
            case .needCaptcha(let image, let message):
                return .needCaptcha(image, message)
            case .badCredential(let message):
                return .badCredential(message)
            case .noCredentials:
                return .needsLogin
            case .networkError(let message):
                return .error(message)
            }
        case .needCaptcha(let image, let message):
            return .needCaptcha(image, message)
        case .badCredential(let message):
            return .badCredential(message)
        }
    }

    func checkSession() async -> SessionOutcome {
        let generation = sessionGeneration
        switch await client.checkSession() {
        case .valid:
            return .valid
        case .error(let message):
            return .error(message)
        case .invalid:
            switch await autoLoginOnce(expectedGeneration: generation) {
            case .success: return .reloggedIn
            case .needCaptcha(let image, let message): return .needCaptcha(image, message)
            case .badCredential(let message): return .badCredential(message)
            case .noCredentials: return .noCredentials
            case .networkError(let message): return .error(message)
            }
        }
    }

    func fetchSchedule(_ term: JwTerm) async -> JwResult<ScheduleBundle> {
        switch await withAutoRelogin({ await self.client.fetchScheduleRaw(term) }) {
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
            WidgetSync.refreshFromCurrentTermCache()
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
        case .needCaptcha(let image, let message):
            return .needCaptcha(image, message)
        case .badCredential(let message):
            return .badCredential(message)
        case .error(let message):
            return .error(message)
        }
    }

    func fetchGrades(_ term: JwTerm) async -> JwResult<[GradeItem]> {
        switch await withAutoRelogin({ await self.client.fetchGradesRaw(term) }) {
        case .ok(let raw):
            store.saveGradesRaw(term: term, raw: raw, fetchedAt: Date().timeIntervalSince1970)
            return .ok(parseGrades(raw))
        case .needsLogin:
            return .needsLogin
        case .needCaptcha(let image, let message):
            return .needCaptcha(image, message)
        case .badCredential(let message):
            return .badCredential(message)
        case .error(let message):
            return .error(message)
        }
    }
}
