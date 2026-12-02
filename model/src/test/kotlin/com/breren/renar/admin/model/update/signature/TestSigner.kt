/*
+ Authors: 	Ran# <ran.hash@proton.me>
+ Created: 	2026/12/01 11:18:08.063831
+ Revised: 	2026/12/01 11:18:08.063831
*/

/*
 * A throwaway release key for signature tests: signs bytes as a release
 * would be signed.
 */
package com.breren.renar.admin.model.update.signature

import java.security.SecureRandom

class TestSigner(
    val secret: ByteArray = ByteArray(ReleaseKey.KEY_BYTES).also(SecureRandom()::nextBytes),
) {
    val key: ReleaseKey = ReleaseKey.fromSecret(secret)

    /** The `.minisig` for [bytes] published as [fileName] at [version]. */
    fun sign(
        bytes: ByteArray,
        version: String,
        fileName: String,
    ): String {
        val digests = digests(bytes)
        return Minisign.sign(secret, digests.blake2b512, Minisign.trustedComment(version, fileName, digests.blake3Hex))
    }

    companion object {
        fun digests(bytes: ByteArray): Digests = FileHashes().apply { update(bytes, bytes.size) }.finish()
    }
}
