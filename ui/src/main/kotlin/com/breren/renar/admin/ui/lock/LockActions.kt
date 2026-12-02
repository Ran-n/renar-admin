/*
+ Authors: 	Ran# <ran.hash@proton.me>
+ Created: 	2026/12/01 11:18:09.266768
+ Revised: 	2026/12/01 11:18:09.266768
*/

/*
 * What the locked screen can do (dispatched by app/AppActions.kt to AccessController).
 */
package com.breren.renar.admin.ui.lock

/** What the locked screen can do. */
interface LockActions {
    fun unlock()

    fun pairAgain()

    fun scan()
}
