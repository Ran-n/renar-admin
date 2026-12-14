/*
+ Authors: 	Ran# <ran.hash@proton.me>
+ Created: 	2026/12/01 11:18:03.456805
+ Revised: 	2026/12/14 20:30:39.151396
*/

/*
 * The composition root: the only place that knows every concrete type. It
 * builds the model's controllers with :platform's implementations, once per
 * process (AdminApplication holds it). Instrumented tests replace the parts
 * that need a person or the internet (the key's fingerprint prompt, the
 * updater's forges, keys and installer) through ContainerConfig.
 */
package com.breren.renar.admin.app

import android.content.Context
import com.breren.renar.admin.model.about.AboutInfo
import com.breren.renar.admin.model.access.AccessController
import com.breren.renar.admin.model.access.AccessServices
import com.breren.renar.admin.model.access.ServerBook
import com.breren.renar.admin.model.lock.LockPolicy
import com.breren.renar.admin.model.logging.LogLevel
import com.breren.renar.admin.model.logging.Logger
import com.breren.renar.admin.model.pairing.PairingInviteReader
import com.breren.renar.admin.model.pairing.TransportPolicy
import com.breren.renar.admin.model.session.DeviceKeys
import com.breren.renar.admin.model.session.Pairing
import com.breren.renar.admin.model.session.SignIn
import com.breren.renar.admin.model.update.AppInstaller
import com.breren.renar.admin.model.update.BuildKind
import com.breren.renar.admin.model.update.Forge
import com.breren.renar.admin.model.update.Forges
import com.breren.renar.admin.model.update.RunningCopy
import com.breren.renar.admin.model.update.UpdateController
import com.breren.renar.admin.model.update.UpdateFolder
import com.breren.renar.admin.model.update.UpdateSchedule
import com.breren.renar.admin.model.update.Updater
import com.breren.renar.admin.model.update.VerifiedDownload
import com.breren.renar.admin.model.update.Version
import com.breren.renar.admin.model.update.signature.ReleaseKey
import com.breren.renar.admin.model.update.signature.ReleaseKeys
import com.breren.renar.admin.platform.device.AndroidPhoneIdentity
import com.breren.renar.admin.platform.device.MonotonicClock
import com.breren.renar.admin.platform.device.PreferencesUpdateSettingsStore
import com.breren.renar.admin.platform.device.WallClock
import com.breren.renar.admin.platform.install.PackageInstallerAppInstaller
import com.breren.renar.admin.platform.keys.ActivityHolder
import com.breren.renar.admin.platform.keys.BiometricSigner
import com.breren.renar.admin.platform.keys.KeystoreDeviceKeys
import com.breren.renar.admin.platform.logging.AndroidLogSink
import com.breren.renar.admin.platform.network.ForgeUpdateSource
import com.breren.renar.admin.platform.network.HttpClients
import com.breren.renar.admin.platform.network.HttpFailures
import com.breren.renar.admin.platform.network.NetworkStatus
import com.breren.renar.admin.platform.network.OkHttpPanelApi
import com.breren.renar.admin.platform.network.UpdateHttp
import com.breren.renar.admin.platform.panel.PanelDownloads
import com.breren.renar.admin.platform.panel.PanelWebViewFactory
import com.breren.renar.admin.platform.panel.WebViewSessionCookies
import com.breren.renar.admin.platform.scanner.QrScanner
import com.breren.renar.admin.platform.storage.EncryptedServerRepository
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import java.io.File

/** What a test may replace; release builds use the defaults. */
@Suppress("LongParameterList") // over 4 parameters: the tests' parameter object
class ContainerConfig(
    val keys: ((ActivityHolder, Logger) -> DeviceKeys)? = null,
    val releaseTarget: String = BuildConfig.RELEASE_TARGET,
    val releaseKeys: List<ReleaseKey> = ReleaseKeys.BUILT_IN,
    val forges: List<Forge> = Forges.DEFAULT,
    val installer: ((Context, ActivityHolder, Logger) -> AppInstaller)? = null,
)

