/*
+ Authors: 	Ran# <ran.hash@proton.me>
+ Created: 	2026/12/01 11:18:07.940668
+ Revised: 	2026/12/08 23:38:38.977850
*/

/*
 * The two forges for updater tests: canned GitHub and GitLab answers, files
 * per URL, a declared length that may differ from the body, request counts,
 * and a recording installer.
 */
package com.breren.renar.admin.model.update

import com.breren.renar.admin.model.update.signature.B3Line
import com.breren.renar.admin.model.update.signature.TestSigner
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import java.io.ByteArrayInputStream
import java.io.File
import java.io.IOException
import java.io.InputStream

class FakeReleaseServer(
    private val signer: TestSigner,
) : UpdateSource {
    val requests = mutableListOf<String>()
    val answers = mutableMapOf<String, String>()
    val failures = mutableMapOf<String, UpdateFailure>()
    val texts = mutableMapOf<String, String>()
    var apk: ByteArray = ByteArray(0)
    var declaredLength: Long? = null
    var breakAfter: Int? = null

    /** Publishes [bytes] as [version] on [forges], signed by the test key unless [signature] is given. */
    fun publish(
        version: String,
        bytes: ByteArray,
        signature: String? = null,
        forges: List<Forge> = FORGES,
    ) {
        val name = ReleaseTarget.assetName(version)
        apk = bytes
        declaredLength = bytes.size.toLong()
        forges.forEach { forge ->
            val files = "$FILES/${forge.name}/v$version/$name"
            answers[forge.name] = answer(forge, version, name, files)
            texts["$files.b3"] = B3Line.line(TestSigner.digests(bytes).blake3Hex, name)
            texts["$files.minisig"] = signature ?: signer.sign(bytes, version, name)
        }
    }

    override suspend fun latest(forge: Forge): String {
        requests += forge.name
        failures[forge.name]?.let { throw UpdateException(it) }
        return answers[forge.name] ?: throw UpdateException(UpdateFailure.Network(NetworkReason.ServerAnswered(404)))
    }

    override suspend fun text(
        url: String,
        limit: Int,
    ): String {
        requests += url
        return texts[url] ?: throw UpdateException(UpdateFailure.Network(NetworkReason.ServerAnswered(404)))
    }

    override suspend fun download(url: String): DownloadBody {
        requests += url
        val stream: InputStream = breakAfter?.let { BreakingStream(apk, it) } ?: ByteArrayInputStream(apk)
        return DownloadBody(stream, declaredLength) { closedBodies++ }
    }

    /** Bodies the download closed: every one it opened, on every path. */
    var closedBodies = 0
        private set

    fun apkRequests(): Int = requests.count { it.endsWith(".apk") }

    private class BreakingStream(
        bytes: ByteArray,
        private val limit: Int,
    ) : InputStream() {
        private val inner = ByteArrayInputStream(bytes)
        private var sent = 0

        override fun read(): Int {
            if (sent >= limit) throw IOException("connection reset")
            sent++
            return inner.read()
        }
    }

    companion object {
        const val FILES = "https://files.example.org"
        val FORGES = listOf(Forges.GITHUB, Forges.GITLAB)

        /** [forge]'s latest-release answer for [version] with its three files under [files]. */
        fun answer(
            forge: Forge,
            version: String,
            name: String,
            files: String,
        ): String {
            val assets = listOf(name, "$name.b3", "$name.minisig").map { it to files + it.removePrefix(name) }
            return if (forge.format == ForgeFormat.GITHUB) {
                val list = assets.joinToString(",") { (n, u) -> """{"name":"$n","browser_download_url":"$u"}""" }
                """{"tag_name":"v$version","html_url":"https://github.com/r/v$version","assets":[$list]}"""
            } else {
                val list = assets.joinToString(",") { (n, u) -> """{"name":"$n","direct_asset_url":"$u"}""" }
                val page = """"_links":{"self":"https://gitlab.com/r/v$version"}"""
                """{"tag_name":"v$version",$page,"assets":{"links":[$list]}}"""
            }
        }
    }
}

class RecordingInstaller : AppInstaller {
    val installed = mutableListOf<ByteArray>()
    var failure: InstallReason? = null

    /** Thrown as it is: a bug in an installer, not an UpdateException. */
    var crash: RuntimeException? = null

    /** When set, each install waits for it (Android's confirmation), so a test can act while it waits. */
    var gate: CompletableDeferred<Unit>? = null

    /** The person approved the install in Android's window: a quit leaves it alone. */
    var approved = false

    /** The waiting install was cancelled (a timeout); [quits] counts the app's quits. */
    var cancelled = false
        private set
    var quits = 0
        private set

    override suspend fun install(apk: File) {
        failure?.let { throw UpdateException(UpdateFailure.Install(it)) }
        crash?.let { throw it }
        try {
            gate?.await()
        } catch (error: CancellationException) {
            cancelled = true
            throw error
        }
        installed += apk.readBytes()
    }

    override fun quit() {
        quits++
        if (!approved) gate?.completeExceptionally(UpdateException(UpdateFailure.Cancelled))
    }
}
