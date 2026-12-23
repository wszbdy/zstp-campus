package com.zstp.campus.data.jw

import android.content.Context
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl
import org.json.JSONArray
import org.json.JSONObject

/** Persists session cookies, account name and the last imported timetable in app-private prefs. */
class JwStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("jw_store", Context.MODE_PRIVATE)

    var account: String
        get() = prefs.getString("account", "").orEmpty()
        set(value) {
            prefs.edit().putString("account", value).apply()
        }

    /** Last week the user was viewing; only a fallback when the 校历 start date is unavailable. */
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

    fun saveScheduleRaw(
        term: JwTerm,
        raw: String,
        fetchedAt: Long,
        periodRaw: String? = null,
        calendarRaw: String? = null,
    ) {
        val editor = prefs.edit()
            .putString("schedule_raw", raw)
            .putInt("schedule_xn", term.xn)
            .putInt("schedule_xq", term.xq)
            .putLong("schedule_at", fetchedAt)
        if (periodRaw != null) editor.putString("period_raw", periodRaw)
        if (calendarRaw != null) editor.putString("calendar_raw", calendarRaw)
        editor.apply()
    }

    fun saveScheduleMeta(periodRaw: String?, calendarRaw: String?) {
        val editor = prefs.edit()
        if (periodRaw != null) editor.putString("period_raw", periodRaw)
        if (calendarRaw != null) editor.putString("calendar_raw", calendarRaw)
        editor.apply()
    }

    fun loadScheduleRaw(): CachedSchedule? {
        val raw = prefs.getString("schedule_raw", null) ?: return null
        val xn = prefs.getInt("schedule_xn", -1)
        val xq = prefs.getInt("schedule_xq", -1)
        if (xn <= 0 || xq <= 0) return null
        return CachedSchedule(
            term = JwTerm(xn, xq),
            raw = raw,
            fetchedAt = prefs.getLong("schedule_at", 0L),
            periodRaw = prefs.getString("period_raw", null),
            calendarRaw = prefs.getString("calendar_raw", null),
        )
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
