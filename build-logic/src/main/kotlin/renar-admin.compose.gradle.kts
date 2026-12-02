/*
+ Authors: 	Ran# <ran.hash@proton.me>
+ Created: 	2026/12/01 11:18:06.191300
+ Revised: 	2026/12/01 11:18:06.191300
*/

// Jetpack Compose for an Android module that draws screens (ui, app).

plugins {
    id("org.jetbrains.kotlin.plugin.compose")
}

pluginManager.withPlugin("com.android.library") {
    extensions.configure<com.android.build.api.dsl.LibraryExtension> {
        buildFeatures { compose = true }
    }
}

pluginManager.withPlugin("com.android.application") {
    extensions.configure<com.android.build.api.dsl.ApplicationExtension> {
        buildFeatures { compose = true }
    }
}
