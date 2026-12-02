/*
+ Authors: 	Ran# <ran.hash@proton.me>
+ Created: 	2026/12/01 11:18:06.505653
+ Revised: 	2026/12/01 11:18:06.505653
*/

// :model — pure Kotlin/JVM, no Android: the domain types, the rules and the
// interfaces :platform implements (docs/design-decisions.md, "Modules").

plugins {
    id("renar-admin.kotlin-jvm")
    id("renar-admin.serialization")
}

dependencies {
    api(libs.kotlinx.coroutines.core)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.bouncycastle.prov)

    testImplementation(libs.junit5.api)
    testImplementation(libs.junit5.params)
    testImplementation(libs.jqwik)
    testImplementation(libs.kotlinx.coroutines.test)
    testRuntimeOnly(libs.junit5.engine)
    testRuntimeOnly(libs.junit.platform.launcher)
}
