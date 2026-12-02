/*
+ Authors: 	Ran# <ran.hash@proton.me>
+ Created: 	2026/12/01 11:18:07.276847
+ Revised: 	2026/12/01 11:18:07.276847
*/

/*
 * The two hashes a release file is checked with, computed in one pass:
 * BLAKE3 (the `.b3` file and the trusted comment) and BLAKE2b-512 (what
 * minisign's prehashed signature signs). Bouncy Castle's digests, so the
 * same code runs on the phone and in the signing tool.
 */
package com.breren.renar.admin.model.update.signature

import org.bouncycastle.crypto.digests.Blake2bDigest
import org.bouncycastle.crypto.digests.Blake3Digest
import java.io.File

/** Feeds bytes to BLAKE3 and BLAKE2b-512 together. */
class FileHashes {
    private val blake3 = Blake3Digest(BLAKE3_BITS)
    private val blake2b = Blake2bDigest(BLAKE2B_BITS)

    fun update(
        bytes: ByteArray,
        length: Int,
    ) {
        blake3.update(bytes, 0, length)
        blake2b.update(bytes, 0, length)
    }

    /** Both hashes of everything fed so far; call once. */
    fun finish(): Digests {
        val b3 = ByteArray(blake3.digestSize).also { blake3.doFinal(it, 0) }
        val b2 = ByteArray(blake2b.digestSize).also { blake2b.doFinal(it, 0) }
        return Digests(b3.toHex(), b2)
    }

    companion object {
        private const val BLAKE3_BITS = 256
        private const val BLAKE2B_BITS = 512
        private const val CHUNK = 64 * 1024

        /** The hashes of [file], read in 64 KiB chunks. */
        fun of(file: File): Digests {
            val hashes = FileHashes()
            val buffer = ByteArray(CHUNK)
            file.inputStream().use { input ->
                generateSequence { input.read(buffer) }.takeWhile { it >= 0 }.forEach { hashes.update(buffer, it) }
            }
            return hashes.finish()
        }

        /** The BLAKE3 hash of [bytes], raw. */
        fun blake3(bytes: ByteArray): ByteArray {
            val digest = Blake3Digest(BLAKE3_BITS)
            digest.update(bytes, 0, bytes.size)
            return ByteArray(digest.digestSize).also { digest.doFinal(it, 0) }
        }
    }
}

/** A file's BLAKE3 (lowercase hex) and BLAKE2b-512 (raw) hashes. */
class Digests(
    val blake3Hex: String,
    val blake2b512: ByteArray,
)

/** `bytes` as lowercase hex. */
fun ByteArray.toHex(): String = joinToString("") { "%02x".format(it) }

/** Reads `.b3` files: one `b3sum` line, the hash in its first 64 characters. */
object B3Line {
    private const val HEX_LENGTH = 64
    private val HEX = Regex("^[0-9a-fA-F]{64}$")

    /** The hash (lowercase hex) on the first line of [text], or null when there is none. */
    fun hash(text: String): String? {
        val first = text.lineSequence().firstOrNull()?.take(HEX_LENGTH) ?: return null
        return first.takeIf(HEX::matches)?.lowercase()
    }

    /** The `.b3` line for [asset]: `<hash>  <asset>`, as b3sum writes it. */
    fun line(
        blake3Hex: String,
        asset: String,
    ): String = "$blake3Hex  $asset\n"
}
