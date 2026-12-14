/*
+ Authors: 	Ran# <ran.hash@proton.me>
+ Created: 	2026/12/01 11:18:08.645670
+ Revised: 	2026/12/14 19:43:43.101826
*/

/*
 * The panel's three phone routes over HTTP (OkHttp): pair, challenge and
 * session (renar-backend routers/admin/devices.py). The JSON is the model's
 * (PanelContract); this file sends it, adds the Cloudflare Access headers
 * (only ever to the paired server, the only host these calls go to) and
 * sorts the answers: 200 read, 401 refused, 422 the app's bug, anything
 * else unexpected. Redirects are not followed: the routes never redirect.
 */
package com.breren.renar.admin.platform.network

import com.breren.renar.admin.model.logging.Logger
import com.breren.renar.admin.model.servers.CloudflareToken
import com.breren.renar.admin.model.servers.PairedServer
import com.breren.renar.admin.model.servers.ServerAddress
import com.breren.renar.admin.model.session.ApiException
import com.breren.renar.admin.model.session.ApiFailure
import com.breren.renar.admin.model.session.PanelApi
import com.breren.renar.admin.model.session.PanelContract
import com.breren.renar.admin.model.session.SessionCookie
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import java.io.IOException

/** [PanelApi] over OkHttp. */
class OkHttpPanelApi(
    private val client: OkHttpClient,
    private val failures: HttpFailures,
    private val log: Logger,
) : PanelApi {
    override suspend fun pair(
        server: ServerAddress,
        cloudflare: CloudflareToken?,
        body: String,
    ): Int = post(Endpoint(server, cloudflare, PanelContract.PAIR_PATH), body) { readJson(it, PanelContract::deviceId) }

    override suspend fun challenge(server: PairedServer): String {
        val endpoint = Endpoint(server.address, server.cloudflare, PanelContract.CHALLENGE_PATH)
        return post(endpoint, PanelContract.challengeBody(server.deviceId)) { readJson(it, PanelContract::challenge) }
    }

    override suspend fun openSession(
        server: PairedServer,
        body: String,
    ): SessionCookie =
        post(Endpoint(server.address, server.cloudflare, PanelContract.SESSION_PATH), body) { response ->
            val prefix = PanelContract.SESSION_COOKIE + "="
            val cookie = response.headers("Set-Cookie").firstOrNull { it.startsWith(prefix) }
            cookie?.let(::SessionCookie) ?: unexpected(response.code, "no session cookie")
        }

    /** A phone route of one server. */
    private class Endpoint(
        val server: ServerAddress,
        val cloudflare: CloudflareToken?,
        val path: String,
    )

    private suspend fun <T> post(
        endpoint: Endpoint,
        body: String,
        read: (Response) -> T,
    ): T =
        withContext(Dispatchers.IO) {
            val request =
                Request
                    .Builder()
                    .url(endpoint.server.endpoint(endpoint.path))
                    .post(body.toRequestBody(JSON))
                    .apply { endpoint.cloudflare?.headers()?.forEach { (name, value) -> header(name, value) } }
                    .build()
            try {
                client.newCall(request).execute().use { response -> answer(response, endpoint.path, read) }
            } catch (error: IOException) {
                val failure = failures.panelFailure(error)
                log.warn(
                    "panel_unreachable",
                    "path" to endpoint.path,
                    "failure" to failure,
                    "error" to error::class.simpleName,
                )
                throw ApiException(ApiFailure.Network(failure), error)
            }
        }

    private fun <T> answer(
        response: Response,
        path: String,
        read: (Response) -> T,
    ): T {
        log.debug("panel_answered", "path" to path, "status" to response.code)
        return when (response.code) {
            HTTP_OK -> read(response)
            HTTP_UNAUTHORIZED -> throw ApiException(ApiFailure.Refused)
            HTTP_UNPROCESSABLE -> {
                log.error("panel_refused_request_shape", null, "path" to path)
                throw ApiException(ApiFailure.AppBug(response.code))
            }
            else -> unexpected(response.code, "status")
        }
    }

    private fun <T> readJson(
        response: Response,
        parse: (String) -> T,
    ): T =
        try {
            // The phone routes answer a few dozen bytes: a bigger answer isn't theirs, and isn't read whole.
            val answer = response.peekBody(MAX_ANSWER_BYTES + 1)
            if (answer.contentLength() > MAX_ANSWER_BYTES) unexpected(response.code, "answer too large")
            parse(answer.string())
        } catch (error: PanelContract.UnreadableAnswer) {
            log.warn("panel_answer_unreadable", "status" to response.code)
            throw ApiException(ApiFailure.UnexpectedAnswer(response.code), error)
        }

    private fun unexpected(
        status: Int,
        what: String,
    ): Nothing {
        log.warn("panel_answer_unexpected", "status" to status, "what" to what)
        throw ApiException(ApiFailure.UnexpectedAnswer(status))
    }

    private companion object {
        val JSON = "application/json".toMediaType()
        const val HTTP_OK = 200
        const val HTTP_UNAUTHORIZED = 401
        const val HTTP_UNPROCESSABLE = 422
        const val MAX_ANSWER_BYTES = 64L * 1024
    }
}
