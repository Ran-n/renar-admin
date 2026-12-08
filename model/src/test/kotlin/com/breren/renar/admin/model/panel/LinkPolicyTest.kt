/*
+ Authors: 	Ran# <ran.hash@proton.me>
+ Created: 	2026/12/01 11:18:07.860199
+ Revised: 	2026/12/08 19:25:09.737299
*/

/*
 * Which links stay inside the app, which go to the browser, and where the
 * Cloudflare headers may go.
 */
package com.breren.renar.admin.model.panel

import com.breren.renar.admin.model.Samples
import com.breren.renar.admin.model.servers.CloudflareToken
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource

class LinkPolicyTest {
    private val policy = LinkPolicy(Samples.server())
    private val devPolicy = LinkPolicy(Samples.server("dev", Samples.devAddress, cloudflare = null))

    @ParameterizedTest
    @ValueSource(
        strings = [
            "https://panel.example.org/admin-path",
            "https://panel.example.org/admin-path/",
            "https://panel.example.org/admin-path/users?page=2",
            "https://PANEL.example.org:443/admin-path/devices#top",
            "https://panel.example.org/admin-path/./users",
            "https://panel.example.org/admin-path/users/../devices",
        ],
    )
    fun `pages of the paired panel stay inside`(url: String) {
        assertEquals(LinkTarget.INSIDE, policy.target(url))
    }

    @ParameterizedTest
    @ValueSource(
        strings = [
            "https://panel.example.org/admin-pathX/",
            "https://panel.example.org/other",
            "https://panel.example.org/",
            "http://panel.example.org/admin-path/",
            "https://panel.example.org:8443/admin-path/",
            "https://evil.example.com/admin-path/",
            "https://panel.example.org.evil.example/admin-path/",
            "mailto:someone@example.com",
            "https://panel.example.org/admin-path/../other",
            "https://panel.example.org/admin-path/%2e%2e/other",
            "https://panel.example.org/admin-path/%2E%2E/other",
            "https://panel.example.org/../admin-path/",
        ],
    )
    fun `everything else opens in the browser`(url: String) {
        assertEquals(LinkTarget.OUTSIDE, policy.target(url))
    }

    @ParameterizedTest
    @ValueSource(
        strings = ["javascript:alert(1)", "file:///sdcard/x", "content://x/y", "intent://x#Intent;end", "not a url"],
    )
    fun `dangerous or unreadable links open nowhere`(url: String) {
        assertEquals(LinkTarget.BLOCKED, policy.target(url))
    }

    @ParameterizedTest
    @ValueSource(
        strings = [
            "https://panel.example.org/admin-path/login",
            "https://panel.example.org/admin-path/login/",
            "https://panel.example.org/admin-path/login?next=/admin-path/users",
            "https://panel.example.org/admin-path/users/../login",
        ],
    )
    fun `the login page means the session ended`(url: String) {
        assertEquals(LinkTarget.LOGIN, policy.target(url))
    }

    @Test
    fun `a dev server on a port keeps its own rules`() {
        assertEquals(LinkTarget.INSIDE, devPolicy.target("http://10.0.2.2:8000/admin-dev/stats"))
        assertEquals(LinkTarget.OUTSIDE, devPolicy.target("http://10.0.2.2/admin-dev/stats"))
        assertEquals(LinkTarget.LOGIN, devPolicy.target("http://10.0.2.2:8000/admin-dev/login"))
    }

    @Test
    fun `cloudflare headers go only to the paired host`() {
        val headers = policy.cloudflareHeadersFor("https://panel.example.org/admin-path/x")

        assertEquals(
            mapOf(
                CloudflareToken.CLIENT_ID_HEADER to Samples.token.clientId,
                CloudflareToken.CLIENT_SECRET_HEADER to Samples.token.clientSecret,
            ),
            headers,
        )
        assertTrue(policy.cloudflareHeadersFor("https://cdn.example.com/admin-path/x").isEmpty())
        assertTrue(policy.cloudflareHeadersFor("http://panel.example.org/admin-path/x").isEmpty())
        assertTrue(devPolicy.cloudflareHeadersFor("http://10.0.2.2:8000/admin-dev/").isEmpty())
    }
}
