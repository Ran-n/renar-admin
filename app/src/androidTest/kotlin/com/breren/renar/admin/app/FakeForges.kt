/*
+ Authors: 	Ran# <ran.hash@proton.me>
+ Created: 	2026/12/01 11:18:03.031043
+ Revised: 	2026/12/01 11:18:03.031043
*/

/*
 * GitHub and GitLab as the updater sees them, on the emulator: each one's
 * latest-release answer in its own format (GitLab's permalink answering 303
 * to the numbered release, as the real one does) and the release files.
 * The test app asks these instead of the real forges (TestAdminApplication),
 * on a fixed local port, so no test reaches the internet.
 */
package com.breren.renar.admin.app

import com.breren.renar.admin.model.update.Forge
import com.breren.renar.admin.model.update.ForgeFormat
import com.breren.renar.admin.model.update.ReleaseTarget
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import okio.Buffer
import java.net.InetAddress

/** What the fake forges publish as the newest release. */
class Offer(
    val version: String,
    val apk: ByteArray,
    val b3: String,
    val minisig: String,
)

/** Both fake forges on one server; [offer] null means neither has a release (404, as GitHub answers). */
class FakeForges {
    private val server = MockWebServer()

    @Volatile var offer: Offer? = null

    init {
        server.dispatcher =
            object : Dispatcher() {
                override fun dispatch(request: RecordedRequest): MockResponse = answer(request.path.orEmpty())
            }
    }

    fun start() = server.start(InetAddress.getByName(HOST), PORT)

    fun stop() = server.shutdown()

    private fun answer(path: String): MockResponse {
        val current = offer ?: return MockResponse().setResponseCode(HTTP_NOT_FOUND)
        val asset = ReleaseTarget.assetName(current.version)
        return when (path) {
            GITHUB_PATH -> json(github(current.version, asset))
            GITLAB_PATH -> MockResponse().setResponseCode(HTTP_SEE_OTHER).addHeader("Location", "/gitlab/release")
            "/gitlab/release" -> json(gitlab(current.version, asset))
            "/files/$asset" -> bytes(current.apk)
            "/files/$asset.b3" -> bytes(current.b3.toByteArray())
            "/files/$asset.minisig" -> bytes(current.minisig.toByteArray())
            else -> MockResponse().setResponseCode(HTTP_NOT_FOUND)
        }
    }

    private fun files(asset: String) = listOf(asset, "$asset.b3", "$asset.minisig").map { it to "$BASE/files/$it" }

    private fun github(
        version: String,
        asset: String,
    ): String {
        val assets = files(asset).joinToString(",") { (n, u) -> """{"name":"$n","browser_download_url":"$u"}""" }
        return """{"tag_name":"v$version","html_url":"$BASE/github/v$version","assets":[$assets]}"""
    }

    private fun gitlab(
        version: String,
        asset: String,
    ): String {
        val links = files(asset).joinToString(",") { (n, u) -> """{"name":"$n","direct_asset_url":"$u"}""" }
        return """{"tag_name":"v$version","_links":{"self":"$BASE/gitlab/v$version"},"assets":{"links":[$links]}}"""
    }

    private fun json(body: String) = MockResponse().setBody(body).addHeader("Content-Type", "application/json")

    private fun bytes(body: ByteArray) =
        MockResponse().setBody(Buffer().write(body)).addHeader("Content-Type", "application/octet-stream")

    companion object {
        private const val HOST = "127.0.0.1"
        private const val PORT = 47613
        private const val BASE = "http://$HOST:$PORT"
        private const val GITHUB_PATH = "/github/latest"
        private const val GITLAB_PATH = "/gitlab/permalink/latest"
        private const val HTTP_SEE_OTHER = 303
        private const val HTTP_NOT_FOUND = 404

        /** The forges the test app asks. */
        val FORGES =
            listOf(
                Forge("GitHub", BASE + GITHUB_PATH, ForgeFormat.GITHUB),
                Forge("GitLab", BASE + GITLAB_PATH, ForgeFormat.GITLAB),
            )
    }
}
