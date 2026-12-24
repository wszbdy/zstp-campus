package com.zstp.campus.ui.jw

import android.app.Application
import android.graphics.BitmapFactory
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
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
import com.zstp.campus.data.jw.academicTermOf
import com.zstp.campus.data.jw.currentTeachingWeek
import com.zstp.campus.data.jw.parseGrades
import com.zstp.campus.data.jw.parsePeriodTimes
import com.zstp.campus.data.jw.parseSemesterCalendar
import com.zstp.campus.data.jw.parseStartDateFromSchedule
import com.zstp.campus.data.jw.parseTimetable
import com.zstp.campus.data.jw.periodTimes
import com.zstp.campus.data.jw.recentTerms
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
 * Holds the Zhengfang session state for the whole app.
 * Passwords are never sent anywhere; the account + password are stored locally (password encrypted
 * with the Android Keystore) so an expired session can silently log in again when importing.
 */
class JwViewModel(app: Application) : AndroidViewModel(app) {
    private val repo = JwRepository(app)
    private val today: LocalDate = LocalDate.now()

    val currentTerm: JwTerm = academicTermOf(today)
    val defaultGradeTerm: JwTerm = com.zstp.campus.data.jw.previousTerm(currentTerm)

    /** Term chips, newest first, including the in-progress term. */
    val terms: List<JwTerm> = buildList {
        add(currentTerm)
        var t = defaultGradeTerm
        repeat(4) {
            add(t)
            t = com.zstp.campus.data.jw.previousTerm(t)
        }
    }

    var loggedIn by mutableStateOf(repo.hasSession)
        private set
    var account by mutableStateOf(repo.account)
        private set
    var week by mutableStateOf(1)
        private set

    /** Current teaching week derived from the 校历 start date; null when unavailable. */
    var currentWeek by mutableStateOf<Int?>(null)
        private set

