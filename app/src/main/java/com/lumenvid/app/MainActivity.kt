package com.lumenvid.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import com.lumenvid.app.ui.AppNavHost
import com.lumenvid.app.ui.ThemeController
import com.lumenvid.core.theme.LumenvidTheme
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject
    lateinit var themeController: ThemeController

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            // ARCH-06: exactly ONE LumenvidTheme wrapper for the whole app. The
            // dark flag comes from ThemeController (shared singleton) which
            // ViewModels sync from the active profile's dark_mode preference —
            // no nested per-screen themes, no double-wrap theme flash.
            val darkTheme by themeController.darkTheme.collectAsState()
            LumenvidTheme(darkTheme = darkTheme) {
                AppNavHost()
            }
        }
    }
}
