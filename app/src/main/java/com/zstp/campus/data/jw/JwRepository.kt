package com.zstp.campus.data.jw

import android.content.Context
import android.graphics.BitmapFactory
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.zstp.campus.data.auth.CredentialDomain
import com.zstp.campus.data.auth.CredentialVault
import com.zstp.campus.widget.WidgetUpdater
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

sealed interface JwResult<out T> {
    data class Ok<T>(val value: T) : JwResult<T>
    data object NeedsLogin : JwResult<Nothing>
    data class NeedCaptcha(val image: ByteArray, val message: String) : JwResult<Nothing>
    data class BadCredential(val message: String) : JwResult<Nothing>
    data class Error(val message: String) : JwResult<Nothing>
}

sealed interface SessionOutcome {
    data object Valid : SessionOutcome
    data object ReloggedIn : SessionOutcome
    data object NoCredentials : SessionOutcome
    data class NeedCaptcha(val image: ByteArray, val message: String) : SessionOutcome
    data class BadCredential(val message: String) : SessionOutcome
    data class Error(val message: String) : SessionOutcome
}

data class ScheduleBundle(
    val slots: List<CourseSlot>,
    val periodTimes: Map<Int, PeriodTime>,
    val calendar: SemesterCalendar,
)

/** Optional timetable metadata that can be refreshed without re-importing the whole schedule. */
data class ScheduleMeta(
    val periodTimes: Map<Int, PeriodTime>?,
    val calendar: SemesterCalendar?,
)

private sealed interface AutoLoginResult {
    data object Success : AutoLoginResult
    data class NeedCaptcha(val image: ByteArray, val message: String) : AutoLoginResult
    data class BadCredential(val message: String) : AutoLoginResult
    data object NoCredentials : AutoLoginResult
    data class NetworkError(val message: String) : AutoLoginResult
}

/** Combines the Zhengfang client, cookie store, encrypted vault and pure parsers. */
class JwRepository(context: Context) {
    private val appContext = context.applicationContext
    private val store = JwStore(context)
    private val vault = CredentialVault(context)
    private val cookieJar = PersistentCookieJar(store)
    private val client = JwClient(cookieJar)

    private val reloginMutex = Mutex()
    @Volatile
    private var sessionGeneration = 0

    val account: String get() = store.account
    val hasSession: Boolean get() = !cookieJar.isEmpty()

    var autoLoginEnabled: Boolean
        get() = store.autoLoginEnabled
        set(value) {
            store.autoLoginEnabled = value
        }

    var lastSessionCheckAt: Long
        get() = store.lastSessionCheckAt
        set(value) {
            store.lastSessionCheckAt = value
        }

    var lastSelectedWeek: Int?
        get() = store.lastSelectedWeek
        set(value) {
            store.lastSelectedWeek = value
        }

    fun rememberAccount(account: String) {
        store.account = account
    }

    fun loadCredentials(): Pair<String, String>? =
        if (store.autoLoginEnabled) vault.load(CredentialDomain.JW) else null

    /** Pure SharedPreferences read: avoids Keystore decrypt on cold start. */
    fun hasStoredCredentials(): Boolean = vault.username(CredentialDomain.JW) != null

    fun clearCredentials() {
        vault.clear(CredentialDomain.JW)
    }

    private suspend fun fetchMetaRaw(term: JwTerm): Pair<String?, String?> {
        val periodRaw = (client.fetchPeriodTimesRaw(term) as? JwApiResult.Ok)?.value
        val calendarRaw = (client.fetchCalendarRaw(term) as? JwApiResult.Ok)?.value
        return periodRaw to calendarRaw
    }

    /** Fetches 节次作息 + 校历 without touching the cached timetable; metadata is optional. */
    suspend fun refreshScheduleMeta(term: JwTerm): ScheduleMeta? {
        val (periodRaw, calendarRaw) = fetchMetaRaw(term)
        if (periodRaw == null && calendarRaw == null) return null
        store.saveScheduleMeta(term, periodRaw, calendarRaw)
        WidgetUpdater.requestUpdate(appContext)
        val times = periodRaw?.let(::parsePeriodTimes)?.takeIf { it.isNotEmpty() }
        val calendar = calendarRaw?.let(::parseSemesterCalendar)
        return ScheduleMeta(times, calendar)
    }

    suspend fun login(username: String, password: String, captcha: String?, remember: Boolean = true): LoginOutcome {
        val outcome = client.login(username, password, captcha)
        if (outcome is LoginOutcome.Success) {
            store.account = username
            sessionGeneration++
            if (remember) {
                vault.save(CredentialDomain.JW, username, password)
                store.autoLoginEnabled = true
            } else {
                vault.clear(CredentialDomain.JW)
                store.autoLoginEnabled = false
            }
        }
        return outcome
    }

    fun logout() {
        cookieJar.clear()
        store.clearSession()
        vault.clear(CredentialDomain.JW)
        store.autoLoginEnabled = false
    }

    fun cachedSchedule(term: JwTerm): CachedSchedule? = store.loadScheduleRaw(term)

    fun savedScheduleTerms(): Set<JwTerm> = store.savedScheduleTerms()

    fun deleteSchedule(term: JwTerm) {
        store.deleteSchedule(term)
        WidgetUpdater.requestUpdate(appContext)
    }

    fun cachedGrades(term: JwTerm): CachedGrades? = store.loadGradesRaw(term)

