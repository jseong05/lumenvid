# PROJECT_STATUS.md

Status: Phase 8 release-readiness pass — UNCOMMITTED working tree awaiting Lumen's review
Updated: 2027-01-02 (fix session 13, no commit per request)
Last Model: nvidia/z-ai/glm-5.3-flash
Goal: quality/UX polish + release readiness (R8, signing-ready, release CI); all changes local
Current: working tree holds Phase 8 pass — PIP fix, queue persistence, mini Now-Playing bar, M3/a11y polish, R8+signing+release.yml, tests, README
Completed (this pass, uncommitted):
  - PIP regression fix: ON_PAUSE/ON_STOP decide via REAL Activity.isInPictureInPictureMode inside a posted runnable (stale Compose flag caused pause-during-PIP); position flush on pause/background
  - Fullscreen + toggle flushes: flushPosition() on enter/exit fullscreen; verified immersive+landscape+Back path
  - Local queue persistence: domain LocalQueueTrack/Snapshot; repo get/save via per-profile DataStore JSON (LocalQueueSnapshotCodec, cap 50, malformed->null); LocalPlayerViewModel restores on init, rebuilds playlist on connect (revoked SAF URIs skipped), persists on append/remove/transition/stop
  - Mini Now-Playing bar: LocalPlaybackMonitor (@Singleton, own MediaController), MiniNowPlayingViewModel/Bar; shown on Home/Search/Library/Settings + tablet layout; play-pause/next/tap-to-open
  - M3/a11y polish: empty states (picker + library sections) icon-led, timer presets moved to strings (timer_preset_25_5/50_10), icon imports fixed (Star/Person), contentDescription audit clean, zero hardcoded colors outside presets, zero hardcoded user-facing Text literals
  - Release readiness: isMinify+isShrinkResources on release; signing purely from env (KEYSTORE_PATH/PASSWORD/ALIAS/PASSWORD, unsigned fallback); app/proguard-rules.pro (JS bridge, kotlinx.serialization, Room, Coil/Media3 dontwarn); .github/workflows/release.yml (v* tags + workflow_dispatch, tests first, artifact + GitHub Release)
  - Tests: LocalQueueSnapshotCodecTest (6), backup round-trip tests (+2: profile_mode/study prefs + queue JSON verbatim; api_key never in backup); README.md written
Blockers: none — awaiting review; CI will validate on next push
Next (manual, on your return): review diff -> commit/push; add signing secrets (KEYSTORE_BASE64/KEYSTORE_PASSWORD/KEY_ALIAS/KEY_PASSWORD) for signed releases; personal YouTube API key on device; verify R8 build once