    var scheduleState by mutableStateOf<ScheduleUiState>(ScheduleUiState.Empty)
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
        repo.cachedSchedule()?.let { cached ->
            val slots = parseTimetable(cached.raw)
            val times = cached.periodRaw?.let(::parsePeriodTimes)?.takeIf { it.isNotEmpty() } ?: periodTimes
            val originalCalendar = cached.calendarRaw?.let(::parseSemesterCalendar)
            val fallbackStart = parseStartDateFromSchedule(cached.raw)
            val calendar = when {
                originalCalendar?.startDate != null -> originalCalendar
                fallbackStart != null -> SemesterCalendar(fallbackStart, originalCalendar?.totalWeeks)
                else -> originalCalendar
            }
            scheduleState = ScheduleUiState.Success(
                term = cached.term,
                slots = slots,
                fetchedAt = cached.fetchedAt,
                fromCache = true,
                periodTimes = times,
                calendar = calendar,
            )
            val maxWeek = maxWeekOf(slots, calendar)
            currentWeek = computeCurrentWeek(slots, calendar)
            // Today/课表 follow the week the user last swiped to; the date-derived current week is
            // only the first-launch default and the reference for the "非本周" badge.
            week = (repo.lastSelectedWeek ?: currentWeek ?: 1).coerceIn(1, maxWeek)
            // Old caches (before v0.2.1) lack 校历/作息: refresh them in the background so the
            // app opens on the real current week without forcing a re-import.
            if (calendar?.startDate == null && loggedIn) {
                viewModelScope.launch {
                    repo.refreshScheduleMeta(cached.term)?.let { applyMeta(it) }
                }
            }
        }
    }

    private fun maxWeekOf(slots: List<CourseSlot>, calendar: SemesterCalendar?): Int =
        (slots.flatMap { it.weeks }.maxOrNull() ?: calendar?.totalWeeks ?: 20).coerceAtLeast(1)

    private fun computeCurrentWeek(slots: List<CourseSlot>, calendar: SemesterCalendar?): Int? {
        val start = calendar?.startDate ?: return null
        return currentTeachingWeek(today, start).coerceIn(1, maxWeekOf(slots, calendar))
    }

    private fun applyMeta(meta: ScheduleMeta) {
        val cur = scheduleState as? ScheduleUiState.Success ?: return
        val calendar = meta.calendar ?: cur.calendar
        scheduleState = cur.copy(
            periodTimes = meta.periodTimes ?: cur.periodTimes,
            calendar = calendar,
        )
        computeCurrentWeek(cur.slots, calendar)?.let { computed ->
            currentWeek = computed
            // Only default to the date-derived week when the user has not chosen a week yet.
            if (repo.lastSelectedWeek == null) {
                week = computed
                repo.lastSelectedWeek = computed
            }
        }
    }

    fun selectWeek(value: Int) {
        val maxWeek = when (val s = scheduleState) {
            is ScheduleUiState.Success -> maxWeekOf(s.slots, s.calendar)
            else -> Int.MAX_VALUE
        }
        week = value.coerceIn(1, maxWeek.coerceAtLeast(1))
        repo.lastSelectedWeek = week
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

    fun submitLogin(usernameInput: String, password: String, captcha: String?) {
        val username = usernameInput.trim()
        if (username.isEmpty() || password.isEmpty()) {
            loginState = LoginUiState.Error("请输入学号和密码")
            return
        }
        if (loginState is LoginUiState.Loading) return
        loginState = LoginUiState.Loading
        viewModelScope.launch {
            when (val outcome = repo.login(username, password, captcha)) {
                is LoginOutcome.Success -> {
                    loggedIn = true
                    account = username
                    loginVisible = false
                    loginState = LoginUiState.Idle
                    val next = afterLogin
                    afterLogin = null
                    next?.invoke()
                }
                is LoginOutcome.NeedCaptcha -> {
                    val bitmap = runCatching {
                        BitmapFactory.decodeByteArray(outcome.image, 0, outcome.image.size)?.asImageBitmap()
                    }.getOrNull()
                    loginState = LoginUiState.NeedCaptcha(bitmap, outcome.message)
                }
                is LoginOutcome.Error -> loginState = LoginUiState.Error(outcome.message)
            }
        }
    }

    fun importSchedule() {
        if (scheduleState is ScheduleUiState.Loading) return
        if (loggedIn) {
            scheduleState = ScheduleUiState.Loading
            viewModelScope.launch { fetchScheduleFlow(retryWithAutoLogin = true) }
            return
        }
        val creds = repo.loadCredentials()
        if (creds != null) {
            scheduleState = ScheduleUiState.Loading
            viewModelScope.launch { autoLoginThenFetch(creds) }
        } else {
            openLogin { importSchedule() }
        }
    }

    private suspend fun fetchScheduleFlow(retryWithAutoLogin: Boolean) {
        when (val result = repo.fetchSchedule(currentTerm)) {
            is JwResult.Ok -> {
                val bundle = result.value
                val computedWeek = computeCurrentWeek(bundle.slots, bundle.calendar)
                currentWeek = computedWeek
                week = computedWeek ?: 1
                repo.lastSelectedWeek = week
                scheduleState = ScheduleUiState.Success(
                    term = currentTerm,
                    slots = bundle.slots,
                    fetchedAt = System.currentTimeMillis(),
                    periodTimes = bundle.periodTimes,
                    calendar = bundle.calendar,
                )
            }
            JwResult.NeedsLogin -> {
                loggedIn = false
                if (retryWithAutoLogin) {
                    val creds = repo.loadCredentials()
                    if (creds != null) {
                        autoLoginThenFetch(creds)
                    } else {
                        scheduleState = ScheduleUiState.NeedsLogin
                        openLogin { importSchedule() }
                    }
                } else {
                    scheduleState = ScheduleUiState.NeedsLogin
                }
            }
            is JwResult.Error -> scheduleState = ScheduleUiState.Error(result.message)
        }
    }

    /** Logs in with the locally saved credentials, then imports the timetable (retrying once). */
    private suspend fun autoLoginThenFetch(creds: Pair<String, String>) {
        when (val outcome = repo.login(creds.first, creds.second, null)) {
            is LoginOutcome.Success -> {
                loggedIn = true
                account = creds.first
                fetchScheduleFlow(retryWithAutoLogin = false)
            }
            is LoginOutcome.NeedCaptcha -> {
                loggedIn = false
                scheduleState = ScheduleUiState.NeedsLogin
                val bitmap = runCatching {
                    BitmapFactory.decodeByteArray(outcome.image, 0, outcome.image.size)?.asImageBitmap()
                }.getOrNull()
                loginState = LoginUiState.NeedCaptcha(bitmap, outcome.message)
                afterLogin = { importSchedule() }
                loginVisible = true
            }
            is LoginOutcome.Error -> {
                loggedIn = false
                scheduleState = ScheduleUiState.NeedsLogin
                loginState = LoginUiState.Error("自动登录失败：${outcome.message}")
                afterLogin = { importSchedule() }
                loginVisible = true
            }
        }
    }

    fun savedLoginCredential(): Pair<String, String>? = repo.loadCredentials()

    private fun cachedGradesFor(term: JwTerm): Pair<List<GradeItem>, Long>? {
        val cached = repo.cachedGrades(term) ?: return null
        val items = parseGrades(cached.raw)
        // Published grades never change: a cached non-empty term is shown without any network call.
        // An empty cached result means "not released yet", so it is re-queried next time.
        return if (items.isNotEmpty()) items to cached.fetchedAt else null
    }

    fun loadGrades(term: JwTerm = gradeTerm ?: defaultGradeTerm, forceRefresh: Boolean = false) {
        gradeTerm = term
        val cached = cachedGradesFor(term)
        if (!forceRefresh && cached != null) {
            gradesState = GradesUiState.Success(
                term = term,
                items = cached.first,
                summary = summarizeGrades(cached.first),
                fromCache = true,
                fetchedAt = cached.second,
            )
            return
        }
        if (!loggedIn) {
            openLogin { loadGrades(term, forceRefresh = true) }
            return
        }
        gradesState = GradesUiState.Loading
        viewModelScope.launch {
            when (val result = repo.fetchGrades(term)) {
                is JwResult.Ok -> {
                    val items = result.value
                    gradesState = GradesUiState.Success(
                        term = term,
                        items = items,
                        summary = summarizeGrades(items),
                        fetchedAt = System.currentTimeMillis(),
                    )
                }
                JwResult.NeedsLogin -> {
                    loggedIn = false
                    gradesState = cached?.let {
                        GradesUiState.Success(term, it.first, summarizeGrades(it.first), fromCache = true, fetchedAt = it.second)
                    } ?: GradesUiState.NeedsLogin
                }
                is JwResult.Error -> {
                    gradesState = cached?.let {
                        GradesUiState.Success(term, it.first, summarizeGrades(it.first), fromCache = true, fetchedAt = it.second)
                    } ?: GradesUiState.Error(result.message)
                }
            }
        }
    }

    fun loadExams(term: JwTerm = examTerm ?: currentTerm) {
        examTerm = term
        if (!loggedIn) {
            openLogin { loadExams(term) }
            return
        }
        examsState = ExamsUiState.Loading
        viewModelScope.launch {
            when (val result = repo.fetchExams(term)) {
                is JwResult.Ok -> examsState = ExamsUiState.Success(term, result.value)
                JwResult.NeedsLogin -> {
                    loggedIn = false
                    examsState = ExamsUiState.NeedsLogin
                }
                is JwResult.Error -> examsState = ExamsUiState.Error(result.message)
            }
        }
    }

    fun logout() {
        repo.logout()
        loggedIn = false
        loginVisible = false
        loginState = LoginUiState.Idle
        gradesState = GradesUiState.Empty
        examsState = ExamsUiState.Empty
        // The imported timetable is local cache and stays viewable offline.
        gradeTerm = null
        examTerm = null
    }
}
