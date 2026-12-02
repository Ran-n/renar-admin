/*
+ Authors: 	Ran# <ran.hash@proton.me>
+ Created: 	2026/12/01 11:18:06.128835
+ Revised: 	2026/12/01 11:18:06.128835
*/

// What every Android module of renar-admin shares: Kotlin compiler warnings
// are errors, Java 17 bytecode, and lint with config/lint/lint.xml where every
// warning is an error. Applied by renar-admin.android-library and
// renar-admin.android-application after their Android plugin.

import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.tasks.KotlinJvmCompile

plugins {
    id("renar-admin.quality")
}

tasks.withType<KotlinJvmCompile>().configureEach {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
        allWarningsAsErrors.set(true)
    }
}

tasks.withType<Test>().configureEach {
    testLogging {
        events("failed")
        exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
    }
}
