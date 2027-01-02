plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
}

android {
    namespace = "com.lumenvid.data"
    compileSdk = 35

    defaultConfig {
        minSdk = 26
        targetSdk = 35
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_1_8
        targetCompatibility = JavaVersion.VERSION_1_8
    }
    kotlinOptions {
        jvmTarget = "1.8"
    }

    // TEST-01: ProfileRepositoryImpl logs via android.util.Log on the cleanup-failure
    // path. Local JVM unit tests (no Robolectric) need Log.* to return defaults
    // instead of throwing "not mocked".
    testOptions {
        unitTests {
            isReturnDefaultValues = true
        }
    }
}

dependencies {
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.core.ktx)
    implementation(project(":domain"))

    // Room
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)

    // Preferences DataStore
    implementation(libs.androidx.datastore.preferences)

    // Profile backup JSON (Phase 3 Part 2)
    implementation(libs.kotlinx.serialization.json)

    // Hilt
    implementation(libs.com.google.dagger.hilt.android)
    ksp(libs.com.google.dagger.hilt.compiler)

    // Lifecycle Compose
    implementation(libs.androidx.lifecycle.runtime.compose)

    // TEST-01/02: JUnit4 + coroutines runTest. No MockK/Robolectric needed —
    // the DAO and the DataStore boundary are covered by hand-written fakes and
    // a real PreferenceDataStore instance on a temp file.
    testImplementation(libs.junit4)
    testImplementation(libs.kotlinx.coroutines.test)
}
