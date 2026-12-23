/*
+ Authors: 	Ran# <ran.hash@proton.me>
+ Created: 	2026/12/01 11:18:03.815749
+ Revised: 	2026/12/23 18:36:45.644796
*/

/*
 * The repository is public and the APK is downloaded by anyone, so neither
 * may name a server: its address, its ADMIN_PATH and its Cloudflare Access
 * token reach the phone only in the pairing QR code. This test reads every
 * text file of the repository and every file inside the release APK and
 * fails on a host name that isn't a forge, a documentation site or a
 * reserved example name; on a subdomain of breren.com (the servers live
 * there); on a public IP address; on anything shaped like a Cloudflare
 * Access token, a JWT or a private key; and on the name of the account that
 * built it (a path from this computer). Library code inside the APK names
 * its own hosts, so there only server names and secrets are looked for.
 */
package com.breren.renar.admin.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.zip.ZipFile

class PublicSourceTest {
    private val root = File(System.getProperty(REPO_ROOT) ?: error("$REPO_ROOT isn't set (app/build.gradle.kts)"))
    private val apkDir = File(System.getProperty(APK_DIR) ?: error("$APK_DIR isn't set (app/build.gradle.kts)"))

    // A CI runner's account (GitHub's is "runner") is a common word in the build files, not a person's name,
    // and its paths never reach a release that is built on the dev PC; GitHub and GitLab both set CI=true.
    private val userName = if (System.getenv("CI") == "true") "" else System.getProperty("user.name").orEmpty()

    @Test
    fun theRepositoryNamesNoServerAndHoldsNoSecret() {
        val findings =
            repositoryFiles().flatMap { file ->
                val text = file.readText().replace(EMBEDDED_PNG, "")
                val where = file.relativeTo(root).invariantSeparatorsPath
                val user = if (file.name == CONTRIBUTORS) emptyList() else userFinding(text, where)
                SourceRules.findings(text).map { "$where: $it" } + user
            }
        assertEquals(emptyList<String>(), findings)
    }

    @Test
    fun theReleaseApkNamesNoServerAndHoldsNoSecret() {
        val apk = apkDir.walk().firstOrNull { it.isFile && it.extension == "apk" }
        assertTrue("no release APK in $apkDir (assembleRelease runs before this test)", apk != null)
        val findings =
            ZipFile(apk!!).use { zip ->
                zip.entries().toList().flatMap { entry ->
                    val text = zip.getInputStream(entry).use { it.readBytes() }.toString(Charsets.ISO_8859_1)
                    ApkRules.findings(text).map { "${entry.name}: $it" } + userFinding(text, entry.name)
                }
            }
        assertEquals(emptyList<String>(), findings)
    }

    @Test
    fun theCiGradleHomeIsOutsideTheCheckout() {
        val gradleHomes = File(root, ".gitlab-ci.yml").readLines().filter { GRADLE_HOME_LINE in it }
        assertEquals(emptyList<String>(), gradleHomes.filter { CHECKOUT_VARIABLE in it })
    }

    @Test
    fun theGradleHomeFolderIsSkipped() {
        assertTrue(".gradle-home" in SKIPPED_FOLDERS)
    }

    private fun userFinding(
        text: String,
        where: String,
    ): List<String> =
        if (userName.length >= MIN_USER_NAME && text.contains(userName, ignoreCase = true)) {
            listOf("$where: the build account's name")
        } else {
            emptyList()
        }

    private fun repositoryFiles(): List<File> =
        root
            .walk()
            .onEnter { it.name !in SKIPPED_FOLDERS }
            .filter { it.isFile && it.name !in SKIPPED_FILES && it.extension.lowercase() !in BINARY }
            .toList()

    private companion object {
        const val REPO_ROOT = "renarAdmin.repoRoot"
        const val APK_DIR = "renarAdmin.releaseApkDir"
        const val MIN_USER_NAME = 3

        // The license's ownership record names the founder on purpose.
        const val CONTRIBUTORS = "CONTRIBUTORS"

        // The CI job's GRADLE_USER_HOME is set outside the checkout (.gitlab-ci.yml); the test below guards that.
        const val GRADLE_HOME_LINE = "GRADLE_USER_HOME"
        const val CHECKOUT_VARIABLE = "CI_PROJECT_DIR"

        // Build output, tool caches and the git folder; none of it is published.
        // .gradle-home is a second guard: a cache left inside a checkout by an older pipeline or by a local run
        // with GRADLE_USER_HOME=./.gradle-home. It is never published, so it is skipped rather than failed.
        val SKIPPED_FOLDERS =
            setOf("build", ".gradle", ".gradle-home", ".git", ".idea", ".kotlin", "dist", ".jqwik-database")

        // local.properties is ignored by git (it holds this computer's SDK path). A linked worktree's .git is a
        // file, not a folder, and names this computer's checkout path.
        val SKIPPED_FILES = setOf("local.properties", ".jqwik-database", ".git")

        // A PNG inside a README screenshot is a baseline's bytes (ReadmeScreenshotsTest), skipped like the PNG itself:
        // its base64 text can spell a short account name by chance.
        val EMBEDDED_PNG = Regex("data:image/png;base64,[A-Za-z0-9+/=]+")
        val BINARY = setOf("png", "jpg", "webp", "jar", "apk", "p12", "jks", "keystore", "gpg")
    }
}
