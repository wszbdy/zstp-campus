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
import com.zstp.campus.data.jw.SemesterCalendar
import com.zstp.campus.data.jw.academicTermOf
import com.zstp.campus.data.jw.currentTeachingWeek
import com.zstp.campus.data.jw.parsePeriodTimes
import com.zstp.campus.data.jw.parseSemesterCalendar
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
 * Passwords are never stored; only the session cookies and the account name are persisted.
 */
class JwViewModel(app: Application) : AndroidViewModel(app) {
    private val repo = JwRepository(app)
    private val today: LocalDate = LocalDate.now()

    val terms: List<JwTerm> = recentTerms(today)
    val currentTerm: JwTerm = academicTermOf(today)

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
            val calendar = cached.calendarRaw?.let(::parseSemesterCalendar)
            scheduleState = ScheduleUiState.Success(
                term = cached.term,
                slots = slots,
                fetchedAt = cached.fetchedAt,
                fromCache = true,
                periodTimes = times,
                calendar = calendar,
            )
            currentWeek = calendar?.startDate?.let { start ->
                val maxWeek = slots.flatMap { it.weeks }.maxOrNull() ?: calendar.totalWeeks ?: 20
                currentTeachingWeek(today, start).coerceIn(1, maxWeek.coerceAtLeast(1))
            }
            currentWeek?.let { week = it }
        }
    }

    fun selectWeek(value: Int) {
        week = value.coerceAtLeast(1)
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
        if (!loggedIn) {
            openLogin { importSchedule() }
            return
        }
        if (scheduleState is ScheduleUiState.Loading) return
        scheduleState = ScheduleUiState.Loading
        viewModelScope.launch {
            when (val result = repo.fetchSchedule(currentTerm)) {
                is JwResult.Ok -> {
                    val bundle = result.value
                    val slots = bundle.slots
                    val maxWeek = (slots.flatMap { it.weeks }.maxOrNull() ?: bundle.calendar.totalWeeks ?: 16)
                        .coerceAtLeast(1)
                    val computedWeek = bundle.calendar.startDate?.let { start ->
                        currentTeachingWeek(today, start).coerceIn(1, maxWeek)
                    }
                    currentWeek = computedWeek
                    week = computedWeek ?: 1
                    scheduleState = ScheduleUiState.Success(
                        term = currentTerm,
                        slots = slots,
                        fetchedAt = System.currentTimeMillis(),
                        periodTimes = bundle.periodTimes,
                        calendar = bundle.calendar,
                    )
                }
                JwResult.NeedsLogin -> {
                    loggedIn = false
                    scheduleState = ScheduleUiState.NeedsLogin
                }
                is JwResult.Error -> scheduleState = ScheduleUiState.Error(result.message)
            }
        }
    }

    fun loadGrades(term: JwTerm = gradeTerm ?: terms.first()) {
        gradeTerm = term
        if (!loggedIn) {
            openLogin { loadGrades(term) }
            return
        }
        gradesState = GradesUiState.Loading
        viewModelScope.launch {
            when (val result = repo.fetchGrades(term)) {
                is JwResult.Ok -> {
                    val items = result.value
                    gradesState = GradesUiState.Success(term, items, summarizeGrades(items))
                }
                JwResult.NeedsLogin -> {
                    loggedIn = false
                    gradesState = GradesUiState.NeedsLogin
                }
                is JwResult.Error -> gradesState = GradesUiState.Error(result.message)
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
        scheduleState = ScheduleUiState.Empty
        currentWeek = null
        gradeTerm = null
        examTerm = null
    }
}
