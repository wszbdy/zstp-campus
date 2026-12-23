package com.zstp.campus.data.jw

import android.content.Context

sealed interface JwResult<out T> {
    data class Ok<T>(val value: T) : JwResult<T>
    data object NeedsLogin : JwResult<Nothing>
    data class Error(val message: String) : JwResult<Nothing>
}

/** Combines the Zhengfang client, cookie store and pure parsers. */
class JwRepository(context: Context) {
    private val store = JwStore(context)
    private val cookieJar = PersistentCookieJar(store)
    private val client = JwClient(cookieJar)

    val account: String get() = store.account
    val hasSession: Boolean get() = !cookieJar.isEmpty()

    fun rememberAccount(account: String) {
        store.account = account
    }

    suspend fun login(username: String, password: String, captcha: String?): LoginOutcome {
        val outcome = client.login(username, password, captcha)
        if (outcome is LoginOutcome.Success) store.account = username
        return outcome
    }

    fun logout() {
        cookieJar.clear()
        store.clearSession()
    }

    fun cachedSchedule(): CachedSchedule? = store.loadScheduleRaw()

    suspend fun fetchSchedule(term: JwTerm): JwResult<List<CourseSlot>> {
        return when (val raw = client.fetchScheduleRaw(term)) {
            is JwApiResult.Ok -> {
                val slots = parseTimetable(raw.value)
                store.saveScheduleRaw(term, raw.value, System.currentTimeMillis())
                JwResult.Ok(slots)
            }
            JwApiResult.NeedsLogin -> JwResult.NeedsLogin
            is JwApiResult.Error -> JwResult.Error(raw.message)
        }
    }

    suspend fun fetchGrades(term: JwTerm): JwResult<List<GradeItem>> {
        return when (val raw = client.fetchGradesRaw(term)) {
            is JwApiResult.Ok -> JwResult.Ok(parseGrades(raw.value))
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