/** Every long-lived object of the app, wired once. */
class AdminContainer(
    context: Context,
    config: ContainerConfig,
) {
    private val app = context.applicationContext

    // the handler logs a failure no flow caught (they catch their own) instead of letting it close the app
    private val scope =
        CoroutineScope(
            SupervisorJob() + Dispatchers.Main.immediate +
                CoroutineExceptionHandler { _, error -> log.error("coroutine_failed", error) },
        )
    private val transport = if (BuildConfig.DEBUG) TransportPolicy.HTTP_ALLOWED else TransportPolicy.HTTPS_ONLY
    private val userAgent = "renar-admin/${BuildConfig.VERSION_NAME}"
    private val failures = HttpFailures(NetworkStatus.of(app))

    val log: Logger = Logger.root(AndroidLogSink(if (BuildConfig.DEBUG) LogLevel.DEBUG else LogLevel.INFO))
    val activities = ActivityHolder()
    val network: NetworkStatus = NetworkStatus.of(app)
    val cookies = WebViewSessionCookies(app, log.child("cookies"))
    val scanner = QrScanner(log.child("scanner"))
    val panels = PanelWebViewFactory(PanelDownloads(app, transport, log.child("downloads")), log.child("panel"))
    val lockPolicy = LockPolicy(MonotonicClock)
    val userAgentSuffix: String = userAgent

    private val keys: DeviceKeys =
        config.keys?.invoke(activities, log.child("keys"))
            ?: KeystoreDeviceKeys(app.packageManager, BiometricSigner(activities, log.child("keys")), log.child("keys"))

    val access: AccessController = buildAccess()

    private val copy =
        RunningCopy(
            build = BuildKind.of(config.releaseTarget, log.child("update")),
            version =
                Version.parse(BuildConfig.VERSION_NAME)
                    ?: error("the build's version isn't semver: ${BuildConfig.VERSION_NAME}"),
            keys = config.releaseKeys,
        )
    private val updateFolder = File(app.cacheDir, "updates")

    val update: UpdateController = buildUpdate(config)
    val updateSchedule = UpdateSchedule(update, scope)

    val about = AboutInfo(BuildConfig.VERSION_NAME, BuildConfig.VERSION_CODE.toLong(), copy.build)

    private fun buildAccess(): AccessController {
        val api = OkHttpPanelApi(HttpClients.calls(userAgent, transport), failures, log.child("api"))
        val repository = EncryptedServerRepository(File(app.noBackupFilesDir, "servers.bin"), log.child("storage"))
        val services =
            AccessServices(
                book = ServerBook(repository, keys, log.child("servers")),
                pairing = Pairing(keys, api, AndroidPhoneIdentity(), log.child("pairing")),
                signIn = SignIn(keys, api, cookies, log.child("session")),
                cookies = cookies,
            )
        return AccessController(PairingInviteReader(transport), services, scope, log.child("access"))
    }

    private fun buildUpdate(config: ContainerConfig): UpdateController {
        val updateLog = log.child("update")
        val http =
            UpdateHttp(
                HttpClients.updateChecks(userAgent, transport),
                HttpClients.downloads(userAgent, transport),
                failures,
            )
        val source = ForgeUpdateSource(http, updateLog)
        val installer =
            config.installer?.invoke(app, activities, updateLog)
                ?: PackageInstallerAppInstaller(app, activities, updateLog)
        val download = VerifiedDownload(updateFolder, MonotonicClock, updateLog)
        val updater = Updater(copy, config.forges, source, download, installer, updateLog)
        val store = PreferencesUpdateSettingsStore(app.getSharedPreferences("updates", Context.MODE_PRIVATE))
        UpdateFolder.sweep(updateFolder, WallClock, updateLog)
        return UpdateController(updater, copy, store, scope, WallClock, updateLog)
    }
}
