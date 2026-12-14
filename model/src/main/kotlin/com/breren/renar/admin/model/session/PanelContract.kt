/*
+ Authors: 	Ran# <ran.hash@proton.me>
+ Created: 	2026/12/01 11:18:07.013557
+ Revised: 	2026/12/14 19:34:10.830974
*/

/*
 * The JSON of the three phone routes of renar-backend
 * (routers/admin/devices.py): pair, challenge and session. Requests are
 * built and answers read here, so their shapes are tested on the JVM and
 * :platform (OkHttpPanelApi) only moves bytes.
 */
package com.breren.renar.admin.model.session

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import java.util.Base64

/** Paths, request bodies and answer parsing of the phone routes. */
object PanelContract {
    const val PAIR_PATH = "/devices/pair"
    const val CHALLENGE_PATH = "/devices/challenge"
    const val SESSION_PATH = "/devices/session"
    const val SESSION_COOKIE = "renar_admin"
    const val LOGIN_PATH = "/login"

    /** The backend's limit on a phone's name. */
    const val MAX_NAME_LENGTH = 200

    private val json = Json { ignoreUnknownKeys = true }

    @Serializable
    private data class PairBody(
        val code: String,
        val name: String,
        @SerialName("public_key") val publicKey: String,
    )

    @Serializable
    private data class ChallengeBody(
        @SerialName("device_id") val deviceId: Int,
    )

    @Serializable
    private data class SessionBody(
        @SerialName("device_id") val deviceId: Int,
        val challenge: String,
        val signature: String,
    )

    @Serializable
    private data class PairAnswer(
        @SerialName("device_id") val deviceId: Int,
    )

    @Serializable
    private data class ChallengeAnswer(
        val challenge: String,
    )

    /** base64url without padding, as the backend reads keys and signatures. */
    fun base64Url(bytes: ByteArray): String = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)

    /**
     * The pairing request: the code from the QR, the phone's name (cut to the
     * backend's limit) and its public key (DER).
     */
    fun pairBody(
        code: String,
        phoneName: String,
        publicKeyDer: ByteArray,
    ): String =
        json.encodeToString(
            PairBody.serializer(),
            PairBody(code, cutToLimit(phoneName), base64Url(publicKeyDer)),
        )

    /** [name] cut to [MAX_NAME_LENGTH] characters as the backend counts them (code points), never inside one. */
    private fun cutToLimit(name: String): String =
        if (name.codePointCount(0, name.length) <= MAX_NAME_LENGTH) {
            name
        } else {
            name.substring(0, name.offsetByCodePoints(0, MAX_NAME_LENGTH))
        }

    fun challengeBody(deviceId: Int): String = json.encodeToString(ChallengeBody.serializer(), ChallengeBody(deviceId))

    /** The session request, carrying the DER ECDSA signature of [SignedMessage]. */
    fun sessionBody(
        deviceId: Int,
        challenge: String,
        signatureDer: ByteArray,
    ): String = json.encodeToString(SessionBody.serializer(), SessionBody(deviceId, challenge, base64Url(signatureDer)))

    /** The device id in a pairing answer; [UnreadableAnswer] otherwise. */
    fun deviceId(answer: String): Int = decode(answer) { json.decodeFromString(PairAnswer.serializer(), it).deviceId }

    /** The challenge in a challenge answer; [UnreadableAnswer] otherwise. */
    fun challenge(answer: String): String =
        decode(answer) { json.decodeFromString(ChallengeAnswer.serializer(), it).challenge }

    private fun <T> decode(
        answer: String,
        read: (String) -> T,
    ): T =
        try {
            read(answer)
        } catch (error: SerializationException) {
            throw UnreadableAnswer(error)
        } catch (error: IllegalArgumentException) {
            throw UnreadableAnswer(error)
        }

    /** An answer that isn't the JSON the contract promises. */
    class UnreadableAnswer(
        cause: Throwable,
    ) : Exception("the server's answer isn't the expected JSON", cause)
}
