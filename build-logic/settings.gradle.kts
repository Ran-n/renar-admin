/*
+ Authors: 	Ran# <ran.hash@proton.me>
+ Created: 	2026/12/01 11:18:05.984677
+ Revised: 	2026/12/01 11:18:05.984677
*/

// The convention plugins every module of renar-admin applies (the skeleton's
// tools/ layer for the build). They share the main build's version catalog.

dependencyResolutionManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
    versionCatalogs {
        create("libs") {
            from(files("../gradle/libs.versions.toml"))
        }
    }
}

rootProject.name = "build-logic"
