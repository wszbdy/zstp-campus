package com.zstp.campus.ui.common

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.zstp.campus.ui.theme.cds.CdsLayout
import com.zstp.campus.ui.theme.cds.CdsMotion
import com.zstp.campus.ui.theme.cds.CdsRadius
import com.zstp.campus.ui.theme.cds.CdsReduceMotion
import com.zstp.campus.ui.theme.cds.CdsSize
import com.zstp.campus.ui.theme.cds.CdsSpace
import com.zstp.campus.ui.theme.cds.CdsType
import com.zstp.campus.ui.theme.cds.cdsColors
import kotlin.math.roundToInt

data class CdsTabItem(val label: String, val icon: ImageVector)

/**
 * Apple Liquid Glass style sliding tab bar, translated from the
 * design-system-layouts-skill `lg-segmented-switch` optical layers:
 * recessed translucent track, pointer-tracked specular glaze, spring-overshoot thumb,
 * top meniscus highlight and a short brightness sheen while morphing between tabs.
 */
@Composable
fun CdsLiquidTabBar(
    items: List<CdsTabItem>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = cdsColors
    val shape = RoundedCornerShape(CdsRadius.pill)

    val trackBg = if (c.isDark) {
        Brush.verticalGradient(
            listOf(Color.White.copy(alpha = 0.09f), Color.White.copy(alpha = 0.05f)),
        )
    } else {
        Brush.verticalGradient(
            listOf(Color(0xFF767680).copy(alpha = 0.14f), Color(0xFF767680).copy(alpha = 0.09f)),
        )
    }
    val thumbBg = if (c.isDark) {
        Brush.verticalGradient(
            listOf(
                Color.White.copy(alpha = 0.25f),
                Color.White.copy(alpha = 0.11f),
                Color(0xFFD2E8FF).copy(alpha = 0.17f),
            ),
        )
    } else {
        Brush.verticalGradient(
            listOf(
                Color.White.copy(alpha = 0.94f),
                Color.White.copy(alpha = 0.72f),
                Color(0xFFF0F5FF).copy(alpha = 0.86f),
            ),
        )
    }
    val glareBase = if (c.isDark) Color.White.copy(alpha = 0.22f) else Color.White.copy(alpha = 0.52f)
    val meniscusColors = if (c.isDark) {
        listOf(
            0.08f to Color.Transparent,
            0.30f to Color.White.copy(alpha = 0.65f),
            0.68f to Color(0xFF82C6FF).copy(alpha = 0.52f),
            0.92f to Color.Transparent,
        )
    } else {
        listOf(
            0.08f to Color.Transparent,
            0.32f to Color.White.copy(alpha = 0.92f),
            0.66f to Color(0xFFC6E0FF).copy(alpha = 0.55f),
            0.92f to Color.Transparent,
        )
    }

    val overshoot = CubicBezierEasing(0.32f, 1.22f, 0.42f, 1f)
    val durMove = CdsReduceMotion.scale(420)
    val durWidth = CdsReduceMotion.scale(380)
    val durMorph = CdsReduceMotion.scale(320)
    val durColor = CdsReduceMotion.scale(220)

    var pointer by remember { mutableStateOf<Offset?>(null) }
    val glareAlpha by animateFloatAsState(
        targetValue = if (pointer != null) 1f else 0f,
        animationSpec = tween(CdsReduceMotion.scale(240), easing = CdsMotion.EaseOut),
        label = "lg-glare",
    )

    val morph = remember { Animatable(0f) }
    var firstSelection by remember { mutableStateOf(true) }
    LaunchedEffect(selectedIndex) {
        if (firstSelection) {
            firstSelection = false
            return@LaunchedEffect
        }
        morph.snapTo(1f)
        morph.animateTo(0f, tween(durMorph, easing = CdsMotion.EaseOut))
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = CdsLayout.gutter, vertical = CdsSpace.sm),
    ) {
        val trackHeight = 62.dp
        val inset = 4.dp
        val itemWidth = (maxWidth - inset * 2) / items.size
        val targetX = inset + itemWidth * selectedIndex
        val thumbX by animateDpAsState(
            targetValue = targetX,
            animationSpec = tween(durMove, easing = overshoot),
            label = "lg-thumb-x",
        )
        val thumbW by animateDpAsState(
            targetValue = itemWidth,
            animationSpec = tween(durWidth, easing = overshoot),
            label = "lg-thumb-w",
        )
        val thumbH = trackHeight - inset * 2

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(trackHeight)
                .clip(shape)
                .background(trackBg)
                .border(
                    width = 0.5.dp,
                    color = if (c.isDark) Color.White.copy(alpha = 0.16f) else Color(0x26000000),
                    shape = shape,
                )
                .drawBehind {
                    val pos = pointer ?: return@drawBehind
                    val radius = 70.dp.toPx()
                    drawRoundRect(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                glareBase.copy(alpha = glareBase.alpha * glareAlpha),
                                Color.Transparent,
                            ),
                            center = pos,
                            radius = radius,
                        ),
                        cornerRadius = CornerRadius(size.height / 2f, size.height / 2f),
                    )
                }
                .pointerInput(Unit) {
                    awaitPointerEventScope {
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            val change = event.changes.firstOrNull()
                            if (change != null) {
                                pointer = if (change.pressed) change.position else null
                            }
                        }
                    }
                },
        ) {
            // Sliding glass thumb
            Box(
                modifier = Modifier
                    .offset { IntOffset(thumbX.roundToPx(), inset.roundToPx()) }
                    .width(thumbW)
                    .height(thumbH)
                    .shadow(
                        elevation = if (c.isDark) 8.dp else 5.dp,
                        shape = shape,
                        clip = false,
                        ambientColor = Color.Black.copy(alpha = 0.18f),
                        spotColor = Color.Black.copy(alpha = 0.18f),
                    )
                    .clip(shape)
                    .background(thumbBg)
                    .border(
                        width = 0.5.dp,
                        color = if (c.isDark) Color.White.copy(alpha = 0.26f) else Color.White.copy(alpha = 0.9f),
                        shape = shape,
                    )
                    .drawBehind {
                        // Top meniscus: horizontal white -> icy blue sheen, faded out by 42% height.
                        val bandHeight = size.height * 0.42f
                        drawRect(
                            brush = Brush.horizontalGradient(
                                colorStops = meniscusColors.toTypedArray(),
                                startX = 0f,
                                endX = size.width,
                            ),
                            size = Size(size.width, bandHeight),
                        )
                        if (morph.value > 0f) {
                            drawRect(color = Color.White.copy(alpha = 0.15f * morph.value))
                        }
                    },
            )

            // Labels + icons sit above the thumb
            Row(modifier = Modifier.fillMaxSize()) {
                items.forEachIndexed { index, item ->
                    val selected = index == selectedIndex
                    val tint by animateColorAsState(
                        targetValue = if (selected) c.ink else c.muted,
                        animationSpec = tween(durColor, easing = CdsMotion.EaseOut),
                        label = "lg-tint",
                    )
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                        modifier = Modifier
                            .width(itemWidth)
                            .fillMaxHeight()
                            .clip(shape)
                            .cdsTap(onTap = { onSelect(index) })
                            .padding(top = 2.dp),
                    ) {
                        Icon(
                            imageVector = item.icon,
                            contentDescription = item.label,
                            tint = tint,
                            modifier = Modifier.size(CdsSize.icon),
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = item.label,
                            color = tint,
                            fontSize = CdsType.caption,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}
