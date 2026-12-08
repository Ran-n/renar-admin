/*
+ Authors: 	Ran# <ran.hash@proton.me>
+ Created: 	2026/12/01 11:18:03.071943
+ Revised: 	2026/12/08 19:25:09.646355
*/

/*
 * A stand-in for renar-backend's admin panel, on the emulator: the three
 * phone routes (pair, challenge, session) as routers/admin/devices.py
 * answers them, with the signature checked the backend's way (P-256 ECDSA
 * over SignedMessage, the request's Host header included), panel pages that
 * need the session cookie and send everyone else to the login page. The
 * backend's own test suite isn't run here; this server follows the same
 * contract (model/session/PanelContract.kt).
 */
package com.breren.renar.admin.app

import com.breren.renar.admin.model.session.PanelContract
import com.breren.renar.admin.model.session.SignedMessage
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.json.JSONObject
import java.security.KeyFactory
import java.security.PublicKey
import java.security.Signature
import java.security.spec.X509EncodedKeySpec
import java.util.Base64
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicInteger

/** The fake panel. */
class FakePanel(
    val server: MockWebServer = MockWebServer(),
) {
    val pairingCode = "pair-" + UUID.randomUUID()
    val sessionsOpened = AtomicInteger()

    /** Every panel page served with a valid session: (path, cookie). */
    val pagesServed = CopyOnWriteArrayList<Pair<String, String>>()

    /** Every secret this server handed out or received, for the logcat check. */
    val secrets = CopyOnWriteArrayList<String>()

    @Volatile var phoneRemoved = false

    private val devices = ConcurrentHashMap<Int, PublicKey>()
    private val challenges = ConcurrentHashMap<String, Int>()
    private val sessions = ConcurrentHashMap.newKeySet<String>()
    private val nextDevice = AtomicInteger(DEVICE_ID)

    init {
        secrets += pairingCode
        server.dispatcher =
            object : Dispatcher() {
                override fun dispatch(request: RecordedRequest): MockResponse = answer(request)
            }
    }

    /** Starts the server; call it off the main thread (finding its address is network work). */
    fun start(): FakePanel =
        apply {
            server.start()
            base = server.url(ADMIN_PATH).toString().trimEnd('/')
        }

    fun stop() = server.shutdown()

    /** The panel's address, as the QR code on its Phones page carries it. */
    lateinit var base: String
        private set

    /** The pairing QR code's text. */
    fun invite(code: String = pairingCode): String = """{"v":1,"server":"$base","code":"$code"}"""

    fun page(name: String): String = "$base/$name"

    /** Ends every session, as the backend does after 8 hours. */
    fun expireSessions() = sessions.clear()

    private fun answer(request: RecordedRequest): MockResponse {
        val path = request.requestUrl?.encodedPath.orEmpty()
        val route = path.removePrefix(ADMIN_PATH)
        return when {
            request.method == "POST" && route == PanelContract.PAIR_PATH -> pair(request)
            request.method == "POST" && route == PanelContract.CHALLENGE_PATH -> challenge(request)
            request.method == "POST" && route == PanelContract.SESSION_PATH -> session(request)
            route == PanelContract.LOGIN_PATH -> html("Sign in", "<p>Sign in to the panel.</p>")
            path.startsWith(ADMIN_PATH) -> panelPage(request, path)
            else -> MockResponse().setResponseCode(HTTP_NOT_FOUND)
        }
    }

    private fun pair(request: RecordedRequest): MockResponse {
        val body = JSONObject(request.body.readUtf8())
        if (body.getString("code") != pairingCode) return refused()
        val der = Base64.getUrlDecoder().decode(body.getString("public_key"))
        secrets += body.getString("public_key")
        val id = nextDevice.getAndIncrement()
        devices[id] = KeyFactory.getInstance("EC").generatePublic(X509EncodedKeySpec(der))
        return json("""{"device_id":$id}""")
    }

    private fun challenge(request: RecordedRequest): MockResponse {
        val id = JSONObject(request.body.readUtf8()).getInt("device_id")
        if (phoneRemoved || !devices.containsKey(id)) return refused()
        val challenge = "challenge-" + UUID.randomUUID()
        challenges[challenge] = id
        secrets += challenge
        return json("""{"challenge":"$challenge"}""")
    }

    private fun session(request: RecordedRequest): MockResponse {
        val body = JSONObject(request.body.readUtf8())
        val id = body.getInt("device_id")
        val challenge = body.getString("challenge")
        val key = devices[id]
        val signature = Base64.getUrlDecoder().decode(body.getString("signature"))
        secrets += body.getString("signature")
        val message = SignedMessage.bytes(request.getHeader("Host").orEmpty(), id, challenge)
        val valid =
            !phoneRemoved && key != null && challenges.remove(challenge) == id &&
                Signature.getInstance("SHA256withECDSA").run {
                    initVerify(key)
                    update(message)
                    verify(signature)
                }
        if (!valid) return refused()
        val sessionId = SESSION_PREFIX + UUID.randomUUID()
        sessions += sessionId
        secrets += sessionId
        sessionsOpened.incrementAndGet()
        return json("{}").addHeader(
            "Set-Cookie",
            "${PanelContract.SESSION_COOKIE}=$sessionId; Path=$ADMIN_PATH; HttpOnly; SameSite=Strict",
        )
    }

    private fun panelPage(
        request: RecordedRequest,
        path: String,
    ): MockResponse {
        val token = sessionCookie(request)?.takeIf { it in sessions }
        if (token == null) {
            return MockResponse()
                .setResponseCode(HTTP_SEE_OTHER)
                .addHeader("Location", "$ADMIN_PATH${PanelContract.LOGIN_PATH}?next=$path")
        }
        pagesServed += path to token
        val links =
            """
            <a id="users" href="$ADMIN_PATH/users">Users</a>
            <a id="settings" href="$ADMIN_PATH/settings">Settings</a>
            <a id="outside" href="https://example.org/elsewhere">Elsewhere</a>
            <form id="post-outside" method="post" action="https://example.org/elsewhere"></form>
            """.trimIndent()
        return html("Panel $path", links)
    }

    private fun refused() = MockResponse().setResponseCode(HTTP_UNAUTHORIZED)

    private fun sessionCookie(request: RecordedRequest): String? =
        request
            .getHeader("Cookie")
            ?.split(';')
            ?.map(String::trim)
            ?.firstOrNull { it.startsWith(PanelContract.SESSION_COOKIE + "=") }
            ?.substringAfter('=')

    private fun json(body: String) = MockResponse().setBody(body).addHeader("Content-Type", "application/json")

    private fun html(
        title: String,
        body: String,
    ) = MockResponse()
        .setBody("<!doctype html><html><head><title>$title</title></head><body><h1>$title</h1>$body</body></html>")
        .addHeader("Content-Type", "text/html; charset=utf-8")

    companion object {
        const val ADMIN_PATH = "/admin-test"
        private const val DEVICE_ID = 7
        private const val SESSION_PREFIX = "session-"
        private const val HTTP_SEE_OTHER = 303
        private const val HTTP_UNAUTHORIZED = 401
        private const val HTTP_NOT_FOUND = 404
    }
}
