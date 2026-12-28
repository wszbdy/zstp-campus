package com.zstp.campus.widget

import androidx.compose.ui.graphics.Color
import androidx.glance.unit.ColorProvider

private fun dayNight(day: Long, night: Long): ColorProvider =
    androidx.glance.color.ColorProvider(day = Color(day), night = Color(night))

internal data class WidgetAColors(
    val cardBg: ColorProvider,
    val primary: ColorProvider,
    val pillBg: ColorProvider,
    val pillText: ColorProvider,
)

internal data class WidgetCoursePalette(
    val bg: ColorProvider,
    val primary: ColorProvider,
    val sub: ColorProvider,
    val bar: ColorProvider,
)

internal data class WidgetStatePalette(
    val bg: ColorProvider,
    val dot: ColorProvider,
    val label: ColorProvider,
    val primary: ColorProvider,
    val bottom: ColorProvider,
)

internal data class WidgetShellColors(
    val cardBg: ColorProvider,
    val headerBg: ColorProvider,
    val headerText: ColorProvider,
    val headerSub: ColorProvider,
    val bodyText: ColorProvider,
    val mutedText: ColorProvider,
)

/** Design-token palettes from the handover mockups, with dark-mode variants for readability. */
internal object WidgetColors {
    val shell = WidgetShellColors(
        cardBg = dayNight(0xFFFFFFFF, 0xFF1E2025),
        headerBg = dayNight(0xFF1D4E89, 0xFF1D4E89),
        headerText = dayNight(0xFFFFFFFF, 0xFFFFFFFF),
        headerSub = dayNight(0xFFE3EDFC, 0xFFE3EDFC),
        bodyText = dayNight(0xFF111318, 0xFFE2E2E9),
        mutedText = dayNight(0xFF62656D, 0xFFA4A8B3),
    )

    val aNext = WidgetAColors(
        cardBg = dayNight(0xFFF8F9FF, 0xFF1E2025),
        primary = dayNight(0xFF191C20, 0xFFE2E2E9),
        pillBg = dayNight(0xFFD6E3FF, 0xFF2F4770),
        pillText = dayNight(0xFF001B3E, 0xFFD6E3FF),
    )

    val aOngoing = WidgetAColors(
        cardBg = dayNight(0xFFD6E3FF, 0xFF1D4E89),
        primary = dayNight(0xFF001B3E, 0xFFFFFFFF),
        pillBg = dayNight(0xFF1D4E89, 0xFFD6E3FF),
        pillText = dayNight(0xFFFFFFFF, 0xFF001B3E),
    )

    val aFuture = WidgetAColors(
        cardBg = dayNight(0xFFF8F9FF, 0xFF1E2025),
        primary = dayNight(0xFF191C20, 0xFFE2E2E9),
        pillBg = dayNight(0xFFE1E2E9, 0xFF2A2D34),
        pillText = dayNight(0xFF191C20, 0xFFC4C6CF),
    )

    val neutralPillBg = dayNight(0xFFE1E2E9, 0xFF2A2D34)
    val neutralPillText = dayNight(0xFF191C20, 0xFFC4C6CF)

    /** Three fixed course colors: teal, blue, orange (assigned by course-name hash). */
    val coursePalettes = listOf(
        WidgetCoursePalette(
            bg = dayNight(0xFFDCF2EC, 0xFF17332E),
            primary = dayNight(0xFF111318, 0xFFE6F4F0),
            sub = dayNight(0xFF41454D, 0xFFB8CFC9),
            bar = dayNight(0xFF0F6B5C, 0xFF5FD0B8),
        ),
        WidgetCoursePalette(
            bg = dayNight(0xFFE3EDFC, 0xFF1B2E4A),
            primary = dayNight(0xFF111318, 0xFFE6EEFF),
            sub = dayNight(0xFF41454D, 0xFFB9C8E2),
            bar = dayNight(0xFF1D4E89, 0xFF8FB8FF),
        ),
        WidgetCoursePalette(
            bg = dayNight(0xFFFFEBD6, 0xFF3B2A17),
            primary = dayNight(0xFF111318, 0xFFFFE9D2),
            sub = dayNight(0xFF41454D, 0xFFD8C3AE),
            bar = dayNight(0xFF9A4A00, 0xFFFFB25C),
        ),
    )

    val courseOngoing = WidgetCoursePalette(
        bg = dayNight(0xFF1D4E89, 0xFF1D4E89),
        primary = dayNight(0xFFFFFFFF, 0xFFFFFFFF),
        sub = dayNight(0xFFE3EDFC, 0xFFE3EDFC),
        bar = dayNight(0xFFFFB25C, 0xFFFFB25C),
    )

    val semesterFinished = WidgetStatePalette(
        bg = dayNight(0xFFDCF2EC, 0xFF17332E),
        dot = dayNight(0xFF0F6B5C, 0xFF62D5BE),
        label = dayNight(0xFF0F6B5C, 0xFF62D5BE),
        primary = dayNight(0xFF111318, 0xFFE6F4F0),
        bottom = dayNight(0xFF0F6B5C, 0xFF9FD9CC),
    )

    val semesterVacation = WidgetStatePalette(
        bg = dayNight(0xFFFFEBD6, 0xFF3B2A17),
        dot = dayNight(0xFF9A4A00, 0xFFFFB25C),
        label = dayNight(0xFF8A4200, 0xFFFFB25C),
        primary = dayNight(0xFF111318, 0xFFFFE9D2),
        bottom = dayNight(0xFF8A4200, 0xFFE0B685),
    )
}
