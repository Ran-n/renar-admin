/*
+ Authors: 	Ran# <ran.hash@proton.me>
+ Created: 	2026/12/01 11:18:09.571903
+ Revised: 	2026/12/08 17:01:06.530833
*/

/*
 * The bar at the top of the panel: which server is open, in green for
 * production and amber for development (so a change never lands on the
 * wrong one), and its menu: switch to another paired server, pair another,
 * forget this one on the phone, lock now, About. Actions go to
 * AccessController (switch, forget, lock, scan) and the shell (About).
 */
package com.breren.renar.admin.ui.workspace

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.breren.renar.admin.model.servers.ServerKind
import com.breren.renar.admin.model.servers.ServerList
import com.breren.renar.admin.ui.R
import com.breren.renar.admin.ui.shared.LocalAdminPalette
import com.breren.renar.admin.ui.shared.TestTags

/** The coloured bar naming the selected server, with its menu; [lock] adds Lock now (null: nothing to lock). */
@Composable
fun ServerSwitch(
    servers: ServerList,
    actions: SwitchActions,
    lock: (() -> Unit)?,
) {
    val selected = servers.selected ?: return
    val palette = LocalAdminPalette.current
    var open by remember { mutableStateOf(false) }
    Box(
        modifier = Modifier.fillMaxWidth().background(palette.kindColor(selected.kind)).testTag(TestTags.SERVER_SWITCH),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(kindName(selected.kind), color = palette.onKindColor(selected.kind), fontWeight = FontWeight.Bold)
                Text(
                    selected.label,
                    color = palette.onKindColor(selected.kind),
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            TextButton(onClick = { open = true }, modifier = Modifier.testTag(TestTags.SERVER_MENU)) {
                Text(stringResource(R.string.switch_menu), color = palette.onKindColor(selected.kind))
            }
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            SwitchMenu(servers, actions, lock) { open = false }
        }
    }
}

@Composable
private fun SwitchMenu(
    servers: ServerList,
    actions: SwitchActions,
    lock: (() -> Unit)?,
    close: () -> Unit,
) {
    val selected = servers.selected ?: return
    servers.servers.filter { it.id != selected.id }.forEach { server ->
        DropdownMenuItem(
            text = { Text("${kindName(server.kind)}: ${server.label}") },
            onClick = {
                close()
                actions.select(server.id)
            },
        )
    }
    MenuEntry(stringResource(R.string.switch_add), close, actions::scan)
    if (lock != null) MenuEntry(stringResource(R.string.switch_lock), close, lock)
    MenuEntry(stringResource(R.string.switch_forget, selected.label), close) { actions.forget(selected.id) }
    HorizontalDivider()
    MenuEntry(stringResource(R.string.switch_about), close, actions::showAbout)
}

@Composable
private fun MenuEntry(
    label: String,
    close: () -> Unit,
    action: () -> Unit,
) {
    DropdownMenuItem(
        text = { Text(label) },
        onClick = {
            close()
            action()
        },
    )
}

@Composable
private fun kindName(kind: ServerKind): String =
    stringResource(if (kind == ServerKind.PRODUCTION) R.string.switch_production else R.string.switch_development)
