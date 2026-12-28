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
import com.zstp.campus.ui.common.AppIcons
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
import com.zstp.campus.MainActivity
import com.zstp.campus.ui.theme.cds.CdsMotion
import com.zstp.campus.ui.theme.cds.cdsColors

private enum class MainTab(val label: String, val icon: ImageVector) {
    Today("今日课程", AppIcons.WbSunny),
    Schedule("课表", AppIcons.CalendarMonth),
    Study("学习", AppIcons.School),
    Life("生活", AppIcons.WaterDrop),
    Mine("我的", AppIcons.Person),
}

private val mainTabs = MainTab.entries.map { CdsTabItem(it.label, it.icon) }

@Composable
fun MainScaffold(
    openTab: String? = null,
    onOpenTabHandled: () -> Unit = {},
) {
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

    LaunchedEffect(openTab) {
        if (openTab == MainActivity.TAB_TODAY) tab = MainTab.Today
        if (openTab != null) onOpenTabHandled()
    }

    // Session probes run on ON_START only (cold start + returning from background); each VM gates itself.
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_START) {
                vm.checkSessionOnStart()
                powerVm.refreshOnStart()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    DisposableEffect(vm, powerVm) {
        powerVm.onJwCredentialInvalidated = { vm.markCredentialInvalidated() }
        onDispose { powerVm.onJwCredentialInvalidated = null }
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
