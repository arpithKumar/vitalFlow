// Measures start-up and scrolling on a phone or emulator, and makes the app's startup profile.
//   Startup profile:  ./gradlew :app:generateBaselineProfile   (needs a signed-in app on the device)
//   Benchmarks:       ./gradlew :baselineprofile:connectedBenchmarkReleaseAndroidTest
// Turn airplane mode on first, so nothing calls Gemini while the app is driven.
plugins {
    alias(libs.plugins.android.test)
    alias(libs.plugins.baselineprofile)
}

android {
    namespace = "com.vitalflow.baselineprofile"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        minSdk = 28
        // Same as the app.
        targetSdk = 37
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        // Emulator numbers aren't real-phone numbers, but before/after on the same emulator compare
        // fairly. On a real phone this changes nothing.
        testInstrumentationRunnerArguments["androidx.benchmark.suppressErrors"] = "EMULATOR"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }

    targetProjectPath = ":app"
}

baselineProfile {
    // Uses the phone that is connected (the emulator), not a managed device.
    useConnectedDevices = true
}

dependencies {
    implementation(libs.ext.junit)
    implementation(libs.uiautomator)
    implementation(libs.benchmark.macro.junit4)
}
