/*
+ Authors: 	Ran# <ran.hash@proton.me>
+ Created: 	2026/12/02 19:27:43.035964
+ Revised: 	2026/12/02 19:27:43.035964
*/

/*
 * The release workflows run packaging/ci/release-build.sh and ./gradlew
 * straight from the checkout; a script committed without git's executable
 * bit fails there with "Permission denied" (the first v0.1.0 run did, since
 * Windows can't keep the bit). This test reads the modes git stores and
 * fails on any shell script or gradlew that isn't 100755.
 */
package com.breren.renar.admin.app

import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File
import java.util.concurrent.TimeUnit

class ScriptModeTest {
    private val root = File(System.getProperty(REPO_ROOT) ?: error("$REPO_ROOT isn't set (app/build.gradle.kts)"))

    @Test
    fun everyScriptIsExecutableInGit() {
        val notExecutable =
            gitIndex()
                .filter { (_, path) -> path.endsWith(".sh") || path == "gradlew" }
                .filter { (mode, _) -> mode != EXECUTABLE }
                .map { (mode, path) -> "$path is $mode; run git update-index --chmod=+x $path" }
        assertEquals(emptyList<String>(), notExecutable)
    }

    private fun gitIndex(): List<Pair<String, String>> {
        val process =
            ProcessBuilder("git", "ls-files", "-s")
                .directory(root)
                .redirectErrorStream(true)
                .start()
        val output = process.inputStream.bufferedReader().readText()
        process.waitFor(GIT_TIMEOUT_SECONDS, TimeUnit.SECONDS)
        assertEquals("git ls-files failed: $output", 0, process.exitValue())
        return output.lines().filter { it.isNotBlank() }.map { line ->
            val (meta, path) = line.split('\t', limit = 2)
            meta.substringBefore(' ') to path
        }
    }

    private companion object {
        const val REPO_ROOT = "renarAdmin.repoRoot"
        const val EXECUTABLE = "100755"
        const val GIT_TIMEOUT_SECONDS = 30L
    }
}
