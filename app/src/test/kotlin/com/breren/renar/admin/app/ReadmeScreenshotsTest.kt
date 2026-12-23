/*
+ Authors: 	Ran# <ran.hash@proton.me>
+ Created: 	2026/12/23 18:24:02.050742
+ Revised: 	2026/12/23 18:24:02.050742
*/

/*
 * The README's screenshots (packaging/readme-screenshots.py) hold the light
 * and the dark capture of the reviewed baselines, byte for byte, so a changed
 * baseline fails here until the script writes them again. The README shows
 * every one of them.
 */
package com.breren.renar.admin.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.Base64

class ReadmeScreenshotsTest {
    private val root = File(System.getProperty(REPO_ROOT) ?: error("$REPO_ROOT isn't set (app/build.gradle.kts)"))
    private val written = File(root, "assets/screenshots").listFiles { file -> file.extension == "svg" }.orEmpty()

    @Test
    fun eachHoldsItsCurrentBaselines() {
        assertTrue("no screenshots in assets/screenshots", written.isNotEmpty())
        for (svg in written) {
            val text = svg.readText()
            for (look in listOf("light", "dark")) {
                val baseline = File(root, "$BASELINES/${svg.nameWithoutExtension}-en-$look.png").readBytes()
                val held = text.contains(Base64.getEncoder().encodeToString(baseline))
                assertTrue("${svg.name} ($look) is out of date: run packaging/readme-screenshots.py", held)
            }
        }
    }

    @Test
    fun theReadmeShowsEachOne() {
        val shown = Regex("assets/screenshots/([\\w-]+)\\.svg").findAll(File(root, "README.md").readText())
        assertEquals(written.map { it.nameWithoutExtension }.toSet(), shown.map { it.groupValues[1] }.toSet())
    }

    private companion object {
        const val REPO_ROOT = "renarAdmin.repoRoot"
        const val BASELINES = "app/src/androidTest/assets/screenshots"
    }
}
