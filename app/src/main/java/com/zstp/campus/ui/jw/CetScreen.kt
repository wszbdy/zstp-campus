package com.zstp.campus.ui.jw

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.zstp.campus.ui.theme.cds.CdsLayout
import com.zstp.campus.ui.theme.cds.CdsSpace

@Composable
fun CetScreen(onBack: () -> Unit) {
    Column(
        Modifier
            .fillMaxSize()
            .padding(horizontal = CdsLayout.gutter),
    ) {
        Spacer(Modifier.height(CdsSpace.md))
        JwBackHeader(title = "四六级", onBack = onBack)
        Spacer(Modifier.height(CdsSpace.lg))
        JwMessageCard(
            title = "四六级查询",
            message = "将通过中国教育考试网官方查询页（cet.neea.edu.cn/cet/）内嵌 WebView 查询：填写准考证号和姓名，验证码由用户手动输入，成绩解析后保存在本机。该模块在 M4 接入。",
        )
    }
}
