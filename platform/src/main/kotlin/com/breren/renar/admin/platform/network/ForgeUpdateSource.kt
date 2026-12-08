/*
+ Authors: 	Ran# <ran.hash@proton.me>
+ Created: 	2026/12/01 11:18:08.537996
+ Revised: 	2026/12/08 16:35:47.791758
*/

/*
 * Where the app's updates come from: the public forges (GitHub and GitLab,
 * model/update/ReleaseOffer.kt). Requests carry only the URL, Accept and
 * `User-Agent: renar-admin/<version>`: no cookie, no Cloudflare header, no
 * identifier. Answers are capped: 1 MiB for the release JSON, 1 KiB for
 * `.b3` and `.minisig`. The files are trusted for their signature, not for
 * the host they come from.
 */
package com.breren.renar.admin.platform.network

import com.breren.renar.admin.model.logging.Logger
import com.breren.renar.admin.model.update.DownloadBody
import com.breren.renar.admin.model.update.Forge
import com.breren.renar.admin.model.update.NetworkReason
import com.breren.renar.admin.model.update.UpdateException
import com.breren.renar.admin.model.update.UpdateFailure
import com.breren.renar.admin.model.update.UpdateSource
import com.breren.renar.admin.model.update.Updater
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.IOException
import java.io.InputStream

/** The clients and failure sorting a [ForgeUpdateSource] uses. */
class UpdateHttp(
    val checks: OkHttpClient,
    val downloads: OkHttpClient,
    val failures: HttpFailures,
)

/** [UpdateSource] over the forges' public APIs. */
class ForgeUpdateSource(
    private val http: UpdateHttp,
    private val log: Logger,
) : UpdateSource {
    override suspend fun latest(forge: Forge): String =
        withContext(Dispatchers.IO) {
            execute(request(forge.latestUrl, forge.accept)) { response ->
                if (response.code == HTTP_OK) capped(response, Updater.ANSWER_LIMIT) else refused(response, forge.name)
            }
        }

    override suspend fun text(
        url: String,
        limit: Int,
    ): String =
        withContext(Dispatchers.IO) {
            execute(request(url, ACCEPT_ANY)) { response ->
                if (response.code == HTTP_OK) capped(response, limit) else refused(response, "file")
            }
        }

    override suspend fun download(url: String): DownloadBody =
        withContext(Dispatchers.IO) {
            val response =
                try {
                    http.downloads.newCall(request(url, ACCEPT_BINARY)).execute()
                } catch (error: IOException) {
                    throw networkFailure(error)
                }
            if (response.code != HTTP_OK) response.use { refused(it, "download") }
            val body = response.body ?: response.use { refused(it, "download") }
            DownloadBody(body.byteStream(), body.contentLength().takeIf { it >= 0 }) { response.close() }
        }

    private fun request(
        url: String,
        accept: String,
    ): Request {
        // The address comes from a release answer: a malformed one is a bad answer, never a crash.
        val address = url.toHttpUrlOrNull() ?: throw UpdateException(UpdateFailure.BadAnswer("not a web address"))
        return Request
            .Builder()
            .url(address)
            .header("Accept", accept)
            .build()
    }

    private fun <T> execute(
        request: Request,
        read: (Response) -> T,
    ): T =
        try {
            http.checks
                .newCall(request)
                .execute()
                .use(read)
        } catch (error: IOException) {
            throw networkFailure(error)
        }

    private fun capped(
        response: Response,
        limit: Int,
    ): String {
        val body = response.body ?: return ""
        val bytes = body.byteStream().use { readAtMost(it, limit + 1) }
        if (bytes.size > limit) throw UpdateException(UpdateFailure.Network(NetworkReason.TooLarge))
        return bytes.toString(Charsets.UTF_8)
    }

    /** Up to [count] bytes (InputStream.readNBytes needs Android 13). */
    private fun readAtMost(
        input: InputStream,
        count: Int,
    ): ByteArray {
        val buffer = ByteArray(count)
        var filled = 0
        while (filled < count) {
            val read = input.read(buffer, filled, count - filled)
            if (read < 0) break
            filled += read
        }
        return buffer.copyOf(filled)
    }

    private fun refused(
        response: Response,
        what: String,
    ): Nothing {
        log.warn("update_source_answered", "what" to what, "status" to response.code)
        throw UpdateException(UpdateFailure.Network(NetworkReason.ServerAnswered(response.code)))
    }

    private fun networkFailure(error: IOException): UpdateException {
        val reason = http.failures.updateReason(error)
        log.warn("update_request_failed", "reason" to reason)
        return UpdateException(UpdateFailure.Network(reason), error)
    }

    private companion object {
        const val HTTP_OK = 200
        const val ACCEPT_ANY = "*/*"
        const val ACCEPT_BINARY = "application/octet-stream"
    }
}
