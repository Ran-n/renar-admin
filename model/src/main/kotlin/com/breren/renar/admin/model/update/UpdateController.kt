/*
+ Authors: 	Ran# <ran.hash@proton.me>
+ Created: 	2026/12/01 11:18:07.388660
+ Revised: 	2026/12/14 20:30:39.915283
*/

/*
 * The updater as the screens see it: the status line of About › Updates and
 * the banner at the top of every screen (offer, download progress, failure). Actions
 * come from :ui (UpdateBanner, AboutScreen); checks and installs are
 * Updater's. Automatic checks run on UpdateSchedule's timer: 24 hours after
 * the last successful check, 1 hour after a failed one; a failed automatic
 * check only changes the status line.
 */
package com.breren.renar.admin.model.update

import com.breren.renar.admin.model.logging.Logger
import com.breren.renar.admin.model.time.Clock
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.time.Duration
import java.time.Instant

/** The banner above the panel. */
sealed interface UpdateBanner {
    data class Offer(
        val offer: ReleaseOffer,
    ) : UpdateBanner

    /** [percent] when the size is known, else [receivedBytes]. */
    data class Downloading(
        val version: Version,
        val percent: Int?,
        val receivedBytes: Long,
    ) : UpdateBanner

    /** Downloaded and proven; Android installs it, after the person confirms in its window. Can't be cancelled. */
    data class Installing(
        val version: Version,
    ) : UpdateBanner

    data class Failed(
        val version: Version,
        val failure: UpdateFailure,
    ) : UpdateBanner
}

/** What the update screens draw. */
data class UpdateView(
    val copy: BuildKind,
    val version: Version,
    val status: UpdateStatus,
    val settings: UpdateSettings,
    val banner: UpdateBanner? = null,
    /** The last offer a check found, kept when a later check fails: what Install update installs. */
    val offer: ReleaseOffer? = null,
)

