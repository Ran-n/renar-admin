/*
+ Authors: 	Ran# <ran.hash@proton.me>
+ Created: 	2026/12/02 21:24:50.045831
+ Revised: 	2026/12/14 20:05:07.467900
*/

/*
 * The release workflows take a release's notes from CHANGELOG.md with the
 * awk program in packaging/ci/release-build.sh and stop when it finds
 * nothing (v0.1.2's runs did: the pattern never matched). This test runs
 * that same program for the version in gradle.properties and for the first
 * release, and checks it prints the section's text and nothing past it.
 * It needs awk on the PATH: CI has it, and so does Git Bash on Windows.
 */
package com.breren.renar.admin.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.Properties
import java.util.concurrent.TimeUnit

class ReleaseNotesTest {
    private val root = File(System.getProperty(REPO_ROOT) ?: error("$REPO_ROOT isn't set (app/build.gradle.kts)"))

    @Test
    fun theCurrentVersionHasNotes() {
        val version =
            Properties()
                .apply { File(root, "gradle.properties").inputStream().use { load(it) } }
                .getProperty("renarAdminVersion")
        val notes = notesFor(version)
        assertTrue("no notes for $version", notes.isNotBlank())
        assertFalse("the notes run into the next section", notes.contains("## ["))
    }

    @Test
    fun theFirstReleaseHasNotes() {
        assertTrue(notesFor("0.1.0").contains("### Added"))
    }

    @Test
    fun anUnknownVersionHasNone() {
        assertEquals("", notesFor("9.9.9").trim())
    }

    private fun notesFor(version: String): String {
        assertTrue("awk isn't on the PATH: this test needs it (docs/development.md)", awkFound())
        // A file, not an argument: Windows re-quotes the program's double quotes.
        val program = File.createTempFile("release-notes", ".awk").apply { writeText(awkProgram()) }
        val process =
            ProcessBuilder("awk", "-v", "version=$version", "-f", program.absolutePath, "CHANGELOG.md")
                .directory(root)
                .start()
        val output = process.inputStream.bufferedReader().readText()
        val errors = process.errorStream.bufferedReader().readText()
        val finished = process.waitFor(TIMEOUT_SECONDS, TimeUnit.SECONDS)
        assertTrue("could not delete $program", program.delete())
        assertTrue("awk didn't finish", finished)
        assertEquals("awk failed: $errors", 0, process.exitValue())
        assertEquals("awk warned: $errors", "", errors)
        return output
    }

    // The single-quoted program after `awk -v version="$version"` in the script.
    private fun awkProgram(): String {
        val script = File(root, "packaging/ci/release-build.sh").readText().replace("\r\n", "\n")
        val start = script.indexOf("awk -v version=\"\$version\" '")
        assertTrue("release-build.sh no longer extracts notes with awk", start >= 0)
        val open = script.indexOf('\'', start) + 1
        return script.substring(open, script.indexOf('\'', open))
    }

    private fun awkFound(): Boolean =
        runCatching {
            ProcessBuilder("awk", "--version").redirectErrorStream(true).start().also {
                it.inputStream.readAllBytes()
                it.waitFor(TIMEOUT_SECONDS, TimeUnit.SECONDS)
            }
        }.isSuccess

    private companion object {
        const val REPO_ROOT = "renarAdmin.repoRoot"
        const val TIMEOUT_SECONDS = 30L
    }
}
