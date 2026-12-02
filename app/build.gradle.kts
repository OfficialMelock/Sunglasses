// Copyright (c) 2026 OfficialMelock. All rights reserved.
// Publisher: OfficialMelock

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "com.officialmelock.sunglasses"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.officialmelock.sunglasses"
        minSdk = 26
        targetSdk = 35
        versionCode = 24
        versionName = "4.4.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        buildConfigField("String", "PUBLISHER_NAME", "\"OfficialMelock\"")
        buildConfigField("String", "COPYRIGHT_NOTICE", "\"© 2026 OfficialMelock. All rights reserved.\"")
    }

    flavorDimensions += "distribution"
    productFlavors {
        create("github") {
            dimension = "distribution"
            buildConfigField("Boolean", "ENABLE_EXTERNAL_DONATIONS", "true")
        }
        create("play") {
            dimension = "distribution"
            buildConfigField("Boolean", "ENABLE_EXTERNAL_DONATIONS", "false")
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
        debug {
            isMinifyEnabled = false
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.ui)
    implementation(libs.androidx.ui.graphics)
    implementation(libs.androidx.ui.tooling.preview)
    implementation(libs.androidx.material3)
    implementation(libs.androidx.material.icons.extended)
    implementation(libs.androidx.webkit)
    implementation(libs.androidx.exifinterface)
    implementation(libs.androidx.camera.core)
    implementation(libs.androidx.camera.camera2)
    implementation(libs.androidx.camera.lifecycle)
    implementation(libs.androidx.camera.view)
    implementation(libs.google.material)

    testImplementation(libs.junit)
    debugImplementation(libs.androidx.ui.tooling)
}

// Automatically export built APK to the parent workspace directory for quick access
val workspaceRootDir = rootProject.layout.projectDirectory.dir("..")

tasks.register("copyDebugApkToWorkspaceRoot") {
    doNotTrackState("Exports APK to shared workspace root directory")
    val githubDebugApk = layout.buildDirectory.file("outputs/apk/github/debug/app-github-debug.apk")
    val playDebugApk = layout.buildDirectory.file("outputs/apk/play/debug/app-play-debug.apk")
    val legacyDebugApk = layout.buildDirectory.file("outputs/apk/debug/app-debug.apk")
    val destApk = workspaceRootDir.file("Sunglasses.apk")
    doLast {
        val src = listOf(githubDebugApk, playDebugApk, legacyDebugApk)
            .map { it.get().asFile }
            .firstOrNull { it.exists() }
        if (src != null) {
            src.copyTo(destApk.asFile, overwrite = true)
            println("Sunglasses APK exported to: ${destApk.asFile.absolutePath}")
        }
    }
}

tasks.register("copyReleaseApkToWorkspaceRoot") {
    doNotTrackState("Exports APK to shared workspace root directory")
    val githubReleaseApk = layout.buildDirectory.file("outputs/apk/github/release/app-github-release.apk")
    val playReleaseApk = layout.buildDirectory.file("outputs/apk/play/release/app-play-release.apk")
    val legacyReleaseApk = layout.buildDirectory.file("outputs/apk/release/app-release.apk")
    val destApk = workspaceRootDir.file("Sunglasses-release.apk")
    doLast {
        val src = listOf(githubReleaseApk, playReleaseApk, legacyReleaseApk)
            .map { it.get().asFile }
            .firstOrNull { it.exists() }
        if (src != null) {
            src.copyTo(destApk.asFile, overwrite = true)
            println("Sunglasses Release APK exported to: ${destApk.asFile.absolutePath}")
        }
    }
}

tasks.configureEach {
    if (name == "assembleDebug" || name == "assembleGithubDebug") {
        finalizedBy("copyDebugApkToWorkspaceRoot")
    }
    if (name == "assembleRelease" || name == "assembleGithubRelease") {
        finalizedBy("copyReleaseApkToWorkspaceRoot")
    }
}
