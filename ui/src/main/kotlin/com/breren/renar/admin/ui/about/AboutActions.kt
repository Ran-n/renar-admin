/*
+ Authors: 	Ran# <ran.hash@proton.me>
+ Created: 	2026/12/01 11:18:09.210556
+ Revised: 	2026/12/01 11:18:09.210556
*/

/*
 * What About can do besides updates (dispatched by app/AppActions.kt).
 */
package com.breren.renar.admin.ui.about

/** What About can do besides updates. */
interface AboutActions {
    fun openLink(url: String)

    fun readLicense()

    fun back()
}
