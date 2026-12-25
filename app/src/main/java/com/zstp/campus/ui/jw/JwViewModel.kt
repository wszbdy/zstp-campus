package com.zstp.campus.ui.jw

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.zstp.campus.data.auth.SessionCheckGate
import com.zstp.campus.data.jw.CachedSchedule
import com.zstp.campus.data.jw.CourseSlot
import com.zstp.campus.data.jw.ExamItem
import com.zstp.campus.data.jw.GradeItem
import com.zstp.campus.data.jw.GradeSummary
import com.zstp.campus.data.jw.JwRepository
import com.zstp.campus.data.jw.JwResult
import com.zstp.campus.data.jw.JwTerm
import com.zstp.campus.data.jw.LoginOutcome
import com.zstp.campus.data.jw.PeriodTime
import com.zstp.campus.data.jw.ScheduleMeta
import com.zstp.campus.data.jw.SemesterCalendar
import com.zstp.campus.data.jw.SessionOutcome
import com.zstp.campus.data.jw.academicTermOf
import com.zstp.campus.data.jw.currentTeachingWeek
import com.zstp.campus.data.jw.defaultWeekForTerm
import com.zstp.campus.data.jw.parseGrades
import com.zstp.campus.data.jw.parsePeriodTimes
import com.zstp.campus.data.jw.parseSemesterCalendar
import com.zstp.campus.data.jw.parseStartDateFromSchedule
import com.zstp.campus.data.jw.parseTimetable
import com.zstp.campus.data.jw.periodTimes
import com.zstp.campus.data.jw.previousTerm
import com.zstp.campus.data.jw.summarizeGrades
import kotlinx.coroutines.launch
import java.time.LocalDate

sealed interface ScheduleUiState {
    data object Empty : ScheduleUiState
    data object Loading : ScheduleUiState
    data class Success(
        val term: JwTerm,
        val slots: List<CourseSlot>,
        val fetchedAt: Long,
        val fromCache: Boolean = false,
        val periodTimes: Map<Int, PeriodTime> = emptyMap(),
        val calendar: SemesterCalendar? = null,
    ) : ScheduleUiState
    data class Error(val message: String) : ScheduleUiState
    data object NeedsLogin : ScheduleUiState
}

sealed interface GradesUiState {
    data object Empty : GradesUiState
    data object Loading : GradesUiState
    data class Success(
        val term: JwTerm,
        val items: List<GradeItem>,
        val summary: GradeSummary,
        val fromCache: Boolean = false,
        val fetchedAt: Long = 0L,
    ) : GradesUiState
    data class Error(val message: String) : GradesUiState
    data object NeedsLogin : GradesUiState
}

sealed interface ExamsUiState {
    data object Empty : ExamsUiState
    data object Loading : ExamsUiState
    data class Success(val term: JwTerm, val items: List<ExamItem>) : ExamsUiState
    data class Error(val message: String) : ExamsUiState
    data object NeedsLogin : ExamsUiState
}

sealed interface LoginUiState {
    data object Idle : LoginUiState
    data object Loading : LoginUiState
    data class NeedCaptcha(val image: ImageBitmap?, val message: String) : LoginUiState
    data class Error(val message: String) : LoginUiState
}

/**
 * Holds Zhengfang session/timetable state. Today tab and Schedule tab keep separate state so
 * browsing a past term never leaks into Today's current-term courses.
 */
class JwViewModel(app: Application) : AndroidViewModel(app) {
    private val repo = JwRepository(app)
    private val today: LocalDate = LocalDate.now()
    private val sessionGate = SessionCheckGate(60_000L)
    private var sessionChecking = false

    val currentTerm: JwTerm = academicTermOf(today)
    val defaultGradeTerm: JwTerm = previousTerm(currentTerm)

    /** Term chips, newest first, including the in-progress term. */
    val terms: List<JwTerm> = buildList {
        add(currentTerm)
        var t = defaultGradeTerm
        repeat(4) {
            add(t)
            t = previousTerm(t)
        }
    }

    var loggedIn by mutableStateOf(repo.hasSession)
        private set
    var account by mutableStateOf(repo.account)
        private set
    var autoLoginEnabled by mutableStateOf(repo.autoLoginEnabled)
        private set
    var hasSavedCredentials by mutableStateOf(repo.hasStoredCredentials())
        private set

    // Today tab state — always bound to currentTerm.
    var todayScheduleState by mutableStateOf<ScheduleUiState>(ScheduleUiState.Empty)
        private set
    var todayWeek by mutableStateOf(1)
        private set
    var todayCurrentWeek by mutableStateOf<Int?>(null)
        private set

