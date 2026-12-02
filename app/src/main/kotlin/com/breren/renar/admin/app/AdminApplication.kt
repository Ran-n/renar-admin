/*
+ Authors: 	Ran# <ran.hash@proton.me>
+ Created: 	2026/12/01 11:18:03.421402
+ Revised: 	2026/12/01 11:18:03.421402
*/

/*
 * The process: builds the container once and watches the app go to the
 * background and come back, to lock it after five minutes away (the model's
 * LockPolicy decides). Tests subclass it to replace parts of the container
 * (androidTest/.../TestAdminApplication.kt).
 */
package com.breren.renar.admin.app

import android.app.Application
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner

/** renar admin's application object. */
open class AdminApplication : Application() {
    /** Every long-lived object, built on first use. */
    val container: AdminContainer by lazy { AdminContainer(this, config()) }

    /** What to build the container with; tests override it. */
    protected open fun config(): ContainerConfig = ContainerConfig()

    override fun onCreate() {
        super.onCreate()
        ProcessLifecycleOwner.get().lifecycle.addObserver(LockWatcher())
        container.log.info("started", "version" to BuildConfig.VERSION_NAME, "debug" to BuildConfig.DEBUG)
    }

    /** Background and foreground for the lock timeout. */
    private inner class LockWatcher : DefaultLifecycleObserver {
        override fun onStop(owner: LifecycleOwner) {
            container.lockPolicy.wentToBackground()
        }

        override fun onStart(owner: LifecycleOwner) {
            if (container.lockPolicy.cameBackNeedsLock()) container.access.relock()
        }
    }
}
