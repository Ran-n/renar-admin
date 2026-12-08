/*
+ Authors: 	Ran# <ran.hash@proton.me>
+ Created: 	2026/12/01 11:18:03.523218
+ Revised: 	2026/12/08 21:38:52.159584
*/

/*
 * The one screen. Keeps the window out of screenshots and the recent-apps
 * preview, hands itself to the key's unlock prompt and the installer, asks
 * for the camera and for files to upload, and draws :ui's AdminScreen from
 * the model's views. Back goes to the previous panel page, then asks before
 * closing. The page shown last is saved, so after process death the app
 * returns to it once unlocked.
 */
package com.breren.renar.admin.app

import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.breren.renar.admin.model.access.AccessState
import com.breren.renar.admin.platform.panel.FileCount
import com.breren.renar.admin.platform.panel.FileRequest
import com.breren.renar.admin.platform.panel.PanelHost
import com.breren.renar.admin.ui.shared.AdminTheme
import com.breren.renar.admin.ui.workspace.AdminScreen
import com.breren.renar.admin.ui.workspace.AdminScreenState
import com.breren.renar.admin.ui.workspace.AdminSlots
import com.breren.renar.admin.ui.workspace.Overlay
import java.io.IOException

/** The app's activity. */
class MainActivity : FragmentActivity() {
    private val container: AdminContainer
        get() = (application as AdminApplication).container

    internal val overlay = mutableStateOf(Overlay.NONE)
    internal val askingToClose = mutableStateOf(false)
    internal lateinit var camera: CameraPermission
    internal lateinit var webViews: WebViewHolder
    private var pendingFiles: ((Array<Uri>?) -> Unit)? = null
    private val licenseText: String by lazy(::readLicense)

    private val pickFiles =
        registerForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
            deliverFiles(uris.toTypedArray().takeIf { it.isNotEmpty() })
        }
    private val pickFile =
        registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            deliverFiles(uri?.let { arrayOf(it) })
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.setFlags(WindowManager.LayoutParams.FLAG_SECURE, WindowManager.LayoutParams.FLAG_SECURE)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) setRecentsScreenshotEnabled(false)
        enableEdgeToEdge()
        container.activities.current = this
        camera = CameraPermission(this, container.log.child("camera"))
        onBackPressedDispatcher.addCallback(this, BackPress())
        if (container.access.view.value.state == AccessState.Loading) {
            container.access.start(savedInstanceState?.getString(SAVED_PAGE))
        }
        val actions = AppActions(this, container)
        val host =
            PanelHost(
                PanelBridge(this, container.access, container.log.child("panel")) { webViews.renew() },
                ::chooseFiles,
                container.network,
                container.userAgentSuffix,
            )
        webViews = WebViewHolder(this, host)
        setContent { AdminTheme { Screen(actions) } }
    }

    override fun onResume() {
        super.onResume()
        camera.refresh()
        container.activities.front.resumed(this)
    }

    override fun onPause() {
        container.activities.front.paused(this)
        super.onPause()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        container.access.lastPageUrl?.let { outState.putString(SAVED_PAGE, it) }
    }

    override fun onDestroy() {
        if (container.activities.current === this) container.activities.current = null
        // Any way the window is closed for good (Close, the recents list) counts: the next open asks to unlock.
        if (isFinishing) {
            container.lockPolicy.closed()
            container.updateSchedule.stop()
            container.update.quit()
        }
        super.onDestroy()
    }

    @Composable
    private fun Screen(actions: AppActions) {
        val access by container.access.view.collectAsStateWithLifecycle()
        val update by container.update.view.collectAsStateWithLifecycle()
        LaunchedEffect(Unit) { container.updateSchedule.start() }
        val state = AdminScreenState(access, update, container.about, overlay.value, licenseText, askingToClose.value)
        val slots =
            AdminSlots(
                panel = { modifier ->
                    val server = access.servers.selected
                    val open = access.state as? AccessState.Open
                    if (server != null && open != null) PanelView(modifier, server, open, webViews)
                },
                camera = { modifier -> CameraSlot(modifier, this, container) },
            )
        AdminScreen(state, actions, slots)
    }

    // A field without `multiple` gets a picker for one file, so the page never receives more than it asked for.
    private fun chooseFiles(
        request: FileRequest,
        onChosen: (Array<Uri>?) -> Unit,
    ) {
        pendingFiles?.invoke(null)
        pendingFiles = onChosen
        val types = request.mimeTypes.toTypedArray()
        when (request.count) {
            FileCount.ONE -> pickFile.launch(types)
            FileCount.MANY -> pickFiles.launch(types)
        }
    }

    private fun deliverFiles(files: Array<Uri>?) {
        pendingFiles?.invoke(files)
        pendingFiles = null
    }

    private fun readLicense(): String =
        try {
            assets.open(LICENSE_ASSET).bufferedReader().use { it.readText() }
        } catch (error: IOException) {
            container.log.error("license_unreadable", error)
            ""
        }

    /** Back: closes About, leaves the camera, goes to the previous page, then asks before closing. */
    private inner class BackPress : OnBackPressedCallback(true) {
        override fun handleOnBackPressed() {
            val webView = webViews.current
            when {
                overlay.value == Overlay.LICENSE -> overlay.value = Overlay.ABOUT
                overlay.value == Overlay.ABOUT -> overlay.value = Overlay.NONE
                container.access.view.value.state == AccessState.Scanning -> container.access.cancelScan()
                webView != null && webView.canGoBack() -> webView.goBack()
                else -> askingToClose.value = true
            }
        }
    }

    private companion object {
        const val SAVED_PAGE = "page"
        const val LICENSE_ASSET = "LICENSE"
    }
}
