/*
+ Authors: 	Ran# <ran.hash@proton.me>
+ Created: 	2026/12/01 11:18:09.324060
+ Revised: 	2026/12/14 19:40:54.565670
*/

/*
 * The screens before a phone is paired: the welcome screen that asks to
 * scan the panel's code (with why the last try failed, if it did), and the
 * scanning screen around the camera view the app supplies (CameraX lives in
 * :platform, so the ui only places it). Actions go to AccessController.
 */
package com.breren.renar.admin.ui.pairing

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.breren.renar.admin.model.access.Problem
import com.breren.renar.admin.model.access.Remedy
import com.breren.renar.admin.ui.R
import com.breren.renar.admin.ui.shared.CenteredScreen
import com.breren.renar.admin.ui.shared.ProblemCard
import com.breren.renar.admin.ui.shared.TestTags

/**
 * "Scan the code from the panel's Phones page", with the last problem if any. [onAbout], when given,
 * adds About below: with no server paired there is no server bar, and so no other way to About (its
 * Check now and the licence).
 */
@Composable
fun WelcomeScreen(
    problem: Problem?,
    onAbout: (() -> Unit)? = null,
    onScan: () -> Unit,
) {
    CenteredScreen(TestTags.WELCOME) {
        Text(stringResource(R.string.welcome_title), style = MaterialTheme.typography.headlineMedium)
        // Before pairing, the only way to try again is to scan the code again (the failed one isn't kept),
        // so every problem here offers that, whatever it offers elsewhere.
        problem?.let { ProblemCard(it, Remedy.SCAN_AGAIN) { onScan() } }
        Text(
            stringResource(R.string.welcome_body),
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center,
        )
        Text(
            stringResource(R.string.welcome_steps),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Button(onClick = onScan, modifier = Modifier.fillMaxWidth().testTag(TestTags.SCAN)) {
            Text(stringResource(R.string.welcome_scan))
        }
        onAbout?.let { about ->
            TextButton(onClick = about, modifier = Modifier.testTag(TestTags.WELCOME_ABOUT)) {
                Text(stringResource(R.string.switch_about))
            }
        }
    }
}

/** The camera, a hint over it and Cancel. */
@Composable
fun ScanningScreen(
    camera: @Composable (Modifier) -> Unit,
    onCancel: () -> Unit,
) {
    Box(modifier = Modifier.fillMaxSize().testTag(TestTags.SCANNING)) {
        camera(Modifier.fillMaxSize())
        Text(
            stringResource(R.string.scanning_hint),
            modifier =
                Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.85f))
                    .padding(16.dp),
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
        )
        Button(
            onClick = onCancel,
            modifier = Modifier.align(Alignment.BottomCenter).padding(32.dp).testTag(TestTags.CANCEL_SCAN),
        ) {
            Text(stringResource(R.string.action_cancel))
        }
    }
}

/** Shown in place of the camera until the permission is given. */
@Composable
fun CameraNeeded(
    modifier: Modifier,
    onAllow: () -> Unit,
) {
    Column(
        modifier = modifier.background(MaterialTheme.colorScheme.background).padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            stringResource(R.string.camera_needed),
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onBackground,
        )
        OutlinedButton(onClick = onAllow, modifier = Modifier.padding(top = 16.dp)) {
            Text(stringResource(R.string.camera_allow))
        }
    }
}

/** The camera was refused and Android won't ask again; [onOpenSettings] opens the app's settings page. */
@Composable
fun CameraBlocked(
    modifier: Modifier,
    onOpenSettings: () -> Unit,
) {
    Column(
        modifier = modifier.background(MaterialTheme.colorScheme.background).padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            stringResource(R.string.camera_blocked),
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onBackground,
        )
        Button(onClick = onOpenSettings, modifier = Modifier.padding(top = 16.dp)) {
            Text(stringResource(R.string.camera_open_settings))
        }
    }
}

/** The camera or the code reader didn't start; [onRetry] tries again. */
@Composable
fun CameraFailed(
    modifier: Modifier,
    onRetry: () -> Unit,
) {
    Column(
        modifier = modifier.background(MaterialTheme.colorScheme.background).padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            stringResource(R.string.camera_failed),
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onBackground,
        )
        OutlinedButton(onClick = onRetry, modifier = Modifier.padding(top = 16.dp)) {
            Text(stringResource(R.string.camera_retry))
        }
    }
}
