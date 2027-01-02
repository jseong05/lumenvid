package com.lumenvid.app.ui.player

import android.webkit.JavascriptInterface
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
    val context = LocalContext.current

    val webViewRef = remember { mutableStateOf<WebView?>(null) }
    val bridge = remember {
        PlayerJsBridge(
            onReady = viewModel::onPlayerReady,
            onStateChanged = viewModel::onStateChanged,
            onCurrentTime = viewModel::onCurrentTime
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

    // Push JS commands from state.
    LaunchedEffect(seekRequest) {
        seekRequest?.let { seconds ->
            webViewRef.value?.evaluateJavascript("seekTo($seconds);", null)
            viewModel.clearSeekRequest()
        }
    }
    LaunchedEffect(speed) {
        webViewRef.value?.evaluateJavascript("setRate($speed);", null)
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
                settings.mediaPlaybackRequiresUserGesture = false
                webViewClient = WebViewClient()
                addJavascriptInterface(bridge, BRIDGE_NAME)
                loadDataWithBaseURL(
                    "https://www.youtube.com",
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

/** JS <-> Kotlin bridge. Called from WebView threads — callbacks must be thread-safe. */
class PlayerJsBridge(
    private val onReady: () -> Unit,
    private val onStateChanged: (Int) -> Unit,
    private val onCurrentTime: (currentSeconds: Long, durationSeconds: Long) -> Unit
) {
    @JavascriptInterface
    fun onReady() {
        onReady()
    }

    @JavascriptInterface
    fun onState(state: String) {
        onStateChanged(state.toIntOrNull() ?: -1)
    }

    @JavascriptInterface
    fun onCurrentTime(current: String, duration: String) {
        val currentSeconds = (current.toDoubleOrNull() ?: 0.0).toLong()
        val durationSeconds = (duration.toDoubleOrNull() ?: 0.0).toLong()
        onCurrentTime(currentSeconds, durationSeconds)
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

private fun buildPlayerHtml(videoId: String): String = """
<!DOCTYPE html>
<html>
<head><meta name="viewport" content="width=device-width, initial-scale=1.0"></head>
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
    playerVars: {'rel': 0, 'playsinline': 1, 'modestbranding': 1},
    events: {
      'onReady': function(e) { e.target.playVideo(); AndroidBridge.onReady(); },
      'onStateChange': function(e) { AndroidBridge.onState(String(e.data)); }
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
