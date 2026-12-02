/*
+ Authors: 	Ran# <ran.hash@proton.me>
+ Created: 	2026/12/01 11:18:09.296005
+ Revised: 	2026/12/01 11:18:09.296005
*/

/*
 * The screens around signing in: the locked screen (Unlock, or the problem
 * that stopped the last unlock with its remedy) and the busy screen shown
 * while loading, pairing or signing in. Actions go to AccessController.
 */
package com.breren.renar.admin.ui.lock

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import com.breren.renar.admin.model.access.Problem
import com.breren.renar.admin.model.access.Remedy
import com.breren.renar.admin.ui.R
import com.breren.renar.admin.ui.shared.CenteredScreen
import com.breren.renar.admin.ui.shared.ProblemCard
import com.breren.renar.admin.ui.shared.TestTags

/** "renar admin is locked": Unlock, or the last problem and its remedy. */
@Composable
fun LockedScreen(
    serverLabel: String,
    problem: Problem?,
    actions: LockActions,
) {
    CenteredScreen(TestTags.LOCKED) {
        Text(
            stringResource(R.string.locked_title),
            style = MaterialTheme.typography.headlineMedium,
            textAlign = TextAlign.Center,
        )
        if (problem != null) {
            ProblemCard(problem) { remedy ->
                when (remedy) {
                    Remedy.RETRY -> actions.unlock()
                    Remedy.PAIR_AGAIN -> actions.pairAgain()
                    Remedy.SCAN_AGAIN -> actions.scan()
                }
            }
        } else {
            Text(stringResource(R.string.locked_body, serverLabel), textAlign = TextAlign.Center)
            Button(onClick = actions::unlock, modifier = Modifier.fillMaxWidth().testTag(TestTags.UNLOCK)) {
                Text(stringResource(R.string.locked_unlock))
            }
        }
    }
}

/** A spinner and what is happening. */
@Composable
fun BusyScreen(message: String) {
    CenteredScreen(TestTags.BUSY) {
        CircularProgressIndicator()
        Text(message, textAlign = TextAlign.Center)
    }
}
