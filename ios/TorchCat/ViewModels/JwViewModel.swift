import Foundation
import Combine

enum ScheduleUiState {
    case empty
    case loading
    case success(ScheduleSuccess)
    case needsLogin
    case error(String)
}

struct ScheduleSuccess {
    let term: JwTerm
    let slots: [CourseSlot]
    let fetchedAt: Double
    let fromCache: Bool
    let periodTimes: [Int: PeriodTime]
    let calendar: SemesterCalendar?
}

enum GradesUiState {
    case empty
    case loading
    case success(GradesSuccess)
    case needsLogin
    case error(String)
}

struct GradesSuccess {
    let term: JwTerm
    let items: [GradeItem]
    let summary: GradeSummary
    let fromCache: Bool
    let fetchedAt: Double
}

enum LoginUiState {
    case idle
    case loading
    case needCaptcha(Data?, String)
    case error(String)
}

/// Holds Zhengfang session/timetable state. Today and Schedule tabs keep separate state so
/// browsing a past term never leaks into Today's current-term courses.
@MainActor
final class JwViewModel: ObservableObject {
    private let repo = JwRepository()
    let today: Date
    private let sessionGate = SessionCheckGate(intervalMs: 60_000)
    private var sessionChecking = false

    let currentTerm: JwTerm
    let defaultGradeTerm: JwTerm
    let terms: [JwTerm]

    @Published var loggedIn: Bool
    @Published var account: String
    @Published var autoLoginEnabled: Bool
    @Published var hasSavedCredentials: Bool

    @Published var todayScheduleState: ScheduleUiState = .empty
    @Published var todayWeek: Int = 1
    @Published var todayCurrentWeek: Int?

    @Published var selectedScheduleTerm: JwTerm
    @Published var scheduleState: ScheduleUiState = .empty
    @Published var scheduleWeek: Int = 1
    @Published var scheduleCurrentWeek: Int?
    @Published var savedTerms: Set<JwTerm> = []

    @Published var gradesState: GradesUiState = .empty
    @Published var gradeTerm: JwTerm?
    @Published var loginVisible = false
    @Published var loginState: LoginUiState = .idle

    private var afterLogin: (() -> Void)?

    init() {
        let now = Date()
        today = now
        let current = academicTerm(of: now)
        currentTerm = current
        selectedScheduleTerm = current
        defaultGradeTerm = previousTerm(current)
        var list: [JwTerm] = [current]
        var cursor = previousTerm(current)
        for _ in 0..<4 {
            list.append(cursor)
            cursor = previousTerm(cursor)
        }
        terms = list
        loggedIn = repo.hasSession
        account = repo.account
        autoLoginEnabled = repo.autoLoginEnabled
        hasSavedCredentials = repo.hasStoredCredentials()
        savedTerms = repo.savedScheduleTerms()

        if let cached = repo.cachedSchedule(term: current) {
            let success = parseCached(cached)
            applySuccessToToday(success)
            scheduleState = .success(success)
            scheduleWeek = todayWeek
            scheduleCurrentWeek = todayCurrentWeek
            if success.calendar?.startDate == nil && loggedIn {
                let term = current
                Task { [weak self] in
                    guard let self else { return }
                    if let meta = await self.repo.refreshScheduleMeta(term) {
                        self.applyMeta(term: term, meta: meta)
                    }
                }
            }
        }
    }

    private func parseCached(_ cached: CachedSchedule) -> ScheduleSuccess {
        let slots = parseTimetable(cached.raw)
        let parsedTimes = cached.periodRaw.map { parsePeriodTimes($0) } ?? [:]
        let times = parsedTimes.isEmpty ? periodTimes : parsedTimes
        let originalCalendar = cached.calendarRaw.map { parseSemesterCalendar($0) }
        let fallbackStart = parseStartDateFromSchedule(cached.raw)
        let calendar: SemesterCalendar?
        if let original = originalCalendar, original.startDate != nil {
            calendar = original
        } else if let fallbackStart {
            calendar = SemesterCalendar(startDate: fallbackStart, totalWeeks: originalCalendar?.totalWeeks)
        } else {
            calendar = originalCalendar
        }
        return ScheduleSuccess(
            term: cached.term,
            slots: slots,
            fetchedAt: cached.fetchedAt,
            fromCache: true,
            periodTimes: times,
            calendar: calendar
        )
    }

    private func maxWeekOf(_ slots: [CourseSlot], _ calendar: SemesterCalendar?) -> Int {
        let fromSlots = slots.flatMap { $0.weeks }.max() ?? calendar?.totalWeeks ?? 20
        return max(1, fromSlots)
    }

