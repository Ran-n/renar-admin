/*
+ Authors: 	Ran# <ran.hash@proton.me>
+ Created: 	2026/12/01 11:18:09.608586
+ Revised: 	2026/12/01 11:18:09.608586
*/

/*
 * What the server switch's menu does (dispatched by app/AppActions.kt).
 */
package com.breren.renar.admin.ui.workspace

/** What the switch's menu does. */
interface SwitchActions {
    fun select(id: String)

    fun scan()

    fun forget(id: String)

    fun lock()

    fun showAbout()
}
