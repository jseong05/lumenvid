# PROJECT_STATUS.md

Status: Phase 3 Part 2 — Batch 2 architecture (ViewModels/UiState/navigation/theme) + status bar fix, pre-CI
Updated: 2027-01-02
Last Model: nvidia/z-ai/glm-5.3-flash
Goal: MVVM architecture for profile screens, resilient navigation, single theme wrapper, status-bar overlap fix (CI-only builds; no local Gradle on Pi 5)
Current: :app screens run on Hilt ViewModels + StateFlow UiState; :data/:domain/:core untouched since Batch 1
Completed:
  - Status bar fix: ProfilePickerScreen custom topBar Column += statusBarsPadding() (M3 Scaffold only auto-insets TopAppBar; custom topBars must pad themselves under enableEdgeToEdge)
  - ARCH-01/02: ProfilePickerViewModel + HomeViewModel (@HiltViewModel, StateFlow uiState); Composables no longer call ProfileRepository directly; MainActivity injects ThemeController instead of the repo
  - ARCH-03: sealed ProfilePickerUiState (Loading/Success/Error) + HomeUiState (Loading/Success/ProfileNotFound/Error); Loading only when no data yet (no list flicker on background reload)
  - ARCH-04: every repo call wrapped in VMs; CancellationException always rethrown; failures map to user-facing Error state, dark-mode toggle reverts optimistically on persist failure (never crash, never silent)
  - ARCH-05: home/{profileId} delivered via SavedStateHandle; blank/missing/deleted id -> ProfileNotFound UI + "Back to Profiles" (pops the dead home entry); restored tab index coerced into range
  - ARCH-06: ThemeController (@Singleton, StateFlow<Boolean>) — exactly one LumenvidTheme in MainActivity; nested Home wrapper removed; theme synced from profile dark_mode on activation + load (no double-wrap flash)
  - UI-01: Home selected tab lives in SavedStateHandle StateFlow (survives rotation AND process death)
  - UI-03: shared LoadingState (CircularProgressIndicator); UI-04: ProfileNotFoundState with back button; ErrorState with retry (StateViews.kt)
  - Deps: none added (hilt-navigation-compose was already wired in toml + :app)
Blockers: none (CI verification pending on next GitHub Actions run)
Next: Commit + push, CI verify Batch 2, device test: picker status bar, tab restore across rotation/process death, dark-mode revert, delete-active promotion, stale home route -> ProfileNotFound
