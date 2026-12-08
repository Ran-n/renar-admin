/*
+ Authors: 	Ran# <ran.hash@proton.me>
+ Created: 	2026/12/01 11:18:09.384832
+ Revised: 	2026/12/08 19:20:22.785585
*/

/*
 * Pieces every screen uses: the centred screen layout, the problem card
 * with its remedy button, and the test tags the rendered tests find
 * controls by.
 */
package com.breren.renar.admin.ui.shared

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.breren.renar.admin.model.access.Problem
import com.breren.renar.admin.model.access.Remedy
import com.breren.renar.admin.ui.R

/** A full-screen column, centred, scrolling when it doesn't fit, at most 560 dp wide. */
@Composable
fun CenteredScreen(
    tag: String,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier =
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(24.dp)
                .testTag(tag),
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(
            modifier = Modifier.widthIn(max = 560.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            content = content,
        )
    }
}

/** A problem's sentence and the button for its remedy ([remedy] when a screen can only offer another). */
@Composable
fun ProblemCard(
    problem: Problem,
    remedy: Remedy = problem.remedy,
    onRemedy: (Remedy) -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth().testTag(TestTags.PROBLEM),
        colors =
            CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.errorContainer,
                contentColor = MaterialTheme.colorScheme.onErrorContainer,
            ),
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(stringResource(problemText(problem)), style = MaterialTheme.typography.bodyLarge)
            Button(onClick = { onRemedy(remedy) }, modifier = Modifier.testTag(TestTags.REMEDY)) {
                Text(stringResource(remedyText(remedy)))
            }
        }
    }
}

private fun remedyText(remedy: Remedy): Int =
    when (remedy) {
        Remedy.RETRY -> R.string.action_retry
        Remedy.SCAN_AGAIN -> R.string.action_scan_again
        Remedy.PAIR_AGAIN -> R.string.action_pair_again
    }
