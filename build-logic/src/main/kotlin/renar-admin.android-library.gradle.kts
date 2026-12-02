/*
+ Authors: 	Ran# <ran.hash@proton.me>
+ Created: 	2026/12/01 11:18:06.162552
+ Revised: 	2026/12/01 11:18:06.162552
*/

// An Android library module (platform, ui): the SDK levels, Java 17 and lint
// shared with the app (renar-admin.android-common).

plugins {
    id("com.android.library")
    id("renar-admin.android-common")
}

android {
    compileSdk = AndroidLevels.COMPILE_SDK
    defaultConfig {
        minSdk = AndroidLevels.MIN_SDK
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        consumerProguardFiles("consumer-rules.pro")
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    lint {
        warningsAsErrors = true
        abortOnError = true
        checkDependencies = false
        lintConfig = rootProject.file("config/lint/lint.xml")
    }
}
