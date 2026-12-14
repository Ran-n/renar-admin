/*
+ Authors: 	Ran# <ran.hash@proton.me>
+ Created: 	2026/12/08 19:45:48.029650
+ Revised: 	2026/12/14 19:43:53.045562
*/

/*
 * The panel's phone routes over a real HTTP server: each status becomes the
 * model's failure, the Cloudflare headers go with every call, the session
 * cookie is read from Set-Cookie, a redirect is never followed, and a server
 * that is gone is a network failure sorted by whether the phone is online.
 */
package com.breren.renar.admin.platform.network

import com.breren.renar.admin.model.pairing.TransportPolicy
import com.breren.renar.admin.model.servers.CloudflareToken
import com.breren.renar.admin.model.servers.PairedServer
import com.breren.renar.admin.model.servers.ServerAddress
import com.breren.renar.admin.model.session.ApiException
import com.breren.renar.admin.model.session.ApiFailure
import com.breren.renar.admin.model.session.NetworkFailure
import com.breren.renar.admin.model.session.PanelContract
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test

class OkHttpPanelApiTest {
    private val server = MockWebServer()
    private var online = true
    private val token = CloudflareToken("id.access", "secret")
    private lateinit var address: ServerAddress

    private val api =
        OkHttpPanelApi(
            HttpClients.calls("renar-admin-test", TransportPolicy.HTTP_ALLOWED),
            HttpFailures { online },
            quietLog,
        )

    @Before
    fun start() {
        server.start()
        address = requireNotNull(ServerAddress.parse(server.url(ADMIN_PATH).toString()))
    }

    @After
    fun stop() = server.shutdown()

    private fun paired(cloudflare: CloudflareToken? = null) = PairedServer("s1", address, DEVICE, "key", cloudflare)

    private fun answer(
        status: Int,
        body: String = "",
    ) = server.enqueue(MockResponse().setResponseCode(status).setBody(body))

    private fun failureOf(call: suspend () -> Unit): ApiFailure {
        try {
            runBlocking { call() }
        } catch (error: ApiException) {
            return error.failure
        }
        fail("the call succeeded")
        error("unreachable")
    }

    @Test
    fun `pairing reads the device id and posts to the pair route with the cloudflare headers`() {
        answer(OK, """{"device_id": 42}""")

        assertEquals(42, runBlocking { api.pair(address, token, "{}") })

        val request = server.takeRequest()
        assertEquals("POST", request.method)
        assertEquals(ADMIN_PATH + PanelContract.PAIR_PATH, request.path)
        token.headers().forEach { (name, value) -> assertEquals(value, request.getHeader(name)) }
    }

    @Test
    fun `no cloudflare token sends no cloudflare headers`() {
        answer(OK, """{"challenge": "abc"}""")

        assertEquals("abc", runBlocking { api.challenge(paired()) })

        val request = server.takeRequest()
        token.headers().keys.forEach { assertNull(request.getHeader(it)) }
    }

    @Test
    fun `401 is a refusal`() {
        answer(UNAUTHORIZED, """{"detail": "Refused"}""")
        assertEquals(ApiFailure.Refused, failureOf { api.challenge(paired()) })
    }

    @Test
    fun `422 is a bug in this app`() {
        answer(UNPROCESSABLE)
        assertEquals(ApiFailure.AppBug(UNPROCESSABLE), failureOf { api.challenge(paired()) })
    }

    @Test
    fun `any other status is an unexpected answer`() {
        answer(SERVER_ERROR)
        assertEquals(ApiFailure.UnexpectedAnswer(SERVER_ERROR), failureOf { api.challenge(paired()) })
    }

    @Test
    fun `a redirect is not followed`() {
        server.enqueue(MockResponse().setResponseCode(FOUND).addHeader("Location", "$ADMIN_PATH/elsewhere"))
        assertEquals(ApiFailure.UnexpectedAnswer(FOUND), failureOf { api.challenge(paired()) })
        assertEquals(1, server.requestCount)
    }

    @Test
    fun `200 with an answer that isn't the expected json is unexpected`() {
        answer(OK, "<html>not json</html>")
        assertEquals(ApiFailure.UnexpectedAnswer(OK), failureOf { api.pair(address, null, "{}") })
    }

    @Test
    fun `an answer far bigger than a phone route's is unexpected, not read whole`() {
        answer(OK, """{"device_id": 42, "padding": """" + "x".repeat(70_000) + """"}""")
        assertEquals(ApiFailure.UnexpectedAnswer(OK), failureOf { api.pair(address, null, "{}") })
    }

    @Test
    fun `the session cookie comes from set-cookie`() {
        val header = PanelContract.SESSION_COOKIE + "=v; Path=/; HttpOnly; Secure"
        server.enqueue(
            MockResponse().setResponseCode(OK).addHeader("Set-Cookie", "other=1").addHeader("Set-Cookie", header),
        )

        assertEquals(header, runBlocking { api.openSession(paired(), "{}") }.setCookieHeader)
    }

    @Test
    fun `a session answer without the cookie is unexpected`() {
        answer(OK)
        assertEquals(ApiFailure.UnexpectedAnswer(OK), failureOf { api.openSession(paired(), "{}") })
    }

    @Test
    fun `a server that is gone is unreachable when online and no network when offline`() {
        server.shutdown()
        assertEquals(ApiFailure.Network(NetworkFailure.UNREACHABLE), failureOf { api.challenge(paired()) })
        online = false
        assertEquals(ApiFailure.Network(NetworkFailure.NO_NETWORK), failureOf { api.challenge(paired()) })
    }

    private companion object {
        const val ADMIN_PATH = "/admin-path"
        const val DEVICE = 7
        const val OK = 200
        const val FOUND = 302
        const val UNAUTHORIZED = 401
        const val UNPROCESSABLE = 422
        const val SERVER_ERROR = 500
    }
}
