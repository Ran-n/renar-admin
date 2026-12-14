/*
+ Authors: 	Ran# <ran.hash@proton.me>
+ Created: 	2026/12/01 11:18:05.955258
+ Revised: 	2026/12/14 19:43:04.843257
*/

// Precompiled script plugins: renar-admin.kotlin-jvm, .android-common,
// .android-library, .android-application, .compose, .serialization and
// .quality (src/main/kotlin).

plugins {
    `kotlin-dsl`
}

dependencies {
    implementation(libs.android.gradle.plugin)
    implementation(libs.kotlin.gradle.plugin)
    implementation(libs.compose.compiler.gradle.plugin)
    implementation(libs.serialization.gradle.plugin)
}
