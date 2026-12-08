/*
+ Authors: 	Ran# <ran.hash@proton.me>
+ Created: 	2026/12/08 19:45:48.065516
+ Revised: 	2026/12/08 19:45:48.065516
*/

/*
 * The update source over a real HTTP server: answers are capped at their
 * limit, a status other than 200 is the server's answer, an address that
 * isn't a web address is a bad answer, and plain HTTP is refused when only
 * HTTPS is allowed.
 */
package com.breren.renar.admin.platform.network

import com.breren.renar.admin.model.pairing.TransportPolicy
import com.breren.renar.admin.model.update.Forge
import com.breren.renar.admin.model.update.ForgeFormat
import com.breren.renar.admin.model.update.NetworkReason
import com.breren.renar.admin.model.update.UpdateException
import com.breren.renar.admin.model.update.UpdateFailure
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.fail
import org.junit.Test

class ForgeUpdateSourceTest {
    private val server = MockWebServer()

    private fun source(transport: TransportPolicy = TransportPolicy.HTTP_ALLOWED): ForgeUpdateSource {
        val http =
            UpdateHttp(
                HttpClients.updateChecks("renar-admin-test", transport),
                HttpClients.downloads("renar-admin-test", transport),
                HttpFailures { true },
            )
        return ForgeUpdateSource(http, quietLog)
    }

    @After
    fun stop() = server.shutdown()

    private fun url(path: String = "/file") = server.url(path).toString()

    private fun body(text: String) = server.enqueue(MockResponse().setBody(text))

    private fun failureOf(call: suspend () -> Unit): UpdateFailure {
        try {
            runBlocking { call() }
        } catch (error: UpdateException) {
            return error.failure
        }
        fail("the call succeeded")
        error("unreachable")
    }

    @Test
    fun `a text up to its limit is read whole`() {
        body("x".repeat(LIMIT))
        assertEquals("x".repeat(LIMIT), runBlocking { source().text(url(), LIMIT) })
    }

    @Test
    fun `a text over its limit is too large`() {
        body("x".repeat(LIMIT + 1))
        assertEquals(UpdateFailure.Network(NetworkReason.TooLarge), failureOf { source().text(url(), LIMIT) })
    }

    @Test
    fun `a status other than 200 is the server's answer`() {
        server.enqueue(MockResponse().setResponseCode(NOT_FOUND))
        val failure = failureOf { source().text(url(), LIMIT) }
        assertEquals(UpdateFailure.Network(NetworkReason.ServerAnswered(NOT_FOUND)), failure)
    }

    @Test
    fun `an address that isn't a web address is a bad answer, asking nobody`() {
        assertEquals(UpdateFailure.BadAnswer("not a web address"), failureOf { source().text("ftp://x/y", LIMIT) })
        assertEquals(0, server.requestCount)
    }

    @Test
    fun `the latest release is asked for with the forge's accept header`() {
        body("{}")
        val forge = Forge("GitHub", url("/latest"), ForgeFormat.GITHUB)

        assertEquals("{}", runBlocking { source().latest(forge) })
        assertEquals(forge.accept, server.takeRequest().getHeader("Accept"))
    }

    @Test
    fun `a download streams the body with its length`() {
        val bytes = ByteArray(DOWNLOAD_SIZE) { it.toByte() }
        server.enqueue(MockResponse().setBody(okio.Buffer().write(bytes)))

        runBlocking { source().download(url()) }.use { download ->
            assertEquals(DOWNLOAD_SIZE.toLong(), download.declaredLength)
            assertArrayEquals(bytes, download.stream.readBytes())
        }
    }

    @Test
    fun `a refused download is the server's answer`() {
        server.enqueue(MockResponse().setResponseCode(NOT_FOUND))
        val failure = failureOf { source().download(url()).close() }
        assertEquals(UpdateFailure.Network(NetworkReason.ServerAnswered(NOT_FOUND)), failure)
    }

    @Test
    fun `plain http is refused when only https is allowed`() {
        val failure = failureOf { source(TransportPolicy.HTTPS_ONLY).text(url(), LIMIT) }
        assertEquals(UpdateFailure.Network(NetworkReason.NotHttps), failure)
        assertEquals(0, server.requestCount)
    }

    private companion object {
        const val LIMIT = 1024
        const val NOT_FOUND = 404
        const val DOWNLOAD_SIZE = 5000
    }
}
