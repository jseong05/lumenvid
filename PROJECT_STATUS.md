# PROJECT_STATUS.md

Status: Batch 3 — unit tests (TEST-01/02) + CI test gate & lint (BUILD-02), pre-CI
Updated: 2027-01-02
Last Model: nvidia/z-ai/glm-5.3-flash
Goal: JVM unit tests for domain validation + data behavior, DataStore isolation tests, CI runs tests before APK release (CI-only builds; no local Gradle on Pi 5)
Current: :domain pure Kotlin (unchanged), :data testable via ProfileDataStore interface seam, CI = tests gate -> APK -> non-blocking lint
Completed:
  - Deps: toml += junit 4.13.2, kotlinx-coroutines-test 1.9.0 (Kotlin 2.0.20-compatible); :domain testImplementation junit4; :data testImplementation junit4 + coroutines-test. NO MockK/Robolectric (fakes + interface seam instead)
  - :data testOptions.unitTests.isReturnDefaultValues = true (android.util.Log on cleanup-failure path returns defaults in JVM tests)
  - Refactor for testability: ProfileDataStore -> interface + ProfileDataStoreImpl (DataStore<Preferences> injected); new data/di/DataStoreModule.kt (@Provides DataStore + @Binds impl); ProfileRepositoryImpl import path unchanged
  - TEST-01 domain: ProfileNameValidatorTest — blank, trim, 24/25 length on trimmed value, case-insensitive duplicate, own-name exemption (PROFILE-02 contract)
  - TEST-01 data: ProfileRepositoryImplTest — FakeProfileDao runs REAL @Transaction default logic (activate/deleteAndPromoteActive); create/read mapping, exactly-one-active, activation failure for unknown id + no state change, delete-active promotes most recent, delete-last clears active, delete non-active keeps active, namespace cleared on delete, CancellationException rethrown (Room delete still happened), IOException/RuntimeException absorbed
  - TEST-02: ProfileDataStoreImplTest on a REAL PreferenceDataStore (temp file, pure JVM) — no cross-profile leak, same key different profiles, clearNamespace removes only "a:" keys (prefix trap "ab:" preserved), unknown namespace no-op, rewrite after clear
  - BUILD-02: build.yml adds "Run unit tests" gate (gradle :domain:test :data:testDebugUnitTest) BEFORE assembleDebug; tests failing = no APK/release. Android Lint step added LAST with continue-on-error: true (non-blocking baseline; flip to blocking after warnings cleaned)
  - YAML gotcha fixed: step name colon+space broke the workflow ("gate: domain" -> "gate, domain")
Blockers: none (CI verification pending on next GitHub Actions run)
Next: Commit + push, verify CI test gate green, review lint report, then decide blocking lint + Phase 3 Part 2 (PIN lock)
