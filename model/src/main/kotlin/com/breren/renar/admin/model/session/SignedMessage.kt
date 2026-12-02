/*
+ Authors: 	Ran# <ran.hash@proton.me>
+ Created: 	2026/12/01 11:18:07.096093
+ Revised: 	2026/12/01 11:18:07.096093
*/

/*
 * The bytes the phone signs to get a panel session, exactly as renar-backend
 * checks them (users/admin_devices.py, signed_message): the prefix, the Host
 * header of the request, the device id and the challenge, joined by NUL
 * bytes. The host is signed so a fake server can't relay a challenge to the
 * real one. The signature itself is made by :platform (DeviceKeys).
 */
package com.breren.renar.admin.model.session

/** What a phone signs for one challenge. */
object SignedMessage {
    const val PREFIX = "renar-admin-phone"
    private const val SEPARATOR: Byte = 0

    /** `renar-admin-phone \0 host \0 deviceId \0 challenge`, UTF-8. */
    fun bytes(
        hostHeader: String,
        deviceId: Int,
        challenge: String,
    ): ByteArray =
        listOf(PREFIX, hostHeader, deviceId.toString(), challenge)
            .map { it.toByteArray(Charsets.UTF_8) }
            .reduce { joined, part -> joined + SEPARATOR + part }
}
