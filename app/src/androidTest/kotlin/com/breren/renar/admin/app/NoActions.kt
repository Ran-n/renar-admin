/*
+ Authors: 	Ran# <ran.hash@proton.me>
+ Created: 	2026/12/01 11:18:03.156337
+ Revised: 	2026/12/08 17:15:03.538879
*/

/*
 * Screen actions that do nothing, for drawing screens alone (ScreenshotTest).
 */
package com.breren.renar.admin.app

import com.breren.renar.admin.ui.about.AboutActions
import com.breren.renar.admin.ui.lock.LockActions
import com.breren.renar.admin.ui.update.UpdateActions
import com.breren.renar.admin.ui.workspace.SwitchActions

/** Every action a drawn-alone screen may take, ignored. */
object NoActions : LockActions, AboutActions, UpdateActions, SwitchActions {
    override fun unlock() = Unit

    override fun pairAgain() = Unit

    override fun scan() = Unit

    override fun openLink(url: String) = Unit

    override fun readLicense() = Unit

    override fun back() = Unit

    override fun update() = Unit

    override fun cancel() = Unit

    override fun skip() = Unit

    override fun hideBanner() = Unit

    override fun checkNow() = Unit

    override fun stopSkipping() = Unit

    override fun checkAutomatically() = Unit

    override fun checkOnlyByHand() = Unit

    override fun select(id: String) = Unit

    override fun forget(id: String) = Unit

    override fun lock() = Unit

    override fun showAbout() = Unit
}
