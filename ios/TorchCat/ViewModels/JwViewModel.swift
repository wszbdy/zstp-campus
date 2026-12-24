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

/// Holds the Zhengfang session state for the whole app.
/// The account + password are stored in the Keychain so an expired session can silently log in
/// again when importing the timetable.
@MainActor
final class JwViewModel: ObservableObject {
    private let repo = JwRepository()

    let today: Date
    let currentTerm: JwTerm
    let defaultGradeTerm: JwTerm
    let terms: [JwTerm]

    @Published var loggedIn: Bool
    @Published var account: String
    @Published var week: Int = 1
    @Published var currentWeek: Int?
    @Published var scheduleState: ScheduleUiState = .empty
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
        loadCachedSchedule()
    }

    private func maxWeekOf(_ slots: [CourseSlot], _ calendar: SemesterCalendar?) -> Int {
        let fromSlots = slots.flatMap { $0.weeks }.max() ?? calendar?.totalWeeks ?? 20
        return max(1, fromSlots)
    }

    private func computeCurrentWeek(_ slots: [CourseSlot], _ calendar: SemesterCalendar?) -> Int? {
        guard let start = calendar?.startDate else { return nil }
        return min(max(currentTeachingWeek(today, start), 1), maxWeekOf(slots, calendar))
    }

    private func loadCachedSchedule() {
        guard let cached = repo.cachedSchedule() else { return }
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
        scheduleState = .success(
            ScheduleSuccess(
                term: cached.term,
                slots: slots,
                fetchedAt: cached.fetchedAt,
                fromCache: true,
                periodTimes: times,
                calendar: calendar
            )
        )
        let maxWeek = maxWeekOf(slots, calendar)
        currentWeek = computeCurrentWeek(slots, calendar)
        week = min(max(repo.lastSelectedWeek ?? currentWeek ?? 1, 1), maxWeek)
        if calendar?.startDate == nil && loggedIn {
            let term = cached.term
            Task { [weak self] in
                guard let self else { return }
                if let meta = await self.repo.refreshScheduleMeta(term) {
                    self.applyMeta(meta)
                }
            }
        }
    }

    private func applyMeta(_ meta: ScheduleMeta) {
        guard case .success(let current) = scheduleState else { return }
        let calendar = meta.calendar ?? current.calendar
        scheduleState = .success(
            ScheduleSuccess(
                term: current.term,
                slots: current.slots,
                fetchedAt: current.fetchedAt,
                fromCache: current.fromCache,
                periodTimes: meta.periodTimes ?? current.periodTimes,
                calendar: calendar
            )
        )
        if let computed = computeCurrentWeek(current.slots, calendar) {
            currentWeek = computed
            if repo.lastSelectedWeek == nil {
                week = computed
                repo.lastSelectedWeek = computed
            }
        }
    }

    func selectWeek(_ value: Int) {
        let maxWeek: Int
        if case .success(let success) = scheduleState {
            maxWeek = maxWeekOf(success.slots, success.calendar)
        } else {
            maxWeek = Int.max
        }
        week = min(max(value, 1), max(1, maxWeek))
        repo.lastSelectedWeek = week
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

    func submitLogin(usernameInput: String, password: String, captcha: String?) {
        let username = usernameInput.trimmingCharacters(in: .whitespacesAndNewlines)
        if username.isEmpty || password.isEmpty {
            loginState = .error("请输入学号和密码")
            return
        }
        if case .loading = loginState { return }
        loginState = .loading
        Task { [weak self] in
            guard let self else { return }
            let outcome = await self.repo.login(username: username, password: password, captcha: captcha)
            switch outcome {
            case .success:
                self.loggedIn = true
                self.account = username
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

    func importSchedule() {
        if case .loading = scheduleState { return }
        if loggedIn {
            scheduleState = .loading
            Task { [weak self] in
                await self?.fetchScheduleFlow(retryWithAutoLogin: true)
            }
            return
        }
        if let creds = repo.loadCredentials() {
            scheduleState = .loading
            Task { [weak self] in
                await self?.autoLoginThenFetch(creds)
            }
        } else {
            openLogin { [weak self] in self?.importSchedule() }
        }
    }

    private func fetchScheduleFlow(retryWithAutoLogin: Bool) async {
        let result = await repo.fetchSchedule(currentTerm)
        switch result {
        case .ok(let bundle):
            let computed = computeCurrentWeek(bundle.slots, bundle.calendar)
            currentWeek = computed
            week = computed ?? 1
            repo.lastSelectedWeek = week
            scheduleState = .success(
                ScheduleSuccess(
                    term: currentTerm,
                    slots: bundle.slots,
                    fetchedAt: Date().timeIntervalSince1970,
                    fromCache: false,
                    periodTimes: bundle.periodTimes,
                    calendar: bundle.calendar
                )
            )
        case .needsLogin:
            loggedIn = false
            if retryWithAutoLogin, let creds = repo.loadCredentials() {
                await autoLoginThenFetch(creds)
            } else {
                scheduleState = .needsLogin
            }
        case .error(let message):
            scheduleState = .error(message)
        }
    }

    /// Logs in with the locally saved credentials, then imports the timetable (retrying once).
    private func autoLoginThenFetch(_ creds: (username: String, password: String)) async {
        let outcome = await repo.login(username: creds.username, password: creds.password, captcha: nil)
        switch outcome {
        case .success:
            loggedIn = true
            account = creds.username
            await fetchScheduleFlow(retryWithAutoLogin: false)
        case .needCaptcha(let image, let message):
            loggedIn = false
            scheduleState = .needsLogin
            loginState = .needCaptcha(image, message)
            afterLogin = { [weak self] in self?.importSchedule() }
            loginVisible = true
        case .error(let message):
            loggedIn = false
            scheduleState = .needsLogin
            loginState = .error("自动登录失败：\(message)")
            afterLogin = { [weak self] in self?.importSchedule() }
            loginVisible = true
        }
    }

    func savedLoginCredential() -> (username: String, password: String)? {
        repo.loadCredentials()
    }

    private func cachedGradesFor(_ term: JwTerm) -> ([GradeItem], Double)? {
        guard let cached = repo.cachedGrades(term) else { return nil }
        let items = parseGrades(cached.raw)
        return items.isEmpty ? nil : (items, cached.fetchedAt)
    }

    func loadGrades(term: JwTerm? = nil, forceRefresh: Bool = false) {
        let selected = term ?? gradeTerm ?? defaultGradeTerm
        gradeTerm = selected
        let cached = cachedGradesFor(selected)
        if !forceRefresh, let cached {
            gradesState = .success(
                GradesSuccess(
                    term: selected,
                    items: cached.0,
                    summary: summarizeGrades(cached.0),
                    fromCache: true,
                    fetchedAt: cached.1
                )
            )
            return
        }
        if !loggedIn {
            openLogin { [weak self] in self?.loadGrades(term: selected, forceRefresh: true) }
            return
        }
        gradesState = .loading
        Task { [weak self] in
            guard let self else { return }
            let result = await self.repo.fetchGrades(selected)
            switch result {
            case .ok(let items):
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
                if let cached {
                    self.gradesState = .success(
                        GradesSuccess(
                            term: selected, items: cached.0, summary: summarizeGrades(cached.0),
                            fromCache: true, fetchedAt: cached.1
                        )
                    )
                } else {
                    self.gradesState = .needsLogin
                }
            case .error(let message):
                if let cached {
                    self.gradesState = .success(
                        GradesSuccess(
                            term: selected, items: cached.0, summary: summarizeGrades(cached.0),
                            fromCache: true, fetchedAt: cached.1
                        )
                    )
                } else {
                    self.gradesState = .error(message)
                }
            }
        }
    }

    func logout() {
        repo.logout()
        loggedIn = false
        loginVisible = false
        loginState = .idle
        gradesState = .empty
        gradeTerm = nil
    }
}
