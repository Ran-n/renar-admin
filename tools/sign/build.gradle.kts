/*
+ Authors: 	Ran# <ran.hash@proton.me>
+ Created: 	2026/12/01 11:18:08.989214
+ Revised: 	2026/12/01 11:18:08.989214
*/

// :tools:sign — renar-admin-sign, the release signing tool (keygen, public,
// sign, verify, keys, asset-name, b3). Not part of the app; shares the
// signature and naming code of :model so the two can't drift.

plugins {
    id("renar-admin.kotlin-jvm")
    application
}

application {
    applicationName = "renar-admin-sign"
    mainClass.set("com.breren.renar.admin.tools.sign.MainKt")
}

tasks.named<JavaExec>("run") {
    standardInput = System.`in`
}

dependencies {
    implementation(project(":model"))
    implementation(libs.bouncycastle.prov)

    testImplementation(libs.junit5.api)
    testImplementation(libs.junit5.params)
    testRuntimeOnly(libs.junit5.engine)
    testRuntimeOnly(libs.junit.platform.launcher)
}
