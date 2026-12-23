package com.zstp.campus.data.jw

import org.json.JSONObject
import kotlin.math.max
import kotlin.math.min

/**
 * Parses a Zhengfang week description such as "1-16周", "1-16周(单)", "1-8周,10-16周"
 * into the set of active teaching weeks.
 */
fun parseWeeks(text: String): Set<Int> {
    if (text.isBlank()) return emptySet()
    val normalized = text
        .replace('（', '(')
        .replace('）', ')')
        .replace(" ", "")
    val result = sortedSetOf<Int>()
    val parts = normalized.split(',', '，', '、').filter { it.isNotBlank() }
    for (part in parts) {
        val oddOnly = part.contains("单")
        val evenOnly = part.contains("双")
        val match = Regex("(\\d+)(?:\\s*[-~至]\\s*(\\d+))?").find(part) ?: continue
        val start = match.groupValues[1].toIntOrNull() ?: continue
        val end = match.groupValues[2].toIntOrNull() ?: start
        for (w in min(start, end)..max(start, end)) {
            if (oddOnly && w % 2 == 0) continue
            if (evenOnly && w % 2 == 1) continue
            result.add(w)
        }
    }
    return result
}

/** Parses "3-4" / "3" / "3~4节" into a start..end period pair. */
fun parsePeriods(text: String): Pair<Int, Int> {
    val match = Regex("(\\d+)(?:\\s*[-~至]\\s*(\\d+))?").find(text) ?: return 0 to 0
    val start = match.groupValues[1].toIntOrNull() ?: return 0 to 0
    val end = match.groupValues[2].toIntOrNull() ?: start
    return min(start, end) to max(start, end)
}

fun parsePassed(scoreText: String): Boolean? {
    val s = scoreText.trim()
    s.toDoubleOrNull()?.let { return it >= 60.0 }
    return when {
        s.contains("不及格") || s.contains("未通过") || s.contains("不合格") -> false
        s.contains("优秀") || s.contains("良好") || s.contains("中等") ||
            s.contains("及格") || s.contains("合格") || s.contains("通过") -> true
        else -> null
    }
}

/** Parses the JSON returned by /kbcx/xskbcx_cxXsKb.html (kbList). */
fun parseTimetable(json: String): List<CourseSlot> {
    val root = runCatching { JSONObject(json) }.getOrNull() ?: return emptyList()
    val list = root.optJSONArray("kbList") ?: return emptyList()
    val slots = ArrayList<CourseSlot>(list.length())
    for (i in 0 until list.length()) {
        val o = list.optJSONObject(i) ?: continue
        val name = o.optString("kcmc").trim()
        val weekday = o.optString("xqj").trim().toIntOrNull() ?: continue
        val (start, end) = parsePeriods(o.optString("jcs"))
        if (name.isEmpty() || weekday !in 1..7 || start <= 0) continue
        slots.add(
            CourseSlot(
                name = name,
                teacher = o.optString("xm").trim(),
                location = o.optString("cdmc").trim(),
                weekday = weekday,
                startPeriod = start,
                endPeriod = end,
                weeks = parseWeeks(o.optString("zcd")),
                weekText = o.optString("zcd").trim(),
                courseId = o.optString("kch_id").trim(),
                className = o.optString("jxbmc").trim(),
            ),
        )
    }
    return slots
}

/** Parses the JSON returned by /cjcx/cjcx_cxXsgrcj.html (items). */
fun parseGrades(json: String): List<GradeItem> {
    val root = runCatching { JSONObject(json) }.getOrNull() ?: return emptyList()
    val items = root.optJSONArray("items") ?: return emptyList()
    val result = ArrayList<GradeItem>(items.length())
    for (i in 0 until items.length()) {
        val o = items.optJSONObject(i) ?: continue
        val name = o.optString("kcmc").trim()
        if (name.isEmpty()) continue
        val score = o.optString("cj").trim()
        result.add(
            GradeItem(
                courseId = o.optString("kch_id").trim(),
                name = name,
                teacher = o.optString("jsxm").trim(),
                creditText = o.optString("xf").trim(),
                scoreText = score,
                gradePointText = o.optString("jd").trim(),
                nature = o.optString("kcxzmc").trim(),
                category = o.optString("kclbmc").trim(),
                term = (o.optString("xnm").trim() + " " + o.optString("xqm").trim()).trim(),
                examType = o.optString("ksxz").trim(),
                className = o.optString("jxbmc").trim(),
                passed = parsePassed(score),
            ),
        )
    }
    return result
}

/**
 * Computes credit totals, weighted average and GPA.
 * GPA only counts required courses (课程性质 contains "必修") when any are present,
 * matching the SchedR convention; otherwise it falls back to all numeric courses.
 */
fun summarizeGrades(items: List<GradeItem>): GradeSummary {
    val totalCredits = items.mapNotNull { it.credit }.sum()
    val required = items.filter { it.nature.contains("必修") }
    val gpaPool = (if (required.isNotEmpty()) required else items).filter {
        it.gradePoint != null && it.credit != null && it.credit!! > 0.0
    }
    val gpa = if (gpaPool.isEmpty()) {
        null
    } else {
        gpaPool.sumOf { it.gradePoint!! * it.credit!! } / gpaPool.sumOf { it.credit!! }
    }
    val scorePool = items.filter { it.score != null && it.credit != null && it.credit!! > 0.0 }
    val weighted = if (scorePool.isEmpty()) {
        null
    } else {
        scorePool.sumOf { it.score!! * it.credit!! } / scorePool.sumOf { it.credit!! }
    }
    return GradeSummary(
        totalCredits = totalCredits,
        weightedAverage = weighted,
        gpa = gpa,
        requiredCredits = required.mapNotNull { it.credit }.sum(),
        courseCount = items.size,
    )
}

/** Parses the JSON returned by /kwgl/kscx_cxXsksxxIndex.html (items). */
fun parseExams(json: String): List<ExamItem> {
    val root = runCatching { JSONObject(json) }.getOrNull() ?: return emptyList()
    val items = root.optJSONArray("items") ?: return emptyList()
    val result = ArrayList<ExamItem>(items.length())
    for (i in 0 until items.length()) {
        val o = items.optJSONObject(i) ?: continue
        val name = o.optString("kcmc").trim()
        if (name.isEmpty()) continue
        result.add(
            ExamItem(
                courseName = name,
                time = o.optString("kssj").trim(),
                location = o.optString("cdmc").trim(),
                campus = o.optString("cdxqmc").trim(),
                seatNo = o.optString("zwh").trim(),
                batch = o.optString("ksmc").trim(),
                examType = o.optString("ksfs").trim(),
                creditText = o.optString("xf").trim(),
                className = o.optString("jxbmc").trim(),
                teacher = o.optString("jsxx").trim(),
            ),
        )
    }
    return result
}
