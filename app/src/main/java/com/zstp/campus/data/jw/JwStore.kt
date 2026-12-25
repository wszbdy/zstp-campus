package com.zstp.campus.data.jw

import android.content.Context
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl
import org.json.JSONArray
import org.json.JSONObject

/** Persists session cookies, account settings and per-term timetable/grades caches. */
class JwStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("jw_store", Context.MODE_PRIVATE)

    init {
        migrateLegacySchedule()
    }

    var account: String
        get() = prefs.getString("account", "").orEmpty()
        set(value) {
            prefs.edit().putString("account", value).apply()
        }

    var autoLoginEnabled: Boolean
        get() = prefs.getBoolean("auto_login_enabled", true)
        set(value) {
            prefs.edit().putBoolean("auto_login_enabled", value).apply()
        }

    var lastSessionCheckAt: Long
        get() = prefs.getLong("last_session_check_at", 0L)
        set(value) {
            prefs.edit().putLong("last_session_check_at", value).apply()
        }

    /** Last week the user was viewing in the current term. */
    var lastSelectedWeek: Int?
        get() = prefs.getInt("last_week", -1).takeIf { it > 0 }
        set(value) {
            prefs.edit().putInt("last_week", value ?: 0).apply()
        }

    fun saveCookies(cookies: List<Cookie>) {
        val arr = JSONArray()
        cookies.forEach { c ->
            arr.put(
                JSONObject()
                    .put("name", c.name)
                    .put("value", c.value)
                    .put("expiresAt", c.expiresAt)
                    .put("domain", c.domain)
                    .put("path", c.path)
                    .put("secure", c.secure)
                    .put("httpOnly", c.httpOnly),
            )
        }
        prefs.edit().putString("cookies", arr.toString()).apply()
    }

    fun loadCookies(): List<Cookie> {
        val text = prefs.getString("cookies", null) ?: return emptyList()
        val arr = runCatching { JSONArray(text) }.getOrNull() ?: return emptyList()
        val out = ArrayList<Cookie>(arr.length())
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val name = o.optString("name")
            val value = o.optString("value")
            val domain = o.optString("domain")
            if (name.isBlank() || domain.isBlank()) continue
            val builder = Cookie.Builder()
                .name(name)
                .value(value)
                .domain(domain)
                .path(o.optString("path", "/"))
            val expiresAt = o.optLong("expiresAt", Long.MAX_VALUE)
            if (expiresAt != Long.MAX_VALUE && expiresAt > 0) builder.expiresAt(expiresAt)
            if (o.optBoolean("secure", false)) builder.secure()
            if (o.optBoolean("httpOnly", false)) builder.httpOnly()
            runCatching { out.add(builder.build()) }
        }
        return out
    }

    fun hasCookies(): Boolean = prefs.getString("cookies", null)?.let { it.length > 2 } == true

    // MARK: - Per-term schedule cache (keys mirror grades_raw_<xn>_<xq>)

    private fun scheduleRawKey(term: JwTerm) = "schedule_raw_${term.xn}_${term.xq}"
    private fun scheduleAtKey(term: JwTerm) = "schedule_at_${term.xn}_${term.xq}"
    private fun periodRawKey(term: JwTerm) = "period_raw_${term.xn}_${term.xq}"
    private fun calendarRawKey(term: JwTerm) = "calendar_raw_${term.xn}_${term.xq}"

    fun saveScheduleRaw(
        term: JwTerm,
        raw: String,
        fetchedAt: Long,
        periodRaw: String? = null,
        calendarRaw: String? = null,
    ) {
        val editor = prefs.edit()
            .putString(scheduleRawKey(term), raw)
            .putLong(scheduleAtKey(term), fetchedAt)
        if (periodRaw != null) editor.putString(periodRawKey(term), periodRaw)
        if (calendarRaw != null) editor.putString(calendarRawKey(term), calendarRaw)
        editor.putStringSet("schedule_terms", savedScheduleTerms().map { termKey(it) }.toSet() + termKey(term))
        editor.apply()
    }

    fun saveScheduleMeta(term: JwTerm, periodRaw: String?, calendarRaw: String?) {
        val editor = prefs.edit()
        if (periodRaw != null) editor.putString(periodRawKey(term), periodRaw)
        if (calendarRaw != null) editor.putString(calendarRawKey(term), calendarRaw)
        editor.apply()
    }

    fun loadScheduleRaw(term: JwTerm): CachedSchedule? {
        val raw = prefs.getString(scheduleRawKey(term), null) ?: return null
        return CachedSchedule(
            term = term,
            raw = raw,
            fetchedAt = prefs.getLong(scheduleAtKey(term), 0L),
            periodRaw = prefs.getString(periodRawKey(term), null),
            calendarRaw = prefs.getString(calendarRawKey(term), null),
        )
    }

    fun savedScheduleTerms(): Set<JwTerm> {
        val set = prefs.getStringSet("schedule_terms", emptySet()) ?: emptySet()
        return set.mapNotNull { key ->
            val parts = key.split("_")
            val xn = parts.getOrNull(0)?.toIntOrNull()
            val xq = parts.getOrNull(1)?.toIntOrNull()
            if (xn != null && xq != null) JwTerm(xn, xq) else null
        }.toSet()
    }

    fun deleteSchedule(term: JwTerm) {
        prefs.edit()
            .remove(scheduleRawKey(term))
            .remove(scheduleAtKey(term))
            .remove(periodRawKey(term))
            .remove(calendarRawKey(term))
            .putStringSet("schedule_terms", savedScheduleTerms().filter { it != term }.map { termKey(it) }.toSet())
            .apply()
    }

    private fun termKey(term: JwTerm) = "${term.xn}_${term.xq}"

    /** Old single-schedule keys (v0.1–v0.5.3) are migrated automatically on first launch. */
    private fun migrateLegacySchedule() {
        val oldRaw = prefs.getString("schedule_raw", null) ?: return
        val xn = prefs.getInt("schedule_xn", -1)
        val xq = prefs.getInt("schedule_xq", -1)
        if (xn <= 0 || xq <= 0) return
        val term = JwTerm(xn, xq)
        if (prefs.getString(scheduleRawKey(term), null) == null) {
            val editor = prefs.edit()
                .putString(scheduleRawKey(term), oldRaw)
                .putLong(scheduleAtKey(term), prefs.getLong("schedule_at", 0L))
                .putStringSet("schedule_terms", savedScheduleTerms().map { termKey(it) }.toSet() + termKey(term))
            prefs.getString("period_raw", null)?.let { editor.putString(periodRawKey(term), it) }
            prefs.getString("calendar_raw", null)?.let { editor.putString(calendarRawKey(term), it) }
            editor.apply()
        }
        prefs.edit()
            .remove("schedule_raw")
            .remove("schedule_xn")
            .remove("schedule_xq")
            .remove("schedule_at")
            .remove("period_raw")
            .remove("calendar_raw")
            .apply()
    }

    /** Grades per term never change once published, so the raw JSON is cached permanently. */
    fun saveGradesRaw(term: JwTerm, raw: String, fetchedAt: Long) {
        prefs.edit()
            .putString(gradesKey(term), raw)
            .putLong(gradesAtKey(term), fetchedAt)
            .apply()
    }

    fun loadGradesRaw(term: JwTerm): CachedGrades? {
        val raw = prefs.getString(gradesKey(term), null) ?: return null
        return CachedGrades(
            term = term,
            raw = raw,
            fetchedAt = prefs.getLong(gradesAtKey(term), 0L),
        )
    }

    private fun gradesKey(term: JwTerm): String = "grades_raw_${term.xn}_${term.xq}"

    private fun gradesAtKey(term: JwTerm): String = "grades_at_${term.xn}_${term.xq}"

    fun clearSession() {
        prefs.edit().remove("cookies").apply()
    }
}

