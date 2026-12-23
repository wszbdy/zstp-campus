package com.zstp.campus.data.jw

import androidx.compose.runtime.Immutable
import java.time.LocalDate

/**
 * Academic term in the school's Zhengfang system.
 * xq: 3 = first semester (autumn), 12 = second semester (spring).
 */
data class JwTerm(val xn: Int, val xq: Int) {
    val xnm: String get() = xn.toString()
    val xqm: String get() = xq.toString()
    val yearLabel: String get() = "$xn-${xn + 1}学年"
    val termLabel: String get() = when (xq) {
        3 -> "第一学期"
        12 -> "第二学期"
        else -> "第${xq}学期"
    }
    val label: String get() = "$yearLabel $termLabel"
}

/** Infers the current academic term from a date (months 8-12: autumn; 3-7: spring). */
fun academicTermOf(date: LocalDate): JwTerm {
    val y = date.year
    return when (date.monthValue) {
        in 8..12 -> JwTerm(y, 3)
        in 1..2 -> JwTerm(y - 1, 3)
        else -> JwTerm(y - 1, 12)
    }
}

fun previousTerm(term: JwTerm): JwTerm =
    if (term.xq == 3) JwTerm(term.xn - 1, 12) else JwTerm(term.xn, 3)

fun nextTerm(term: JwTerm): JwTerm =
    if (term.xq == 3) JwTerm(term.xn, 12) else JwTerm(term.xn + 1, 3)

/** Recent terms, newest first, starting with the most recent completed term. */
fun recentTerms(date: LocalDate, count: Int = 6): List<JwTerm> {
    val first = previousTerm(academicTermOf(date))
    val list = mutableListOf<JwTerm>()
    var t = first
    repeat(count) {
        list.add(t)
        t = previousTerm(t)
    }
    return list
}

@Immutable
data class CourseSlot(
    val name: String,
    val teacher: String,
    val location: String,
    /** 1 = Monday ... 7 = Sunday */
    val weekday: Int,
    /** 1-based period numbers within the day */
    val startPeriod: Int,
    val endPeriod: Int,
    /** Weeks this course is active; empty when the source text could not be parsed. */
    val weeks: Set<Int>,
    val weekText: String,
    val courseId: String,
    val className: String,
)

data class GradeItem(
    val courseId: String,
    val name: String,
    val teacher: String,
    val creditText: String,
    val scoreText: String,
    val gradePointText: String,
    /** 课程性质, e.g. 必修 / 选修 */
    val nature: String,
    /** 课程类别 */
    val category: String,
    val term: String,
    val examType: String,
    val className: String,
    /** null = unrecognised score text (e.g. 缓考) */
    val passed: Boolean?,
) {
    val credit: Double? get() = creditText.trim().toDoubleOrNull()
    val score: Double? get() = scoreText.trim().toDoubleOrNull()
    val gradePoint: Double? get() = gradePointText.trim().toDoubleOrNull()
}

data class GradeSummary(
    val totalCredits: Double,
    val weightedAverage: Double?,
    /** GPA weighted by credits, required courses only when their nature can be identified. */
    val gpa: Double?,
    val requiredCredits: Double,
    val courseCount: Int,
)

data class ExamItem(
    val courseName: String,
    val time: String,
    val location: String,
    val campus: String,
    val seatNo: String,
    val batch: String,
    val examType: String,
    val creditText: String,
    val className: String,
    val teacher: String,
)