    // Schedule tab state — follows selectedScheduleTerm.
    var selectedScheduleTerm by mutableStateOf(currentTerm)
        private set
    var scheduleState by mutableStateOf<ScheduleUiState>(ScheduleUiState.Empty)
        private set
    var scheduleWeek by mutableStateOf(1)
        private set
    var scheduleCurrentWeek by mutableStateOf<Int?>(null)
        private set
    var savedTerms by mutableStateOf<Set<JwTerm>>(emptySet())
        private set

    var gradesState by mutableStateOf<GradesUiState>(GradesUiState.Empty)
        private set
    var examsState by mutableStateOf<ExamsUiState>(ExamsUiState.Empty)
        private set

    var gradeTerm by mutableStateOf<JwTerm?>(null)
        private set
    var examTerm by mutableStateOf<JwTerm?>(null)
        private set

    var loginVisible by mutableStateOf(false)
        private set
    var loginState by mutableStateOf<LoginUiState>(LoginUiState.Idle)
        private set

    private var afterLogin: (() -> Unit)? = null

    init {
        savedTerms = repo.savedScheduleTerms()
        val cached = repo.cachedSchedule(currentTerm)
        if (cached != null) {
            val success = parseCached(cached)
            applySuccessToToday(success)
            scheduleState = success
            scheduleWeek = todayWeek
            scheduleCurrentWeek = todayCurrentWeek
            if (success.calendar?.startDate == null && loggedIn) {
                viewModelScope.launch {
                    repo.refreshScheduleMeta(currentTerm)?.let { applyMeta(currentTerm, it) }
                }
            }
        }
    }

    private fun parseCached(cached: CachedSchedule): ScheduleUiState.Success {
        val slots = parseTimetable(cached.raw)
        val times = cached.periodRaw?.let(::parsePeriodTimes)?.takeIf { it.isNotEmpty() } ?: periodTimes
        val originalCalendar = cached.calendarRaw?.let(::parseSemesterCalendar)
        val fallbackStart = parseStartDateFromSchedule(cached.raw)
        val calendar = when {
            originalCalendar?.startDate != null -> originalCalendar
            fallbackStart != null -> SemesterCalendar(fallbackStart, originalCalendar?.totalWeeks)
            else -> originalCalendar
        }
        return ScheduleUiState.Success(
            term = cached.term,
            slots = slots,
            fetchedAt = cached.fetchedAt,
            fromCache = true,
            periodTimes = times,
            calendar = calendar,
        )
    }

    private fun maxWeekOf(slots: List<CourseSlot>, calendar: SemesterCalendar?): Int =
        (slots.flatMap { it.weeks }.maxOrNull() ?: calendar?.totalWeeks ?: 20).coerceAtLeast(1)

    private fun computeCurrentWeek(slots: List<CourseSlot>, calendar: SemesterCalendar?): Int? {
        val start = calendar?.startDate ?: return null
        return currentTeachingWeek(today, start).coerceIn(1, maxWeekOf(slots, calendar))
    }

    private fun computeWeekForTerm(term: JwTerm, slots: List<CourseSlot>, calendar: SemesterCalendar?): Int? {
        val start = calendar?.startDate ?: return null
        val week = currentTeachingWeek(today, start)
        if (term != currentTerm && week !in 1..maxWeekOf(slots, calendar)) return null
        return week.coerceIn(1, maxWeekOf(slots, calendar))
    }

    private fun applySuccessToToday(success: ScheduleUiState.Success) {
        todayScheduleState = success
        todayCurrentWeek = computeCurrentWeek(success.slots, success.calendar)
        todayWeek = defaultWeekForTerm(
            term = currentTerm,
            currentTerm = currentTerm,
            slots = success.slots,
            calendar = success.calendar,
            today = today,
            lastSelectedWeek = repo.lastSelectedWeek,
        )
    }

    private fun applyMeta(term: JwTerm, meta: ScheduleMeta) {
        if (term == currentTerm) {
            val cur = todayScheduleState as? ScheduleUiState.Success ?: return
            val calendar = meta.calendar ?: cur.calendar
            val updated = cur.copy(
                periodTimes = meta.periodTimes ?: cur.periodTimes,
                calendar = calendar,
            )
            todayScheduleState = updated
            computeCurrentWeek(updated.slots, calendar)?.let { computed ->
                todayCurrentWeek = computed
                if (repo.lastSelectedWeek == null) {
                    todayWeek = computed
                    repo.lastSelectedWeek = computed
                    if (selectedScheduleTerm == currentTerm) scheduleWeek = computed
                }
            }
            if (selectedScheduleTerm == currentTerm) {
                scheduleState = updated
                scheduleCurrentWeek = todayCurrentWeek
            }
        } else if (selectedScheduleTerm == term) {
            val cur = scheduleState as? ScheduleUiState.Success ?: return
            val calendar = meta.calendar ?: cur.calendar
            scheduleState = cur.copy(
                periodTimes = meta.periodTimes ?: cur.periodTimes,
                calendar = calendar,
            )
            scheduleCurrentWeek = computeWeekForTerm(term, cur.slots, calendar)
        }
    }

