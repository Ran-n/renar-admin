/*
+ Authors: 	Ran# <ran.hash@proton.me>
+ Created: 	2026/12/01 11:18:09.540620
+ Revised: 	2026/12/08 17:01:06.130245
*/

/*
 * The shell: draws the step the model is at (welcome, scanning, busy,
 * locked, the panel) and, over it, About and the license when asked. The
 * panel's web view and the camera are the app's views (they live in
 * :platform), handed in as slots. Keeps only view state (which page of
 * About is open); everything else comes from the model's views and goes
 * back as actions.
 */
package com.breren.renar.admin.ui.workspace

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import com.breren.renar.admin.model.about.AboutInfo
import com.breren.renar.admin.model.access.AccessState
import com.breren.renar.admin.model.access.AccessView
import com.breren.renar.admin.model.update.UpdateView
import com.breren.renar.admin.ui.R
import com.breren.renar.admin.ui.about.AboutActions
import com.breren.renar.admin.ui.about.AboutScreen
import com.breren.renar.admin.ui.about.LicenseScreen
import com.breren.renar.admin.ui.lock.BusyScreen
import com.breren.renar.admin.ui.lock.LockActions
import com.breren.renar.admin.ui.lock.LockedScreen
import com.breren.renar.admin.ui.pairing.ScanningScreen
import com.breren.renar.admin.ui.pairing.WelcomeScreen
import com.breren.renar.admin.ui.shared.ProblemCard
import com.breren.renar.admin.ui.shared.TestTags
import com.breren.renar.admin.ui.update.UpdateActions
import com.breren.renar.admin.ui.update.UpdateBannerBar

/** Which page is over the panel. */
enum class Overlay { NONE, ABOUT, LICENSE }

/** Everything the shell draws; [askingToClose] is set when back is pressed on the panel's first page. */
class AdminScreenState(
    val access: AccessView,
    val update: UpdateView,
    val about: AboutInfo,
    val overlay: Overlay,
    val licenseText: String,
    val askingToClose: Boolean,
)

/** Every action the shell's screens can take. */
interface AdminActions :
    LockActions,
    SwitchActions,
    UpdateActions,
    AboutActions {
    fun cancelScan()

    fun reload()

    fun confirmClose()

    fun dismissClose()
}

/** The app's views placed by the shell. */
class AdminSlots(
    val panel: @Composable (Modifier) -> Unit,
    val camera: @Composable (Modifier) -> Unit,
)

/** The whole screen; `state.askingToClose` shows "Close renar admin?". */
@Composable
fun AdminScreen(
    state: AdminScreenState,
    actions: AdminActions,
    slots: AdminSlots,
) {
    Surface(color = MaterialTheme.colorScheme.background, modifier = Modifier.fillMaxSize()) {
        Box(modifier = Modifier.fillMaxSize().safeDrawingPadding()) {
            // The panel stays composed under About and the licence: leaving it would destroy its web view,
            // and coming back would reload an older page and lose what was typed into it.
            Column(modifier = Modifier.fillMaxSize()) {
                if (state.overlay == Overlay.NONE) UpdateBannerBar(state.update.banner, actions)
                Box(modifier = Modifier.fillMaxWidth().weight(1f)) { Step(state, actions, slots) }
            }
            if (state.overlay != Overlay.NONE) {
                // An opaque Surface: it hides the panel and takes every touch meant for it.
                Surface(color = MaterialTheme.colorScheme.background, modifier = Modifier.fillMaxSize()) {
                    when (state.overlay) {
                        Overlay.ABOUT -> AboutScreen(state.about, state.update, actions, actions)
                        Overlay.LICENSE -> LicenseScreen(state.licenseText, actions::back)
                        Overlay.NONE -> Unit
                    }
                }
            }
        }
        if (state.askingToClose) CloseDialog(actions)
    }
}

@Composable
private fun Step(
    state: AdminScreenState,
    actions: AdminActions,
    slots: AdminSlots,
) {
    val access = state.access
    when (val step = access.state) {
        AccessState.Loading -> BusyScreen(stringResource(R.string.busy_loading))
        is AccessState.Welcome -> WithServerBar(state, actions) { WelcomeScreen(step.problem, actions::scan) }
        AccessState.Scanning -> ScanningScreen(slots.camera, actions::cancelScan)
        AccessState.Pairing -> BusyScreen(stringResource(R.string.busy_pairing))
        AccessState.Unlocking -> BusyScreen(stringResource(R.string.busy_unlocking))
        is AccessState.Locked ->
            WithServerBar(state, actions) {
                LockedScreen(
                    access.servers.selected
                        ?.label
                        .orEmpty(),
                    step.problem,
                    actions,
                )
            }
        is AccessState.Open -> PanelScreen(state, step, actions, slots)
    }
}

/**
 * The server bar above a locked or welcome screen, so a server that can't be reached never traps the
 * person: they can still switch to another one, forget it or pair a new one. Shows nothing with no server.
 */
@Composable
private fun WithServerBar(
    state: AdminScreenState,
    actions: AdminActions,
    content: @Composable () -> Unit,
) {
    Column(modifier = Modifier.fillMaxSize()) {
        ServerSwitch(state.access.servers, actions, lock = null)
        Box(modifier = Modifier.fillMaxWidth().weight(1f)) { content() }
    }
}

@Composable
private fun PanelScreen(
    state: AdminScreenState,
    open: AccessState.Open,
    actions: AdminActions,
    slots: AdminSlots,
) {
    Column(modifier = Modifier.fillMaxSize()) {
        ServerSwitch(state.access.servers, actions, lock = actions::lock)
        Box(modifier = Modifier.fillMaxWidth().weight(1f).testTag(TestTags.PANEL)) {
            slots.panel(Modifier.fillMaxSize())
            open.problem?.let { problem ->
                Surface(color = MaterialTheme.colorScheme.background, modifier = Modifier.fillMaxSize()) {
                    Box(modifier = Modifier.fillMaxSize()) { ProblemCard(problem) { actions.reload() } }
                }
            }
        }
    }
}

@Composable
private fun CloseDialog(actions: AdminActions) {
    AlertDialog(
        modifier = Modifier.testTag(TestTags.CLOSE_DIALOG),
        onDismissRequest = actions::dismissClose,
        title = { Text(stringResource(R.string.close_title)) },
        confirmButton = {
            TextButton(
                onClick = actions::confirmClose,
            ) { Text(stringResource(R.string.close_confirm)) }
        },
        dismissButton = { TextButton(onClick = actions::dismissClose) { Text(stringResource(R.string.close_stay)) } },
    )
}
