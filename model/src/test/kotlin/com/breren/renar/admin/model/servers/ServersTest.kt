/*
+ Authors: 	Ran# <ran.hash@proton.me>
+ Created: 	2026/12/01 11:18:07.886444
+ Revised: 	2026/12/02 19:20:46.607774
*/

/*
 * Server addresses, kinds and the server list.
 */
package com.breren.renar.admin.model.servers

import com.breren.renar.admin.model.Samples
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource

class ServerAddressTest {
    @Test
    fun `parses an https panel address`() {
        val address = ServerAddress.parse("https://panel.example.org/admin-x1")

        assertEquals(ServerAddress("https", "panel.example.org", 443, "/admin-x1"), address)
        assertEquals("panel.example.org", address?.hostHeader)
        assertEquals("https://panel.example.org/admin-x1/", address?.home)
    }

    @Test
    fun `keeps a non-default port in the host header`() {
        val address = ServerAddress.parse("http://10.0.2.2:8000/admin-dev/")

        assertEquals("10.0.2.2:8000", address?.hostHeader)
        assertEquals("http://10.0.2.2:8000/admin-dev", address?.base)
        assertEquals("http://10.0.2.2:8000/admin-dev/devices/pair", address?.endpoint("/devices/pair"))
    }

    @Test
    fun `lowercases scheme and host`() {
        assertEquals("api.example.com", ServerAddress.parse("HTTPS://API.Example.com/a")?.host)
    }

    @ParameterizedTest
    @ValueSource(
        strings = [
            "", "not a url", "https://host", "https://host/", "ftp://host/admin", "https:///admin",
            "https://user:pw@host/admin", "https://host/admin?x=1", "https://host/admin#top", "/admin",
        ],
    )
    fun `refuses anything that isn't a plain panel url`(text: String) {
        assertNull(ServerAddress.parse(text))
    }
}

class ServerKindTest {
    @ParameterizedTest
    @ValueSource(
        strings = [
            "http://panel.example.org/a", "https://localhost/a", "https://10.0.2.2:8000/a", "https://192.0.2.20/a",
            "https://dev.panel.example.org/a", "https://api-dev.panel.example.org/a", "https://staging.example.com/a",
            "https://[::1]:8000/a",
        ],
    )
    fun `development servers are told apart`(url: String) {
        assertEquals(ServerKind.DEVELOPMENT, ServerKind.of(ServerAddress.parse(url)!!))
    }

    @ParameterizedTest
    @ValueSource(
        strings = ["https://panel.example.org/a", "https://devices.example.com/a", "https://panel.example.net/a"],
    )
    fun `everything else is production`(url: String) {
        assertEquals(ServerKind.PRODUCTION, ServerKind.of(ServerAddress.parse(url)!!))
    }
}

class ServerListTest {
    private val prod = Samples.server("prod")
    private val dev = Samples.server("dev", Samples.devAddress, cloudflare = null)

    @Test
    fun `a new pairing is added and selected`() {
        val list = ServerList().withPaired(prod).withPaired(dev)

        assertEquals(listOf(prod, dev), list.servers)
        assertEquals(dev, list.selected)
    }

    @Test
    fun `pairing the same address again replaces the old pairing`() {
        val again = prod.copy(id = "prod-2", deviceId = 9)
        val list = ServerList().withPaired(prod).withPaired(dev)

        assertEquals(listOf(prod), list.replacedBy(again))
        assertEquals(listOf(dev, again), list.withPaired(again).servers)
    }

    @Test
    fun `removing the selected server selects the first left`() {
        val list = ServerList().withPaired(prod).withPaired(dev).without("dev")

        assertEquals(prod, list.selected)
        assertTrue(list.without("prod").isEmpty)
        assertNull(list.without("prod").selected)
    }

    @Test
    fun `selecting an unknown server changes nothing`() {
        val list = ServerList().withPaired(prod)

        assertEquals(list, list.selecting("nope"))
        assertEquals(prod, list.withPaired(dev).selecting("prod").selected)
    }

    @Test
    fun `the cloudflare secret never shows in text`() {
        assertFalse(Samples.token.secretShown(prod.toString()))
        assertFalse(Samples.token.secretShown(ServerList().withPaired(prod).toString()))
    }

    private fun CloudflareToken.secretShown(text: String): Boolean = clientSecret in text
}
