# PROJECT_STATUS.md

Status: Phase 6 COMPLETE — study memos (timestamps) + Pomodoro timer + daily watch limit; Phase 5 embed/local fixes in
Updated: 2027-01-02 (fix session 7)
Last Model: nvidia/z-ai/glm-5.3-flash
Goal: policy-compliant playback + study tooling; CI-only builds (no local Gradle on Pi 5)
Current: Room v4 (study_memos + MIGRATION_3_4 registered in DatabaseModule); embed 152 fix (referrer meta + origin match); local player pendingUri race + MediaMetadataRetriever metadata
Completed:
  - Embed fix (152-4): head referrer meta strict-origin-when-cross-origin; base URL https://www.youtube.com == playerVars origin (+enablejsapi, playsinline, rel 0, modestbranding); domStorageEnabled + MIXED_CONTENT_NEVER_ALLOW; onError bridge -> inline hint card for uploader-disabled embedding + existing Open in YouTube fallback; NO ad blocking/stream extraction/fake headers
  - Local player: SAF pick before MediaController connect now queued (pendingUri) and auto-started on connect; takePersistableUriPermission try/catch kept; MediaMetadataRetriever on Dispatchers.IO -> title (fallback DISPLAY_NAME), artist (fallback Unknown artist), duration mm:ss, embeddedPicture bitmap (SDK>=27); audio card with album art/placeholder + title + artist
  - Phase 6 data: StudyMemoEntity/StudyMemoDao (profileId FK CASCADE + 2 indexes), MIGRATION_3_4 (Room naming), DatabaseModule @Provides studyMemoDao, repo interface+impl: getMemos/getMemosForMedia/addMemo/updateMemoContent/deleteMemo + per-profile DataStore daily-limit prefs (limit minutes, watch day/seconds with rollover reset)
  - Phase 6 domain (pure JVM): StudyTimer state machine (FOCUS/BREAK auto-pause, presets 25/5 50/10 custom, formatClock), DailyWatchLimit.status + UTC dayKey, MediaKeys (yt:<id> / local:<uriHash>)
  - Phase 6 UI: MemoSection (below players, never over YouTube controls; tap-to-seek chips) in both players; Library MEMOS section with delete; Home tab StudySection (Pomodoro timer + limit setting + gentle "limit reached" notes); daily usage accumulates from player ticks (YT 5s save ticks, local 10s flush while playing)
  - Tests: StudyTimerTest (9), DailyWatchLimitTest (6, fixed UTC epoch values), StudyMemoIsolationTest (8, PROFILE-05 cross-profile no-ops + rollover); FakeStudyMemoDao added; all R.string keys verified; all 6 DAOs have @Provides
Blockers: none (CI verification pending)
Next: Commit + push, CI verify (:domain:test :data:testDebugUnitTest assembleDebug), device test: embed error hint, local metadata/art, memo add+seek, pomodoro, limit warning; then tablet layout/Phase 7
