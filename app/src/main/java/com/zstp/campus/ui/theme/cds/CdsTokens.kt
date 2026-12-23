package com.zstp.campus.ui.theme.cds

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.tween
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * CDS (Campus Design System) tokens.
 *
 * Layered surfaces use micro-contrast instead of heavy shadows; text uses three weights;
 * motion uses five durations and three semantic curves. All rules live here so screens
 * never hard-code colors, spacing, radii or durations.
 */
@Immutable
data class CdsColors(
    val page: Color,
    val s0: Color,
    val s1: Color,
    val s2: Color,
    val ink: Color,
    val inkSecondary: Color,
    val muted: Color,
    val hairline: Color,
    val brand: Color,
    val onBrand: Color,
    val accent: Color,
    val danger: Color,
    val success: Color,
    val warning: Color,
    val isDark: Boolean,
)

val LightCdsColors = CdsColors(
    page = Color(0xFFF3F4F6),
    s0 = Color(0xFFF7F8FA),
    s1 = Color(0xFFFBFBFC),
    s2 = Color(0xFFFFFFFF),
    ink = Color(0xFF1A1A19),
    inkSecondary = Color(0xFF52514E),
    muted = Color(0xFF898781),
    hairline = Color(0x1420201F),
    brand = Color(0xFF1D4E89),
    onBrand = Color(0xFFFFFFFF),
    accent = Color(0xFF2A78D6),
    danger = Color(0xFFD03B3B),
    success = Color(0xFF009300),
    warning = Color(0xFFFAB219),
    isDark = false,
)

val DarkCdsColors = CdsColors(
    page = Color(0xFF0B0B0B),
    s0 = Color(0xFF111112),
    s1 = Color(0xFF151515),
    s2 = Color(0xFF1A1A19),
    ink = Color(0xFFF0F0F2),
    inkSecondary = Color(0xFFB7B7BC),
    muted = Color(0xFF8E8E93),
    hairline = Color(0x24FFFFFF),
    brand = Color(0xFF6EA8E8),
    onBrand = Color(0xFF07131F),
    accent = Color(0xFF6EA8E8),
    danger = Color(0xFFE06A6A),
    success = Color(0xFF4CB04C),
    warning = Color(0xFFF0B43A),
    isDark = true,
)

val LocalCdsColors = staticCompositionLocalOf { LightCdsColors }

/** Current CDS colors; read inside composables instead of touching LocalCdsColors directly. */
val cdsColors: CdsColors
    @Composable
    @ReadOnlyComposable
    get() = LocalCdsColors.current

object CdsRadius {
    val xs: Dp = 4.dp
    val sm: Dp = 6.dp
    val md: Dp = 8.dp
    val lg: Dp = 12.dp
    val xl: Dp = 16.dp
    val xxl: Dp = 20.dp
    val panel: Dp = 14.dp
    val composer: Dp = 24.dp
    val pill: Dp = 999.dp
    val courseCell: Dp = 10.dp

    /** Nested radius: outer surface is 4dp larger than its inner element. */
    fun card(inner: Dp = md): Dp = inner + 4.dp
}

object CdsSpace {
    val hairline: Dp = 2.dp
    val xs: Dp = 4.dp
    val sm: Dp = 8.dp
    val md: Dp = 12.dp
    val lg: Dp = 16.dp
    val xl: Dp = 24.dp
    val xxl: Dp = 32.dp
    val huge: Dp = 48.dp
}

object CdsSize {
    val control: Dp = 32.dp
    val icon: Dp = 20.dp
    val iconSm: Dp = 17.dp
    val iconLg: Dp = 26.dp
    val btnSm: Dp = 32.dp
    val btnMd: Dp = 36.dp
    val btnLg: Dp = 44.dp
}

object CdsType {
    val body: TextUnit = 13.sp
    val bodySm: TextUnit = 12.sp
    val caption: TextUnit = 11.sp
    val label: TextUnit = 12.sp
    val title: TextUnit = 15.sp
    val titleLg: TextUnit = 17.sp
    val display: TextUnit = 22.sp
    val numLg: TextUnit = 26.sp

    /** Only one primary number per page is allowed to use this size (e.g. power balance). */
    val numXl: TextUnit = 62.sp

    val prose: TextUnit = 16.sp
    val proseLeading: TextUnit = 24.sp
}

object CdsLayout {
    val gutter: Dp = 16.dp
    val cardPadding: Dp = 16.dp
    val sectionGap: Dp = 24.dp
    val itemGap: Dp = 12.dp
    val touchMin: Dp = 48.dp
}

object CdsMotion {
    const val durFast = 60
    const val durSnap = 120
    const val durBase = 200
    const val durSheet = 300
    const val durSlow = 450

    val EaseOut: Easing = CubicBezierEasing(0.165f, 0.84f, 0.44f, 1f)
    val EaseSnap: Easing = CubicBezierEasing(0.32f, 0.72f, 0f, 1f)
    val EaseOvershoot: Easing = CubicBezierEasing(0.34f, 1.3f, 0.64f, 1f)
    val EaseInOut: Easing = CubicBezierEasing(0.45f, 0f, 0.55f, 1f)

    fun <T> fast(): FiniteAnimationSpec<T> = tween(durFast, easing = EaseOut)
    fun <T> snap(): FiniteAnimationSpec<T> = tween(durSnap, easing = EaseSnap)
    fun <T> base(): FiniteAnimationSpec<T> = tween(durBase, easing = EaseOut)
    fun <T> sheet(): FiniteAnimationSpec<T> = tween(durSheet, easing = EaseOut)
    fun <T> slow(): FiniteAnimationSpec<T> = tween(durSlow, easing = EaseOut)
    fun <T> pop(): FiniteAnimationSpec<T> = tween(durSnap, easing = EaseOvershoot)
}

/** App-level reduce-motion switch; system animator scale is handled by the platform. */
object CdsReduceMotion {
    var appLevelDisabled by mutableStateOf(false)

    val enabled: Boolean
        get() = !appLevelDisabled

    fun scale(ms: Int): Int = if (enabled) ms else 0
}

fun <T> FiniteAnimationSpec<T>.orInstant(): FiniteAnimationSpec<T> =
    if (CdsReduceMotion.enabled) this else tween(0)

@Composable
fun ZstpTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val colors = if (darkTheme) DarkCdsColors else LightCdsColors
    val scheme = if (darkTheme) {
        darkColorScheme(
            primary = colors.brand,
            onPrimary = colors.onBrand,
            secondary = colors.accent,
            background = colors.page,
            onBackground = colors.ink,
            surface = colors.s2,
            onSurface = colors.ink,
            surfaceVariant = colors.s1,
            onSurfaceVariant = colors.inkSecondary,
            error = colors.danger,
        )
    } else {
        lightColorScheme(
            primary = colors.brand,
            onPrimary = colors.onBrand,
            secondary = colors.accent,
            background = colors.page,
            onBackground = colors.ink,
            surface = colors.s2,
            onSurface = colors.ink,
            surfaceVariant = colors.s1,
            onSurfaceVariant = colors.inkSecondary,
            error = colors.danger,
        )
    }
    CompositionLocalProvider(LocalCdsColors provides colors) {
        MaterialTheme(colorScheme = scheme, content = content)
    }
}