    private func computeCurrentWeek(_ slots: [CourseSlot], _ calendar: SemesterCalendar?) -> Int? {
        guard let start = calendar?.startDate else { return nil }
        return min(max(currentTeachingWeek(today, start), 1), maxWeekOf(slots, calendar))
    }

    private func computeWeekForTerm(_ term: JwTerm, _ slots: [CourseSlot], _ calendar: SemesterCalendar?) -> Int? {
        guard let start = calendar?.startDate else { return nil }
        let week = currentTeachingWeek(today, start)
        if term != currentTerm && !(1...maxWeekOf(slots, calendar)).contains(week) { return nil }
        return min(max(week, 1), maxWeekOf(slots, calendar))
    }

    private func applySuccessToToday(_ success: ScheduleSuccess) {
        todayScheduleState = .success(success)
        todayCurrentWeek = computeCurrentWeek(success.slots, success.calendar)
        todayWeek = defaultWeekForTerm(
            term: currentTerm,
            currentTerm: currentTerm,
            slots: success.slots,
            calendar: success.calendar,
            today: today,
            lastSelectedWeek: repo.lastSelectedWeek
        )
    }

    private func applyMeta(term: JwTerm, meta: ScheduleMeta) {
        if term == currentTerm {
            guard case .success(let cur) = todayScheduleState else { return }
            let calendar = meta.calendar ?? cur.calendar
            let updated = ScheduleSuccess(
                term: cur.term,
                slots: cur.slots,
                fetchedAt: cur.fetchedAt,
                fromCache: cur.fromCache,
                periodTimes: meta.periodTimes ?? cur.periodTimes,
                calendar: calendar
            )
            todayScheduleState = .success(updated)
            if let computed = computeCurrentWeek(updated.slots, calendar) {
                todayCurrentWeek = computed
                if repo.lastSelectedWeek == nil {
                    todayWeek = computed
                    repo.lastSelectedWeek = computed
                    if selectedScheduleTerm == currentTerm { scheduleWeek = computed }
                }
            }
            if selectedScheduleTerm == currentTerm {
                scheduleState = .success(updated)
                scheduleCurrentWeek = todayCurrentWeek
            }
        } else if selectedScheduleTerm == term {
            guard case .success(let cur) = scheduleState else { return }
            let calendar = meta.calendar ?? cur.calendar
            scheduleState = .success(
                ScheduleSuccess(
                    term: cur.term,
                    slots: cur.slots,
                    fetchedAt: cur.fetchedAt,
                    fromCache: cur.fromCache,
                    periodTimes: meta.periodTimes ?? cur.periodTimes,
                    calendar: calendar
                )
            )
            scheduleCurrentWeek = computeWeekForTerm(term, cur.slots, calendar)
        }
    }

    func selectScheduleTerm(_ term: JwTerm) {
        if selectedScheduleTerm == term, case .success = scheduleState { return }
        selectedScheduleTerm = term
        if let cached = repo.cachedSchedule(term: term) {
            let success = parseCached(cached)
            scheduleState = .success(success)
            scheduleCurrentWeek = computeWeekForTerm(term, success.slots, success.calendar)
            if term == currentTerm {
                applySuccessToToday(success)
                scheduleWeek = todayWeek
            } else {
                scheduleWeek = defaultWeekForTerm(
                    term: term,
                    currentTerm: currentTerm,
                    slots: success.slots,
                    calendar: success.calendar,
                    today: today,
                    lastSelectedWeek: nil
                )
            }
            return
        }
        scheduleState = .empty
        scheduleWeek = 1
        scheduleCurrentWeek = nil
        importSchedule(term: term)
    }

    func selectScheduleWeek(_ value: Int) {
        let maxWeek: Int
        if case .success(let success) = scheduleState {
            maxWeek = maxWeekOf(success.slots, success.calendar)
        } else {
            maxWeek = Int.max
        }
        let clamped = min(max(value, 1), max(1, maxWeek))
        scheduleWeek = clamped
        if selectedScheduleTerm == currentTerm {
            todayWeek = clamped
            repo.lastSelectedWeek = clamped
        }
    }

