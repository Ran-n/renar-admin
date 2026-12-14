/*
+ Authors: 	Ran# <ran.hash@proton.me>
+ Created: 	2026/12/01 11:18:07.449943
+ Revised: 	2026/12/14 20:30:40.707692
*/

/*
 * The update check and the proven install, in the order the in-app updater
 * rule sets: ask every forge for its latest release at the same time, take
 * the newest any of them offers (a tie goes to the earlier forge; a forge
 * that fails is ignored while another answers), decide whether to offer
 * it; to install, fetch the `.b3` and `.minisig`, check the signature's
 * statement for this version, file name and hash before one byte of the APK
 * is requested, then download and verify it (VerifiedDownload.kt) and hand
 * it to the system installer. The screen state around it is
 * UpdateController.kt.
 */
package com.breren.renar.admin.model.update

import com.breren.renar.admin.model.logging.Logger
import com.breren.renar.admin.model.update.signature.B3Line
import com.breren.renar.admin.model.update.signature.Minisign
import com.breren.renar.admin.model.update.signature.ReleaseKey
import com.breren.renar.admin.model.update.signature.SignatureException
import com.breren.renar.admin.model.update.signature.Statement
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import java.time.Instant

/** What a check found. */
sealed interface UpdateStatus {
    /** Built from source: never checks. */
    data object SourceBuild : UpdateStatus

    data object NotChecked : UpdateStatus

    data class UpToDate(
        val checkedAt: Instant,
    ) : UpdateStatus

    data class Available(
        val offer: ReleaseOffer,
        val checkedAt: Instant,
    ) : UpdateStatus

    /** A newer [version] is out, but without this app's APK, `.b3` or `.minisig`: nothing to offer yet. */
    data class NoBuild(
        val version: Version,
        val checkedAt: Instant,
    ) : UpdateStatus

    /** A newer version the person chose to skip. */
    data class Skipped(
        val version: Version,
        val checkedAt: Instant,
    ) : UpdateStatus

    data class Failed(
        val failure: UpdateFailure,
    ) : UpdateStatus
}

/** Whether an offered release is offered to this copy. */
object UpdateDecision {
    /**
     * [decided], unless a release newer than this copy and than any offer has no build yet: then
     * [UpdateStatus.NoBuild], so a release still being uploaded never reads as "up to date".
     */
    fun withoutBuild(
        decided: UpdateStatus,
        current: Version,
        unbuilt: Version?,
        offer: ReleaseOffer?,
    ): UpdateStatus {
        val newer = unbuilt?.takeIf { isWanted(it, current) && (offer == null || it > offer.version) }
        val checkedAt =
            when (decided) {
                is UpdateStatus.UpToDate -> decided.checkedAt
                is UpdateStatus.Skipped -> decided.checkedAt
                else -> null
            }
        return if (newer != null && checkedAt != null) UpdateStatus.NoBuild(newer, checkedAt) else decided
    }

    /** Newer than [current], and not a pre-release unless [current] is one. */
    fun isWanted(
        version: Version,
        current: Version,
    ): Boolean = version > current && (!version.isPreRelease || current.isPreRelease)

    /** Newer than [current], not a pre-release unless [current] is one, and not skipped. */
    fun decide(
        current: Version,
        offer: ReleaseOffer?,
        skipped: Version?,
        now: Instant,
    ): UpdateStatus {
        val candidate = offer?.takeIf { isWanted(it.version, current) }
        return when {
            candidate == null -> UpdateStatus.UpToDate(now)
            skipped != null && skipped >= candidate.version -> UpdateStatus.Skipped(candidate.version, now)
            else -> UpdateStatus.Available(candidate, now)
        }
    }
}

/** Which copy is running: its build, its version and the keys it trusts. */
class RunningCopy(
    val build: BuildKind,
    val version: Version,
    val keys: List<ReleaseKey>,
)

