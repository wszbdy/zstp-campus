package com.zstp.campus.ui.jw

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zstp.campus.data.jw.ExamItem
import com.zstp.campus.data.jw.JwTerm
import com.zstp.campus.ui.theme.cds.CdsCard
import com.zstp.campus.ui.theme.cds.CdsLayout
import com.zstp.campus.ui.theme.cds.CdsPill
import com.zstp.campus.ui.theme.cds.CdsSpace
import com.zstp.campus.ui.theme.cds.CdsType
import com.zstp.campus.ui.theme.cds.cdsColors

@Composable
fun ExamsScreen(vm: JwViewModel, onBack: () -> Unit) {
    val terms = vm.terms
    val selectedTerm: JwTerm = vm.examTerm ?: vm.currentTerm
    LaunchedEffect(Unit) {
        if (vm.examsState is ExamsUiState.Empty) vm.loadExams(selectedTerm)
    }
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = CdsLayout.gutter),
    ) {
        Spacer(Modifier.height(CdsSpace.md))
        JwBackHeader(title = "考试安排", onBack = onBack)
        Spacer(Modifier.height(CdsSpace.md))
        JwTermChips(terms = terms, selected = selectedTerm, onSelect = { vm.loadExams(it) })
        Spacer(Modifier.height(CdsSpace.sm))

        when (val state = vm.examsState) {
            ExamsUiState.Empty, ExamsUiState.Loading -> JwMessageCard(
                title = "正在读取考试",
                message = "正在从正方教务获取 ${selectedTerm.label} 的考试安排…",
            )

            ExamsUiState.NeedsLogin -> JwMessageCard(
                title = "登录状态已失效",
                message = "重新登录教务后继续查看考试安排。",
                actionLabel = "登录教务",
                onAction = { vm.openLogin { vm.loadExams(selectedTerm) } },
            )

            is ExamsUiState.Error -> JwMessageCard(
                title = "读取失败",
                message = state.message,
                actionLabel = "重试",
                onAction = { vm.loadExams(selectedTerm) },
            )

            is ExamsUiState.Success -> {
                if (state.items.isEmpty()) {
                    JwMessageCard(
                        title = "暂无考试安排",
                        message = "${state.term.label} 没有查询到考试记录。",
                    )
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(CdsSpace.sm)) {
                        state.items.forEach { ExamRow(it) }
                    }
                }
            }
        }
        Spacer(Modifier.height(CdsSpace.xxl))
    }
}

@Composable
private fun ExamRow(item: ExamItem) {
    val c = cdsColors
    CdsCard(modifier = Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = item.courseName,
                color = c.ink,
                fontSize = CdsType.title,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f),
                lineHeight = 19.sp,
            )
            if (item.seatNo.isNotBlank()) {
                CdsPill(text = "座号 ${item.seatNo}", color = c.brand)
            }
        }
        Spacer(Modifier.height(CdsSpace.sm))
        if (item.time.isNotBlank()) {
            Text(
                text = item.time,
                color = c.ink,
                fontSize = CdsType.body,
                fontWeight = FontWeight.Medium,
            )
            Spacer(Modifier.height(2.dp))
        }
        val place = listOf(item.location, item.campus).filter { it.isNotBlank() }.joinToString(" · ")
        if (place.isNotBlank()) {
            Text(
                text = place,
                color = c.inkSecondary,
                fontSize = CdsType.bodySm,
            )
        }
        val meta = listOf(item.batch, item.examType, item.creditText.takeIf { it.isNotBlank() }?.let { "$it 学分" })
            .filter { !it.isNullOrBlank() }
            .joinToString(" · ")
        if (meta.isNotBlank()) {
            Spacer(Modifier.height(CdsSpace.xs))
            Text(
                text = meta,
                color = c.muted,
                fontSize = CdsType.caption,
            )
        }
    }
}
