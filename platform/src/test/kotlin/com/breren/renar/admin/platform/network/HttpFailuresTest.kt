/*
+ Authors: 	Ran# <ran.hash@proton.me>
+ Created: 	2026/12/08 19:45:48.099008
+ Revised: 	2026/12/08 19:45:48.099008
*/

/*
 * Request failures sorted for the messages: a certificate problem is one
 * whatever the network, the rest depend on whether the phone is online
 * (panel) or on the kind of error (updater).
 */
package com.breren.renar.admin.platform.network

import com.breren.renar.admin.model.session.NetworkFailure
import com.breren.renar.admin.model.update.NetworkReason
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.security.cert.CertificateException
import javax.net.ssl.SSLException
import javax.net.ssl.SSLHandshakeException
import javax.net.ssl.SSLPeerUnverifiedException

class HttpFailuresTest {
    private val online = HttpFailures { true }
    private val offline = HttpFailures { false }

    @Test
    fun `a certificate problem is one even offline`() {
        listOf(
            SSLHandshakeException("bad"),
            SSLPeerUnverifiedException("bad"),
            IOException("wrapped", CertificateException("expired")),
        ).forEach {
            assertEquals(NetworkFailure.CERTIFICATE, offline.panelFailure(it))
            assertEquals(NetworkReason.SecureConnectionFailed, online.updateReason(it))
        }
    }

    @Test
    fun `the panel's other failures depend on the network`() {
        assertEquals(NetworkFailure.NO_NETWORK, offline.panelFailure(IOException("down")))
        assertEquals(NetworkFailure.UNREACHABLE, online.panelFailure(UnknownHostException("x")))
    }

    @Test
    fun `the updater names each kind of error`() {
        assertEquals(NetworkReason.NotHttps, online.updateReason(CleartextRefused()))
        assertEquals(NetworkReason.NotFound, online.updateReason(UnknownHostException("x")))
        assertEquals(NetworkReason.TimedOut, online.updateReason(SocketTimeoutException()))
        assertEquals(NetworkReason.SecureConnectionFailed, online.updateReason(SSLException("reset")))
        assertEquals(NetworkReason.ConnectionFailed, online.updateReason(IOException("reset")))
    }
}