    fun selectScheduleTerm(term: JwTerm) {
        if (selectedScheduleTerm == term && scheduleState is ScheduleUiState.Success) return
        selectedScheduleTerm = term
        val cached = repo.cachedSchedule(term)
        if (cached != null) {
            val success = parseCached(cached)
            scheduleState = success
            scheduleCurrentWeek = computeWeekForTerm(term, success.slots, success.calendar)
            scheduleWeek = if (term == currentTerm) {
                applySuccessToToday(success)
                todayWeek
            } else {
                defaultWeekForTerm(term, currentTerm, success.slots, success.calendar, today, null)
            }
            return
        }
        scheduleState = ScheduleUiState.Empty
        scheduleWeek = 1
        scheduleCurrentWeek = null
        importSchedule(term)
    }

    fun selectScheduleWeek(value: Int) {
        val maxWeek = (scheduleState as? ScheduleUiState.Success)?.let { maxWeekOf(it.slots, it.calendar) } ?: Int.MAX_VALUE
        val clamped = value.coerceIn(1, maxWeek.coerceAtLeast(1))
        scheduleWeek = clamped
        if (selectedScheduleTerm == currentTerm) {
            todayWeek = clamped.coerceIn(1, maxWeek.coerceAtLeast(1))
            repo.lastSelectedWeek = todayWeek
        }
    }

    /** Startup / ON_START probe with 60s debounce; completely async and silent when offline. */
    fun checkSessionOnStart() {
        val now = System.currentTimeMillis()
        if (!sessionGate.shouldCheck(now, repo.lastSessionCheckAt, sessionChecking)) return
        if (!repo.hasSession && (!autoLoginEnabled || !hasSavedCredentials)) {
            repo.lastSessionCheckAt = now
            return
        }
        sessionChecking = true
        viewModelScope.launch {
            try {
                when (val outcome = repo.checkSession()) {
                    SessionOutcome.Valid -> {
                        loggedIn = true
                        account = repo.account
                    }
                    SessionOutcome.ReloggedIn -> {
                        loggedIn = true
                        account = repo.account
                        autoLoginEnabled = repo.autoLoginEnabled
                        hasSavedCredentials = repo.hasStoredCredentials()
                    }
                    SessionOutcome.NoCredentials -> {
                        loggedIn = false
                        autoLoginEnabled = repo.autoLoginEnabled
                        hasSavedCredentials = repo.hasStoredCredentials()
                    }
                    is SessionOutcome.NeedCaptcha -> {
                        loggedIn = false
                        val bitmap = repo.decodeCaptcha(outcome.image)
                        loginState = LoginUiState.NeedCaptcha(bitmap, outcome.message)
                        loginVisible = true
                    }
                    is SessionOutcome.BadCredential -> {
                        loggedIn = false
                        autoLoginEnabled = false
                        hasSavedCredentials = false
                    }
                    is SessionOutcome.Error -> Unit // offline/timeout: keep credentials and cached data silently
                }
            } finally {
                sessionChecking = false
                repo.lastSessionCheckAt = System.currentTimeMillis()
            }
        }
    }

    fun openLogin(onSuccess: (() -> Unit)? = null) {
        afterLogin = onSuccess
        loginState = LoginUiState.Idle
        loginVisible = true
    }

    fun dismissLogin() {
        loginVisible = false
        loginState = LoginUiState.Idle
        afterLogin = null
    }

    fun clearLoginError() {
        if (loginState is LoginUiState.Error) loginState = LoginUiState.Idle
    }

    /** Called when another flow (power SSO reusing JW credentials) found the JW password invalid. */
    fun markCredentialInvalidated() {
        repo.clearCredentials()
        repo.autoLoginEnabled = false
        autoLoginEnabled = false
        hasSavedCredentials = false
    }

    fun updateAutoLoginEnabled(enabled: Boolean) {
        if (enabled) {
            repo.autoLoginEnabled = true
        } else {
            repo.autoLoginEnabled = false
            repo.clearCredentials()
            hasSavedCredentials = false
        }
        autoLoginEnabled = repo.autoLoginEnabled
    }

