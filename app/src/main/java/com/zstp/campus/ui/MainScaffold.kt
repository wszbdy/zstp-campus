package com.zstp.campus.ui

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.School
import androidx.compose.material.icons.outlined.WaterDrop
import androidx.compose.material.icons.outlined.WbSunny
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.zstp.campus.ui.common.cdsTap
import com.zstp.campus.ui.screens.LifeScreen
import com.zstp.campus.ui.screens.MineScreen
import com.zstp.campus.ui.screens.ScheduleScreen
import com.zstp.campus.ui.screens.StudyScreen
import com.zstp.campus.ui.screens.TodayScreen
import com.zstp.campus.ui.theme.cds.CdsLayout
import com.zstp.campus.ui.theme.cds.CdsMotion
import com.zstp.campus.ui.theme.cds.CdsRadius
import com.zstp.campus.ui.theme.cds.CdsSize
import com.zstp.campus.ui.theme.cds.CdsSpace
import com.zstp.campus.ui.theme.cds.CdsType
import com.zstp.campus.ui.theme.cds.cdsColors

private enum class MainTab(val label: String, val icon: ImageVector) {
    Today("今日课程", Icons.Outlined.WbSunny),
    Schedule("课表", Icons.Outlined.CalendarMonth),
    Study("学习", Icons.Outlined.School),
    Life("生活", Icons.Outlined.WaterDrop),
    Mine("我的", Icons.Outlined.Person),
}

@Composable
fun MainScaffold() {
    val c = cdsColors
    var tab by remember { mutableStateOf(MainTab.Today) }
    Column(
        Modifier
            .fillMaxSize()
            .background(c.page)
            .systemBarsPadding(),
    ) {
        Crossfade(
            targetState = tab,
            animationSpec = tween(CdsMotion.durBase, easing = CdsMotion.EaseOut),
            label = "main-tab",
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
        ) { current ->
            when (current) {
                MainTab.Today -> TodayScreen()
                MainTab.Schedule -> ScheduleScreen()
                MainTab.Study -> StudyScreen()
                MainTab.Life -> LifeScreen()
                MainTab.Mine -> MineScreen()
            }
        }
        CdsBottomBar(current = tab, onSelect = { tab = it })
    }
}

@Composable
private fun CdsBottomBar(current: MainTab, onSelect: (MainTab) -> Unit) {
    val c = cdsColors
    val shape = RoundedCornerShape(CdsRadius.composer)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = CdsLayout.gutter, vertical = CdsSpace.sm)
            .clip(shape)
            .background(c.s2)
            .border(0.5.dp, c.hairline, shape)
            .padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MainTab.entries.forEach { item ->
            val selected = item == current
            val tint = if (selected) c.brand else c.muted
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(CdsRadius.lg))
                    .cdsTap(onTap = { onSelect(item) })
                    .padding(vertical = 4.dp),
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
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                    maxLines = 1,
                )
            }
        }
    }
}
