/*
+ Authors: 	Ran# <ran.hash@proton.me>
+ Created: 	2026/12/01 11:18:09.148303
+ Revised: 	2026/12/01 11:18:09.148303
*/

// :ui — the Compose screens and theme (light and dark), strings in English
// and Spanish. Draws from :model's state; never touches :platform.

plugins {
    id("renar-admin.android-library")
    id("renar-admin.compose")
}

android {
    namespace = "com.breren.renar.admin.ui"
}

dependencies {
    api(project(":model"))
    api(platform(libs.compose.bom))
    api(libs.compose.ui)
    api(libs.compose.material3)
    implementation(libs.compose.ui.graphics)
    implementation(libs.compose.ui.tooling.preview)

    testImplementation(libs.junit4)
}
