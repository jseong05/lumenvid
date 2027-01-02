package com.lumenvid.app.ui.player

import android.util.Log
import android.webkit.ConsoleMessage
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.lumenvid.app.LocalIsInPipMode
import com.lumenvid.app.R
import com.lumenvid.app.buildPipParams
import com.lumenvid.app.ui.search.formatDuration
import com.lumenvid.app.ui.search.openYouTube
import com.lumenvid.domain.playback.AbLoopState

/**
 * Phase 5: official YouTube IFrame Player inside a WebView. POLICY COMPLIANCE:
 *  - official embedded player only; NO ad blocking, NO stream extraction,
 *    NO downloading, NO audio-only background play (paused on ON_PAUSE/ON_STOP
 *    unless in Picture-in-Picture).
 *  - the player viewport is 16:9 at full width (>= 200dp on every supported
 *    screen) and NO custom UI is drawn OVER YouTube's controls — all app
 *    controls (speed, A-B loop, favorite, open-in-YouTube) sit BELOW it.
 */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun YouTubePlayerScreen(
    viewModel: YouTubePlayerViewModel,
    onBack: () -> Unit
) {
    val pipMode = LocalIsInPipMode.current
    val abLoop by viewModel.abLoop.collectAsState()
    val speed by viewModel.playbackSpeed.collectAsState()
    val seekRequest by viewModel.seekRequest.collectAsState()
    val isFavorite by viewModel.isFavorite.collectAsState()
    val title by viewModel.videoTitle.collectAsState()
    val embedError by viewModel.embedError.collectAsState()
    val memos by viewModel.memos.collectAsState()
    val dailyLimitReached by viewModel.dailyLimitReached.collectAsState()
    val context = LocalContext.current

    val webViewRef = remember { mutableStateOf<WebView?>(null) }
    // True once the IFrame API reported onReady — gates evaluateJavascript
    // calls (setRate/seekTo) that would otherwise hit the page before its
    // <script> defined the helper functions ("setRate is not defined").
    val pageReady = remember { mutableStateOf(false) }
    val bridge = remember {
        PlayerJsBridge(
            onReadyCallback = {
                pageReady.value = true
                viewModel.onPlayerReady()
            },
            onStateChangedCallback = viewModel::onStateChanged,
            onCurrentTimeCallback = viewModel::onCurrentTime,
            onErrorCallback = viewModel::onError
        )
    }

    // Enable auto-PIP while on this screen only (S+), disable elsewhere.
    DisposableEffect(Unit) {
        val activity = context as? ComponentActivity
        activity?.setPictureInPictureParams(buildPipParams(autoEnterEnabled = true))
        onDispose {
            activity?.setPictureInPictureParams(buildPipParams(autoEnterEnabled = false))
        }
    }

    // Policy: pause YouTube playback on ON_PAUSE/ON_STOP whenever NOT in PIP.
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(pipMode, lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE -> {
                    if (!pipMode) {
                        webViewRef.value?.evaluateJavascript("pauseVideo();", null)
                        webViewRef.value?.onPause()
                    }
                }
                Lifecycle.Event.ON_STOP -> {
                    if (!pipMode) {
                        webViewRef.value?.evaluateJavascript("pauseVideo();", null)
                    }
                }
                Lifecycle.Event.ON_RESUME -> webViewRef.value?.onResume()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    // Push JS commands from state — only once the page's helper functions exist.
    LaunchedEffect(seekRequest) {
        seekRequest?.let { seconds ->
            if (pageReady.value) {
                webViewRef.value?.evaluateJavascript("seekTo($seconds);", null)
            }
            viewModel.clearSeekRequest()
        }
    }
    LaunchedEffect(speed) {
        if (pageReady.value) {
            webViewRef.value?.evaluateJavascript("setRate($speed);", null)
        }
    }

    if (pipMode) {
        // PIP: ONLY the player, nothing else.
        PlayerWebView(
            viewModel = viewModel,
            bridge = bridge,
            webViewRef = webViewRef
        )
        return
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = title.ifBlank { stringResource(R.string.player_title) },
                        maxLines = 1
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.back)
                        )
                    }
                },
                actions = {
                    IconButton(onClick = {
                        (context as? ComponentActivity)
                            ?.enterPictureInPictureMode(buildPipParams(autoEnterEnabled = false))
                    }) {
                        Icon(
                            Icons.Filled.PictureInPictureAlt,
                            contentDescription = stringResource(R.string.enter_pip)
                        )
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
        ) {
            PlayerWebView(viewModel = viewModel, bridge = bridge, webViewRef = webViewRef)

            // Embed restriction hint (101/150/152): some uploaders disable
            // embedding — the app NEVER bypasses it (no fake headers, no
            // stream extraction); the fallback is the official YouTube app.
            embedError?.let { code ->
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                ) {
                    Text(
                        text = stringResource(R.string.embed_error_hint, code),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }

            // Gentle daily-limit note (never force-stops playback).
            if (dailyLimitReached) {
                Text(
                    text = stringResource(R.string.limit_reached),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.tertiary,
                    modifier = Modifier.padding(horizontal = 16.dp)
                )
            }

            // ---- app controls BELOW the player (never overlaid) ----
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilledTonalButton(
                        onClick = { webViewRef.value?.evaluateJavascript("playPause();", null) }
                    ) {
                        Text(stringResource(R.string.play_pause))
                    }
                    FilledTonalButton(onClick = viewModel::cycleSpeed) {
                        Text(stringResource(R.string.speed_label, speed))
                    }
                    AbLoopButtons(abLoop, viewModel)
                    Spacer(modifier = Modifier.weight(1f))
                    IconButton(onClick = viewModel::toggleFavorite) {
                        Icon(
                            imageVector = if (isFavorite) {
                                Icons.Filled.Favorite
                            } else {
                                Icons.Filled.FavoriteBorder
                            },
                            contentDescription = stringResource(R.string.toggle_favorite),
                            tint = if (isFavorite) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                    }
                }
                OutlinedButton(
                    onClick = { openYouTube(context, buildStubVideo(viewModel.videoId)) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Filled.OpenInNew, contentDescription = null)
                    Text(
                        stringResource(R.string.open_in_youtube),
                        modifier = Modifier.padding(start = 8.dp)
                    )
                }

                // Phase 6: timestamped study memos — BELOW the controls, never
                // overlaying YouTube's player chrome.
                MemoSection(
                    memos = memos,
                    onAdd = viewModel::addMemoAtCurrentTime,
                    onDelete = viewModel::deleteMemo,
                    onSeek = { timestampMs ->
                        viewModel.requestSeekTo(timestampMs / 1000L)
                    }
                )
            }
        }
    }
}

