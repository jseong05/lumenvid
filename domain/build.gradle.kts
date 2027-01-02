plugins {
    kotlin("jvm")
}

dependencies {
    implementation("org.jetbrains.kotlin:kotlin-stdlib:2.0.20")

    // TEST-01: plain JUnit4 — :domain stays pure Kotlin/JVM, no Android, no coroutines.
    testImplementation(libs.junit4)
}