/** Checks for and installs updates. */
@Suppress("LongParameterList") // over 4 parameters: ports injected by the root
class Updater(
    private val copy: RunningCopy,
    private val forges: List<Forge>,
    private val source: UpdateSource,
    private val download: VerifiedDownload,
    private val installer: AppInstaller,
    private val log: Logger,
) {
    /** Asks every forge at once; a failure is a [UpdateStatus.Failed], never thrown. */
    suspend fun check(
        skipped: Version?,
        now: Instant,
    ): UpdateStatus {
        if (copy.build == BuildKind.Source) return UpdateStatus.SourceBuild
        val answers = coroutineScope { forges.map { forge -> async { ask(forge) } }.awaitAll() }
        val failures = answers.mapNotNull { it.failure }
        if (failures.size == answers.size) {
            log.warn("check_failed", "reasons" to failures)
            return UpdateStatus.Failed(UpdateFailure.AllSources(failures))
        }
        // Each forge's release is judged before the newest is taken: a pre-release this copy doesn't
        // want, on one forge, must not hide a stable release the other offers.
        val releases = answers.mapNotNull { it.release }.filter { UpdateDecision.isWanted(it.version, copy.version) }
        val newest = releases.mapNotNull { it.offer }.fold(null, ::newer)
        val unbuilt = releases.filter { it.offer == null }.maxOfOrNull { it.version }
        val decided = UpdateDecision.decide(copy.version, newest, skipped, now)
        return UpdateDecision.withoutBuild(decided, copy.version, unbuilt, newest).also {
            log.info("check_done", "status" to it::class.simpleName, "source" to newest?.source)
        }
    }

    /** One forge's answer: its release (whose offer is null when it has no complete build), or why it failed. */
    private class Answer(
        val release: ForgeRelease?,
        val failure: SourceFailure?,
    )

    // Every failure stays this forge's: one thrown out of async would cancel the other forge's answer too.
    private suspend fun ask(forge: Forge): Answer =
        runCatching {
            val body = withTimeout(CHECK_TIMEOUT_MILLIS) { source.latest(forge) }
            Answer(ReleaseOfferReader.release(forge, body), null)
        }.getOrElse { error -> Answer(null, SourceFailure(forge.name, failureOf(forge, error))) }

    private fun failureOf(
        forge: Forge,
        error: Throwable,
    ): UpdateFailure =
        when (error) {
            is TimeoutCancellationException -> UpdateFailure.Network(NetworkReason.TimedOut)
            is CancellationException -> throw error
            is UpdateException -> error.failure
            is OfferException -> {
                log.warn("answer_unreadable", "source" to forge.name, "detail" to error.message)
                UpdateFailure.BadAnswer(error.message.orEmpty())
            }
            else -> {
                log.error("source_failed_unexpectedly", error, "source" to forge.name)
                UpdateFailure.BadAnswer(error::class.simpleName.orEmpty())
            }
        }

    /** The newer of two offers; on a tie, the earlier forge's ([kept]). */
    private fun newer(
        kept: ReleaseOffer?,
        next: ReleaseOffer,
    ): ReleaseOffer = if (kept == null || next.version > kept.version) next else kept

    /**
     * Proves, downloads, verifies and installs [offer]; on any failure [UpdateException], and nothing installed.
     * [installing] is called once the download is proven, as Android's installer takes over.
     */
    suspend fun install(
        offer: ReleaseOffer,
        cancel: CancelFlag,
        installing: () -> Unit = {},
        progress: DownloadProgress,
    ) {
        val proof = prove(offer)
        // A Cancel tapped while the .b3 and .minisig were fetched never asks for the APK.
        stopIfCancelled(cancel)
        log.info("download_started", "version" to offer.version)
        val file = download.fetch({ source.download(offer.apkUrl) }, proof, cancel, progress)
        try {
            stopIfCancelled(cancel)
            installing()
            // Only Android's answer ends an install: one nobody confirms would leave Installing up for good.
            withTimeoutOrNull(CONFIRM_TIMEOUT_MILLIS) { installer.install(file) }
                ?: throw UpdateException(UpdateFailure.Install(InstallReason.NOT_CONFIRMED)).also {
                    log.warn("install_not_confirmed", "version" to offer.version)
                }
            log.info("installed", "version" to offer.version)
        } finally {
            if (file.exists() && !file.delete()) log.warn("download_not_deleted", "file" to file.name)
        }
    }

    private fun stopIfCancelled(cancel: CancelFlag) {
        if (cancel.isCancelled) throw UpdateException(UpdateFailure.Cancelled)
    }

    /** The app quit: see [AppInstaller.quit]. */
    fun quit(): QuitResult = installer.quit()

    /** The `.b3` and `.minisig`, checked for this version, asset name and hash before the APK is asked for. */
    private suspend fun prove(offer: ReleaseOffer): DownloadProof {
        val b3 = B3Line.hash(source.text(offer.checksumUrl, SMALL_FILE_LIMIT))
        if (b3 == null) {
            log.error("checksum_file_unreadable", null, "version" to offer.version)
            throw UpdateException(UpdateFailure.ChecksumMismatch)
        }
        val signature = signatureText(offer)
        return try {
            val (sig, key) =
                Minisign.checkStatement(
                    signature,
                    Statement(offer.version.toString(), offer.assetName, b3),
                    copy.keys,
                )
            DownloadProof(b3, sig, key)
        } catch (error: SignatureException) {
            log.error("signature_refused", error, "version" to offer.version)
            throw UpdateException(UpdateFailure.NotSigned, error)
        }
    }

    /** The `.minisig` text; a missing one (404) means the release isn't signed. */
    private suspend fun signatureText(offer: ReleaseOffer): String =
        try {
            source.text(offer.signatureUrl, SMALL_FILE_LIMIT)
        } catch (error: UpdateException) {
            val missing = error.failure == UpdateFailure.Network(NetworkReason.ServerAnswered(NOT_FOUND))
            if (missing) log.error("signature_missing", error, "version" to offer.version)
            throw if (missing) UpdateException(UpdateFailure.NotSigned, error) else error
        }

    companion object {
        /** `.b3` and `.minisig` files are capped at 1 KiB. */
        const val SMALL_FILE_LIMIT = 1024

        /** The latest-release answer is capped at 1 MiB. */
        const val ANSWER_LIMIT = 1024 * 1024

        /** How long Android's install confirmation may wait for the person before the install fails. */
        const val CONFIRM_TIMEOUT_MILLIS = 15 * 60 * 1000L

        /** A whole check of one forge. */
        const val CHECK_TIMEOUT_MILLIS = 30_000L

        private const val NOT_FOUND = 404
    }
}
