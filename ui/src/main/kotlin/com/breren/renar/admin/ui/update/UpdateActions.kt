/*
+ Authors: 	Ran# <ran.hash@proton.me>
+ Created: 	2026/12/01 11:18:09.483461
+ Revised: 	2026/12/01 11:18:09.483461
*/

/*
 * What the update controls do (dispatched by app/UpdateDispatch.kt to UpdateController).
 */
package com.breren.renar.admin.ui.update

/** What the update controls do (UpdateController). */
interface UpdateActions {
    fun update()

    fun cancel()

    fun skip()

    fun hideBanner()

    fun checkNow()

    fun stopSkipping()

    fun checkAutomatically()

    fun checkOnlyByHand()
}
