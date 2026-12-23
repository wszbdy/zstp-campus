package com.zstp.campus.ui.jw

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zstp.campus.data.cet.CetResult
import com.zstp.campus.data.cet.CetStore
import com.zstp.campus.ui.theme.cds.CdsCard
import com.zstp.campus.ui.theme.cds.CdsLayout
import com.zstp.campus.ui.theme.cds.CdsSpace
import com.zstp.campus.ui.theme.cds.CdsType
import com.zstp.campus.ui.theme.cds.cdsColors
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@Composable
fun CetScreen(onBack: () -> Unit) {
    val c = cdsColors
    val context = LocalContext.current
    val store = remember { CetStore(context) }
    var saved by remember { mutableStateOf(store.load()) }
    var showWeb by remember { mutableStateOf(false) }
    BackHandler(enabled = showWeb) { showWeb = false }

    if (showWeb) {
        CetWebViewScreen(
            onClose = { showWeb = false },
            onResult = { parsed ->
                val result = CetResult(parsed.totalScore, parsed.oralGrade, System.currentTimeMillis())
                store.save(result)
                saved = result
                showWeb = false
            },
        )
        return
    }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = CdsLayout.gutter),
    ) {
        Spacer(Modifier.height(CdsSpace.md))
        JwBackHeader(title = "四六级", onBack = onBack)
        Spacer(Modifier.height(CdsSpace.lg))

        CdsCard(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = "全国大学英语四、六级考试",
                color = c.ink,
                fontSize = CdsType.title,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.height(CdsSpace.sm))
            Text(
                text = "通过中国教育考试网官方查询页查询：输入姓名、证件号码/准考证号和验证码，读取到成绩后只保存在本机。",
                color = c.inkSecondary,
                fontSize = CdsType.body,
                lineHeight = 20.sp,
            )
            Spacer(Modifier.height(CdsSpace.lg))
            JwPrimaryPill(text = "打开官方查询页", onClick = { showWeb = true })
        }

        val result = saved
        if (result != null) {
            Spacer(Modifier.height(CdsSpace.md))
            CdsCard(modifier = Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "上次查询结果",
                        color = c.ink,
                        fontSize = CdsType.title,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = formatCetTime(result.updatedAt),
                        color = c.muted,
                        fontSize = CdsType.caption,
                    )
                }
                Spacer(Modifier.height(CdsSpace.lg))
                Row(modifier = Modifier.fillMaxWidth()) {
                    CetMetric(
                        value = result.totalScore?.toString() ?: "—",
                        label = "笔试总分",
                        modifier = Modifier.weight(1f),
                    )
                    CetMetric(
                        value = result.oralGrade ?: "—",
                        label = "口试等级",
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
        Spacer(Modifier.height(CdsSpace.xxl))
    }
}

@Composable
private fun CetMetric(value: String, label: String, modifier: Modifier = Modifier) {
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

private val cetTimeFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("MM-dd HH:mm")

private fun formatCetTime(millis: Long): String =
    Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).format(cetTimeFormatter)
