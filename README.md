<div align="center">

# lumenvid

**Study-focused Android video & local media player — official YouTube embeds, private local playback, zero compromises on policy.**

![Platform](https://img.shields.io/badge/Android-8.0%2B%20%7C%20API%2026%2B-3DDC84?logo=android&logoColor=white)
![Language](https://img.shields.io/badge/Kotlin-2.0.20-7F52FF?logo=kotlin&logoColor=white)
![UI](https://img.shields.io/badge/Jetpack%20Compose-BOM%202024.09-4285F4?logo=android&logoColor=white)
![Player](https://img.shields.io/badge/Media3-1.4.1-AA00FF)
![Database](https://img.shields.io/badge/Room-v4-0366D6)
![Build](https://github.com/jseong05/lumenvid/actions/workflows/build.yml/badge.svg)
![License](https://img.shields.io/badge/License-Private%20Proprietary-red)

</div>

## Table of Contents

- [Overview](#overview)
- [Features](#features)
  - [Study mode](#study-mode)
  - [Music mode](#music-mode)
  - [General mode](#general-mode)
- [Architecture](#architecture)
- [Installation](#installation)
- [Release Files](#release-files)
- [Setup](#setup)
  - [YouTube Data API key](#youtube-data-api-key)
  - [GitHub Secrets — release signing](#github-secrets--release-signing)
- [YouTube API Policy Compliance](#youtube-api-policy-compliance)
- [Testing & Development](#testing--development)

## Overview

lumenvid turns a phone or tablet into a focused study and media device.
Each **profile** is a fully isolated space (Room foreign keys +
profileId-scoped DAOs) with its own mode, preferences, library, and study
tools. YouTube content plays exclusively through the **official IFrame embed**
and is searched through the **official Data API v3** — embedding restrictions
are surfaced honestly, never bypassed. Local audio/video plays through a
**Media3 `MediaSessionService`** with true background audio, a persistent
queue, and Picture-in-Picture.

## Features

### Study mode

Home switches to the study dashboard:

- **Pomodoro study timer** — 25/5, 50/10, or custom focus/break lengths
  (pure-Kotlin state machine, auto-pauses between phases).
- **Daily watch limit** — a gentle per-profile limit that warns when reached;
  playback is never force-stopped.
- **Timestamped study memos** — attach a note to the current playback time of
  any YouTube video (`yt:<videoId>`) or local file (`local:<uriHash>`);
  tap-to-seek chips; stored per profile in Room (v4).

### Music mode

Tuned for local listening:

- **Multi-file queue** — SAF multi-pick appends to an ExoPlayer playlist;
  auto-advance, prev/next, tap-to-play, per-row remove.
- **Persistent queue** — the queue (max 50 tracks) is saved as per-profile
  DataStore JSON; revoked SAF URIs are skipped gracefully on restore.
- **Mini Now-Playing bar** — control playback from any tab without leaving
  Home/Search/Library/Settings.
- **Metadata** — title, artist, duration, and embedded album art extracted
  with the platform `MediaMetadataRetriever` (no extra dependencies).
- **True background audio** — `MediaSessionService` keeps audio alive with
  lock-screen/notification controls.

### General mode

A minimal dashboard: quick links to Search / Library / Local player, dark-mode
toggle, and profile switching — nothing else in the way.

All modes share: official YouTube search (per-profile favorites, playlists,
subscriptions, history), the embedded player with A-B loop and playback speed,
honest embed-restriction hints (101/150/152) with an "Open in YouTube"
fallback, manual **open-by-URL-or-video-ID** (works with **no API key**), and
a per-profile JSON **backup/restore** (PIN hashes and API keys are never
included).

## Architecture

Four Gradle modules, dependency direction `:app → :data → :domain`:

| Module | Type | Responsibility |
|---|---|---|
| `:app` | Android (Compose + Hilt) | All UI, ViewModels, `LocalMediaService`, playback monitors, backup file IO |
| `:data` | Android (Room, DataStore, kotlinx-serialization) | Room v4 database (6 tables, all `profileId`-CASCADE-scoped), content/backup repositories, per-profile DataStore |
| `:domain` | **Pure Kotlin/JVM** | Models + repository interfaces + pure logic: `AbLoopState`, `PlaybackSpeed`, `StudyTimer`, `DailyWatchLimit`, `LocalQueue`, `YouTubeUrlParser`, `ProfileMode` |
| `:core` | Android | Shared Material 3 theme |

`:domain` has **zero** Android dependencies, so player/study logic runs in CI
as plain JVM unit tests.

Database schema history: v1→v2 profile theming, v2→v3 five per-profile content
tables, v3→v4 `study_memos` — every step is an explicit, entity-verified
`Migration` (no destructive fallbacks).

## Installation

1. Grab the latest debug APK from
   [GitHub Releases](https://github.com/jseong05/lumenvid/releases) (or build
   it yourself — see [Testing & Development](#testing--development)).
2. Sideload it (Android 8.0+ / API 26+): allow *Install unknown apps* for the
   source you use, then open the APK.
3. Create a profile, optionally set a PIN, pick a mode, and go.

> CI runners sign debug builds with ephemeral debug keystores, so **updating
> over a previous CI build requires uninstalling first** (this resets local
> app data — profiles are throwaway test data).

## Release Files

| File | Description |
|---|---|
| `lumenvid-<tag>-debug.apk` | Android 8.0+ (API 26+) Debug APK · Ready to sideload |
| `app-release.aab` *(signed builds)* | Play-ready Android App Bundle (R8-minified, signed via CI secrets) |

## Setup

### YouTube Data API key

1. Create a project in [Google Cloud Console](https://console.cloud.google.com/)
   and enable **YouTube Data API v3**.
2. Create an API key and paste it in **Settings → YouTube API key**.
3. The key stays on-device: never logged, never synced, never included in
   backups. Without a key, search is disabled — the player still works via
   the manual open-by-URL/video-ID flow.

### GitHub Secrets — release signing

Release signing is optional and driven **only** by repository secrets (nothing
hardcoded, unsigned fallback if absent):

| Secret | Meaning |
|---|---|
| `KEYSTORE_BASE64` | Base64 of the release keystore file |
| `KEYSTORE_PASSWORD` | Keystore password |
| `KEY_ALIAS` | Signing key alias |
| `KEY_PASSWORD` | Key password |

Create the material locally:

```bash
keytool -genkeypair -v -keystore release.keystore -alias lumenvid \
  -keyalg RSA -keysize 2048 -validity 10000
base64 -w0 release.keystore   # -> KEYSTORE_BASE64
```

Push a tag `v*` (or run the workflow manually) and
`.github/workflows/release.yml` builds the R8-minified, resource-shrunk
signed AAB + APK and publishes a GitHub Release.

## YouTube API Policy Compliance

lumenvid is built around the official surfaces, deliberately:

- Official **IFrame embed** in a WebView, using the app's real origin as the
  document base URL and matching `playerVars.origin` — no fake headers, no
  user-agent spoofing.
- Official **YouTube Data API v3** for search and metadata.
- **No** ad blocking, stream extraction, downloading, or audio-only
  background play: YouTube playback pauses when backgrounded **unless** the
  video is visible in Picture-in-Picture.
- Embed restrictions (errors 101/150/152) are shown honestly with an
  **Open in YouTube** fallback.

## Testing & Development

- **Requirements:** JDK 17; build in GitHub Actions (this project's dev box is
  a Raspberry Pi 5 — no local Gradle/Android Studio).
- **Unit tests (pure JVM):**
  - `:domain` — Pomodoro timer machine, daily-limit math, queue index
    bookkeeping, URL/ID parsing, profile-mode parsing, A-B loop/speed logic.
  - `:data` — per-profile isolation (PROFILE-05), backup round-trip (mode and
    study preferences travel; PIN hashes and API keys never do), queue JSON
    codec (cap + malformed-input safety).
- **CI:** every push runs the test gate + debug build + non-blocking lint
  (`build.yml`); tags `v*` run the release pipeline (`release.yml`).
- **Code style:** every user-facing string lives in `strings.xml`; every DAO
  has an explicit Hilt `@Provides`; every Room schema change needs an explicit
  migration.
