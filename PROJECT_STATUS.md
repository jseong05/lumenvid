# PROJECT_STATUS.md

Status: Phase 3 Part 1 implemented (Profile picker + Home + per-profile persistence, Room v2); Phase 2 verified on device
Updated: 2027-01-02
Last Model: nvidia/z-ai/glm-5.3-flash
Goal: Phase 2 project foundation and first Debug APK build verification (CI only; no local build on Pi 5)
Current: 4-module structure (:app, :core, :domain, :data), Gradle version catalog, CI workflow configured
Completed:
  - gradle/libs.versions.toml (AGP 8.5.0, Gradle 8.9, JDK 17, Kotlin 2.0.20, KSP, Compose BOM, Hilt, Room, DataStore, Nav Compose); REMOVED androidx-compose-material3-window-size-class (reserved alias 'class')
  - settings.gradle.kts + root build.gradle.kts (no wrapper jars)
  - .github/workflows/build.yml (setup-gradle@v4, check settings.gradle.kts, gradle assembleDebug --stacktrace)
  - :domain pure Kotlin (Profile model, ProfileRepository interface)
  - :data Room + Preferences DataStore namespaced ${profileId}:${key} + Hilt DI
  - :core Material 3 Light/Dark LumenvidTheme
  - :app Hilt app, MainActivity, NavHost, MainScreen with theme toggle + Room profile state
  - minSdk 26, compileSdk/targetSdk 35
  - CI fix round: Color.kt material3.Color->ui.graphics.Color + internal schemes; Room exportSchema=false; ProfileDataStore missing preferencesDataStore delegate + broken readString; manifest package attr removed; @mipmap refs -> drawable/ic_launcher (new vector)
Blockers: none (CI cannot be verified locally on Pi 5; will confirm on next GitHub Actions run)
  - CI fix round 4: MainScreen.kt (LocalContext platform pkg, R import, rememberCoroutineScope/fillMaxSize/LaunchedEffect, removed invalid android.R.string.unknown); AppNavHost navigation pkg -> androidx.navigation.compose; app deps += compose-ui + material3 (not transitive from :core)
Blockers: none
  - CI fix round 5: AppNavHost += fillMaxSize import; MainScreen += rememberCoroutineScope import; profileText smart-cast fix via local val currentProfile capture
Blockers: none
  - Phase 3 Part 1: Profile model/Room v2 += colorKey/iconKey (destructive migration), repo += save/readPreference + clearNamespace on delete, active_profile_id in DataStore; app: ProfilePickerScreen (cards/create-edit dialog/delete confirm), HomeScreen (5-tab bottom nav, per-profile dark_mode, switch profile), AppNavHost routes profiles + home/{profileId}, MainActivity enableEdgeToEdge; MainScreen.kt deleted; status bar overlap fixed via Scaffold innerPadding
Blockers: none
Next: Commit + push, CI verify Phase 3, then device test profile flows