    fun submitLogin(usernameInput: String, password: String, captcha: String?, remember: Boolean = true) {
        val username = usernameInput.trim()
        if (username.isEmpty() || password.isEmpty()) {
            loginState = LoginUiState.Error("请输入学号和密码")
            return
        }
        if (loginState is LoginUiState.Loading) return
        loginState = LoginUiState.Loading
        viewModelScope.launch {
            when (val outcome = repo.login(username, password, captcha, remember)) {
                is LoginOutcome.Success -> {
                    loggedIn = true
                    account = username
                    autoLoginEnabled = repo.autoLoginEnabled
                    hasSavedCredentials = repo.hasStoredCredentials()
                    loginVisible = false
                    loginState = LoginUiState.Idle
                    val next = afterLogin
                    afterLogin = null
                    next?.invoke()
                }
                is LoginOutcome.NeedCaptcha -> {
                    val bitmap = repo.decodeCaptcha(outcome.image)
                    loginState = LoginUiState.NeedCaptcha(bitmap, outcome.message)
                }
                is LoginOutcome.Error -> loginState = LoginUiState.Error(outcome.message)
            }
        }
    }

    fun savedLoginCredential(): Pair<String, String>? = repo.loadCredentials()

    fun importSchedule(term: JwTerm = currentTerm) {
        val affectsToday = term == currentTerm
        if (affectsToday) {
            if (todayScheduleState is ScheduleUiState.Loading) return
            todayScheduleState = ScheduleUiState.Loading
            if (selectedScheduleTerm == currentTerm) scheduleState = ScheduleUiState.Loading
        } else {
            if (selectedScheduleTerm == term && scheduleState is ScheduleUiState.Loading) return
            if (selectedScheduleTerm == term) scheduleState = ScheduleUiState.Loading
        }
        viewModelScope.launch { fetchScheduleFlow(term, affectsToday) }
    }

    private suspend fun fetchScheduleFlow(term: JwTerm, affectsToday: Boolean) {
        when (val result = repo.fetchSchedule(term)) {
            is JwResult.Ok -> {
                loggedIn = true
                account = repo.account
                val bundle = result.value
                val success = ScheduleUiState.Success(
                    term = term,
                    slots = bundle.slots,
                    fetchedAt = System.currentTimeMillis(),
                    fromCache = false,
                    periodTimes = bundle.periodTimes,
                    calendar = bundle.calendar,
                )
                savedTerms = repo.savedScheduleTerms()
                if (affectsToday) {
                    todayScheduleState = success
                    todayCurrentWeek = computeCurrentWeek(bundle.slots, bundle.calendar)
                    todayWeek = (todayCurrentWeek ?: 1).coerceIn(1, maxWeekOf(bundle.slots, bundle.calendar))
                    repo.lastSelectedWeek = todayWeek
                    if (selectedScheduleTerm == currentTerm) {
                        scheduleState = success
                        scheduleCurrentWeek = todayCurrentWeek
                        scheduleWeek = todayWeek
                    }
                }
                if (selectedScheduleTerm == term) {
                    scheduleState = success
                    scheduleCurrentWeek = computeWeekForTerm(term, bundle.slots, bundle.calendar)
                    scheduleWeek = if (term == currentTerm) {
                        todayWeek
                    } else {
                        defaultWeekForTerm(term, currentTerm, bundle.slots, bundle.calendar, today, null)
                    }
                }
            }
            is JwResult.NeedsLogin -> {
                loggedIn = false
                setFailedState(term, affectsToday, ScheduleUiState.NeedsLogin)
                openLogin { importSchedule(term) }
            }
            is JwResult.NeedCaptcha -> {
                loggedIn = false
                setFailedState(term, affectsToday, ScheduleUiState.NeedsLogin)
                loginState = LoginUiState.NeedCaptcha(repo.decodeCaptcha(result.image), result.message)
                afterLogin = { importSchedule(term) }
                loginVisible = true
            }
            is JwResult.BadCredential -> {
                loggedIn = false
                autoLoginEnabled = false
                hasSavedCredentials = false
                setFailedState(term, affectsToday, ScheduleUiState.Error("自动登录失败：${result.message}"))
                loginState = LoginUiState.Error("自动登录失败：${result.message}")
                afterLogin = { importSchedule(term) }
                loginVisible = true
            }
            is JwResult.Error -> restoreCachedOrError(term, affectsToday, result.message)
        }
    }

    private fun setFailedState(term: JwTerm, affectsToday: Boolean, state: ScheduleUiState) {
        if (affectsToday) todayScheduleState = state
        if (selectedScheduleTerm == term) scheduleState = state
    }

