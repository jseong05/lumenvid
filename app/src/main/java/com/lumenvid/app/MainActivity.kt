package com.lumenvid.app

import android.app.PictureInPictureParams
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.util.Rational
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import com.lumenvid.app.ui.AppNavHost
import com.lumenvid.app.ui.ThemeController
import com.lumenvid.core.theme.LumenvidTheme
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

/** True while the Activity is in Picture-in-Picture mode (Phase 5). */
val LocalIsInPipMode = staticCompositionLocalOf { false }

/** 16:9 PIP params; auto-enter on Android 12+ is guarded by SDK_INT >= S. */
fun buildPipParams(autoEnterEnabled: Boolean): PictureInPictureParams =
    PictureInPictureParams.Builder()
        .setAspectRatio(Rational(16, 9))
        .apply {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                setAutoEnterEnabled(autoEnterEnabled)
            }
        }
        .build()

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject
    lateinit var themeController: ThemeController

    private var isInPipMode by mutableStateOf(false)

    override fun onPictureInPictureModeChanged(
        isInPictureInPictureMode: Boolean,
        newConfig: Configuration
    ) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        isInPipMode = isInPictureInPictureMode
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            // ARCH-06: exactly ONE LumenvidTheme wrapper for the whole app.
            val darkTheme by themeController.darkTheme.collectAsState()
            CompositionLocalProvider(LocalIsInPipMode provides isInPipMode) {
                LumenvidTheme(darkTheme = darkTheme) {
                    AppNavHost()
                }
            }
        }
    }
}
