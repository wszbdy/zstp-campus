package com.zstp.campus.ui.jw

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zstp.campus.data.jw.JwTerm
import com.zstp.campus.ui.common.cdsTap
import com.zstp.campus.ui.theme.cds.CdsCard
import com.zstp.campus.ui.theme.cds.CdsPill
import com.zstp.campus.ui.theme.cds.CdsRadius
import com.zstp.campus.ui.theme.cds.CdsSpace
import com.zstp.campus.ui.theme.cds.CdsType
import com.zstp.campus.ui.theme.cds.cdsColors

/**
 * Inline year + semester picker for the timetable. Years default to the current academic year
 * plus the previous 4; "更早学年" extends the list, so old terms are not limited to JwTermChips.
 */
@Composable
fun TermPickerPanel(
    currentTerm: JwTerm,
    selectedTerm: JwTerm,
    savedTerms: Set<JwTerm>,
    onSelect: (JwTerm) -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = cdsColors
    var yearCount by remember {
        mutableStateOf(maxOf(5, currentTerm.xn - selectedTerm.xn + 1).coerceAtLeast(5))
    }
    var selectedYear by remember { mutableStateOf(selectedTerm.xn) }
    var selectedXq by remember { mutableStateOf(selectedTerm.xq) }
    val years = remember(yearCount) { (0 until yearCount).map { currentTerm.xn - it } }

    fun pick(year: Int, xq: Int) {
        selectedYear = year
        selectedXq = xq
        onSelect(JwTerm(year, xq))
    }

    CdsCard(modifier = modifier.fillMaxWidth(), padding = PaddingValues(CdsSpace.md)) {
        Text(
            text = "选择学年 / 学期",
            color = c.ink,
            fontSize = CdsType.body,
            fontWeight = FontWeight.SemiBold,
        )
        Spacer(Modifier.height(CdsSpace.sm))
        Text(text = "学年", color = c.muted, fontSize = CdsType.caption)
        Spacer(Modifier.height(CdsSpace.xs))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(CdsSpace.sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            years.forEach { year ->
                val selected = year == selectedYear
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(CdsRadius.pill))
                        .background(if (selected) c.brand else c.s1)
                        .cdsTap(onTap = { selectedYear = year })
                        .padding(horizontal = CdsSpace.md, vertical = 7.dp),
                ) {
                    Text(
                        text = "$year-${year + 1}",
                        color = if (selected) c.onBrand else c.inkSecondary,
                        fontSize = CdsType.caption,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(CdsRadius.pill))
                    .background(c.s1)
                    .cdsTap(onTap = { yearCount += 4 })
                    .padding(horizontal = CdsSpace.md, vertical = 7.dp),
            ) {
                Text(
                    text = "更早学年 ‹",
                    color = c.brand,
                    fontSize = CdsType.caption,
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }

        Spacer(Modifier.height(CdsSpace.md))
        Text(text = "学期", color = c.muted, fontSize = CdsType.caption)
        Spacer(Modifier.height(CdsSpace.xs))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(CdsSpace.sm),
        ) {
            listOf(3 to "第一学期", 12 to "第二学期").forEach { (xq, label) ->
                val term = JwTerm(selectedYear, xq)
                val selected = selectedXq == xq
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(CdsRadius.lg))
                        .background(if (selected) c.brand else c.s1)
                        .cdsTap(onTap = { pick(selectedYear, xq) })
                        .padding(horizontal = CdsSpace.sm, vertical = CdsSpace.md),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = label,
                        color = if (selected) c.onBrand else c.ink,
                        fontSize = CdsType.body,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                    )
                    Spacer(Modifier.height(CdsSpace.xs))
                    Row(horizontalArrangement = Arrangement.spacedBy(CdsSpace.xs)) {
                        if (term == currentTerm) {
                            CdsPill(text = "当前", color = if (selected) c.onBrand else c.brand)
                        }
                        if (savedTerms.contains(term)) {
                            CdsPill(text = "已保存", color = if (selected) c.onBrand else c.success)
                        }
                    }
                }
            }
        }

        if (selectedTerm != currentTerm) {
            Spacer(Modifier.height(CdsSpace.md))
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Spacer(Modifier.weight(1f))
                Text(
                    text = "回到当前学期",
                    color = c.brand,
                    fontSize = CdsType.bodySm,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier
                        .clip(RoundedCornerShape(CdsRadius.pill))
                        .cdsTap(onTap = { onSelect(currentTerm) })
                        .padding(horizontal = CdsSpace.sm, vertical = CdsSpace.xs),
                )
            }
        }
        Spacer(Modifier.height(CdsSpace.xs))
        Text(
            text = "已保存的学期可离线查看；未保存的学期选择后会自动从教务拉取。",
            color = c.muted,
            fontSize = CdsType.caption,
            lineHeight = 15.sp,
        )
    }
}
