import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.hiltAndroid)
    alias(libs.plugins.googleServices)
    alias(libs.plugins.firebaseCrashlytics)
    alias(libs.plugins.baselineprofile)
}

// The upload key for Play lives outside git: keystore.properties in the project root
// (storeFile, storePassword, keyAlias, keyPassword). Without it the release build is unsigned.
val uploadKey =
    rootProject.file("keystore.properties").takeIf { it.isFile }?.let { file ->
        Properties().apply { file.inputStream().use { load(it) } }
    }

android {
    // Migration tests read the exported Room schemas (app/schemas) from the test APK's assets.
    sourceSets {
        getByName("androidTest").assets.directories.add("$projectDir/schemas")
    }
    namespace = "com.vitalflow.app"
    compileSdk {
        version = release(37)
    }

    lint {
        lintConfig = file("lint.xml")
    }

    defaultConfig {
        applicationId = "com.vitalflow.app"
        minSdk = 26
        targetSdk = 37
        versionCode = 1
        versionName = "1.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        javaCompileOptions {
            annotationProcessorOptions {
                arguments["room.schemaLocation"] = "$projectDir/schemas"
            }
        }
    }

    packaging {
        jniLibs {
            keepDebugSymbols.add("**/libdatastore_shared_counter.so")
        }
    }

    signingConfigs {
        if (uploadKey != null) {
            create("upload") {
                storeFile = rootProject.file(uploadKey.getProperty("storeFile"))
                storePassword = uploadKey.getProperty("storePassword")
                keyAlias = uploadKey.getProperty("keyAlias")
                keyPassword = uploadKey.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        // The build types the baseline profile plugin adds (benchmarkRelease, nonMinifiedRelease)
        // are signed with the debug key so they install over a debug build and keep its data.
        configureEach {
            if (name == "benchmarkRelease" || name == "nonMinifiedRelease") {
                signingConfig = signingConfigs.getByName("debug")
            }
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
            if (uploadKey != null) {
                signingConfig = signingConfigs.getByName("upload")
            }
            // The R8 mapping goes to Crashlytics only from a signed Play build (it needs Firebase
            // access), so crash traces from the store are readable. Local and CI builds skip it.
            configure<com.google.firebase.crashlytics.buildtools.gradle.CrashlyticsExtension> {
                mappingFileUploadEnabled = uploadKey != null
            }
        }
    }
    compileOptions {
        isCoreLibraryDesugaringEnabled = true
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }
    buildFeatures {
        viewBinding = true
        buildConfig = true
    }
    testOptions {
        unitTests {
            // Libraries that log through android.util.Log (Firestore's object mapper warns about
            // properties it ignores) must not throw "not mocked" in JVM tests.
            isReturnDefaultValues = true
        }
    }
}

dependencies {
    // Installs the startup profile (made by :baselineprofile) so the release build starts faster.
    implementation(libs.profileinstaller)
    // Seekable fragment transitions, so the back gesture previews the screen below (predictive back).
    implementation(libs.transition)
    "baselineProfile"(project(":baselineprofile"))
    implementation(libs.androidx.core.ktx)
    implementation(libs.appcompat)
    implementation(libs.material)
    implementation(libs.activity)
    implementation(libs.constraintlayout)
    implementation(libs.androidx.credentials)
    implementation(libs.androidx.credentials.play.services.auth)
    implementation(libs.googleid)
    implementation(libs.androidx.work.runtime)
    implementation(libs.firebase.firestore)
    testImplementation(libs.junit)
    androidTestImplementation(libs.ext.junit)
    androidTestImplementation(libs.espresso.core)
    // Accessibility Test Framework (labels, touch targets, contrast) for the screen audit.
    androidTestImplementation(libs.espresso.accessibility)
    androidTestImplementation(libs.androidx.room.testing)

    implementation(libs.androidx.core.splashscreen)

    implementation(libs.glide)
    annotationProcessor(libs.glide.compiler)

    // Navigation
    implementation(libs.androidx.navigation.fragment)
    implementation(libs.androidx.navigation.ui)

    // Hilt (Java Annotation Processor uses 'kapt' normally, but for Java only projects we use annotationProcessor)
    implementation(libs.hilt.android)
    annotationProcessor(libs.hilt.compiler) // Using annotationProcessor for Java

    // Room
    implementation(libs.androidx.room.runtime)
    annotationProcessor(libs.androidx.room.compiler)

    // Firebase
    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.auth)
    implementation(libs.firebase.config)
    implementation(libs.firebase.crashlytics)

    // Lottie
    implementation(libs.lottie)

    implementation(libs.androidx.health.connect)
    implementation(libs.guava)
    implementation(libs.androidx.lifecycle.viewmodel)
    implementation(libs.kotlinx.coroutines.guava)

    // Core Library Desugaring (Fixes API 26 LocalDateTime error on older phones)
    coreLibraryDesugaring(libs.desugar.jdk.libs)

    implementation(libs.gson)

    implementation(libs.retrofit)
    implementation(libs.retrofit.gson)
    implementation(libs.okhttp)
    implementation(libs.okhttp.logging)

    implementation(libs.commons.io)

    // RxJava
    // RxJava 3 & RxAndroid
    implementation(libs.rxjava)
    implementation(libs.rxandroid)
    // Room RxJava Support (CRITICAL)
    implementation(libs.androidx.room.rxjava3)

    implementation(libs.androidx.biometric)
    implementation(libs.androidx.swiperefreshlayout)

    // Shimmer skeleton loading
    implementation(libs.shimmer)

//    debugImplementation(libs.leakcanary.android)
}

tasks.withType<JavaCompile>().configureEach {
    options.compilerArgs.add("-Xlint:deprecation")
    options.compilerArgs.add("-Xlint:unchecked")
    options.compilerArgs.add("-Werror")
}
