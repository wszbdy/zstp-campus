package com.zstp.campus.ui

import android.app.Application
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.School
import androidx.compose.material.icons.outlined.WaterDrop
import androidx.compose.material.icons.outlined.WbSunny
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import com.zstp.campus.ui.common.CdsLiquidTabBar
import com.zstp.campus.ui.common.CdsTabItem
import com.zstp.campus.ui.jw.JwLoginDialog
import com.zstp.campus.ui.jw.JwViewModel
import com.zstp.campus.ui.power.PowerViewModel
import com.zstp.campus.ui.power.PowerWebViewScreen
import com.zstp.campus.ui.screens.LifeScreen
import com.zstp.campus.ui.water.WaterViewModel
import com.zstp.campus.ui.screens.MineScreen
import com.zstp.campus.ui.screens.ScheduleScreen
import com.zstp.campus.ui.screens.StudyScreen
import com.zstp.campus.ui.screens.TodayScreen
import com.zstp.campus.ui.theme.cds.CdsMotion
import com.zstp.campus.ui.theme.cds.cdsColors

private enum class MainTab(val label: String, val icon: ImageVector) {
    Today("今日课程", Icons.Outlined.WbSunny),
    Schedule("课表", Icons.Outlined.CalendarMonth),
    Study("学习", Icons.Outlined.School),
    Life("生活", Icons.Outlined.WaterDrop),
    Mine("我的", Icons.Outlined.Person),
}

private val mainTabs = MainTab.entries.map { CdsTabItem(it.label, it.icon) }

@Composable
fun MainScaffold() {
    val c = cdsColors
    val app = LocalContext.current.applicationContext as Application
    val vm: JwViewModel = viewModel(
        factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T = JwViewModel(app) as T
        },
    )
    val powerVm: PowerViewModel = viewModel(
        factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T = PowerViewModel(app) as T
        },
    )
    val waterVm: WaterViewModel = viewModel(
        factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T = WaterViewModel(app) as T
        },
    )
    var tab by remember { mutableStateOf(MainTab.Today) }

    // Session probes run on every ON_START (cold start + returning from background); ViewModels debounce 60s.
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_START) {
                vm.checkSessionOnStart()
                powerVm.checkSessionOnStart()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    LaunchedEffect(Unit) {
        vm.checkSessionOnStart()
        powerVm.checkSessionOnStart()
    }

    Box(Modifier.fillMaxSize()) {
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
                    MainTab.Today -> TodayScreen(vm)
                    MainTab.Schedule -> ScheduleScreen(vm)
                    MainTab.Study -> StudyScreen(vm)
                    MainTab.Life -> LifeScreen(powerVm, waterVm)
                    MainTab.Mine -> MineScreen(vm, powerVm)
                }
            }
            CdsLiquidTabBar(
                items = mainTabs,
                selectedIndex = tab.ordinal,
                onSelect = { index -> tab = MainTab.entries[index] },
            )
        }

        if (vm.loginVisible) {
            JwLoginDialog(vm)
        }
        if (powerVm.webVisible) {
            PowerWebViewScreen(powerVm)
        }
    }
}
