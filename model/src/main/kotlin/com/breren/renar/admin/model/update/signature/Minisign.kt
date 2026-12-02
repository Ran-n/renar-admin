/*
+ Authors: 	Ran# <ran.hash@proton.me>
+ Created: 	2026/12/01 11:18:07.303358
+ Revised: 	2026/12/01 11:18:07.303358
*/

/*
 * Release signatures in minisign's format (jedisct1.github.io/minisign), so
 * anyone can check a download with `minisign -Vm <file> -P <key>`. A
 * `.minisig` holds four lines:
 *
 *   untrusted comment: signature from renar-admin-sign
 *   base64("ED" + key id + Ed25519 signature over the file's BLAKE2b-512 hash)
 *   trusted comment: renar-admin-release-v2 version:<v> file:<name> blake3:<hash>
 *   base64(Ed25519 signature over the first signature + the trusted comment)
 *
 * The updater checks the second signature and the trusted comment before it
 * downloads anything ([checkStatement]) and the first signature against the
 * bytes received ([checkFile]). Only the prehashed mode (`ED`) is read or
 * written. Signing is used only by tools/sign.
 */
package com.breren.renar.admin.model.update.signature

import org.bouncycastle.crypto.params.Ed25519PrivateKeyParameters
import org.bouncycastle.crypto.signers.Ed25519Signer
import java.util.Base64

/** A parsed `.minisig`. */
class Minisig(
    val keyId: ByteArray,
    val fileSignature: ByteArray,
    val trustedComment: String,
    val commentSignature: ByteArray,
)

/** Why a signature was refused. */
enum class SignatureProblem {
    /** The text isn't a prehashed minisign signature. */
    UNREADABLE,

    /** No trusted key made it (unknown key id, or a signature that doesn't hold). */
    NOT_SIGNED,

    /** Signed by a release key, but for another version, file or hash. */
    OTHER_RELEASE,

    /** The downloaded bytes aren't the ones signed. */
    OTHER_FILE,
}

/** A refused signature, with why (for the log; the person sees one sentence for all of them). */
class SignatureException(
    val problem: SignatureProblem,
    detail: String,
) : Exception("$problem: $detail")

/** Reading, checking and writing minisign signatures. */
object Minisign {
    const val COMMENT_TAG = "renar-admin-release-v2"
    const val UNTRUSTED_COMMENT = "untrusted comment: signature from renar-admin-sign"
    private const val UNTRUSTED_PREFIX = "untrusted comment: "
    private const val TRUSTED_PREFIX = "trusted comment: "
    private val PREHASHED = byteArrayOf('E'.code.toByte(), 'D'.code.toByte())
    const val SIGNATURE_BYTES = 64
    private const val LINES = 4

    /** The release statement a signature must carry for this version, file name and BLAKE3 hash. */
    fun trustedComment(
        version: String,
        fileName: String,
        blake3Hex: String,
    ): String = "$COMMENT_TAG version:$version file:$fileName blake3:${blake3Hex.lowercase()}"

    /** The parts of a `.minisig`; [SignatureException] (UNREADABLE) otherwise. */
    fun parse(text: String): Minisig {
        val lines = text.replace("\r\n", "\n").trim('\n').split('\n')
        if (lines.size != LINES) unreadable("${lines.size} lines instead of $LINES")
        val (untrusted, first, trusted) = lines
        val second = lines[LINES - 1]
        if (!untrusted.startsWith(UNTRUSTED_PREFIX)) unreadable("no untrusted comment line")
        if (!trusted.startsWith(TRUSTED_PREFIX)) unreadable("no trusted comment line")
        val blob = base64(first, "the signature line")
        if (blob.size !=
            PREHASHED.size + ReleaseKey.KEY_ID_BYTES + SIGNATURE_BYTES
        ) {
            unreadable("the signature line has the wrong length")
        }
        if (!blob.copyOfRange(0, PREHASHED.size).contentEquals(PREHASHED)) unreadable("not a prehashed (ED) signature")
        val commentSignature = base64(second, "the trusted comment's signature")
        if (commentSignature.size != SIGNATURE_BYTES) unreadable("the trusted comment's signature has the wrong length")
        val idEnd = PREHASHED.size + ReleaseKey.KEY_ID_BYTES
        return Minisig(
            keyId = blob.copyOfRange(PREHASHED.size, idEnd),
            fileSignature = blob.copyOfRange(idEnd, blob.size),
            trustedComment = trusted.removePrefix(TRUSTED_PREFIX),
            commentSignature = commentSignature,
        )
    }

