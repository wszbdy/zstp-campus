package com.zstp.campus.data.jw

import android.content.Context

sealed interface JwResult<out T> {
    data class Ok<T>(val value: T) : JwResult<T>
    data object NeedsLogin : JwResult<Nothing>
    data class Error(val message: String) : JwResult<Nothing>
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

/** Combines the Zhengfang client, cookie store and pure parsers. */
class JwRepository(context: Context) {
    private val store = JwStore(context)
    private val credentials = JwCredentialStore(context)
    private val cookieJar = PersistentCookieJar(store)
    private val client = JwClient(cookieJar)

    val account: String get() = store.account
    val hasSession: Boolean get() = !cookieJar.isEmpty()
    var lastSelectedWeek: Int?
        get() = store.lastSelectedWeek
        set(value) {
            store.lastSelectedWeek = value
        }

    fun rememberAccount(account: String) {
        store.account = account
    }

    private suspend fun fetchMetaRaw(term: JwTerm): Pair<String?, String?> {
        val periodRaw = (client.fetchPeriodTimesRaw(term) as? JwApiResult.Ok)?.value
        val calendarRaw = (client.fetchCalendarRaw(term) as? JwApiResult.Ok)?.value
        return periodRaw to calendarRaw
    }

    /** Fetches 节次作息 + 校历 without touching the cached timetable; used when cache lacks them. */
    suspend fun refreshScheduleMeta(term: JwTerm): ScheduleMeta? {
        val (periodRaw, calendarRaw) = fetchMetaRaw(term)
        if (periodRaw == null && calendarRaw == null) return null
        store.saveScheduleMeta(periodRaw, calendarRaw)
        val times = periodRaw?.let(::parsePeriodTimes)?.takeIf { it.isNotEmpty() }
        val calendar = calendarRaw?.let(::parseSemesterCalendar)
        return ScheduleMeta(times, calendar)
    }

    suspend fun login(username: String, password: String, captcha: String?): LoginOutcome {
        val outcome = client.login(username, password, captcha)
        if (outcome is LoginOutcome.Success) {
            store.account = username
            credentials.save(username, password)
        }
        return outcome
    }

    fun loadCredentials(): Pair<String, String>? = credentials.load()

    fun logout() {
        cookieJar.clear()
        store.clearSession()
        credentials.clear()
    }

    fun cachedSchedule(): CachedSchedule? = store.loadScheduleRaw()

    fun cachedGrades(term: JwTerm): CachedGrades? = store.loadGradesRaw(term)

    suspend fun fetchSchedule(term: JwTerm): JwResult<ScheduleBundle> {
        return when (val raw = client.fetchScheduleRaw(term)) {
            is JwApiResult.Ok -> {
                val slots = parseTimetable(raw.value)
                // 节次作息 and 校历 are optional metadata: never fail the import because of them.
                val (periodRaw, calendarRaw) = fetchMetaRaw(term)
                store.saveScheduleRaw(term, raw.value, System.currentTimeMillis(), periodRaw, calendarRaw)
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
            JwApiResult.NeedsLogin -> JwResult.NeedsLogin
            is JwApiResult.Error -> JwResult.Error(raw.message)
        }
    }

    suspend fun fetchGrades(term: JwTerm): JwResult<List<GradeItem>> {
        return when (val raw = client.fetchGradesRaw(term)) {
            is JwApiResult.Ok -> {
                store.saveGradesRaw(term, raw.value, System.currentTimeMillis())
                JwResult.Ok(parseGrades(raw.value))
            }
            JwApiResult.NeedsLogin -> JwResult.NeedsLogin
            is JwApiResult.Error -> JwResult.Error(raw.message)
        }
    }

    suspend fun fetchExams(term: JwTerm): JwResult<List<ExamItem>> {
        return when (val raw = client.fetchExamsRaw(term)) {
            is JwApiResult.Ok -> JwResult.Ok(parseExams(raw.value))
            JwApiResult.NeedsLogin -> JwResult.NeedsLogin
            is JwApiResult.Error -> JwResult.Error(raw.message)
        }
    }
}
