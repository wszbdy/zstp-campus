package com.zstp.campus.ui.jw

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zstp.campus.ui.common.cdsTap
import com.zstp.campus.ui.theme.cds.CdsCard
import com.zstp.campus.ui.theme.cds.CdsRadius
import com.zstp.campus.ui.theme.cds.CdsSpace
import com.zstp.campus.ui.theme.cds.CdsType
import com.zstp.campus.ui.theme.cds.cdsColors

@Composable
fun JwBackHeader(title: String, onBack: () -> Unit) {
    val c = cdsColors
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(CircleShape)
                .background(c.s2)
                .cdsTap(onTap = onBack),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                contentDescription = "返回",
                tint = c.ink,
                modifier = Modifier.size(20.dp),
            )
        }
        Spacer(Modifier.size(CdsSpace.sm))
        Text(
            text = title,
            color = c.ink,
            fontSize = CdsType.display,
            fontWeight = FontWeight.Bold,
        )
    }
}

@Composable
fun JwMessageCard(
    title: String,
    message: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val c = cdsColors
    CdsCard(modifier = modifier.fillMaxWidth()) {
        Text(text = title, color = c.ink, fontSize = CdsType.title, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(CdsSpace.xs))
        Text(text = message, color = c.inkSecondary, fontSize = CdsType.body, lineHeight = 20.sp)
        if (actionLabel != null && onAction != null) {
            Spacer(Modifier.height(CdsSpace.lg))
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(CdsRadius.pill))
                    .background(c.brand)
                    .cdsTap(onTap = onAction)
                    .padding(horizontal = CdsSpace.lg, vertical = CdsSpace.sm),
            ) {
                Text(
                    text = actionLabel,
                    color = c.onBrand,
                    fontSize = CdsType.label,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}

@Composable
fun JwPrimaryPill(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val c = cdsColors
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(CdsRadius.pill))
            .background(c.brand)
            .cdsTap(onTap = onClick)
            .padding(horizontal = CdsSpace.lg, vertical = CdsSpace.sm),
    ) {
        Text(
            text = text,
            color = c.onBrand,
            fontSize = CdsType.label,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

@Composable
fun JwTermChips(
    terms: List<com.zstp.campus.data.jw.JwTerm>,
    selected: com.zstp.campus.data.jw.JwTerm,
    onSelect: (com.zstp.campus.data.jw.JwTerm) -> Unit,
) {
    val c = cdsColors
    // horizontalScroll is required: without it Row measures the last chip with the remaining
    // (tiny) width, wrapping its label into ~17 lines and inflating the whole row height.
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(vertical = CdsSpace.xs),
        horizontalArrangement = Arrangement.spacedBy(CdsSpace.sm),
    ) {
        terms.take(5).forEach { term ->
            val isSelected = term == selected
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(CdsRadius.pill))
                    .background(if (isSelected) c.brand else c.s2)
                    .cdsTap(onTap = { onSelect(term) })
                    .padding(horizontal = CdsSpace.md, vertical = 7.dp),
            ) {
                Text(
                    text = term.label,
                    color = if (isSelected) c.onBrand else c.inkSecondary,
                    fontSize = CdsType.caption,
                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }
    }
}
