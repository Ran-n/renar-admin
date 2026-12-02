/*
+ Authors: 	Ran# <ran.hash@proton.me>
+ Created: 	2026/12/01 11:18:08.608559
+ Revised: 	2026/12/01 11:18:08.608559
*/

/*
 * What a failed request means for the person: no network, a server that
 * can't be reached, or a certificate that isn't trusted (never skipped).
 * Shared by the panel calls (OkHttpPanelApi) and the updater
 * (ServerUpdateSource); the web view has its own codes (PanelWebViewClient).
 */
package com.breren.renar.admin.platform.network

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.breren.renar.admin.model.session.NetworkFailure
import com.breren.renar.admin.model.update.NetworkReason
import java.io.IOException
import java.io.InterruptedIOException
import java.net.UnknownHostException
import java.security.cert.CertificateException
import javax.net.ssl.SSLException
import javax.net.ssl.SSLHandshakeException
import javax.net.ssl.SSLPeerUnverifiedException

/** Whether the phone has a working network now. */
fun interface NetworkStatus {
    fun isOnline(): Boolean

    companion object {
        /** The system's view: an active network that reaches the internet. */
        fun of(context: Context): NetworkStatus {
            val manager = context.getSystemService(ConnectivityManager::class.java)
            return NetworkStatus {
                val capabilities = manager?.getNetworkCapabilities(manager.activeNetwork)
                capabilities?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
            }
        }
    }
}

/** Sorts request failures. */
class HttpFailures(
    private val network: NetworkStatus,
) {
    /** The kind of failure [error] is, for the panel's messages. */
    fun panelFailure(error: IOException): NetworkFailure =
        when {
            isCertificate(error) -> NetworkFailure.CERTIFICATE
            !network.isOnline() -> NetworkFailure.NO_NETWORK
            else -> NetworkFailure.UNREACHABLE
        }

    /** The short reason [error] gives, for the updater's messages. */
    fun updateReason(error: IOException): NetworkReason =
        when {
            error is CleartextRefused -> NetworkReason.NotHttps
            isCertificate(error) -> NetworkReason.SecureConnectionFailed
            error is UnknownHostException -> NetworkReason.NotFound
            error is InterruptedIOException -> NetworkReason.TimedOut
            error is SSLException -> NetworkReason.SecureConnectionFailed
            else -> NetworkReason.ConnectionFailed
        }

    private fun isCertificate(error: IOException): Boolean =
        error is SSLHandshakeException ||
            error is SSLPeerUnverifiedException ||
            generateSequence<Throwable>(error) { it.cause }.any { it is CertificateException }
}
