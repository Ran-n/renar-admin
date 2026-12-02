/*
+ Authors: 	Ran# <ran.hash@proton.me>
+ Created: 	2026/12/01 11:18:07.388660
+ Revised: 	2026/12/01 11:18:07.388660
*/

/*
 * The updater as the screens see it: the status line of About › Updates and
 * the banner at the top of every screen (offer, download progress, failure). Actions
 * come from :ui (UpdateBanner, AboutScreen); checks and installs are
 * Updater's. Automatic checks run when the app opens: 24 hours after the
 * last successful check, 1 hour after a failed one; a failed automatic
 * check only changes the status line.
 */
package com.breren.renar.admin.model.update

import com.breren.renar.admin.model.logging.Logger
import com.breren.renar.admin.model.time.Clock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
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
)

/** Runs checks and installs; publishes [view]. */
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
    private var job: Job? = null
    private var cancelFlag = CancelFlag()
    private var lastFailure: Instant? = null
    private var hiddenVersion: Version? = null

    val view: StateFlow<UpdateView> = mutableView.asStateFlow()

    /** The app opened (on any screen): checks when automatic checks are on and one is due. */
    fun opened() {
        val settings = mutableView.value.settings
        if (copy.build == BuildKind.Source || !settings.checkAutomatically || !isDue(settings)) return
        runCheck(CheckKind.AUTOMATIC)
    }

    /** "Check now" in About. */
    fun checkNow() = runCheck(CheckKind.MANUAL)

    /** "Update and restart": proves, downloads and installs the offered version. */
    fun update() {
        val offer = (mutableView.value.status as? UpdateStatus.Available)?.offer ?: return
        cancelFlag = CancelFlag()
        val flag = cancelFlag
        job?.cancel()
        job =
            scope.launch {
                showBanner(UpdateBanner.Downloading(offer.version, null, 0))
                try {
                    updater.install(offer, flag) { received, total -> showProgress(offer.version, received, total) }
                    showBanner(null)
                } catch (error: UpdateException) {
                    val cancelled = error.failure == UpdateFailure.Cancelled
                    showBanner(
                        if (cancelled) UpdateBanner.Offer(offer) else UpdateBanner.Failed(offer.version, error.failure),
                    )
                }
            }
    }

    /** Stops a download; the file is deleted by the download itself. */
    fun cancel() {
        cancelFlag.cancel()
        log.info("download_cancelled")
    }

    /** "Skip this version": quiet until a newer one. */
    fun skip() {
        val status = mutableView.value.status as? UpdateStatus.Available ?: return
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
        job?.cancel()
        job =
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
        saveSettings(mutableView.value.settings.copy(lastCheck = now))
        val banner =
            (status as? UpdateStatus.Available)
                ?.offer
                ?.takeIf {
                    it.version != hiddenVersion
                }?.let(UpdateBanner::Offer)
        mutableView.update { it.copy(status = status, banner = banner) }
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

    private companion object {
        val CHECK_INTERVAL: Duration = Duration.ofHours(24)
        val RETRY_AFTER_FAILURE: Duration = Duration.ofHours(1)
        const val PERCENT = 100L
    }
}
