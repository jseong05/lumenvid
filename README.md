# lumenvid

A study-first, privacy-respecting Android media app for YouTube (official embeds
and Data API) and local audio/video playback, with per-profile study tooling:
timestamped memos, a Pomodoro study timer, and a gentle daily watch limit.

**Policy compliance is a hard rule:** official YouTube IFrame embeds and the
official Data API only. No ad blocking, no stream extraction, no downloading,
no unauthorized background audio, no fake headers or user-agent spoofing.

## Features

- **Profiles** — multiple local profiles with optional PIN lock, per-profile
  color/icon, and full per-profile data isolation (Room foreign keys +
  profileId-scoped DAO statements).
- **Profile modes** — `General` / `Study` / `Music` (per-profile DataStore
  preference, no Room migration). Study mode surfaces the study tools on Home.
- **YouTube search** — official Data API v3 (`search.list` + batched
  `contentDetails`), per-profile favorites/playlists/subscriptions/history,
  heuristic Shorts filter, manual "open by URL or video ID" that needs **no
  API key**.
- **YouTube player** — official IFrame embed inside a WebView with an honest
  app origin (`https://com.lumenvid.app`), true HTML5 fullscreen, seamless
  Picture-in-Picture, A-B loop, playback speed, resume from watch history,
  timestamped study memos (tap-to-seek), and an honest embed-restriction hint
  (101/150/152) with an "Open in YouTube" fallback.
- **Local player** — SAF-picked audio/video (zero storage permissions), Media3
  `MediaSessionService` with true background audio, notification controls,
  multi-file queue (persisted per profile, capped at 50, revoked URIs skipped),
  prev/next + auto-advance, album art/artist/duration extraction via
  `MediaMetadataRetriever`, A-B loop, speed, PIP.
- **Mini Now-Playing bar** — compact bar above the bottom navigation whenever
  local media is loaded; play/pause, next, tap to reopen the player.
- **Study tools** — timestamped memos per media (`yt:<videoId>` /
  `local:<uriHash>`), Pomodoro timer (25/5, 50/10, custom), gentle daily watch
  limit (per-profile DataStore; warns, never force-stops).
- **Backups** — per-profile JSON export/import (PIN hash and API keys are
  **never** included).

## Architecture (4 modules)

| Module | Type | Contents |
|---|---|---|
| `:app` | Android (Compose, Hilt) | UI (screens/tabs/players), ViewModels, `LocalMediaService`, backup file IO |
| `:domain` | Pure Kotlin/JVM | Models, repository interfaces, pure logic (`AbLoopState`, `PlaybackSpeed`, `StudyTimer`, `DailyWatchLimit`, `LocalQueue`, `YouTubeUrlParser`, `ProfileMode`, `ProfileNameValidator`) |
| `:data` | Android (Room, DataStore, kotlinx-serialization) | Room DB (v4: profiles + 5 content tables + study_memos, all CASCADE-scoped), `ProfileContentRepositoryImpl`, `ProfileBackupRepositoryImpl`, per-profile DataStore |
| `:core` | Android | Shared theme (`LumenvidTheme`) |

Dependency direction: `:app → :data → :domain` (and `:app → :domain`).
`:domain` has **no** Android dependencies — all player/study logic there is
pure JVM and unit-tested in CI.

## YouTube policy compliance

- Official IFrame embed (WebView) with the app's real origin as base URL and
  `playerVars.origin`; `Referer` policy `strict-origin-when-cross-origin`.
- No ad blocking, no stream extraction, no downloads, no fake headers or
  user-agent spoofing.
- YouTube playback pauses when the app is backgrounded **unless** the video is
  visible in Picture-in-Picture (policy-correct PIP behavior).
- Embed restrictions (errors 101/150/152) are surfaced honestly with an
  "Open in YouTube" fallback — never bypassed.

## Building

Requires JDK 17. Standard Android project:

```bash
gradle assembleDebug          # debug APK (CI does this on every push)
gradle :domain:test :data:testDebugUnitTest   # unit test gate
```

**Do not build on the dev Raspberry Pi** — builds run in GitHub Actions.

## API key setup

The YouTube Data API key is entered in-app under **Settings → YouTube API key**
and stored on-device only (never logged, never in backups, never synced).
Create a key at <https://console.cloud.google.com/> with the **YouTube Data API
v3** enabled. Without a key, search is disabled but the player still works via
the manual "open by URL or video ID" flow.

## Release signing (Phase 8, optional)

Signing is driven purely by environment/secrets — nothing is hardcoded:

| Secret / env | Meaning |
|---|---|
| `KEYSTORE_BASE64` | Base64 of the release keystore file (CI decodes it) |
| `KEYSTORE_PATH` | Path to the keystore (set by CI locally) |
| `KEYSTORE_PASSWORD` | Keystore password |
| `KEY_ALIAS` | Signing key alias |
| `KEY_PASSWORD` | Key password |

- Pushing a tag `v*` (or running it manually) triggers
  `.github/workflows/release.yml`: unit tests → R8-minified, resource-shrunk
  `bundleRelease` + `assembleRelease` → GitHub Release.
- If signing secrets are absent the build still succeeds **unsigned**.

Generate a keystore locally:

```bash
keytool -genkeypair -v -keystore release.keystore -alias lumenvid \
  -keyalg RSA -keysize 2048 -validity 10000
base64 -w0 release.keystore   # -> KEYSTORE_BASE64 secret
```

Keep the keystore + passwords out of the repository entirely.

## Testing

- `:domain` — pure JVM JUnit4: timer state machine, daily limit math, queue
  index bookkeeping, URL parsing, profile-mode parsing, playback logic.
- `:data` — pure JVM: repository isolation (PROFILE-05), JSON codecs (backup,
  queue), backup round-trip (ProfileMode included, PIN/API keys excluded).
- CI runs both suites on every push (`build.yml`) and on `v*` tags
  (`release.yml`).
