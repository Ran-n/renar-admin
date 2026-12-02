/*
+ Authors: 	Ran# <ran.hash@proton.me>
+ Created: 	2026/12/01 11:18:02.900971
+ Revised: 	2026/12/01 11:18:02.900971
*/

// :app — the Android application: the entry Activity, the wiring of every
// concrete type (AdminContainer), the manifest. Release builds come out
// unsigned (packaging/android/sign-release.sh signs them with apksigner, so
// the keystore never meets Gradle or CI) and carry their update target from
// RENAR_ADMIN_RELEASE_TARGET; any other build is a build from source.

plugins {
    id("renar-admin.android-application")
    id("renar-admin.compose")
}

val appVersion: String = providers.gradleProperty("renarAdminVersion").get()
val releaseTarget: String = providers.environmentVariable("RENAR_ADMIN_RELEASE_TARGET").getOrElse("")

/** 1.2.3 -> 10203: each part up to 99, so a newer version always installs over an older one. */
fun versionCodeOf(version: String): Int {
    val (major, minor, patch) = version.substringBefore('-').split('.').map(String::toInt)
    require(minor < 100 && patch < 100) { "version parts above 99 don't fit the version code: $version" }
    return major * 10_000 + minor * 100 + patch
}

android {
    namespace = "com.breren.renar.admin.app"

    defaultConfig {
        applicationId = "com.breren.renar.admin"
        versionName = appVersion
        versionCode = versionCodeOf(appVersion)
        testInstrumentationRunner = "com.breren.renar.admin.app.AdminTestRunner"
        // Each instrumented test in a fresh process with no saved servers (Test Orchestrator).
        testInstrumentationRunnerArguments["clearPackageData"] = "true"
        buildConfigField("String", "RELEASE_TARGET", "\"\"")
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            buildConfigField("String", "RELEASE_TARGET", "\"$releaseTarget\"")
        }
    }

    buildFeatures {
        buildConfig = true
    }

    testOptions {
        animationsDisabled = true
        execution = "ANDROIDX_TEST_ORCHESTRATOR"
    }

    packaging {
        resources.excludes += listOf("META-INF/versions/9/OSGI-INF/MANIFEST.MF", "META-INF/DEPENDENCIES")
    }
}

// PublicSourceTest reads the whole repository and the release APK: nothing may name a server.
val releaseApkDir = layout.buildDirectory.dir("outputs/apk/release")
val repoRoot: String = rootDir.absolutePath
tasks.withType<Test>().configureEach {
    dependsOn("assembleRelease")
    systemProperty("renarAdmin.repoRoot", repoRoot)
    systemProperty("renarAdmin.releaseApkDir", releaseApkDir.get().asFile.absolutePath)
    // The repository is its input, which Gradle doesn't track here: always run.
    outputs.upToDateWhen { false }
}

val licenseAsset =
    tasks.register<LicenseAsset>("licenseAsset") {
        license.set(rootProject.layout.projectDirectory.file("LICENSE"))
        outputDir.set(layout.buildDirectory.dir("generated/licenseAsset"))
    }

androidComponents {
    onVariants { variant -> variant.sources.assets?.addGeneratedSourceDirectory(licenseAsset, LicenseAsset::outputDir) }
}

dependencies {
    implementation(project(":model"))
    implementation(project(":platform"))
    implementation(project(":ui"))
    implementation(libs.activity.compose)
    implementation(libs.fragment)
    implementation(libs.lifecycle.process)
    implementation(libs.lifecycle.runtime.compose)

    testImplementation(libs.junit4)

    androidTestImplementation(platform(libs.compose.bom))
    androidTestImplementation(libs.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.test.core)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.rules)
    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(libs.uiautomator)
    androidTestImplementation(libs.okhttp.mockwebserver)
    androidTestImplementation(libs.okhttp.tls)
    androidTestImplementation(libs.kotlinx.coroutines.test)
    androidTestImplementation(libs.androidx.test.services.storage)
    androidTestImplementation(libs.biometric)
    debugImplementation(libs.compose.ui.test.manifest)
    androidTestUtil(libs.androidx.test.orchestrator)
    androidTestUtil(libs.androidx.test.services)
}
