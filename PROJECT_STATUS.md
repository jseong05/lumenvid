# PROJECT_STATUS.md

Status: Phase 3 Part 1 + P0/P2 Batch 1 hardening (data stability + validation, pre-CI)
Updated: 2027-01-02
Last Model: nvidia/z-ai/glm-5.3-flash
Goal: Profile system stability: explicit migrations, transactional activation, active-profile SSOT, dialog validation (CI-only builds, no local Gradle on Pi 5)
Current: Room v2 with explicit MIGRATION_1_2; destructive migration removed; SSOT = Room isActive
Completed:
  - Step 1: override default-value compile error was already fixed in commit 6d1d2c7; interface-side `= ""` default on readPreference also removed (callers pass explicit default)
  - DATA-01: fallbackToDestructiveMigration removed; explicit MIGRATION_1_2 adds colorKey/iconKey TEXT NOT NULL DEFAULT 'violet'/'person'; exportSchema stays false until Phase 4 (schema JSONs need KSP/CI); dead getDatabase() second-DB-path (bypassed migrations) deleted
  - DATA-02: ProfileDao.setActiveProfile(id) as @Transaction (clearActive + activate) replaces N+1 read-modify-write loop; @Update removed
  - DATA-03: SSOT for activeProfileId = Room isActive; DataStore app_global:active_profile_id duplicate removed (was write-only, never read anywhere)
  - DATA-04: ProfileDao.deleteAndPromoteActive(id): deleting the active profile promotes most recent remaining one, all in one transaction
  - DATA-05: DataStore clearNamespace is best-effort on delete (any non-cancellation exception caught + Log.w; Room delete stays authoritative; worst case = harmless orphaned keys)
  - DATA-06: setActiveProfile returns Result<Unit>, fails on unknown profileId; picker navigates only onSuccess
  - PROFILE-01/02: ProfileNameValidator (trim, non-blank, max 24 chars, case-insensitive unique names; edited profile excluded) + inline isError/supportingText errors in dialog
  - PROFILE-03: dialog state remember keyed by initial?.id — no stale values across profiles
  - Security audit: no hardcoded secrets/tokens; .gitignore += .env, .env.*, *.env; manifest clean (allowBackup=false, usesCleartextTraffic=false, only launcher activity exported)
  - Audit round: DATA-05 catch widened IOException -> Exception (CancellationException rethrown) so cleanup never crashes after the Room delete; no stale refs left (DAO update()/getDatabase()/active_profile_id all gone)
Blockers: none (CI verification pending on next GitHub Actions run)
Next: Commit + push, CI verify, device test (delete active profile -> promotion, duplicate-name error, activation failure path)
