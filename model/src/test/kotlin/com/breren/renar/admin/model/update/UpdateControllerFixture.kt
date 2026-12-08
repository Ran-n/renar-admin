/*
+ Authors: 	Ran# <ran.hash@proton.me>
+ Created: 	2026/12/09 00:52:44.421081
+ Revised: 	2026/12/09 00:53:45.351914
*/

/*
 * What the update controller tests share: a fake release server and
 * installer, a test clock and scheduler, and helpers that run the
 * controller's coroutines with or without moving time.
 */
package com.breren.renar.admin.model.update

import com.breren.renar.admin.model.RecordingSink
import com.breren.renar.admin.model.TestClock
import com.breren.renar.admin.model.update.signature.TestSigner
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import org.junit.jupiter.api.io.TempDir
import java.io.File

@OptIn(ExperimentalCoroutinesApi::class)
abstract class UpdateControllerFixture {
    @TempDir
    lateinit var folder: File

    protected val scope = TestScope()
    protected val signer = TestSigner()
    protected val server = FakeReleaseServer(signer)
    protected val clock = TestClock()
    protected val sink = RecordingSink()
    protected val store = MemoryStore()
    protected val installer = RecordingInstaller()

    protected fun controller(build: BuildKind = BuildKind.Release(ReleaseTarget.ANDROID_UNIVERSAL)): UpdateController {
        val copy = RunningCopy(build, Version(1, 0, 0), listOf(signer.key))
        val io = StandardTestDispatcher(scope.testScheduler)
        val download = VerifiedDownload(folder, clock, sink.logger(), io = io)
        val updater = Updater(copy, FakeReleaseServer.FORGES, server, download, installer, sink.logger())
        return UpdateController(updater, copy, store, scope, clock, sink.logger())
    }

    /** Runs what is ready without moving time, so a pending install doesn't reach its confirmation timeout. */
    protected fun UpdateController.running(): UpdateView {
        scope.testScheduler.runCurrent()
        return view.value
    }

    protected fun UpdateController.settled(): UpdateView {
        scope.advanceUntilIdle()
        return view.value
    }

    protected class MemoryStore : UpdateSettingsStore {
        var settings = UpdateSettings()

        override fun load(): UpdateSettings = settings

        override fun save(settings: UpdateSettings) {
            this.settings = settings
        }
    }
}
