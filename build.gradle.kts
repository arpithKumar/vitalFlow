// Top-level build file where you can add configuration options common to all sub-projects/modules.
buildscript {
    dependencies {
        // The Android Gradle Plugin compiles Kotlin with the version bundled in it (2.2 for AGP 9.5).
        // Libraries built with a newer Kotlin cannot be read by that compiler, so a newer Kotlin Gradle
        // plugin is put on the build classpath. Raise it together with libraries that need it.
        classpath(libs.kotlin.gradle.plugin)
    }
}

plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.android.test) apply false
    alias(libs.plugins.baselineprofile) apply false
    alias(libs.plugins.hiltAndroid) apply false
    alias(libs.plugins.googleServices) apply false
    alias(libs.plugins.firebaseCrashlytics) apply false
}
