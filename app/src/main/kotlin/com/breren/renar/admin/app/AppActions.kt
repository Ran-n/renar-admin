/*
+ Authors: 	Ran# <ran.hash@proton.me>
+ Created: 	2026/12/01 11:18:03.488825
+ Revised: 	2026/12/14 19:34:19.652450
*/

/*
 * Every action of :ui's screens, dispatched: access actions to
 * AccessController, update actions to UpdateController (UpdateDispatch), page and dialog
 * changes to the activity's view state, links to the browser. Also the
 * camera slot (CameraX view or the permission request).
 */
package com.breren.renar.admin.app

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import com.breren.renar.admin.model.update.UpdateController
import com.breren.renar.admin.ui.pairing.CameraBlocked
import com.breren.renar.admin.ui.pairing.CameraFailed
import com.breren.renar.admin.ui.pairing.CameraNeeded
import com.breren.renar.admin.ui.update.UpdateActions
import com.breren.renar.admin.ui.workspace.AdminActions
import com.breren.renar.admin.ui.workspace.Overlay

/** [AdminActions] for the app; the update actions go to [UpdateDispatch]. */
class AppActions(
    private val activity: MainActivity,
    container: AdminContainer,
) : AdminActions,
    UpdateActions by UpdateDispatch(container.update) {
    private val access = container.access
    private val bridge = PanelBridge(activity, access, container.log.child("links"))

    override fun unlock() = access.unlock()

    override fun pairAgain() = access.pairAgain()

    override fun scan() {
        activity.overlay.value = Overlay.NONE
        access.scan()
    }

    override fun cancelScan() = access.cancelScan()

    override fun select(id: String) = access.select(id)

    override fun forget(id: String) = access.forget(id)

    override fun lock() = access.lock()

    override fun reload() = access.reload()

    override fun showAbout() {
        activity.overlay.value = Overlay.ABOUT
    }

    override fun readLicense() {
        activity.overlay.value = Overlay.LICENSE
    }

    override fun back() {
        activity.overlay.value = if (activity.overlay.value == Overlay.LICENSE) Overlay.ABOUT else Overlay.NONE
    }

    override fun openLink(url: String) = bridge.openOutside(url)

    // Closing locks: the session ends now, and opening the app again (the process may still live) asks to unlock.
    override fun confirmClose() {
        activity.askingToClose.value = false
        access.lock()
        activity.finish()
    }

    override fun dismissClose() {
        activity.askingToClose.value = false
    }
}

/** The update banner's and About's update actions, to [UpdateController]. */
class UpdateDispatch(
    private val update: UpdateController,
) : UpdateActions {
    override fun update() = update.update()

    override fun cancel() = update.cancel()

    override fun skip() = update.skip()

    override fun hideBanner() = update.hideBanner()

    override fun checkNow() = update.checkNow()

    override fun stopSkipping() = update.stopSkipping()

    override fun checkAutomatically() = update.checkAutomatically()

    override fun checkOnlyByHand() = update.checkOnlyByHand()
}

/** The camera while scanning, or the request for its permission. */
@Composable
fun CameraSlot(
    modifier: Modifier,
    activity: MainActivity,
    container: AdminContainer,
) {
    when (activity.camera.state.value) {
        CameraAccess.GRANTED -> LiveCamera(modifier, activity, container)
        CameraAccess.ASK -> CameraNeeded(modifier, activity.camera::ask)
        CameraAccess.BLOCKED -> CameraBlocked(modifier, activity.camera::openSettings)
    }
}

/** The camera view and its reader; on a failure, the problem with Try again. */
@Composable
private fun LiveCamera(
    modifier: Modifier,
    activity: MainActivity,
    container: AdminContainer,
) {
    var attempt by remember { mutableIntStateOf(0) }
    var failed by remember { mutableStateOf(false) }
    if (failed) {
        CameraFailed(modifier) {
            failed = false
            attempt++
        }
        return
    }
    val session =
        remember(attempt) {
            container.scanner.start(activity, activity, container.access::codeRead) { failed = true }
        }
    DisposableEffect(session) { onDispose { session.stop() } }
    AndroidView(factory = { session.view }, modifier = modifier)
}