    private fun restoreCachedOrError(term: JwTerm, affectsToday: Boolean, message: String) {
        val cached = repo.cachedSchedule(term)?.let { parseCached(it) }
        val state: ScheduleUiState = cached ?: ScheduleUiState.Error(message)
        if (affectsToday) todayScheduleState = state
        if (selectedScheduleTerm == term) scheduleState = state
    }

    private fun cachedGradesFor(term: JwTerm): Pair<List<GradeItem>, Long>? {
        val cached = repo.cachedGrades(term) ?: return null
        val items = parseGrades(cached.raw)
        return if (items.isNotEmpty()) items to cached.fetchedAt else null
    }

    private fun fallbackGrades(term: JwTerm, cached: Pair<List<GradeItem>, Long>?): GradesUiState? =
        cached?.let { GradesUiState.Success(term, it.first, summarizeGrades(it.first), fromCache = true, fetchedAt = it.second) }

    fun loadGrades(term: JwTerm = gradeTerm ?: defaultGradeTerm, forceRefresh: Boolean = false) {
        gradeTerm = term
        val cached = cachedGradesFor(term)
        if (!forceRefresh && cached != null) {
            gradesState = fallbackGrades(term, cached)!!
            return
        }
        if (!loggedIn && !(autoLoginEnabled && hasSavedCredentials)) {
            openLogin { loadGrades(term, forceRefresh = true) }
            return
        }
        gradesState = GradesUiState.Loading
        viewModelScope.launch {
            when (val result = repo.fetchGrades(term)) {
                is JwResult.Ok -> {
                    loggedIn = true
                    account = repo.account
                    val items = result.value
                    gradesState = GradesUiState.Success(
                        term = term,
                        items = items,
                        summary = summarizeGrades(items),
                        fetchedAt = System.currentTimeMillis(),
                    )
                }
                is JwResult.NeedsLogin -> {
                    loggedIn = false
                    gradesState = fallbackGrades(term, cached) ?: GradesUiState.NeedsLogin
                    openLogin { loadGrades(term, forceRefresh = true) }
                }
                is JwResult.NeedCaptcha -> {
                    loggedIn = false
                    gradesState = fallbackGrades(term, cached) ?: GradesUiState.NeedsLogin
                    loginState = LoginUiState.NeedCaptcha(repo.decodeCaptcha(result.image), result.message)
                    afterLogin = { loadGrades(term, forceRefresh = true) }
                    loginVisible = true
                }
                is JwResult.BadCredential -> {
                    loggedIn = false
                    autoLoginEnabled = false
                    hasSavedCredentials = false
                    gradesState = fallbackGrades(term, cached) ?: GradesUiState.Error("自动登录失败：${result.message}")
                }
                is JwResult.Error -> {
                    gradesState = fallbackGrades(term, cached) ?: GradesUiState.Error(result.message)
                }
            }
        }
    }

    fun loadExams(term: JwTerm = examTerm ?: currentTerm) {
        examTerm = term
        if (!loggedIn && !(autoLoginEnabled && hasSavedCredentials)) {
            openLogin { loadExams(term) }
            return
        }
        examsState = ExamsUiState.Loading
        viewModelScope.launch {
            when (val result = repo.fetchExams(term)) {
                is JwResult.Ok -> {
                    loggedIn = true
                    account = repo.account
                    examsState = ExamsUiState.Success(term, result.value)
                }
                is JwResult.NeedsLogin -> {
                    loggedIn = false
                    examsState = ExamsUiState.NeedsLogin
                    openLogin { loadExams(term) }
                }
                is JwResult.NeedCaptcha -> {
                    loggedIn = false
                    examsState = ExamsUiState.NeedsLogin
                    loginState = LoginUiState.NeedCaptcha(repo.decodeCaptcha(result.image), result.message)
                    afterLogin = { loadExams(term) }
                    loginVisible = true
                }
                is JwResult.BadCredential -> {
                    loggedIn = false
                    autoLoginEnabled = false
                    hasSavedCredentials = false
                    examsState = ExamsUiState.Error("自动登录失败：${result.message}")
                }
                is JwResult.Error -> examsState = ExamsUiState.Error(result.message)
            }
        }
    }

    fun logout() {
        repo.logout()
        loggedIn = false
        autoLoginEnabled = false
        hasSavedCredentials = false
        loginVisible = false
        loginState = LoginUiState.Idle
        gradesState = GradesUiState.Empty
        examsState = ExamsUiState.Empty
        gradeTerm = null
        examTerm = null
    }
}