@Composable
private fun AbLoopButtons(abLoop: AbLoopState, viewModel: YouTubePlayerViewModel) {
    Button(onClick = viewModel::setLoopA) { Text(stringResource(R.string.ab_set_a)) }
    Button(onClick = viewModel::setLoopB) { Text(stringResource(R.string.ab_set_b)) }
    if (abLoop.isActive) {
        FilledTonalButton(onClick = viewModel::clearLoop) {
            Text(
                stringResource(
                    R.string.ab_active,
                    formatDuration(abLoop.aSeconds ?: 0L),
                    formatDuration(abLoop.bSeconds ?: 0L)
                )
            )
        }
    }
}

@Composable
private fun PlayerWebView(
    viewModel: YouTubePlayerViewModel,
    bridge: PlayerJsBridge,
    webViewRef: MutableState<WebView?>
) {
    AndroidView(
        factory = { ctx ->
            WebView(ctx).apply {
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                settings.databaseEnabled = true
                settings.mediaPlaybackRequiresUserGesture = false
                // Everything the player loads is HTTPS; no mixed content.
                settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                webViewClient = WebViewClient()
                // Debug-only console piping: shows YouTube's exact embed error /
                // origin warnings in `adb logcat -s YTPlayer`. No sensitive data.
                webChromeClient = object : WebChromeClient() {
                    override fun onConsoleMessage(message: ConsoleMessage): Boolean {
                        Log.d(
                            TAG,
                            "yt[${message.messageLevel()}] ${message.message()}" +
                                " (${message.sourceId()}:${message.lineNumber()})"
                        )
                        return true
                    }
                }
                addJavascriptInterface(bridge, BRIDGE_NAME)
                // 152-4 ROOT FIX: the host page must NOT pretend to be
                // youtube.com (that reads as origin spoofing and gets rejected).
                // Use the app's REAL origin as the base URL, and pass the SAME
                // value as the playerVars `origin` — YouTube then validates the
                // iframe Referer/Origin against an honest app origin. The
                // <meta name="referrer"> in the HTML head governs the Referer
                // the child iframe request carries (strict-origin-when-cross-
                // origin). NO custom User-Agent, NO fake headers, NO stream
                // extraction — official IFrame API only.
                loadDataWithBaseURL(
                    APP_ORIGIN,
                    buildPlayerHtml(viewModel.videoId),
                    "text/html",
                    "UTF-8",
                    null
                )
            }.also { webViewRef.value = it }
        },
        onRelease = { webView ->
            webViewRef.value = null
            webView.destroy()
        },
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(16f / 9f) // 16:9 viewport, full width (>= 200dp)
            .background(Color.Black)
    )
}

