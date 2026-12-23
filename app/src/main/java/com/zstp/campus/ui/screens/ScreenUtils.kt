package com.zstp.campus.ui.screens

import java.time.DayOfWeek
import java.time.LocalDate

internal fun weekdayZh(day: DayOfWeek): String = when (day) {
    DayOfWeek.MONDAY -> "周一"
    DayOfWeek.TUESDAY -> "周二"
    DayOfWeek.WEDNESDAY -> "周三"
    DayOfWeek.THURSDAY -> "周四"
    DayOfWeek.FRIDAY -> "周五"
    DayOfWeek.SATURDAY -> "周六"
    DayOfWeek.SUNDAY -> "周日"
}

internal fun dateTitle(today: LocalDate): String =
    "${today.monthValue}月${today.dayOfMonth}日 · ${weekdayZh(today.dayOfWeek)}"
