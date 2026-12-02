/*
+ Authors: 	Ran# <ran.hash@proton.me>
+ Created: 	2026/12/01 11:18:08.962059
+ Revised: 	2026/12/01 11:18:08.962059
*/

// renar-admin: the Android admin app for the renar panel. Modules follow the
// approved Kotlin + Android skeleton (docs/design-decisions.md): app, model,
// platform, ui, plus the signing tool under tools/ and the convention
// plugins in build-logic/.

pluginManagement {
    includeBuild("build-logic")
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "renar-admin"

include(":app", ":model", ":platform", ":ui", ":tools:sign")