data class CachedGrades(
    val term: JwTerm,
    val raw: String,
    val fetchedAt: Long,
)

data class CachedSchedule(
    val term: JwTerm,
    val raw: String,
    val fetchedAt: Long,
    val periodRaw: String? = null,
    val calendarRaw: String? = null,
)

/** OkHttp CookieJar backed by [JwStore]; survives process restarts. */
class PersistentCookieJar(private val store: JwStore) : CookieJar {
    private val cookies = ArrayList<Cookie>()

    init {
        cookies.addAll(store.loadCookies())
    }

    @Synchronized
    override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
        cookies.forEach { incoming ->
            this.cookies.removeAll {
                it.name == incoming.name && it.domain == incoming.domain && it.path == incoming.path
            }
            this.cookies.add(incoming)
        }
        store.saveCookies(this.cookies)
    }

    @Synchronized
    override fun loadForRequest(url: HttpUrl): List<Cookie> {
        val now = System.currentTimeMillis()
        return cookies.filter { c ->
            (c.expiresAt == Long.MAX_VALUE || c.expiresAt > now) && c.matches(url)
        }
    }

    @Synchronized
    fun clear() {
        cookies.clear()
        store.saveCookies(emptyList())
    }

    @Synchronized
    fun isEmpty(): Boolean = cookies.isEmpty()
}