    /// Startup / foreground probe with 60s debounce; async and silent when offline.
    func checkSessionOnStart() {
        let now = Date().timeIntervalSince1970 * 1000
        if !sessionGate.shouldCheck(nowMs: now, lastCompletedAt: repo.lastSessionCheckAt, inProgress: sessionChecking) {
            return
        }
        if !repo.hasSession && (!autoLoginEnabled || !hasSavedCredentials) {
            repo.lastSessionCheckAt = now
            return
        }
        sessionChecking = true
        Task { [weak self] in
            guard let self else { return }
            let outcome = await self.repo.checkSession()
            switch outcome {
            case .valid:
                self.loggedIn = true
                self.account = self.repo.account
            case .reloggedIn:
                self.loggedIn = true
                self.account = self.repo.account
                self.autoLoginEnabled = self.repo.autoLoginEnabled
                self.hasSavedCredentials = self.repo.hasStoredCredentials()
            case .noCredentials:
                self.loggedIn = false
                self.autoLoginEnabled = self.repo.autoLoginEnabled
                self.hasSavedCredentials = self.repo.hasStoredCredentials()
            case .needCaptcha(let image, let message):
                self.loggedIn = false
                self.loginState = .needCaptcha(image, message)
                self.loginVisible = true
            case .badCredential:
                self.loggedIn = false
                self.autoLoginEnabled = false
                self.hasSavedCredentials = false
            case .error:
                break
            }
            self.sessionChecking = false
            self.repo.lastSessionCheckAt = Date().timeIntervalSince1970 * 1000
        }
    }

    func openLogin(onSuccess: (() -> Void)? = nil) {
        afterLogin = onSuccess
        loginState = .idle
        loginVisible = true
    }

    func dismissLogin() {
        loginVisible = false
        loginState = .idle
        afterLogin = nil
    }

    func clearLoginError() {
        if case .error = loginState { loginState = .idle }
    }

    /// Called when another flow (power SSO reusing JW credentials) found the JW password invalid.
    func markCredentialInvalidated() {
        repo.clearCredentials()
        repo.autoLoginEnabled = false
        autoLoginEnabled = false
        hasSavedCredentials = false
    }

    func updateAutoLoginEnabled(_ enabled: Bool) {
        if enabled {
            repo.autoLoginEnabled = true
        } else {
            repo.autoLoginEnabled = false
            repo.clearCredentials()
            hasSavedCredentials = false
        }
        autoLoginEnabled = repo.autoLoginEnabled
    }

    func submitLogin(usernameInput: String, password: String, captcha: String?, remember: Bool = true) {
        let username = usernameInput.trimmingCharacters(in: .whitespacesAndNewlines)
        if username.isEmpty || password.isEmpty {
            loginState = .error("请输入学号和密码")
            return
        }
        if case .loading = loginState { return }
        loginState = .loading
        Task { [weak self] in
            guard let self else { return }
            let outcome = await self.repo.login(username: username, password: password, captcha: captcha, remember: remember)
            switch outcome {
            case .success:
                self.loggedIn = true
                self.account = username
                self.autoLoginEnabled = self.repo.autoLoginEnabled
                self.hasSavedCredentials = self.repo.hasStoredCredentials()
                self.loginVisible = false
                self.loginState = .idle
                let next = self.afterLogin
                self.afterLogin = nil
                next?()
            case .needCaptcha(let image, let message):
                self.loginState = .needCaptcha(image, message)
            case .error(let message):
                self.loginState = .error(message)
            }
        }
    }

    func savedLoginCredential() -> (username: String, password: String)? {
        repo.loadCredentials()
    }

    func importSchedule(term: JwTerm? = nil) {
        let target = term ?? currentTerm
        let affectsToday = target == currentTerm
        if affectsToday {
            if case .loading = todayScheduleState { return }
            todayScheduleState = .loading
            if selectedScheduleTerm == currentTerm { scheduleState = .loading }
        } else {
            if selectedScheduleTerm == target, case .loading = scheduleState { return }
            if selectedScheduleTerm == target { scheduleState = .loading }
        }
        Task { [weak self] in
            await self?.fetchScheduleFlow(term: target, affectsToday: affectsToday)
        }
    }