/**
 * JS <-> Kotlin bridge. Called from WebView threads — callbacks must be
 * thread-safe. Callback properties carry a *Callback suffix: an unqualified
 * `onReady()` inside the class resolves to the MEMBER FUNCTION (member beats
 * property-invoke), which made the old bridge recurse into itself and die with
 * a StackOverflowError on every onReady (device-confirmed via logcat).
 */
class PlayerJsBridge(
    private val onReadyCallback: () -> Unit,
    private val onStateChangedCallback: (Int) -> Unit,
    private val onCurrentTimeCallback: (currentSeconds: Long, durationSeconds: Long) -> Unit,
    private val onErrorCallback: (Int) -> Unit
) {
    @JavascriptInterface
    fun onReady() {
        onReadyCallback()
    }

    @JavascriptInterface
    fun onState(state: String) {
        onStateChangedCallback(state.toIntOrNull() ?: -1)
    }

    @JavascriptInterface
    fun onCurrentTime(current: String, duration: String) {
        val currentSeconds = (current.toDoubleOrNull() ?: 0.0).toLong()
        val durationSeconds = (duration.toDoubleOrNull() ?: 0.0).toLong()
        onCurrentTimeCallback(currentSeconds, durationSeconds)
    }

    @JavascriptInterface
    fun onError(code: String) {
        onErrorCallback(code.toIntOrNull() ?: -1)
    }
}

private fun buildStubVideo(videoId: String) =
    com.lumenvid.domain.model.YouTubeVideo(
        videoId = videoId,
        title = "",
        channelTitle = "",
        thumbnailUrl = ""
    )

private const val BRIDGE_NAME = "AndroidBridge"
private const val TAG = "YTPlayer"

/**
 * The app's real web origin, used as the WebView document base URL AND as the
 * IFrame API `origin`. Must stay in sync with buildPlayerHtml's playerVars.
 */
private const val APP_ORIGIN = "https://com.lumenvid.app"

private fun buildPlayerHtml(videoId: String): String = """
<!DOCTYPE html>
<html>
<head>
<meta name="viewport" content="width=device-width, initial-scale=1.0">
<meta name="referrer" content="strict-origin-when-cross-origin">
</head>
<body style="margin:0;padding:0;background:#000;">
<div id="player"></div>
<script src="https://www.youtube.com/iframe_api"></script>
<script>
var player = null;
function onYouTubeIframeAPIReady() {
  player = new YT.Player('player', {
    width: '100%',
    height: '100%',
    videoId: '$videoId',
    playerVars: {'rel': 0, 'playsinline': 1, 'modestbranding': 1, 'enablejsapi': 1, 'origin': '$APP_ORIGIN'},
    events: {
      'onReady': function(e) { e.target.playVideo(); AndroidBridge.onReady(); },
      'onStateChange': function(e) { AndroidBridge.onState(String(e.data)); },
      'onError': function(e) { AndroidBridge.onError(String(e.data)); }
    }
  });
}
setInterval(function() {
  if (player && player.getCurrentTime) {
    AndroidBridge.onCurrentTime(String(player.getCurrentTime()), String(player.getDuration()));
  }
}, 500);
function playPause() {
  if (!player || !player.getPlayerState) return;
  var s = player.getPlayerState();
  if (s === 1 || s === 3) { player.pauseVideo(); } else { player.playVideo(); }
}
function seekTo(s) { if (player && player.seekTo) { player.seekTo(Number(s), true); } }
function setRate(r) { if (player && player.setPlaybackRate) { player.setPlaybackRate(Number(r)); } }
function pauseVideo() { if (player && player.pauseVideo) { player.pauseVideo(); } }
</script>
</body>
</html>
""".trimIndent()
