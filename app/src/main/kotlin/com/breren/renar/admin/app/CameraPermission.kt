/*
+ Authors: 	Ran# <ran.hash@proton.me>
+ Created: 	2026/12/08 17:23:40.237805
+ Revised: 	2026/12/08 17:23:40.237805
*/

/*
 * The camera permission for scanning: granted, still to ask, or blocked (the
 * person refused and Android won't ask again, so only the app's system
 * settings page can allow it). Re-read whenever the app comes back to the
 * front, so allowing it in Settings takes effect on return.
 */
package com.breren.renar.admin.app

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import com.breren.renar.admin.model.logging.Logger

/** Where the camera permission stands. */
enum class CameraAccess { GRANTED, ASK, BLOCKED }

/** Asks for the camera, tells a refusal Android won't ask about again apart, and opens the app's settings. */
class CameraPermission(
    private val activity: ComponentActivity,
    private val log: Logger,
) {
    private val access = mutableStateOf(if (granted()) CameraAccess.GRANTED else CameraAccess.ASK)
    val state: State<CameraAccess> = access

    private val request =
        activity.registerForActivityResult(ActivityResultContracts.RequestPermission()) { allowed ->
            access.value =
                when {
                    allowed -> CameraAccess.GRANTED
                    activity.shouldShowRequestPermissionRationale(CAMERA) -> CameraAccess.ASK
                    else -> CameraAccess.BLOCKED
                }
            log.info("camera_permission", "access" to access.value)
        }

    /** Shows Android's request (it answers at once, refused, when the camera is blocked). */
    fun ask() = request.launch(CAMERA)

    /** Re-reads the permission: the person may have allowed it in Settings meanwhile. */
    fun refresh() {
        if (granted()) access.value = CameraAccess.GRANTED
    }

    /** Opens this app's page in the system settings, where the camera can be allowed. */
    fun openSettings() {
        val page =
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", activity.packageName, null))
        try {
            activity.startActivity(page)
        } catch (error: ActivityNotFoundException) {
            log.error("app_settings_unavailable", error)
            activity.startActivity(Intent(Settings.ACTION_SETTINGS))
        }
    }

    private fun granted() = activity.checkSelfPermission(CAMERA) == PackageManager.PERMISSION_GRANTED

    private companion object {
        const val CAMERA = Manifest.permission.CAMERA
    }
}
