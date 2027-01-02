# PROJECT_STATUS.md

Status: Phase 7 COMPLETE — Profile modes (General/Study/Music), local queue, adaptive tablet layout; Phase 8 (AGP/signing) pending
Updated: 2027-01-02 (fix session 12)
Last Model: nvidia/z-ai/glm-5.3-flash
Goal: mode-aware study tooling, multi-file local queue, phone+tablet adaptive layout; CI-only builds (no local Gradle on Pi 5)
Current: Room stays v4 (mode in per-profile DataStore — zero migration); queue index math in pure-Kotlin LocalQueue; NavigationRail >= 600dp
Completed:
  - Profile mode: ProfileMode enum + lenient fromStored (default GENERAL, case/whitespace tolerant) in :domain; repo get/setProfileMode via per-profile DataStore (key profile_mode, NO Room migration); Settings ProfileModeCard (3 FilterChips); HomeViewModel profileMode flow
  - Home cleanup: removed the outdated "Phase 3 — ... arrives in Phase 4" placeholder card entirely; STUDY mode -> StudySection (Pomodoro + daily limit); GENERAL/MUSIC -> minimal dashboard card (mode badge + quick links Search/Library/Local); all 5 phase_status_* + title_phase2 placeholder strings deleted, Local tab gets a real description
  - Local queue: OpenMultipleDocuments appends to the ExoPlayer playlist (single pick = one-track append; first pick auto-plays; append never interrupts); prev/next buttons + auto-advance (player-native); QueueList with title/artist/duration + active highlight + tap-to-play + per-row remove; pendingUris (thread-safe) fixes the pre-connect pick race for multi-pick; onPlayerError -> inline local_playback_error message; MediaMetadataRetriever fills duration/artist/art per track; A-B loop, speed, PIP, background audio untouched
  - Adaptive (Phase 7): LocalConfiguration.screenWidthDp >= 600 -> NavigationRail (Home) + two-pane Local player (player+controls left, queue+memos right); phone layout compact with verticalScroll; content descriptions kept
  - Tests: ProfileModeTest (4), LocalQueueTest (11 — append/prev/next bounds/remove before-active/active/last/only/OOB), profile-mode per-profile isolation case in StudyMemoIsolationTest; R.string cross-check clean; all 6 DAOs still @Provides'd
Blockers: none (CI verification pending)
Next: Commit + push, CI verify, device test: mode switch re-renders Home, queue prev/next/auto-advance/remove, tablet two-pane, then Phase 8 (AGP upgrades + release signing)
