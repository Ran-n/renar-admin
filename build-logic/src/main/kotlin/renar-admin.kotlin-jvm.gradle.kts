/*
+ Authors: 	Ran# <ran.hash@proton.me>
+ Created: 	2026/12/01 11:18:06.221469
+ Revised: 	2026/12/01 11:18:06.221469
*/

// A pure Kotlin/JVM module (model, tools): Java 17 bytecode so Android can
// load it, every compiler warning an error, Android lint (so the app's lint
// sees these sources too) with every warning an error, and JUnit 5 for tests
// (every engine on the test classpath: Jupiter, and jqwik where a module
// adds it).

import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("org.jetbrains.kotlin.jvm")
    id("renar-admin.quality")
    id("com.android.lint")
}

lint {
    warningsAsErrors = true
    abortOnError = true
    lintConfig = rootProject.file("config/lint/lint.xml")
}

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
        allWarningsAsErrors.set(true)
    }
}

tasks.withType<JavaCompile>().configureEach {
    options.compilerArgs.addAll(listOf("-Xlint:all", "-Werror"))
}

tasks.withType<Test>().configureEach {
    useJUnitPlatform()
    testLogging {
        events("failed")
        exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
    }
}
