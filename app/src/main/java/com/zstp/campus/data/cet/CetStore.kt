package com.zstp.campus.data.cet

import android.content.Context

class CetStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("cet_store", Context.MODE_PRIVATE)

    fun load(): CetResult? {
        if (!prefs.contains("updated_at")) return null
        val total = prefs.getInt("total", -1).takeIf { it >= 0 }
        return CetResult(
            totalScore = total,
            oralGrade = prefs.getString("oral", null)?.takeIf { it.isNotBlank() },
            updatedAt = prefs.getLong("updated_at", 0L),
        )
    }

    fun save(result: CetResult) {
        prefs.edit()
            .putInt("total", result.totalScore ?: -1)
            .putString("oral", result.oralGrade)
            .putLong("updated_at", result.updatedAt)
            .apply()
    }
}
