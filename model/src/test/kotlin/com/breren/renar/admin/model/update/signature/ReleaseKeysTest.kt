/*
+ Authors: 	Ran# <ran.hash@proton.me>
+ Created: 	2026/12/01 11:18:08.031503
+ Revised: 	2026/12/08 19:41:56.999967
*/

/*
 * The built-in release keys and the signature format checked from outside:
 * the JDK's own Ed25519 accepts what Minisign writes, and reference vectors
 * pin both hashes.
 */
package com.breren.renar.admin.model.update.signature

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.io.File
import java.math.BigInteger
import java.security.KeyFactory
import java.security.Signature
import java.security.spec.EdECPoint
import java.security.spec.EdECPublicKeySpec
import java.security.spec.NamedParameterSpec

class ReleaseKeysTest {
    private val signer = TestSigner()
    private val bytes = "the apk".toByteArray()
    private val name = "renar-admin-1.2.3-android-universal-portable.apk"
    private val digests = TestSigner.digests(bytes)
    private val text = signer.sign(bytes, "1.2.3", name)

    @Test
    fun `the JDK's own Ed25519 accepts what is written`() {
        val sig = Minisign.parse(text)
        val verifier = Signature.getInstance("Ed25519")
        verifier.initVerify(jdkKey(signer.key.publicKey))
        verifier.update(digests.blake2b512)

        assertTrue(verifier.verify(sig.fileSignature))
    }

    @Test
    fun `reference vectors pin both hashes`() {
        val empty = TestSigner.digests(ByteArray(0))

        assertEquals("af1349b9f5f9a1a6a0404dea36dcc9499bcb25c9adc112b7cc9a93cae41f3262", empty.blake3Hex)
        assertEquals(
            "786a02f742015903c6c6fd852552d272912f4740e15847618a86e217f71f5419" +
                "d25e1031afee585313896444934eb04b903a685b1448b755d56f701afe9be2ce",
            empty.blake2b512.toHex(),
        )
    }

    @Test
    fun `the built-in keys are valid, distinct and written as minisign prints them`() {
        val keys = ReleaseKeys.BUILT_IN

        assertEquals(2, keys.size)
        assertNotEquals(keys[0], keys[1])
        keys.forEach {
            assertTrue(it.minisignForm().startsWith("RW") && it.minisignForm().length == 56)
            assertTrue(it.parameters() != null)
        }
    }

    @Test
    fun `the README lists exactly the built-in keys`() {
        val root = generateSequence(File("").absoluteFile) { it.parentFile }.first { File(it, "README.md").isFile }
        val listed = MINISIGN_KEY.findAll(File(root, "README.md").readText()).map { it.value }.toSet()

        assertEquals(ReleaseKeys.BUILT_IN.map { it.minisignForm() }.toSet(), listed)
    }

    private fun jdkKey(raw: ByteArray): java.security.PublicKey {
        val littleEndian = raw.reversedArray()
        val xOdd = littleEndian[0].toInt() and 0x80 != 0
        littleEndian[0] = (littleEndian[0].toInt() and 0x7F).toByte()
        val point = EdECPoint(xOdd, BigInteger(1, littleEndian))
        return KeyFactory.getInstance("Ed25519").generatePublic(EdECPublicKeySpec(NamedParameterSpec.ED25519, point))
    }

    private companion object {
        val MINISIGN_KEY = Regex("""RW[A-Za-z0-9+/]{54}""")
    }
}
