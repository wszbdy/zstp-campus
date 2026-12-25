package com.zstp.campus.data.power

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

data class CachedPower(
    val kwh: Double,
    val room: String?,
    val updatedAt: Long,
    val history: List<PowerPoint>,
)

/** App-private storage for the last power reading and its daily history. */
class PowerStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("power_store", Context.MODE_PRIVATE)

    fun load(): CachedPower? {
        if (!prefs.contains("last_kwh")) return null
        val kwh = prefs.getFloat("last_kwh", Float.NaN).toDouble()
        if (kwh.isNaN()) return null
        return CachedPower(
            kwh = kwh,
            room = prefs.getString("last_room", null)?.takeIf { it.isNotBlank() },
            updatedAt = prefs.getLong("last_at", 0L),
            history = loadHistory(),
        )
    }

    fun save(cached: CachedPower) {
        prefs.edit()
            .putFloat("last_kwh", cached.kwh.toFloat())
            .putString("last_room", cached.room)
            .putLong("last_at", cached.updatedAt)
            .putString("history", historyToJson(cached.history))
            .apply()
    }

    private fun loadHistory(): List<PowerPoint> {
        val text = prefs.getString("history", null) ?: return emptyList()
        val arr = runCatching { JSONArray(text) }.getOrNull() ?: return emptyList()
        val out = ArrayList<PowerPoint>(arr.length())
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            out.add(PowerPoint(o.optLong("day"), o.optDouble("kwh")))
        }
        return out.filter { !it.kwh.isNaN() }.sortedBy { it.epochDay }
    }

    private fun historyToJson(points: List<PowerPoint>): String {
        val arr = JSONArray()
        points.forEach { p -> arr.put(JSONObject().put("day", p.epochDay).put("kwh", p.kwh)) }
        return arr.toString()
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

    var reuseJwCredentials: Boolean
        get() = prefs.getBoolean("reuse_jw_credentials", false)
        set(value) {
            prefs.edit().putBoolean("reuse_jw_credentials", value).apply()
        }

    /** Avoids sending the low-balance notification more than once per day. */
    var lastLowNotifiedDay: Long
        get() = prefs.getLong("last_low_notified_day", -1L)
        set(value) {
            prefs.edit().putLong("last_low_notified_day", value).apply()
        }
}
