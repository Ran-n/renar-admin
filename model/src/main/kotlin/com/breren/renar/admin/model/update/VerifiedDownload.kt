/*
+ Authors: 	Ran# <ran.hash@proton.me>
+ Created: 	2026/12/01 11:18:07.478164
+ Revised: 	2026/12/14 20:30:41.402058
*/

/*
 * Receives an update's APK and proves it before anything installs it: the
 * bytes stream into a `renar-admin-update-*` file in the update folder,
 * hashed as they arrive (BLAKE3 and BLAKE2b-512), within the size and time
 * limits; then the BLAKE3 hash must equal the `.b3` and minisign's first
 * signature must hold for the bytes. Any failure deletes the file. The
 * signature statement was already checked before the download started
 * (Updater.kt); the HTTP part is :platform's (ForgeUpdateSource).
 */
package com.breren.renar.admin.model.update

import com.breren.renar.admin.model.logging.Logger
import com.breren.renar.admin.model.time.Clock
import com.breren.renar.admin.model.update.signature.FileHashes
import com.breren.renar.admin.model.update.signature.Minisig
import com.breren.renar.admin.model.update.signature.Minisign
import com.breren.renar.admin.model.update.signature.ReleaseKey
import com.breren.renar.admin.model.update.signature.SignatureException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.SocketTimeoutException
import java.time.Duration
import java.util.concurrent.atomic.AtomicBoolean

/** The download limits: size, and total time (a stalled read is the HTTP client's 60 s read timeout). */
data class DownloadLimits(
    val maxBytes: Long = MAX_DOWNLOAD_BYTES,
    val maxTime: Duration = MAX_DOWNLOAD_TIME,
) {
    companion object {
        /** 200 MiB. */
        const val MAX_DOWNLOAD_BYTES: Long = 200L * 1024 * 1024
        val MAX_DOWNLOAD_TIME: Duration = Duration.ofMinutes(30)
    }
}

/** What the received bytes must match: the `.b3` hash and the signature (already checked for its statement). */
class DownloadProof(
    val blake3Hex: String,
    val signature: Minisig,
    val key: ReleaseKey,
)

/** Set to stop a download between chunks. A fresh one per download. */
class CancelFlag {
    private val cancelled = AtomicBoolean(false)

    val isCancelled: Boolean
        get() = cancelled.get()

    fun cancel() = cancelled.set(true)
}

/** Download progress, reported once per whole percent (or per MiB when the size is unknown). */
fun interface DownloadProgress {
    fun report(
        received: Long,
        total: Long?,
    )
}

