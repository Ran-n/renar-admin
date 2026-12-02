/*
+ Authors: 	Ran# <ran.hash@proton.me>
+ Created: 	2026/12/01 11:18:08.236750
+ Revised: 	2026/12/01 11:18:08.236750
*/

// :platform — Android access behind :model's interfaces: the Keystore key and
// biometric prompt, encrypted server list, HTTP (OkHttp), the panel web view,
// the QR scanner (CameraX + ML Kit's bundled model), the package installer
// and logging.

plugins {
    id("renar-admin.android-library")
}

android {
    namespace = "com.breren.renar.admin.platform"
}

dependencies {
    api(project(":model"))
    implementation(libs.kotlinx.coroutines.android)
    api(libs.okhttp)
    implementation(libs.core)
    implementation(libs.fragment)
    implementation(libs.biometric)
    implementation(libs.camerax.camera2)
    implementation(libs.camerax.lifecycle)
    api(libs.camerax.view)
    implementation(libs.mlkit.barcode)

    testImplementation(libs.junit4)
    testImplementation(libs.okhttp.mockwebserver)
    testImplementation(libs.kotlinx.coroutines.test)
}
