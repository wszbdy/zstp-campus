package com.zstp.campus.ui.common

import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import com.zstp.campus.ui.theme.cds.CdsMotion
import com.zstp.campus.ui.theme.cds.CdsReduceMotion

/**
 * Press feedback: a 0.985 scale-down with a light haptic tick.
 * No ripple, because cards are large tappable surfaces and the scale already conveys touch.
 */
@Composable
fun Modifier.cdsTap(
    enabled: Boolean = true,
    onTap: () -> Unit,
    onLongPress: (() -> Unit)? = null,
): Modifier {
    val view = LocalView.current
    var pressed by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled) 0.985f else 1f,
        animationSpec = tween(
            durationMillis = CdsReduceMotion.scale(CdsMotion.durFast),
            easing = CdsMotion.EaseOut,
        ),
        label = "cds-press",
    )
    return this
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .pointerInput(enabled, onTap, onLongPress) {
            if (!enabled) return@pointerInput
            detectTapGestures(
                onPress = {
                    pressed = true
                    try {
                        tryAwaitRelease()
                    } finally {
                        pressed = false
                    }
                },
                onTap = {
                    runCatching { view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP) }
                    onTap()
                },
                onLongPress = onLongPress?.let { cb ->
                    {
                        runCatching { view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS) }
                        cb()
                    }
                },
            )
        }
}

/** Full-screen route entrance: 0.98 -> 1 scale, fade, and 10dp rise over 200ms EaseOut. */
@Composable
fun CdsRoute(
    key: Any?,
    from: Float = 0.98f,
    riseDp: Float = 10f,
    content: @Composable () -> Unit,
) {
    val p = rememberCdsEnter(0, key)
    val risePx = with(LocalDensity.current) { riseDp.dp.toPx() }
    Box(
        Modifier
            .fillMaxSize()
            .graphicsLayer {
                val v = p.coerceIn(0f, 1f)
                val s = from + (1f - from) * v
                scaleX = s
                scaleY = s
                alpha = v
                translationY = (1f - v) * risePx
            },
    ) {
        content()
    }
}

/** Staggered entrance progress (0 -> 1) with a 30ms delay per list index. */
@Composable
fun rememberCdsEnter(index: Int, key: Any? = Unit): Float {
    val progress = remember(key, index) { Animatable(0f) }
    LaunchedEffect(key, index) {
        progress.snapTo(0f)
        progress.animateTo(
            targetValue = 1f,
            animationSpec = tween(
                durationMillis = CdsReduceMotion.scale(CdsMotion.durBase),
                delayMillis = CdsReduceMotion.scale(index * 30),
                easing = CdsMotion.EaseOut,
            ),
        )
    }
    return progress.value
}

/** Apply entrance progress as 0.96 -> 1 scale, fade and 8dp rise. */
@Composable
fun Modifier.cdsEnter(progress: Float, riseDp: Float = 8f): Modifier {
    val risePx = with(LocalDensity.current) { riseDp.dp.toPx() }
    return this.graphicsLayer {
        val p = progress.coerceIn(0f, 1f)
        val s = 0.96f + 0.04f * p
        scaleX = s
        scaleY = s
        alpha = p
        translationY = (1f - p) * risePx
    }
}