/** Runs checks and installs; publishes [view]. */
@Suppress("LongParameterList") // over 4 parameters: ports injected by the root
class UpdateController(
    private val updater: Updater,
    private val copy: RunningCopy,
    private val store: UpdateSettingsStore,
    private val scope: CoroutineScope,
    private val clock: Clock,
    private val log: Logger,
) {
    private val mutableView =
        MutableStateFlow(
            UpdateView(copy.build, copy.version, initialStatus(), store.load()),
        )

    // Apart, so a check never cancels a download that is running (and can't stop it: it watches the CancelFlag).
    private var checkJob: Job? = null
    private var installJob: Job? = null
    private var cancelFlag = CancelFlag()
    private var lastFailure: Instant? = null
    private var hiddenVersion: Version? = null

    // The last offer a successful check found: a failed check later never takes it away (the banner keeps it).
    private var knownOffer: UpdateStatus.Available? = null

    val view: StateFlow<UpdateView> = mutableView.asStateFlow()

    /** Checks when automatic checks are on and one is due (UpdateSchedule asks). */
    fun checkIfDue() {
        val settings = mutableView.value.settings
        if (copy.build == BuildKind.Source || !settings.checkAutomatically || !isDue(settings)) return
        runCheck(CheckKind.AUTOMATIC)
    }

    /** "Check now" in About. */
    fun checkNow() = runCheck(CheckKind.MANUAL)

    /** "Install update": proves, downloads and installs the offered version. */
    fun update() {
        val offer =
            knownOffer?.offer ?: run {
                log.warn("update_without_offer")
                return
            }
        if (installJob?.isActive == true) return // a second tap doesn't start a second download
        cancelFlag = CancelFlag()
        val flag = cancelFlag
        installJob =
            scope.launch {
                showBanner(UpdateBanner.Downloading(offer.version, null, 0))
                val result =
                    runCatching {
                        updater.install(
                            offer,
                            flag,
                            progress = { received, total -> showProgress(offer.version, received, total) },
                            installing = { showBanner(UpdateBanner.Installing(offer.version)) },
                        )
                    }
                showBanner(result.exceptionOrNull()?.let { installBanner(offer, it) })
            }
    }

    /** The banner after a failed install; anything but an UpdateException is a bug, logged and shown as one. */
    private fun installBanner(
        offer: ReleaseOffer,
        error: Throwable,
    ): UpdateBanner? {
        if (error is CancellationException) throw error
        val failure =
            (error as? UpdateException)?.failure ?: UpdateFailure.Install(InstallReason.FAILED).also {
                log.error("update_failed_unexpectedly", error)
            }
        // After a Cancel or a quit the banner offers what its buttons act on: the known offer (none, no banner),
        // unless the person hid that version with the banner's ×.
        return if (failure ==
            UpdateFailure.Cancelled
        ) {
            knownOffer?.offer?.takeIf { it.version != hiddenVersion }?.let(UpdateBanner::Offer)
        } else {
            UpdateBanner.Failed(offer.version, failure)
        }
    }

    /** Stops a download (not an install: Android's window has its own Cancel); the download deletes its file. */
    fun cancel() {
        cancelFlag.cancel()
        log.info("download_cancelled")
    }

    /**
     * The person quit the app: a download stops and deletes its file (the cancel flag, checked between
     * chunks and once more before installing), and an install whose confirmation hasn't shown yet is
     * abandoned, so Android's window never opens after quit; those end as a Cancel does, and the quit
     * waits up to [QUIT_WAIT] for them, off the main thread. An install whose window the person sees,
     * or approved, is left to Android: its job goes on until Android answers, and nothing waits for it.
     */
    fun quit() {
        val job = installJob?.takeIf { it.isActive } ?: return
        cancelFlag.cancel()
        val result = updater.quit()
        log.info("update_quit", "result" to result)
        if (result == QuitResult.LEFT_TO_ANDROID) return
        scope.launch {
            if (withTimeoutOrNull(QUIT_WAIT.toMillis()) { job.join() } ==
                null
            ) {
                log.warn("update_still_running_after_quit")
            }
        }
    }

    /** "Skip this version": quiet until a newer one. */
    fun skip() {
        val status =
            knownOffer ?: run {
                log.warn("skip_without_offer")
                return
            }
        knownOffer = null
        mutableView.update { it.copy(offer = null) }
        saveSettings(mutableView.value.settings.copy(skippedVersion = status.offer.version.toString()))
        mutableView.update {
            it.copy(
                status = UpdateStatus.Skipped(status.offer.version, status.checkedAt),
                banner = null,
            )
        }
    }

    /** "Stop skipping X": offers it again and checks at once. */
    fun stopSkipping() {
        saveSettings(mutableView.value.settings.copy(skippedVersion = null))
        runCheck(CheckKind.MANUAL)
    }

    /** The banner's ×: hidden until the next start or a different version. */
    fun hideBanner() {
        hiddenVersion = (mutableView.value.banner as? UpdateBanner.Offer)?.offer?.version
        showBanner(null)
    }

    fun checkAutomatically() = saveSettings(mutableView.value.settings.copy(checkAutomatically = true))

    fun checkOnlyByHand() = saveSettings(mutableView.value.settings.copy(checkAutomatically = false))

    private fun runCheck(kind: CheckKind) {
        if (copy.build == BuildKind.Source) return
        checkJob?.cancel()
        checkJob =
            scope.launch {
                val settings = mutableView.value.settings
                val skipped = settings.skippedVersion?.let(Version::parse)
                val now = clock.now()
                when (val status = updater.check(skipped, now)) {
                    is UpdateStatus.Failed -> failed(status, kind, now)
                    else -> succeeded(status, now)
                }
            }
    }

    private fun failed(
        status: UpdateStatus.Failed,
        kind: CheckKind,
        now: Instant,
    ) {
        lastFailure = now
        val keepOffer = mutableView.value.status is UpdateStatus.Available
        if (!keepOffer || kind == CheckKind.MANUAL) mutableView.update { it.copy(status = status) }
    }

    private fun succeeded(
        status: UpdateStatus,
        now: Instant,
    ) {
        lastFailure = null
        knownOffer = status as? UpdateStatus.Available
        saveSettings(mutableView.value.settings.copy(lastCheck = now))
        val banner =
            (status as? UpdateStatus.Available)
                ?.offer
                ?.takeIf {
                    it.version != hiddenVersion
                }?.let(UpdateBanner::Offer)
        // A running download keeps its banner; the new status still shows in About.
        val downloading = installJob?.isActive == true
        mutableView.update {
            it.copy(status = status, banner = if (downloading) it.banner else banner, offer = knownOffer?.offer)
        }
    }

    private fun isDue(settings: UpdateSettings): Boolean {
        val now = clock.now()
        val failedAt = lastFailure
        val last = settings.lastCheck
        return when {
            failedAt != null -> Duration.between(failedAt, now) >= RETRY_AFTER_FAILURE
            last == null -> true
            else -> last.isAfter(now) || Duration.between(last, now) >= CHECK_INTERVAL
        }
    }

    private fun showProgress(
        version: Version,
        received: Long,
        total: Long?,
    ) {
        val percent = total?.takeIf { it > 0 }?.let { (received * PERCENT / it).toInt() }
        showBanner(UpdateBanner.Downloading(version, percent, received))
    }

    private fun showBanner(banner: UpdateBanner?) = mutableView.update { it.copy(banner = banner) }

    private fun saveSettings(settings: UpdateSettings) {
        store.save(settings)
        mutableView.update { it.copy(settings = settings) }
    }

    private fun initialStatus(): UpdateStatus =
        if (copy.build == BuildKind.Source) UpdateStatus.SourceBuild else UpdateStatus.NotChecked

    private enum class CheckKind { AUTOMATIC, MANUAL }

    companion object {
        private val CHECK_INTERVAL: Duration = Duration.ofHours(24)
        private val RETRY_AFTER_FAILURE: Duration = Duration.ofHours(1)
        private const val PERCENT = 100L

        /** How long a quit waits for a running update to stop. */
        val QUIT_WAIT: Duration = Duration.ofSeconds(5)
    }
}
