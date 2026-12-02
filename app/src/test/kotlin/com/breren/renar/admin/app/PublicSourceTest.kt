/*
+ Authors: 	Ran# <ran.hash@proton.me>
+ Created: 	2026/12/01 11:18:03.815749
+ Revised: 	2026/12/01 11:18:03.815749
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
    private val userName = System.getProperty("user.name").orEmpty()

    @Test
    fun theRepositoryNamesNoServerAndHoldsNoSecret() {
        val findings =
            repositoryFiles().flatMap { file ->
                val text = file.readText()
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

        // Build output, tool caches and the git folder; none of it is published.
        val SKIPPED_FOLDERS = setOf("build", ".gradle", ".git", ".idea", ".kotlin", "dist", ".jqwik-database")

        // local.properties is ignored by git (it holds this computer's SDK path).
        val SKIPPED_FILES = setOf("local.properties", ".jqwik-database")
        val BINARY = setOf("png", "jpg", "webp", "jar", "apk", "p12", "jks", "keystore", "gpg")
    }
}

/** What may not appear in the repository's text. */
object SourceRules {
    private val url = Regex("""(?i)\b[a-z][a-z0-9+.-]*://([a-z0-9.-]+)""")
    private val email = Regex("""(?i)\b[a-z0-9._%+-]+@([a-z0-9.-]+\.[a-z]{2,})\b""")
    private val quotedHost = Regex("""(?i)["'`]([a-z0-9-]+(?:\.[a-z0-9-]+)+)["'`:/]""")
    private val ip = Regex("""(?<![\w.])(\d{1,3}(?:\.\d{1,3}){3})(?![\w.])""")

    /** Hosts (and their subdomains) that may be named: forges, documentation, reserved examples. */
    private val allowedHosts =
        setOf(
            "github.com",
            "githubusercontent.com",
            "github.io",
            "gitlab.com",
            "codeberg.org",
            "example.com",
            "example.org",
            "example.net",
            "android.com",
            "gradle.org",
            "shields.io",
            "adoptium.net",
            "keepachangelog.com",
            "semver.org",
            "conventionalcommits.org",
            "apache.org",
            "w3.org",
            "ghcr.io",
        )

    /** Named exactly, never a subdomain: the company site and the author's mail domain. */
    private val exactHosts = setOf("breren.com", "proton.me")

    // RFC 2606 / 6761: names that never reach a real server.
    private val reservedTlds = setOf("example", "test", "invalid", "localhost")

    // 1.2.3.4 is a malformed version in VersionTest, not an address.
    private val allowedIps = setOf("127.0.0.1", "10.0.2.2", "0.0.0.0", "1.2.3.4")

    private val tlds =
        setOf("com", "org", "net", "io", "dev", "me", "es", "eu", "gal", "cloud", "xyz", "co", "uk", "de", "info")

    fun findings(text: String): List<String> = hostFindings(text) + ipFindings(text) + TokenRules.findings(text)

    private fun hostFindings(text: String): List<String> {
        val hosts =
            url.findAll(text).map { it.groupValues[1] } +
                email.findAll(text).map { it.groupValues[1] } +
                quotedHost.findAll(text).map { it.groupValues[1] }.filter(::looksLikeHost)
        return hosts
            .map { it.lowercase().trimEnd('.') }
            .filter(::isDomain)
            .filterNot(::allowed)
            .distinct()
            .map { "host $it" }
            .toList()
    }

    private fun ipFindings(text: String): List<String> =
        ip
            .findAll(text)
            .map { it.groupValues[1] }
            .filter { it !in allowedIps && !isPrivate(it) }
            .distinct()
            .map { "IP address $it" }
            .toList()

    private fun allowed(host: String): Boolean =
        host in exactHosts ||
            allowedHosts.any { host == it || host.endsWith(".$it") } ||
            host.substringAfterLast('.') in reservedTlds ||
            ip.matches(host)

    /** A name with a dot and a top-level part of two letters or more (not `host`, `a.b` or a placeholder). */
    private fun isDomain(host: String): Boolean = '.' in host && host.substringAfterLast('.').length >= 2

    private fun looksLikeHost(candidate: String): Boolean =
        candidate.substringAfterLast('.').lowercase() in tlds && !candidate.first().isDigit()

    private fun isPrivate(address: String): Boolean {
        val (a, b) = address.split('.').map(String::toInt)
        return a == PRIVATE_A || (a == PRIVATE_B && b in PRIVATE_B_SECOND) || (a == PRIVATE_C && b == PRIVATE_C_SECOND)
    }

    private const val PRIVATE_A = 10
    private const val PRIVATE_B = 172
    private val PRIVATE_B_SECOND = 16..31
    private const val PRIVATE_C = 192
    private const val PRIVATE_C_SECOND = 168
}

/** What may not appear in the release APK. */
object ApkRules {
    private val breren = Regex("""(?i)\b(?:[a-z0-9-]+\.)+breren\.com\b""")
    private val renarUrl = Regex("""(?i)://([a-z0-9.-]*renar[a-z0-9.-]*)""")

    fun findings(text: String): List<String> {
        val hosts = breren.findAll(text).map { it.value } + renarUrl.findAll(text).map { it.groupValues[1] }
        return hosts.map { "host ${it.lowercase()}" }.distinct().toList() + TokenRules.findings(text)
    }
}

/** Secret shapes: Cloudflare Access service tokens, JWTs (the CF_Authorization cookie), private keys. */
object TokenRules {
    private val rules =
        mapOf(
            "a Cloudflare Access client id" to Regex("""\b[0-9a-f]{32}\.access\b"""),
            "a JWT" to Regex("""\beyJ[A-Za-z0-9_-]{8,}\.eyJ[A-Za-z0-9_-]{8,}\.[A-Za-z0-9_-]{8,}"""),
            "a private key" to Regex("""-----BEGIN [A-Z ]*PRIVATE KEY-----"""),
            "a minisign secret key" to Regex("""\bRWRTY0Iy[A-Za-z0-9+/=]{20,}"""),
        )

    fun findings(text: String): List<String> = rules.filter { (_, rule) -> rule.containsMatchIn(text) }.keys.toList()
}
