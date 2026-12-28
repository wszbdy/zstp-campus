package com.zstp.campus

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.zstp.campus.ui.MainScaffold
import com.zstp.campus.ui.theme.cds.ZstpTheme
import com.zstp.campus.widget.WidgetUpdater

class MainActivity : ComponentActivity() {
    private var openTab by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        openTab = intent.getStringExtra(EXTRA_OPEN_TAB)
        setContent {
            ZstpTheme {
                MainScaffold(
                    openTab = openTab,
                    onOpenTabHandled = { openTab = null },
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        openTab = intent.getStringExtra(EXTRA_OPEN_TAB)
    }

    override fun onStart() {
        super.onStart()
        WidgetUpdater.requestUpdate(applicationContext)
    }

    companion object {
        const val EXTRA_OPEN_TAB = "open_tab"
        const val TAB_TODAY = "today"
    }
}
