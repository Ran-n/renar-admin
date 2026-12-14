/*
+ Authors: 	Ran# <ran.hash@proton.me>
+ Created: 	2026/12/14 20:05:12.430648
+ Revised: 	2026/12/14 20:05:12.430648
*/

/*
 * What the shell draws over the step: About or the licence on an opaque
 * Surface, and the "Close renar admin?" dialog (AdminScreen.kt places them).
 */
package com.breren.renar.admin.ui.workspace

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import com.breren.renar.admin.ui.R
import com.breren.renar.admin.ui.about.AboutScreen
import com.breren.renar.admin.ui.about.LicenseScreen
import com.breren.renar.admin.ui.shared.TestTags

/** About or the licence, on an opaque Surface: it hides the panel and takes every touch meant for it. */
@Composable
internal fun Overlaid(
    state: AdminScreenState,
    actions: AdminActions,
) {
    Surface(color = MaterialTheme.colorScheme.background, modifier = Modifier.fillMaxSize()) {
        when (state.overlay) {
            Overlay.ABOUT -> AboutScreen(state.about, state.update, actions, actions)
            Overlay.LICENSE -> LicenseScreen(state.licenseText, actions::back)
            Overlay.NONE -> Unit
        }
    }
}

@Composable
internal fun CloseDialog(actions: AdminActions) {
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
