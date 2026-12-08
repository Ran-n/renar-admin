/*
+ Authors: 	Ran# <ran.hash@proton.me>
+ Created: 	2026/12/02 20:07:12.154406
+ Revised: 	2026/12/08 17:43:14.295981
*/

/*
 * The rules PublicSourceTest applies: what may not appear in the repository's
 * text (server names, public IP addresses, secrets) and in the release APK.
 */
package com.breren.renar.admin.app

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
            "simpleicons.org",
            "developers.cloudflare.com",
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

    // RFC 5737: ranges kept for documentation and examples, never a real host.
    private val documentationRanges = listOf("192.0.2.", "198.51.100.", "203.0.113.")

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
            .filter { it !in allowedIps && !isPrivate(it) && !isDocumentation(it) }
            .distinct()
            .map { "IP address $it" }
            .toList()

    private fun isDocumentation(ip: String): Boolean = documentationRanges.any { ip.startsWith(it) }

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
