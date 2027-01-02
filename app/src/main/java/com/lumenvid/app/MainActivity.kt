package com.lumenvid.app

import android.app.PictureInPictureParams
import android.content.Intent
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
import androidx.lifecycle.lifecycleScope
import com.lumenvid.app.ui.AppNavHost
import com.lumenvid.app.ui.ThemeController
import com.lumenvid.core.theme.LumenvidTheme
import com.lumenvid.domain.repository.ProfileRepository
import com.lumenvid.domain.util.YouTubeUrlParser
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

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

    @Inject
    lateinit var profileRepository: ProfileRepository

    private var isInPipMode by mutableStateOf(false)

    /** Phase 8: share-to-lumenvid target route, consumed by AppNavHost. */
    private var pendingRoute by mutableStateOf<String?>(null)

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
        handleSendIntent(intent)
        setContent {
            // ARCH-06: exactly ONE LumenvidTheme wrapper for the whole app.
            val darkTheme by themeController.darkTheme.collectAsState()
            CompositionLocalProvider(LocalIsInPipMode provides isInPipMode) {
                LumenvidTheme(darkTheme = darkTheme) {
                    AppNavHost(
                        pendingRoute = pendingRoute,
                        onPendingRouteConsumed = { pendingRoute = null }
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleSendIntent(intent)
    }

    /**
     * Phase 8: share-to-lumenvid. A text/plain share containing a YouTube
     * URL/video id opens the embedded player under the ACTIVE profile. No
     * active profile -> the app just opens at the profile picker (honest
     * fallback, no crash). No API key involved — the IFrame embed is free.
     */
    private fun handleSendIntent(intent: Intent?) {
        if (intent?.action != Intent.ACTION_SEND) return
        val text = intent.getStringExtra(Intent.EXTRA_TEXT).orEmpty()
        val videoId = YouTubeUrlParser.extractVideoId(text) ?: return
        lifecycleScope.launch {
            val active = try {
                withContext(Dispatchers.IO) { profileRepository.getActiveProfile() }
            } catch (_: Exception) {
                null
            }
            if (active != null) {
                pendingRoute = "player/youtube/${active.id}/$videoId"
            }
        }
    }
}