    private func fetchScheduleFlow(term: JwTerm, affectsToday: Bool) async {
        switch await repo.fetchSchedule(term) {
        case .ok(let bundle):
            loggedIn = true
            account = repo.account
            let success = ScheduleSuccess(
                term: term,
                slots: bundle.slots,
                fetchedAt: Date().timeIntervalSince1970,
                fromCache: false,
                periodTimes: bundle.periodTimes,
                calendar: bundle.calendar
            )
            savedTerms = repo.savedScheduleTerms()
            if affectsToday {
                todayScheduleState = .success(success)
                todayCurrentWeek = computeCurrentWeek(bundle.slots, bundle.calendar)
                todayWeek = min(max(todayCurrentWeek ?? 1, 1), maxWeekOf(bundle.slots, bundle.calendar))
                repo.lastSelectedWeek = todayWeek
                if selectedScheduleTerm == currentTerm {
                    scheduleState = .success(success)
                    scheduleCurrentWeek = todayCurrentWeek
                    scheduleWeek = todayWeek
                }
            }
            if selectedScheduleTerm == term {
                scheduleState = .success(success)
                scheduleCurrentWeek = computeWeekForTerm(term, bundle.slots, bundle.calendar)
                scheduleWeek = term == currentTerm
                    ? todayWeek
                    : defaultWeekForTerm(
                        term: term,
                        currentTerm: currentTerm,
                        slots: bundle.slots,
                        calendar: bundle.calendar,
                        today: today,
                        lastSelectedWeek: nil
                    )
            }
        case .needsLogin:
            loggedIn = false
            setFailedState(term: term, affectsToday: affectsToday, state: .needsLogin)
            openLogin { [weak self] in self?.importSchedule(term: term) }
        case .needCaptcha(let image, let message):
            loggedIn = false
            setFailedState(term: term, affectsToday: affectsToday, state: .needsLogin)
            loginState = .needCaptcha(image, message)
            afterLogin = { [weak self] in self?.importSchedule(term: term) }
            loginVisible = true
        case .badCredential(let message):
            loggedIn = false
            autoLoginEnabled = false
            hasSavedCredentials = false
            setFailedState(term: term, affectsToday: affectsToday, state: .error("自动登录失败：\(message)"))
            loginState = .error("自动登录失败：\(message)")
            afterLogin = { [weak self] in self?.importSchedule(term: term) }
            loginVisible = true
        case .error(let message):
            restoreCachedOrError(term: term, affectsToday: affectsToday, message: message)
        }
    }

    private func setFailedState(term: JwTerm, affectsToday: Bool, state: ScheduleUiState) {
        if affectsToday { todayScheduleState = state }
        if selectedScheduleTerm == term { scheduleState = state }
    }

    private func restoreCachedOrError(term: JwTerm, affectsToday: Bool, message: String) {
        let state: ScheduleUiState
        if let cached = repo.cachedSchedule(term: term) {
            state = .success(parseCached(cached))
        } else {
            state = .error(message)
        }
        if affectsToday { todayScheduleState = state }
        if selectedScheduleTerm == term { scheduleState = state }
    }

    private func cachedGradesFor(_ term: JwTerm) -> ([GradeItem], Double)? {
        guard let cached = repo.cachedGrades(term: term) else { return nil }
        let items = parseGrades(cached.raw)
        return items.isEmpty ? nil : (items, cached.fetchedAt)
    }

    private func fallbackGrades(_ term: JwTerm, cached: ([GradeItem], Double)?) -> GradesUiState? {
        guard let cached else { return nil }
        return .success(
            GradesSuccess(
                term: term,
                items: cached.0,
                summary: summarizeGrades(cached.0),
                fromCache: true,
                fetchedAt: cached.1
            )
        )
    }

    func loadGrades(term: JwTerm? = nil, forceRefresh: Bool = false) {
        let selected = term ?? gradeTerm ?? defaultGradeTerm
        gradeTerm = selected
        let cached = cachedGradesFor(selected)
        if !forceRefresh, let cached {
            gradesState = fallbackGrades(selected, cached: cached) ?? .empty
            return
        }
        if !loggedIn && !(autoLoginEnabled && hasSavedCredentials) {
            openLogin { [weak self] in self?.loadGrades(term: selected, forceRefresh: true) }
            return
        }
        gradesState = .loading
        Task { [weak self] in
            guard let self else { return }
            switch await self.repo.fetchGrades(selected) {
            case .ok(let items):
                self.loggedIn = true
                self.account = self.repo.account
                self.gradesState = .success(
                    GradesSuccess(
                        term: selected,
                        items: items,
                        summary: summarizeGrades(items),
                        fromCache: false,
                        fetchedAt: Date().timeIntervalSince1970
                    )
                )
            case .needsLogin:
                self.loggedIn = false
                self.gradesState = self.fallbackGrades(selected, cached: cached) ?? .needsLogin
                self.openLogin { [weak self] in self?.loadGrades(term: selected, forceRefresh: true) }
            case .needCaptcha(let image, let message):
                self.loggedIn = false
                self.gradesState = self.fallbackGrades(selected, cached: cached) ?? .needsLogin
                self.loginState = .needCaptcha(image, message)
                self.afterLogin = { [weak self] in self?.loadGrades(term: selected, forceRefresh: true) }
                self.loginVisible = true
            case .badCredential(let message):
                self.loggedIn = false
                self.autoLoginEnabled = false
                self.hasSavedCredentials = false
                self.gradesState = self.fallbackGrades(selected, cached: cached) ?? .error("自动登录失败：\(message)")
            case .error(let message):
                self.gradesState = self.fallbackGrades(selected, cached: cached) ?? .error(message)
            }
        }
    }

    func logout() {
        repo.logout()
        loggedIn = false
        autoLoginEnabled = false
        hasSavedCredentials = false
        loginVisible = false
        loginState = .idle
        gradesState = .empty
        gradeTerm = nil
    }
}