    /**
     * Before the download: the signature is by one of [keys] and states this
     * version, file name and hash. Returns it with the key that signed it.
     */
    fun checkStatement(
        text: String,
        expected: Statement,
        keys: List<ReleaseKey>,
    ): Pair<Minisig, ReleaseKey> {
        val sig = parse(text)
        val key = keys.firstOrNull { it.keyId.contentEquals(sig.keyId) } ?: notSigned("unknown key id")
        val signed = sig.fileSignature + sig.trustedComment.toByteArray(Charsets.UTF_8)
        if (!verify(key, signed, sig.commentSignature)) notSigned("the trusted comment's signature doesn't hold")
        val wanted = trustedComment(expected.version, expected.fileName, expected.blake3Hex)
        if (sig.trustedComment != wanted) {
            throw SignatureException(SignatureProblem.OTHER_RELEASE, "the signature is for '${sig.trustedComment}'")
        }
        return sig to key
    }

    /** After the download: the first signature holds for the BLAKE2b-512 hash of the bytes received. */
    fun checkFile(
        sig: Minisig,
        key: ReleaseKey,
        blake2b512: ByteArray,
    ) {
        if (!verify(key, blake2b512, sig.fileSignature)) {
            throw SignatureException(SignatureProblem.OTHER_FILE, "the downloaded file is not the signed one")
        }
    }

    /** The `.minisig` text for a file with hash [blake2b512], signed by [secret] (32-byte Ed25519 seed). */
    fun sign(
        secret: ByteArray,
        blake2b512: ByteArray,
        trustedComment: String,
    ): String {
        require('\n' !in trustedComment && '\r' !in trustedComment) { "a trusted comment is one line" }
        val key = ReleaseKey.fromSecret(secret)
        val fileSignature = ed25519Sign(secret, blake2b512)
        val commentSignature = ed25519Sign(secret, fileSignature + trustedComment.toByteArray(Charsets.UTF_8))
        val encoder = Base64.getEncoder()
        return listOf(
            UNTRUSTED_COMMENT,
            encoder.encodeToString(PREHASHED + key.keyId + fileSignature),
            TRUSTED_PREFIX + trustedComment,
            encoder.encodeToString(commentSignature),
        ).joinToString(separator = "\n", postfix = "\n")
    }

    private fun verify(
        key: ReleaseKey,
        message: ByteArray,
        signature: ByteArray,
    ): Boolean {
        val publicKey = key.parameters() ?: return false
        val verifier = Ed25519Signer()
        verifier.init(false, publicKey)
        verifier.update(message, 0, message.size)
        return verifier.verifySignature(signature)
    }

    private fun ed25519Sign(
        secret: ByteArray,
        message: ByteArray,
    ): ByteArray {
        val signer = Ed25519Signer()
        signer.init(true, Ed25519PrivateKeyParameters(secret, 0))
        signer.update(message, 0, message.size)
        return signer.generateSignature()
    }

    private fun base64(
        text: String,
        what: String,
    ): ByteArray =
        try {
            Base64.getDecoder().decode(text.trim())
        } catch (_: IllegalArgumentException) {
            unreadable("$what is not base64")
        }

    private fun unreadable(detail: String): Nothing = throw SignatureException(SignatureProblem.UNREADABLE, detail)

    private fun notSigned(detail: String): Nothing = throw SignatureException(SignatureProblem.NOT_SIGNED, detail)
}
