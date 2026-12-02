/*
+ Authors: 	Ran# <ran.hash@proton.me>
+ Created: 	2026/12/01 11:18:06.624946
+ Revised: 	2026/12/01 11:18:06.624946
*/

/*
 * What the app shows, as one value: the step of getting into the panel
 * (AccessState) and the paired servers (for the switch at the top). Made by
 * AccessController; drawn by :ui (AdminScreen).
 */
package com.breren.renar.admin.model.access

import com.breren.renar.admin.model.servers.ServerList

/** The step the app is at. */
sealed interface AccessState {
    /** Reading the saved servers. */
    data object Loading : AccessState

    /** No pairing to use: "Scan the code from the panel's Phones page", with why the last try failed, if it did. */
    data class Welcome(
        val problem: Problem? = null,
    ) : AccessState

    /** The camera is looking for a pairing code. */
    data object Scanning : AccessState

    /** Making the key and pairing with the server. */
    data object Pairing : AccessState

    /** A server is paired but no session is open: unlock to sign in, with why the last try failed, if it did. */
    data class Locked(
        val problem: Problem? = null,
    ) : AccessState

    /** Asking the person to unlock and signing in. */
    data object Unlocking : AccessState

    /**
     * The panel is open at [url]; [visit] grows each time the page must be
     * (re)loaded; [problem] is why the page couldn't load, if it couldn't.
     */
    data class Open(
        val url: String,
        val visit: Int,
        val problem: Problem? = null,
    ) : AccessState
}

/** Everything the screen draws: the step and the servers. */
data class AccessView(
    val state: AccessState,
    val servers: ServerList,
)
