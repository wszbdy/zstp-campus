package com.zstp.campus.ui.theme.cds

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zstp.campus.ui.common.cdsTap

/** White card on the page canvas: micro-contrast surface plus a 0.5dp hairline border. */
@Composable
fun CdsCard(
    modifier: Modifier = Modifier,
    radius: Dp = CdsRadius.composer,
    padding: PaddingValues = PaddingValues(CdsSpace.lg),
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val c = cdsColors
    val shape = RoundedCornerShape(radius)
    var m = modifier
        .clip(shape)
        .background(c.s2)
        .border(0.5.dp, c.hairline, shape)
    if (onClick != null) m = m.cdsTap(onTap = onClick)
    Column(m.padding(padding), content = content)
}

@Composable
fun CdsSectionTitle(
    text: String,
    trailing: String? = null,
    modifier: Modifier = Modifier,
    onTrailingClick: (() -> Unit)? = null,
) {
    val c = cdsColors
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = CdsLayout.gutter),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = text,
            color = c.ink,
            fontSize = CdsType.title,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.weight(1f),
        )
        if (trailing != null) {
            Text(
                text = trailing,
                color = c.brand,
                fontSize = CdsType.caption,
                modifier = if (onTrailingClick != null) {
                    Modifier.cdsTap(onTap = onTrailingClick)
                } else {
                    Modifier
                },
            )
        }
    }
}

/** Small pill label, used for status hints such as "待接入" or "低余额". */
@Composable
fun CdsPill(
    text: String,
    color: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier,
) {
    Text(
        text = text,
        color = color,
        fontSize = CdsType.caption,
        fontWeight = FontWeight.Medium,
        modifier = modifier
            .clip(RoundedCornerShape(CdsRadius.pill))
            .background(color.copy(alpha = 0.10f))
            .padding(horizontal = CdsSpace.sm, vertical = 3.dp),
    )
}
