package com.zstp.campus.data.cet

data class ParsedCet(val totalScore: Int?, val oralGrade: String?)

data class CetResult(val totalScore: Int?, val oralGrade: String?, val updatedAt: Long)

/**
 * Parses the CET score result page text from cjcx.neea.edu.cn.
 * Result rows include "笔试总分" and "口试等级" (e.g. "笔试总分：425", "口试等级：A").
 */
fun parseCetResultText(text: String): ParsedCet? {
    if (text.isBlank()) return null
    val hasMarker = text.contains("笔试总分") || text.contains("口试等级")
    if (!hasMarker) return null
    val total = Regex("笔试总分\\s*[：:]?\\s*(\\d{2,3})")
        .find(text)?.groupValues?.getOrNull(1)?.toIntOrNull()
    val oral = Regex("口试等级\\s*[：:]?\\s*([^\\s，,；;]{1,4})")
        .find(text)?.groupValues?.getOrNull(1)?.takeIf { it.isNotBlank() }
    if (total == null && oral == null) return null
    return ParsedCet(total, oral)
}
