package com.zstp.campus.ui.jw

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zstp.campus.data.jw.GradeItem
import com.zstp.campus.data.jw.GradeSummary
import com.zstp.campus.data.jw.JwTerm
import com.zstp.campus.ui.common.cdsTap
import com.zstp.campus.ui.theme.cds.CdsCard
import com.zstp.campus.ui.theme.cds.CdsLayout
import com.zstp.campus.ui.theme.cds.CdsPill
import com.zstp.campus.ui.theme.cds.CdsRadius
import com.zstp.campus.ui.theme.cds.CdsSpace
import com.zstp.campus.ui.theme.cds.CdsType
import com.zstp.campus.ui.theme.cds.cdsColors
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun GradesScreen(vm: JwViewModel, onBack: () -> Unit) {
    val c = cdsColors
    val terms = vm.terms
    val selectedTerm: JwTerm = vm.gradeTerm ?: vm.defaultGradeTerm
    LaunchedEffect(Unit) {
        if (vm.gradesState is GradesUiState.Empty) vm.loadGrades(vm.defaultGradeTerm)
    }
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = CdsLayout.gutter),
    ) {
        Spacer(Modifier.height(CdsSpace.md))
        JwBackHeader(title = "成绩绩点", onBack = onBack)
        Spacer(Modifier.height(CdsSpace.md))
        JwTermChips(terms = terms, selected = selectedTerm, onSelect = { vm.loadGrades(it) })
        Spacer(Modifier.height(CdsSpace.sm))

        when (val state = vm.gradesState) {
            GradesUiState.Empty, GradesUiState.Loading -> JwMessageCard(
                title = "正在读取成绩",
                message = "正在从正方教务获取 ${selectedTerm.label} 的成绩…",
            )

            GradesUiState.NeedsLogin -> JwMessageCard(
                title = "登录状态已失效",
                message = "重新登录教务后继续查看成绩。",
                actionLabel = "登录教务",
                onAction = { vm.openLogin { vm.loadGrades(selectedTerm) } },
            )

            is GradesUiState.Error -> JwMessageCard(
                title = "读取失败",
                message = state.message,
                actionLabel = "重试",
                onAction = { vm.loadGrades(selectedTerm) },
            )

            is GradesUiState.Success -> {
                if (state.fetchedAt > 0L) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = CdsSpace.sm),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = (if (state.fromCache) "已缓存 · 更新于 " else "更新于 ") +
                                formatGradesTime(state.fetchedAt),
                            color = c.muted,
                            fontSize = CdsType.caption,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            text = "刷新",
                            color = c.brand,
                            fontSize = CdsType.bodySm,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier
                                .cdsTap(onTap = { vm.loadGrades(state.term, forceRefresh = true) })
                                .padding(horizontal = CdsSpace.sm, vertical = CdsSpace.xs),
                        )
                    }
                }
                GradesSummaryCard(state.summary)
                Spacer(Modifier.height(CdsSpace.md))
                if (state.items.isEmpty()) {
                    JwMessageCard(
                        title = "暂无成绩",
                        message = "${state.term.label} 没有查询到成绩记录，可以切换到其他学期看看。",
                    )
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(CdsSpace.sm)) {
                        state.items.forEach { GradeRow(it) }
                    }
                }
            }
        }
        Spacer(Modifier.height(CdsSpace.xxl))
    }
}

@Composable
private fun GradesSummaryCard(summary: GradeSummary) {
    val c = cdsColors
    CdsCard(modifier = Modifier.fillMaxWidth()) {
        Row(modifier = Modifier.fillMaxWidth()) {
            MetricCell(
                value = formatOne(summary.totalCredits),
                label = "总学分",
                modifier = Modifier.weight(1f),
            )
            MetricCell(
                value = summary.weightedAverage?.let { formatTwo(it) } ?: "—",
                label = "加权均分",
                modifier = Modifier.weight(1f),
            )
            MetricCell(
                value = summary.gpa?.let { formatTwo(it) } ?: "—",
                label = "绩点（必修）",
                modifier = Modifier.weight(1f),
            )
        }
        Spacer(Modifier.height(CdsSpace.sm))
        Text(
            text = "绩点仅统计必修课，按学分加权；共 ${summary.courseCount} 条记录。",
            color = c.muted,
            fontSize = CdsType.caption,
        )
    }
}

@Composable
private fun MetricCell(value: String, label: String, modifier: Modifier = Modifier) {
    val c = cdsColors
    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = value,
            color = c.ink,
            fontSize = CdsType.numLg,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = label,
            color = c.muted,
            fontSize = CdsType.caption,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun GradeRow(item: GradeItem) {
    val c = cdsColors
    val scoreColor = when (item.passed) {
        true -> c.ink
        false -> c.danger
        null -> c.inkSecondary
    }
    CdsCard(
        modifier = Modifier.fillMaxWidth(),
        padding = androidx.compose.foundation.layout.PaddingValues(
            horizontal = CdsSpace.lg,
            vertical = CdsSpace.md,
        ),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = item.name,
                    color = c.ink,
                    fontSize = CdsType.title,
                    fontWeight = FontWeight.SemiBold,
                    lineHeight = 19.sp,
                )
                Spacer(Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (item.nature.isNotBlank()) {
                        CdsPill(
                            text = item.nature,
                            color = if (item.nature.contains("必修")) c.brand else c.muted,
                        )
                        Spacer(Modifier.size(CdsSpace.xs))
                    }
                    Text(
                        text = buildString {
                            if (item.creditText.isNotBlank()) append("${item.creditText} 学分")
                            if (item.teacher.isNotBlank()) {
                                if (isNotEmpty()) append(" · ")
                                append(item.teacher)
                            }
                        },
                        color = c.muted,
                        fontSize = CdsType.caption,
                    )
                }
            }
            Spacer(Modifier.size(CdsSpace.md))
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = item.scoreText.ifBlank { "—" },
                    color = scoreColor,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                )
                if (item.gradePointText.isNotBlank()) {
                    Text(
                        text = "绩点 ${item.gradePointText}",
                        color = c.muted,
                        fontSize = CdsType.caption,
                    )
                }
            }
        }
    }
}

private fun formatOne(v: Double): String = String.format(Locale.US, "%.1f", v)
private fun formatTwo(v: Double): String = String.format(Locale.US, "%.2f", v)

private val gradesTimeFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("MM-dd HH:mm")

private fun formatGradesTime(millis: Long): String =
    Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).format(gradesTimeFormatter)
