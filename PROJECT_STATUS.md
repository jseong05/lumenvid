# PROJECT_STATUS.md

Status: Phase 4 — YouTube Data API v3 + PROFILE-05 content schema (Room v3) + Search/Library tabs wired, pre-CI
Updated: 2027-01-02
Last Model: nvidia/z-ai/glm-5.3-flash
Goal: official-API search with per-device key, strict per-profile content storage, study filters, real Search/Library/Settings tabs (CI-only builds; no local Gradle on Pi 5)
Current: Room v3 (5 new content tables via MIGRATION_2_3); YouTube client = HttpURLConnection + kotlinx-serialization (zero HTTP deps); Coil added for thumbnails
Completed:
  - PROFILE-05 schema: favorite_videos, subscribed_channels, playlists, playlist_items, watch_history — EVERY table has profileId FK -> profiles(id) ON DELETE CASCADE + profileId index (+ unique composite indexes against duplicates); MIGRATION_2_3 hand-written (CREATE TABLE/INDEX exactly matching @Entity shapes for TableInfo validation); profiles rows untouched; no destructive migration
  - DAOs scoped: every statement filters WHERE profileId = :profileId
  - YouTube: YouTubeRepository/YouTubeApiKeyProvider (:domain) + YouTubeRepositoryImpl (search.list + batched videos.list contentDetails for durations); errors = MissingApiKey/QuotaExceeded/NetworkError/ApiError; CancellationException always rethrown; key stored in DataStore app_global namespace (never logged, never in backups — backup exports per-profile namespaces only)
  - Study prefs (per-profile DataStore keys): recommendations feed toggle (default OFF) + shorts heuristic filter (title #shorts OR duration <= 60s — labeled as heuristic in UI); ShortsFilter + DurationParser pure JVM helpers
  - Search tab: search bar, results (thumbnail via Coil / title / channel / duration), favorite heart, save-to-playlist dialog (create+save), subscribe toggle, Loading/Empty/MissingApiKey/Error states, Load more, external youtube.com link (stub until Phase 5 player)
  - Library tab: filter-chip sections Favorites/Playlists/Subscriptions/History; playlist create/rename/delete + items view; watch-history recording on open; all scoped by profileId
  - Settings tab: masked API key entry (save/clear, present indicator) + study toggles + PIN + backup cards (moved from HomeScreen); HomeScreen slimmed to tab dispatcher
  - Tests: StudyFiltersTest (duration + shorts, 9), YouTubeJsonParserTest (6), YouTubeRepositoryImplTest MissingApiKey (2), ProfileContentRepositoryImplTest isolation (7, PROFILE-05); CI command unchanged
Blockers: none (CI verification pending; lint non-blocking)
Next: Commit + push, CI verify Phase 4, device test: key setup -> search -> favorite/playlist/subscribe -> library sections -> delete profile cascades content