/** Streams, hashes and verifies one download into [folder], on [io] (reading blocks: never the screen's thread). */
@Suppress("LongParameterList") // over 4 parameters: injected; tests replace defaults
class VerifiedDownload(
    private val folder: File,
    private val clock: Clock,
    private val log: Logger,
    private val limits: DownloadLimits = DownloadLimits(),
    private val io: CoroutineDispatcher = Dispatchers.IO,
) {
    /** Opens the download with [open] and [receive]s it, both on [io]. */
    suspend fun fetch(
        open: suspend () -> DownloadBody,
        proof: DownloadProof,
        cancel: CancelFlag,
        progress: DownloadProgress,
    ): File = withContext(io) { receive(open(), proof, cancel, progress) }

    /** The verified file, or [UpdateException]; nothing is left behind on failure. */
    fun receive(
        body: DownloadBody,
        proof: DownloadProof,
        cancel: CancelFlag,
        progress: DownloadProgress,
    ): File {
        // Closed on every path, the early refusals included, so no connection is left open.
        body.use {
            val declared = it.declaredLength
            if (declared != null && declared > limits.maxBytes) fail(NetworkReason.TooLarge)
            val file = newFile()
            var verified = false
            try {
                val hashes = stream(it, file, cancel, progress)
                verify(hashes, proof)
                stopIfCancelled(cancel)
                log.info("download_verified", "bytes" to file.length())
                verified = true
                return file
            } catch (error: IOException) {
                throw notSaved(error)
            } finally {
                // Every failure, the unexpected ones included, leaves no partial file behind.
                if (!verified) deleteQuietly(file)
            }
        }
    }

    /** The file the download goes to; a full or unwritable folder is a Storage failure, never a crash. */
    private fun newFile(): File =
        try {
            folder.mkdirs()
            File.createTempFile(UpdateFolder.PREFIX, ".apk", folder)
        } catch (error: IOException) {
            throw notSaved(error)
        }

    private fun notSaved(error: IOException): UpdateException {
        log.error("download_not_saved", error)
        return UpdateException(UpdateFailure.Storage(error.message.orEmpty()), error)
    }

    private fun stream(
        body: DownloadBody,
        file: File,
        cancel: CancelFlag,
        progress: DownloadProgress,
    ): FileHashes {
        val hashes = FileHashes()
        val meter = ProgressMeter(body.declaredLength, progress)
        val deadline = clock.now().plus(limits.maxTime)
        val buffer = ByteArray(CHUNK)
        FileOutputStream(file).use { out ->
            var received = 0L
            while (true) {
                stopIfCancelled(cancel)
                if (clock.now().isAfter(deadline)) fail(NetworkReason.TimedOut)
                val read = readChunk(body, buffer)
                if (read < 0) break
                received += read
                if (received > limits.maxBytes) fail(NetworkReason.TooLarge)
                out.write(buffer, 0, read)
                hashes.update(buffer, read)
                meter.advance(received)
            }
            out.fd.sync()
            if (body.declaredLength != null && received != body.declaredLength) fail(NetworkReason.CutShort)
        }
        return hashes
    }

    private fun readChunk(
        body: DownloadBody,
        buffer: ByteArray,
    ): Int =
        try {
            body.stream.read(buffer)
        } catch (error: SocketTimeoutException) {
            throw UpdateException(UpdateFailure.Network(NetworkReason.TimedOut), error)
        } catch (error: IOException) {
            throw UpdateException(UpdateFailure.Network(NetworkReason.ConnectionFailed), error)
        }

    private fun verify(
        hashes: FileHashes,
        proof: DownloadProof,
    ) {
        val digests = hashes.finish()
        if (!digests.blake3Hex.equals(proof.blake3Hex, ignoreCase = true)) {
            log.error("checksum_mismatch", null)
            throw UpdateException(UpdateFailure.ChecksumMismatch)
        }
        try {
            Minisign.checkFile(proof.signature, proof.key, digests.blake2b512)
        } catch (error: SignatureException) {
            log.error("signature_refused", error)
            throw UpdateException(UpdateFailure.NotSigned, error)
        }
    }

    private fun deleteQuietly(file: File) {
        if (file.exists() && !file.delete()) log.warn("leftover_not_deleted", "file" to file.name)
    }

    private fun stopIfCancelled(cancel: CancelFlag) {
        if (cancel.isCancelled) throw UpdateException(UpdateFailure.Cancelled)
    }

    private fun fail(reason: NetworkReason): Nothing = throw UpdateException(UpdateFailure.Network(reason))

    private class ProgressMeter(
        private val total: Long?,
        private val progress: DownloadProgress,
    ) {
        private var lastStep = -1L

        fun advance(received: Long) {
            val step = if (total != null && total > 0) received * PERCENT / total else received / MIB
            if (step != lastStep) {
                lastStep = step
                progress.report(received, total)
            }
        }
    }

    private companion object {
        const val CHUNK = 64 * 1024
        const val PERCENT = 100L
        const val MIB = 1024L * 1024
    }
}

/** The folder downloads go to, and its cleanup at start. */
object UpdateFolder {
    const val PREFIX = "renar-admin-update-"

    /** Leftover downloads older than this are deleted at start; a younger one may be a live download. */
    val LEFTOVER_AGE: Duration = Duration.ofMinutes(40)

    /** Deletes this app's downloads in [folder] older than [LEFTOVER_AGE]; other files stay. Returns how many went. */
    fun sweep(
        folder: File,
        clock: Clock,
        log: Logger,
    ): Int {
        val cutoff = clock.now().minus(LEFTOVER_AGE).toEpochMilli()
        val old =
            folder.listFiles().orEmpty().filter {
                it.isFile &&
                    it.name.startsWith(
                        PREFIX,
                    ) && it.lastModified() < cutoff
            }
        return old.count { file ->
            file.delete().also { deleted -> if (!deleted) log.warn("leftover_not_deleted", "file" to file.name) }
        }
    }
}
