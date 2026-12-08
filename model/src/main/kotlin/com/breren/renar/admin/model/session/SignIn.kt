/*
+ Authors: 	Ran# <ran.hash@proton.me>
+ Created: 	2026/12/01 11:18:07.143085
+ Revised: 	2026/12/08 17:46:09.084679
*/

/*
 * The two things a phone does with a panel: pair once (make a key, send its
 * public half with the code from the QR) and sign in each time (ask for a
 * challenge, sign it after the person unlocks, hand the session cookie to
 * the web view). Called by access/AccessController.kt; the ports are in
 * Ports.kt.
 */
package com.breren.renar.admin.model.session

import com.breren.renar.admin.model.logging.Logger
import com.breren.renar.admin.model.pairing.PairingInvite
import com.breren.renar.admin.model.servers.PairedServer

/** Pairs this phone with the panel an invite names. */
class Pairing(
    private val keys: DeviceKeys,
    private val api: PanelApi,
    private val phone: PhoneIdentity,
    private val log: Logger,
) {
    /**
     * Makes a key, pairs it and returns the new server. On any failure, a
     * cancel included, the key is deleted and the failure is thrown on.
     */
    suspend fun pair(invite: PairingInvite): PairedServer {
        val id = phone.newServerId()
        val alias = KEY_ALIAS_PREFIX + id
        log.info("pairing_started", "server" to invite.server.origin)
        val publicKey = keys.create(alias)
        var deviceId: Int? = null
        try {
            deviceId =
                api.pair(invite.server, invite.cloudflare, PanelContract.pairBody(invite.code, phone.name, publicKey))
        } catch (error: ApiException) {
            log.warn("pairing_refused", "server" to invite.server.origin, "failure" to error.failure)
            throw error
        } finally {
            if (deviceId == null) keys.delete(alias)
        }
        log.info("pairing_done", "server" to invite.server.origin, "device_id" to deviceId)
        return PairedServer(id, invite.server, deviceId, alias, invite.cloudflare)
    }

    companion object {
        const val KEY_ALIAS_PREFIX = "renar-admin-server-"
    }
}

/** What the phone tells a panel about itself, and where new server ids come from. */
interface PhoneIdentity {
    /** The name the panel's Phones page shows (the phone's model). */
    val name: String

    /** A new, unique id for a paired server. */
    fun newServerId(): String
}

/** Signs this phone in to a paired panel. */
class SignIn(
    private val keys: DeviceKeys,
    private val api: PanelApi,
    private val cookies: SessionCookies,
    private val log: Logger,
) {
    /** Gets a challenge, signs it (the person unlocks), opens a session and installs its cookie; throws on failure. */
    suspend fun into(server: PairedServer) {
        log.info("sign_in_started", "server" to server.address.origin, "device_id" to server.deviceId)
        val challenge = api.challenge(server)
        val message = SignedMessage.bytes(server.address.hostHeader, server.deviceId, challenge)
        val signature = keys.sign(server.keyAlias, message)
        val cookie = api.openSession(server, PanelContract.sessionBody(server.deviceId, challenge, signature))
        cookies.install(server, cookie)
        log.info("sign_in_done", "server" to server.address.origin, "device_id" to server.deviceId)
    }
}
