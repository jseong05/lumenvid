# PROJECT_STATUS.md

Status: Phase 5 — official YouTube IFrame player + Media3 local player (background) + PIP + A-B loop, pre-CI
Updated: 2027-01-02
Last Model: nvidia/z-ai/glm-5.3-flash
Goal: policy-compliant embedded YouTube playback, local Media3 playback with true background audio, PIP, A-B loop (CI-only builds; no local Gradle on Pi 5)
Current: media3 1.4.1 wired; routes player/youtube/{profileId}/{videoId} + player/local/{profileId}; LocalMediaService registered (mediaPlayback FGS, exported=false)
Completed:
  - Deps: media3-exoplayer/session/ui 1.4.1 (toml + :app); Coil already present. Manifest: FOREGROUND_SERVICE, FOREGROUND_SERVICE_MEDIA_PLAYBACK, POST_NOTIFICATIONS (runtime-requested on 13+ before picking media, denial = notification hidden only); MainActivity supportsPictureInPicture + configChanges; LocalMediaService with foregroundServiceType=mediaPlayback, exported=false; allowBackup/usesCleartextTraffic kept
  - Playback logic (:domain, pure Kotlin): AbLoopState (withA/withB validate b > a, moving A releases invalid B, clear, shouldLoop) + PlaybackSpeed (0.5..2.0 clamp, preset cycle) + PlaybackTest (13 cases, runs in existing CI gate)
  - YouTube player (policy-compliant): route player/youtube/{profileId}/{videoId}; WebView + official IFrame API; 16:9 full-width viewport (>=200dp), NO custom UI over YouTube controls (speed/A-B/favorite/open-in-YouTube BELOW); JS bridge (playPause/seekTo/setRate + 500ms currentTime callback -> throttled 5s watch_history.lastPositionMs writes scoped to profileId); pauseVideo + webView.onPause() on ON_PAUSE/ON_STOP unless in PIP (no audio-only background for YouTube)
  - Local player (true background): LocalMediaService (ExoPlayer + MediaSessionService, audio focus, becoming-noisy, wake lock); LocalPlayerViewModel binds MediaController via SessionToken; Local tab -> Open local player -> SAF OpenDocument(audio/*,video/*) + persistable permission; PlayerView for video, audio card for audio; play/pause/seek slider/speed cycle/A-B loop (250ms tick -> seekTo(A))/stop; keeps playing when screen off or app backgrounded
  - PIP: 16:9 PictureInPictureParams (autoEnterEnabled guarded SDK_INT >= S, enabled only on player screens via setPictureInPictureParams lifecycle); MainActivity tracks onPictureInPictureModeChanged -> LocalIsInPipMode CompositionLocal; player screens render ONLY the video surface in PIP (no bars/controls); PIP trigger button on both players
Blockers: none (CI verification pending; lint non-blocking)
Next: Commit + push, CI verify Phase 5, device test: YouTube embed plays + pauses on background + PIP; local file pick -> background audio + lock-screen controls; A-B loop both players