    private suspend fun autoLoginOnce(expectedGeneration: Int): AutoLoginResult = reloginMutex.withLock {
        if (sessionGeneration != expectedGeneration) return@withLock AutoLoginResult.Success
        if (!store.autoLoginEnabled) return@withLock AutoLoginResult.NoCredentials
        val creds = vault.load(CredentialDomain.JW) ?: return@withLock AutoLoginResult.NoCredentials
        cookieJar.clear()
        when (val outcome = client.login(creds.first, creds.second, null)) {
            is LoginOutcome.Success -> {
                store.account = creds.first
                sessionGeneration++
                AutoLoginResult.Success
            }
            is LoginOutcome.NeedCaptcha -> AutoLoginResult.NeedCaptcha(outcome.image, outcome.message)
            is LoginOutcome.Error -> {
                if (JwClient.isCredentialErrorMessage(outcome.message)) {
                    vault.clear(CredentialDomain.JW)
                    store.autoLoginEnabled = false
                    AutoLoginResult.BadCredential(outcome.message)
                } else {
                    AutoLoginResult.NetworkError(outcome.message)
                }
            }
        }
    }

    private suspend fun <T> withAutoRelogin(call: suspend () -> JwApiResult<T>): JwResult<T> {
        val generation = sessionGeneration
        return when (val first = call()) {
            is JwApiResult.Ok -> JwResult.Ok(first.value)
            is JwApiResult.Error -> JwResult.Error(first.message)
            JwApiResult.NeedsLogin -> when (val relogin = autoLoginOnce(generation)) {
                is AutoLoginResult.Success -> when (val second = call()) {
                    is JwApiResult.Ok -> JwResult.Ok(second.value)
                    is JwApiResult.Error -> JwResult.Error(second.message)
                    JwApiResult.NeedsLogin -> JwResult.NeedsLogin
                }
                is AutoLoginResult.NeedCaptcha -> JwResult.NeedCaptcha(relogin.image, relogin.message)
                is AutoLoginResult.BadCredential -> JwResult.BadCredential(relogin.message)
                AutoLoginResult.NoCredentials -> JwResult.NeedsLogin
                is AutoLoginResult.NetworkError -> JwResult.Error(relogin.message)
            }
        }
    }

    /** Startup probe: check the cookie, silently re-login once if expired. */
    suspend fun checkSession(): SessionOutcome {
        val generation = sessionGeneration
        return when (val check = client.checkSession()) {
            SessionCheckResult.Valid -> SessionOutcome.Valid
            is SessionCheckResult.Error -> SessionOutcome.Error(check.message)
            SessionCheckResult.Invalid -> when (val relogin = autoLoginOnce(generation)) {
                is AutoLoginResult.Success -> SessionOutcome.ReloggedIn
                is AutoLoginResult.NeedCaptcha -> SessionOutcome.NeedCaptcha(relogin.image, relogin.message)
                is AutoLoginResult.BadCredential -> SessionOutcome.BadCredential(relogin.message)
                AutoLoginResult.NoCredentials -> SessionOutcome.NoCredentials
                is AutoLoginResult.NetworkError -> SessionOutcome.Error(relogin.message)
            }
        }
    }

    suspend fun fetchSchedule(term: JwTerm): JwResult<ScheduleBundle> {
        return when (val raw = withAutoRelogin { client.fetchScheduleRaw(term) }) {
            is JwResult.Ok -> {
                val slots = parseTimetable(raw.value)
                // 节次作息 and 校历 are optional metadata: never fail the import because of them.
                val (periodRaw, calendarRaw) = fetchMetaRaw(term)
                store.saveScheduleRaw(term, raw.value, System.currentTimeMillis(), periodRaw, calendarRaw)
                WidgetUpdater.requestUpdate(appContext)
                val times = periodRaw?.let(::parsePeriodTimes)?.takeIf { it.isNotEmpty() } ?: periodTimes
                val baseCal = calendarRaw?.let(::parseSemesterCalendar) ?: SemesterCalendar(null, null)
                val fallbackStart = parseStartDateFromSchedule(raw.value)
                val calendar = if (baseCal.startDate == null && fallbackStart != null) {
                    baseCal.copy(startDate = fallbackStart)
                } else {
                    baseCal
                }
                JwResult.Ok(ScheduleBundle(slots, times, calendar))
            }
            is JwResult.NeedsLogin -> JwResult.NeedsLogin
            is JwResult.NeedCaptcha -> raw
            is JwResult.BadCredential -> raw
            is JwResult.Error -> raw
        }
    }

    suspend fun fetchGrades(term: JwTerm): JwResult<List<GradeItem>> {
        return when (val raw = withAutoRelogin { client.fetchGradesRaw(term) }) {
            is JwResult.Ok -> {
                store.saveGradesRaw(term, raw.value, System.currentTimeMillis())
                JwResult.Ok(parseGrades(raw.value))
            }
            is JwResult.NeedsLogin -> JwResult.NeedsLogin
            is JwResult.NeedCaptcha -> raw
            is JwResult.BadCredential -> raw
            is JwResult.Error -> raw
        }
    }

    suspend fun fetchExams(term: JwTerm): JwResult<List<ExamItem>> {
        return when (val raw = withAutoRelogin { client.fetchExamsRaw(term) }) {
            is JwResult.Ok -> JwResult.Ok(parseExams(raw.value))
            is JwResult.NeedsLogin -> JwResult.NeedsLogin
            is JwResult.NeedCaptcha -> raw
            is JwResult.BadCredential -> raw
            is JwResult.Error -> raw
        }
    }

    fun decodeCaptcha(bytes: ByteArray): ImageBitmap? = runCatching {
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
    }.getOrNull()
}
