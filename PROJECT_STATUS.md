# PROJECT_STATUS.md

Status: CI test fix + Phase 3 Part 2 (PROFILE-04 PIN lock + backup/restore), pre-CI
Updated: 2027-01-02
Last Model: nvidia/z-ai/glm-5.3-flash
Goal: green CI tests, per-profile PIN lock (salted PBKDF2, throttle), local-first JSON backup via SAF (CI-only builds; no local Gradle on Pi 5)
Current: Room stays v2 (pinHash column reused); new :domain security/lock/backup contracts; :data impls + tests; app UI gates + Settings controls
Completed:
  - CI FIX: ProfileNameValidatorTest trimmed-length case was WRONG (a*24+" " trims to 24 = VALID); test math corrected — validator was already correct (trim before length)
  - PROFILE-04 storage: PinHasher (:domain, pure JVM) — PBKDF2WithHmacSHA256, SecureRandom 16B salt, 60k iters, MessageDigest.isEqual, strict ASCII-digit 4-6 validation, self-describing "pbkdf2sha256:iter:salt:hash" encoding; NO plaintext PIN, NO logging
  - ProfileLockRepository (:domain) + impl (:data): set/change/remove/verify + in-memory per-profile unlock session; brute-force throttle: 5 wrong -> 30 s cooldown (LockedOut(retryAfterMs)); InvalidNewPin never burns an attempt; clearSession on delete
  - Backup: versioned JSON (schemaVersion 1, kotlinx-serialization 1.7.3) — profile metadata + preferences; pinHash NEVER exported (model has no field, asserted in tests); ProfileBackupRepository (:domain) + impl: restore validates schema/name (ProfileNameValidator), auto-suffixes name conflicts within 24-char limit, regenerates taken IDs, never overwrites/auto-activates
  - SAF: CreateDocument/OpenDocument via BackupFileStore (:app) — zero storage permissions; export-then-delete option in delete dialog (export failure keeps the profile)
  - UI: PIN gate dialog on picker (attempts left + live cooldown countdown, numeric-password keyboard); Settings tab: Set/Change/Remove PIN dialogs + Export/Import backup cards + auto-clearing feedback
  - Tests: PinHasherTest (:domain, 8), ProfileBackupRepositoryImplTest (:data, 12), readNamespace cases; shared fakes extracted to data/src/test Fakes.kt; CI command unchanged (:domain:test :data:testDebugUnitTest)
Blockers: none (CI verification pending on next GitHub Actions run)
Next: Commit + push, CI verify, device test: PIN gate flow, cooldown, backup export/import round-trip, delete-with-export
