/*
+ Authors: 	Ran# <ran.hash@proton.me>
+ Created: 	2026/12/01 11:18:09.512682
+ Revised: 	2026/12/14 20:02:31.805828
*/

/*
 * The updater on screen: the banner above the panel (offer, download
 * progress, failure) and the Updates section of About (status line,
 * automatic checks, Check now, Stop skipping, Install update). Drawn
 * from the model's UpdateView; actions go to UpdateController. A build from
 * source shows only its sentence, no controls.
 */
package com.breren.renar.admin.ui.update

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.breren.renar.admin.model.update.UpdateBanner
import com.breren.renar.admin.model.update.UpdateStatus
import com.breren.renar.admin.model.update.UpdateView
import com.breren.renar.admin.ui.R
import com.breren.renar.admin.ui.shared.TestTags
import com.breren.renar.admin.ui.shared.checkFailureSentence
import com.breren.renar.admin.ui.shared.updateFailureSentence
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

private const val MIB = 1024.0 * 1024.0

/** The banner for [banner]; nothing when there is none. */
@Composable
fun UpdateBannerBar(
    banner: UpdateBanner?,
    actions: UpdateActions,
) {
    if (banner == null) return
    Surface(
        color = MaterialTheme.colorScheme.primaryContainer,
        modifier = Modifier.fillMaxWidth().testTag(TestTags.UPDATE_BANNER),
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            when (banner) {
                is UpdateBanner.Offer -> {
                    Text(stringResource(R.string.update_available, banner.offer.version.toString()))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = actions::update) { Text(stringResource(R.string.update_install)) }
                        TextButton(onClick = actions::skip) { Text(stringResource(R.string.update_skip)) }
                        TextButton(onClick = actions::hideBanner) { Text(stringResource(R.string.update_hide)) }
                    }
                }
                is UpdateBanner.Downloading -> {
                    Text(downloadingText(banner))
                    OutlinedButton(onClick = actions::cancel) { Text(stringResource(R.string.action_cancel)) }
                }
                // No Cancel: Android's own window has one, and the app can't stop an install it handed over.
                is UpdateBanner.Installing ->
                    Text(stringResource(R.string.update_installing, banner.version.toString()))
                is UpdateBanner.Failed -> {
                    Text(updateFailureSentence(banner.version.toString(), banner.failure))
                    TextButton(onClick = actions::hideBanner) { Text(stringResource(R.string.update_hide)) }
                }
            }
        }
    }
}

@Composable
private fun downloadingText(banner: UpdateBanner.Downloading): String {
    val version = banner.version.toString()
    val percent = banner.percent
    return if (percent != null) {
        stringResource(R.string.update_downloading_percent, version, percent)
    } else {
        stringResource(
            R.string.update_downloading_bytes,
            version,
            String.format(
                Locale.getDefault(),
                "%.1f",
                banner.receivedBytes / MIB,
            ),
        )
    }
}

/** About's Updates section. */
@Composable
fun UpdateSection(
    view: UpdateView,
    actions: UpdateActions,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.updates_title), style = MaterialTheme.typography.titleMedium)
        Text(statusLine(view.status), style = MaterialTheme.typography.bodyMedium)
        if (view.status == UpdateStatus.SourceBuild) return@Column
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.updates_automatic), modifier = Modifier.weight(1f))
            Switch(
                checked = view.settings.checkAutomatically,
                onCheckedChange = { on -> if (on) actions.checkAutomatically() else actions.checkOnlyByHand() },
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = actions::checkNow) { Text(stringResource(R.string.updates_check_now)) }
            if (offersInstall(view)) {
                Button(onClick = actions::update) {
                    Text(stringResource(R.string.update_install))
                }
            }
        }
        view.settings.skippedVersion?.let { skipped ->
            TextButton(
                onClick = actions::stopSkipping,
            ) { Text(stringResource(R.string.updates_stop_skipping, skipped)) }
        }
    }
}

/**
 * Whether About offers Install update: on the known offer, not the status (a failed Check now keeps the
 * offer, as the banner does), and not while one downloads or installs (the banner above shows that, with
 * its Cancel).
 */
fun offersInstall(view: UpdateView): Boolean =
    view.offer != null && view.banner !is UpdateBanner.Downloading && view.banner !is UpdateBanner.Installing

/** The status line, as the updater rule words it. */
@Composable
fun statusLine(status: UpdateStatus): String =
    when (status) {
        UpdateStatus.SourceBuild -> stringResource(R.string.status_source)
        UpdateStatus.NotChecked -> stringResource(R.string.status_not_checked)
        is UpdateStatus.UpToDate -> stringResource(R.string.status_up_to_date, time(status.checkedAt))
        is UpdateStatus.Available ->
            stringResource(
                R.string.status_available,
                status.offer.version.toString(),
                time(status.checkedAt),
            )
        is UpdateStatus.NoBuild ->
            stringResource(
                R.string.status_no_build,
                status.version.toString(),
                time(status.checkedAt),
            )
        is UpdateStatus.Skipped ->
            stringResource(
                R.string.status_skipped,
                status.version.toString(),
                time(status.checkedAt),
            )
        is UpdateStatus.Failed -> checkFailureSentence(status.failure)
    }

private fun time(instant: Instant): String =
    DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withZone(ZoneId.systemDefault()).format(instant)
