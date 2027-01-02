# PROJECT_STATUS.md

Status: Phase 8 COMPLETE + live-device verified; day closed 2027-01-03 01:00 KST
Updated: 2027-01-03 (session 15 — day close)
Last Model: nvidia/z-ai/glm-5.3-flash
Goal: policy-compliant playback + study tooling + release readiness; all work committed & pushed
Current: HEAD 97f5469 on origin/main; working tree CLEAN; CI green; latest APK v2027.01.02-97f5469 installed on main phone (SM-F741N)
Completed:
  - Phase 8 (all committed 33871d5..97f5469): MediaStore device browser (scoped permissions, IO query, Coil art), deferred POST_NOTIFICATIONS, dialog mode chips (General/Study/Music), share-to-lumenvid (ACTION_SEND -> active profile -> embedded player), local queue persistence (DataStore JSON, cap 50, revoked-URI safe), mini Now-Playing bar, R8 + env-only signing + release.yml, stale-asset pruning in build.yml, README rewrite
  - Live-device fixes (root-caused via adb): MediaSessionService intent-filter (local playback dead since Phase 5), WAKE_LOCK permission (play() SecurityException crash), HomeViewModel init order NPE, bridge onReady self-recursion, embed 152-4 honest-origin fix, icon/color pickers LazyRow
  - On-device VERIFIED: embed plays w/o 152, resume 160s->168s (DB-confirmed), position flush on back, PIP enter + playback in PIP, WAKE_LOCK granted (dumpsys), MediaStore browser renders, cold start clean
Blockers: none
Next (Lumen's list):
  1. MAIN PHONE: Local tab -> tap a device track -> confirm playback (WAKE_LOCK fix final check) -> queue persistence -> mini bar
  2. YouTube fullscreen button manual thumb test
  3. Tomorrow: spare S4 (LineageOS 12) -> automation rig + regression script (agreed)
  4. Signing secrets (KEYSTORE_BASE64 etc) when ready for signed releases
Rule: every push to main auto-builds Android APK + publishes to Releases (build.yml) — confirmed working all session
