/*
+ Authors: 	Ran# <ran.hash@proton.me>
+ Created: 	2026/12/01 11:18:09.239464
+ Revised: 	2026/12/08 19:41:57.040232
*/

/*
 * About renar admin: the app, its version and build, the author, Breren
 * with its original logo, the license (readable in full), third-party code,
 * the links, and the Updates section. Drawn from the model's AboutInfo and
 * UpdateView; links open in the browser through the app.
 */
package com.breren.renar.admin.ui.about

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.breren.renar.admin.model.about.AboutInfo
import com.breren.renar.admin.model.update.BuildKind
import com.breren.renar.admin.model.update.UpdateView
import com.breren.renar.admin.ui.R
import com.breren.renar.admin.ui.shared.LocalAdminPalette
import com.breren.renar.admin.ui.shared.TestTags
import com.breren.renar.admin.ui.update.UpdateActions
import com.breren.renar.admin.ui.update.UpdateSection

/** About renar admin. */
@Composable
fun AboutScreen(
    info: AboutInfo,
    update: UpdateView,
    actions: AboutActions,
    updateActions: UpdateActions,
) {
    Column(
        modifier =
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(24.dp)
                .testTag(TestTags.ABOUT),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        TextButton(onClick = actions::back) { Text(stringResource(R.string.action_back)) }
        Text(stringResource(R.string.about_title), style = MaterialTheme.typography.headlineSmall)
        Text(stringResource(R.string.app_description), style = MaterialTheme.typography.bodyMedium)
        Text(stringResource(R.string.about_version, info.version, info.versionCode))
        Text(buildText(info.build), color = MaterialTheme.colorScheme.onSurfaceVariant)
        HorizontalDivider()
        Labelled(stringResource(R.string.about_author), "${info.author} <${info.authorEmail}>")
        Publisher(info, actions)
        HorizontalDivider()
        Labelled(stringResource(R.string.about_license), info.license)
        TextButton(onClick = actions::readLicense) { Text(stringResource(R.string.about_read_license)) }
        Text(stringResource(R.string.about_third_party), style = MaterialTheme.typography.titleSmall)
        info.thirdParty.forEach { Text("${it.name}: ${it.license}", style = MaterialTheme.typography.bodySmall) }
        HorizontalDivider()
        Links(info, actions)
        HorizontalDivider()
        UpdateSection(update, updateActions)
    }
}

@Composable
private fun buildText(build: BuildKind): String =
    when (build) {
        is BuildKind.Release -> stringResource(R.string.about_build_release, build.target)
        BuildKind.Source -> stringResource(R.string.about_build_source)
    }

@Composable
private fun Labelled(
    label: String,
    value: String,
) {
    Column {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value)
    }
}

/** Breren's original logo with its name, linking to its site. */
@Composable
private fun Publisher(
    info: AboutInfo,
    actions: AboutActions,
) {
    val logo = if (LocalAdminPalette.current.isDark) R.drawable.breren_logo_dark else R.drawable.breren_logo_light
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Image(
            painterResource(logo),
            contentDescription = stringResource(R.string.about_breren_logo),
            modifier = Modifier.size(56.dp),
        )
        TextButton(onClick = { actions.openLink(info.companyUrl) }) { Text(stringResource(R.string.about_made_by)) }
    }
}

@Composable
private fun Links(
    info: AboutInfo,
    actions: AboutActions,
) {
    Text(stringResource(R.string.about_links), style = MaterialTheme.typography.titleSmall)
    listOf(
        R.string.about_source to info.links.source,
        R.string.about_releases to info.links.releases,
        R.string.about_releases_gitlab to info.links.gitlabReleases,
        R.string.about_releases_codeberg to info.links.codebergReleases,
        R.string.about_changelog to info.links.changelog,
        R.string.about_issues to info.links.issues,
    ).forEach { (label, url) ->
        TextButton(
            onClick = { actions.openLink(url) },
            modifier = Modifier.fillMaxWidth(),
        ) { Text(stringResource(label)) }
    }
}

/** The full license text, scrollable. */
@Composable
fun LicenseScreen(
    text: String,
    onBack: () -> Unit,
) {
    Column(
        modifier =
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(24.dp)
                .testTag(TestTags.LICENSE),
    ) {
        TextButton(onClick = onBack) { Text(stringResource(R.string.action_back)) }
        Text(text, style = MaterialTheme.typography.bodySmall)
    }
}
