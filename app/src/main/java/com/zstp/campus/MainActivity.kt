package com.zstp.campus

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.zstp.campus.ui.MainScaffold
import com.zstp.campus.ui.theme.cds.ZstpTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            ZstpTheme {
                MainScaffold()
            }
        }
    }
}
