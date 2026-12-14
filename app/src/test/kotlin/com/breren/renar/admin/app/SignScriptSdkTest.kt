/*
+ Authors: 	Ran# <ran.hash@proton.me>
+ Created: 	2026/12/02 22:15:23.350082
+ Revised: 	2026/12/14 20:05:07.957305
*/

/*
 * packaging/android/sign-release.sh finds apksigner through sdk.dir in
 * local.properties when ANDROID_HOME isn't set. Android Studio writes that
 * line properties-escaped (sdk.dir=C\:\\Users\\...); the script used to keep
 * the backslash and look in "C\:/..." (signing 0.1.3 stopped there). This
 * test runs the script's own sdk.dir line on the forms Android Studio writes
 * and checks each gives a plain path. It needs bash: CI has it, and so does
 * Git Bash on Windows.
 */
package com.breren.renar.admin.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files
import java.util.concurrent.TimeUnit

class SignScriptSdkTest {
    private val root = File(System.getProperty(REPO_ROOT) ?: error("$REPO_ROOT isn't set (app/build.gradle.kts)"))

    @Test
    fun aWindowsPathWithForwardSlashesLosesTheEscape() {
        assertEquals("C:/Users/someone/Android/Sdk", sdkFrom("""sdk.dir=C\:/Users/someone/Android/Sdk"""))
    }

    @Test
    fun aWindowsPathWithBackslashesBecomesForwardSlashes() {
        assertEquals("C:/Users/someone/Android/Sdk", sdkFrom("""sdk.dir=C\:\\Users\\someone\\Android\\Sdk"""))
    }

    @Test
    fun aUnixPathStaysAsItIs() {
        assertEquals("/home/someone/Android/Sdk", sdkFrom("sdk.dir=/home/someone/Android/Sdk"))
    }

    private fun sdkFrom(line: String): String {
        assertTrue("bash isn't on the PATH: this test needs it (docs/development.md)", bashFound())
        // Inside the build folder and named relative to the repository: the bash on the PATH may be WSL's,
        // which can't read a C:/ path. Bash runs from the repository, as Windows can't delete a process's
        // working folder.
        val dir = Files.createTempDirectory(File(root, "app/build").toPath(), "sign-sdk").toFile()
        try {
            val properties = File(dir, "local.properties").apply { writeText("$line\n") }
            val command = sdkCommand().replace("local.properties", "'${relative(properties)}'")
            // A file, not an argument: Windows re-quotes the script's quotes and backslashes.
            val script = File(dir, "sdk.sh").apply { writeText("printf '%s\\n' \"${'$'}($command)\"\n") }
            val process =
                ProcessBuilder("bash", relative(script))
                    .directory(root)
                    .redirectErrorStream(true)
                    .start()
            val output = process.inputStream.bufferedReader().readText()
            assertTrue("bash didn't finish", process.waitFor(TIMEOUT_SECONDS, TimeUnit.SECONDS))
            assertEquals("bash failed: $output", 0, process.exitValue())
            return output.trim()
        } finally {
            assertTrue("could not delete $dir", dir.deleteRecursively())
        }
    }

    private fun relative(file: File): String = file.relativeTo(root).invariantSeparatorsPath

    // The command inside sdk="$(...)" on the script's local.properties line.
    private fun sdkCommand(): String {
        val line =
            File(root, "packaging/android/sign-release.sh")
                .readLines()
                .firstOrNull { "local.properties | sed" in it }
        assertTrue("sign-release.sh no longer reads sdk.dir from local.properties", line != null)
        return line!!.substringAfter("\"$(").substringBeforeLast(")\"")
    }

    private fun bashFound(): Boolean =
        runCatching {
            ProcessBuilder("bash", "--version").redirectErrorStream(true).start().also {
                it.inputStream.readAllBytes()
                it.waitFor(TIMEOUT_SECONDS, TimeUnit.SECONDS)
            }
        }.isSuccess

    private companion object {
        const val REPO_ROOT = "renarAdmin.repoRoot"
        const val TIMEOUT_SECONDS = 30L
    }
}
