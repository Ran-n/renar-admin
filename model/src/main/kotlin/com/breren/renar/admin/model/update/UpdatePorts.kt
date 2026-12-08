/*
+ Authors: 	Ran# <ran.hash@proton.me>
+ Created: 	2026/12/01 11:18:07.417779
+ Revised: 	2026/12/09 00:48:51.639420
*/

/*
 * What the updater needs from the phone, as interfaces :platform implements:
 * the forges it asks (UpdateSource), the system installer (AppInstaller) and
 * where its settings are kept (UpdateSettingsStore). Failures are typed so
 * the person reads a plain sentence (UpdateFailure).
 */
package com.breren.renar.admin.model.update

import java.io.Closeable
import java.io.InputStream
import java.time.Instant

/** The forges that publish the app's releases, over HTTPS. */
interface UpdateSource {
    /** [forge]'s latest-release JSON (at most 1 MiB); [UpdateException] for anything but a 200. */
    suspend fun latest(forge: Forge): String

    /** A small text file (`.b3`, `.minisig`), at most [limit] bytes. */
    suspend fun text(
        url: String,
        limit: Int,
    ): String

    /** Starts downloading [url]; the caller reads and closes the body. */
    suspend fun download(url: String): DownloadBody
}

/** A download in progress: the bytes and the length the server declared, if any. */
class DownloadBody(
    val stream: InputStream,
    val declaredLength: Long?,
    private val onClose: () -> Unit,
) : Closeable {
    override fun close() {
        stream.close()
        onClose()
    }
}

/** Hands a verified APK to the system's installer. */
fun interface AppInstaller {
    /** Installs [apk] (the system asks the person to confirm); [UpdateException] (Install) on failure. */
    suspend fun install(apk: java.io.File)

    /**
     * The app quit: an install whose confirmation hasn't shown yet ends as [UpdateFailure.Cancelled]
     * (its session abandoned, also one still being written); one the person sees, or approved, is left
     * alone and reported as [QuitResult.LEFT_TO_ANDROID].
     */
    fun quit(): QuitResult = QuitResult.STOPPED
}

/** The updater's saved settings. */
data class UpdateSettings(
    val checkAutomatically: Boolean = true,
    val lastCheck: Instant? = null,
    val skippedVersion: String? = null,
)

/** Keeps [UpdateSettings] between runs. */
interface UpdateSettingsStore {
    fun load(): UpdateSettings

    fun save(settings: UpdateSettings)
}

/** Why an update step failed. */
sealed interface UpdateFailure {
    /** The downloaded bytes didn't match the `.b3`. */
    data object ChecksumMismatch : UpdateFailure

    /** The `.minisig` is missing, unreadable, by a stranger, or for another release or other bytes. */
    data object NotSigned : UpdateFailure

    /** The network or the server failed. */
    data class Network(
        val reason: NetworkReason,
    ) : UpdateFailure

    /** The latest-release answer couldn't be read. */
    data class BadAnswer(
        val detail: String,
    ) : UpdateFailure

    /** Every forge failed; each one's reason, in the forges' order. */
    data class AllSources(
        val reasons: List<SourceFailure>,
    ) : UpdateFailure

    /** The download couldn't be written to the phone's storage. */
    data class Storage(
        val detail: String,
    ) : UpdateFailure

    /** The installer refused or failed; the installer's own words go only to the log. */
    data class Install(
        val reason: InstallReason,
    ) : UpdateFailure

    /** The person cancelled. */
    data object Cancelled : UpdateFailure
}

/** Why Android didn't install an update, in a fixed set the screens can word in every language. */
enum class InstallReason {
    /** The person said no in the system's confirmation, or closed it. */
    REFUSED,

    /** Not enough room on the phone. */
    NO_SPACE,

    /** It clashes with the installed app (another signing key, an older version). */
    CONFLICT,

    /** It doesn't run on this phone. */
    INCOMPATIBLE,

    /** The file isn't a valid app. */
    INVALID,

    /** Android or the phone's owner blocks installs. */
    BLOCKED,

    /** Nobody confirmed it in Android's window in time (Updater.CONFIRM_TIMEOUT_MILLIS). */
    NOT_CONFIRMED,

    /** Anything else. */
    FAILED,
}

/** Why one forge couldn't be asked. */
data class SourceFailure(
    val source: String,
    val failure: UpdateFailure,
)

/** A short network reason, never with a URL or header. */
sealed interface NetworkReason {
    data object TimedOut : NetworkReason

    data object NotFound : NetworkReason

    data object ConnectionFailed : NetworkReason

    data object TooLarge : NetworkReason

    data object NotHttps : NetworkReason

    data object SecureConnectionFailed : NetworkReason

    data object CutShort : NetworkReason

    data class ServerAnswered(
        val status: Int,
    ) : NetworkReason
}

/** An update step that failed. */
class UpdateException(
    val failure: UpdateFailure,
    cause: Throwable? = null,
) : Exception("update failed: $failure", cause)
