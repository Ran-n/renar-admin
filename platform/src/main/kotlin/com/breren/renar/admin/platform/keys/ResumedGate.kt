/*
+ Authors: 	Ran# <ran.hash@proton.me>
+ Created: 	2026/12/08 21:36:42.538945
+ Revised: 	2026/12/08 21:38:53.281490
*/

/*
 * Runs an action on the app's window once it is in front: at once when it
 * is, else when it next resumes. Android may block an activity started
 * from the background, and a confirmation nobody sees leaves the caller
 * waiting, so screens that must be seen (the install confirmation) wait
 * for the window instead. All calls come on the main thread.
 */
package com.breren.renar.admin.platform.keys

/** Actions waiting for a resumed [T]; [T] is the activity (a plain type, so tests need no Android). */
class ResumedGate<T : Any> {
    private var resumed: T? = null
    private val waiting = mutableListOf<(T) -> Unit>()

    /** [window] came to the front: runs what waited for it, in order. */
    fun resumed(window: T) {
        resumed = window
        val ready = waiting.toList()
        waiting.clear()
        ready.forEach { it(window) }
    }

    /** [window] left the front. */
    fun paused(window: T) {
        if (resumed === window) resumed = null
    }

    /** Runs [action] now if a window is in front, else when one is; the result drops it if it hasn't run. */
    fun whenResumed(action: (T) -> Unit): () -> Unit {
        resumed?.let {
            action(it)
            return {}
        }
        waiting += action
        return { waiting -= action }
    }
}
