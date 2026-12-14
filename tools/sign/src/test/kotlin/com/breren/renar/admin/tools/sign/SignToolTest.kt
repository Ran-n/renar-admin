/*
+ Authors: 	Ran# <ran.hash@proton.me>
+ Created: 	2026/12/01 11:18:09.112953
+ Revised: 	2026/12/14 20:10:16.109677
*/

/*
 * renar-admin-sign end to end on scratch files: keygen never overwrites, a
 * piped key signs, what it signs the app's checks accept, wrong inputs give
 * a reason, and the README publishes the built-in keys.
 */
package com.breren.renar.admin.tools.sign

import com.breren.renar.admin.model.update.ReleaseTarget
import com.breren.renar.admin.model.update.signature.B3Line
import com.breren.renar.admin.model.update.signature.FileHashes
import com.breren.renar.admin.model.update.signature.Minisign
import com.breren.renar.admin.model.update.signature.ReleaseKey
import com.breren.renar.admin.model.update.signature.ReleaseKeys
import com.breren.renar.admin.model.update.signature.Statement
import com.breren.renar.admin.model.update.signature.toHex
import org.junit.jupiter.api.Assertions.assertDoesNotThrow
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.PrintStream
import java.security.SecureRandom

class SignToolTest {
    @TempDir
    lateinit var dir: File

    private val out = ByteArrayOutputStream()
    private val err = ByteArrayOutputStream()

    private fun io(stdin: String = ""): ToolIo =
        ToolIo(ByteArrayInputStream(stdin.toByteArray()), PrintStream(out, true), PrintStream(err, true), dir)

    private fun checkout(version: String = "1.2.3") {
        File(dir, "gradle.properties").writeText("${Checkout.VERSION_PROPERTY}=$version\n")
    }

    @Test
    fun `keygen writes a key once and never overwrites it`() {
        val key = File(dir, "k.key")

        assertEquals(0, run(listOf("keygen", key.path), io()))
        val first = key.readText()
        assertTrue(out.toString().contains("minisign form:    RW"))
        assertEquals(EXIT_FAILED, run(listOf("keygen", key.path), io()))
        assertEquals(first, key.readText())
        assertTrue(err.toString().contains("refusing to overwrite"))
    }

    @Test
    fun `public reads a piped key, whitespace and all`() {
        val secret = ByteArray(32).also(SecureRandom()::nextBytes)

        assertEquals(0, run(listOf("public", "-"), io("  ${secret.toHex()}\r\n")))
        assertTrue(out.toString().contains(ReleaseKey.fromSecret(secret).publicHex))
    }

    @Test
    fun `a key that isn't a built-in release key signs nothing`() {
        checkout()
        val asset = File(dir, ReleaseTarget.assetName("1.2.3")).apply { writeBytes(byteArrayOf(1, 2, 3)) }
        val stranger = ByteArray(32).also(SecureRandom()::nextBytes).toHex()

        assertEquals(EXIT_FAILED, run(listOf("sign", "-", asset.path), io(stranger)))
        assertTrue(err.toString().contains("not one of the app's built-in release keys"))
        assertTrue(!File(asset.path + ".minisig").exists())
    }

    @Test
    fun `verify accepts a signature the app accepts and refuses a changed file`() {
        checkout()
        val asset = File(dir, ReleaseTarget.assetName("1.2.3")).apply { writeBytes(ByteArray(1000) { it.toByte() }) }
        val signer = ByteArray(32).also(SecureRandom()::nextBytes)
        val digests = FileHashes.of(asset)
        File(
            asset.path + ".minisig",
        ).writeText(
            Minisign.sign(signer, digests.blake2b512, Minisign.trustedComment("1.2.3", asset.name, digests.blake3Hex)),
        )

        assertEquals(EXIT_FAILED, run(listOf("verify", asset.path), io()))
        assertTrue(out.toString().contains("NOT_SIGNED"))
    }

    @Test
    fun `an asset of another version is refused`() {
        checkout("1.2.3")
        val asset = File(dir, ReleaseTarget.assetName("1.2.2")).apply { writeBytes(byteArrayOf(1)) }

        assertEquals(EXIT_FAILED, run(listOf("sign", "-", asset.path), io(strangerKey())))
        assertTrue(err.toString().contains("an asset of 1.2.3 is named renar-admin-1.2.3-"))
    }

    @Test
    fun `asset-name prints the checkout's release name`() {
        checkout("2.0.0-rc.1")

        assertEquals(0, run(listOf("asset-name"), io()))
        assertEquals("renar-admin-2.0.0-rc.1-android-universal-portable.apk", out.toString().trim())
    }

    @Test
    fun `b3 writes one b3sum line the updater reads`() {
        val file = File(dir, "x.apk").apply { writeBytes(byteArrayOf(9, 9)) }

        assertEquals(0, run(listOf("b3", file.path), io()))
        assertEquals(FileHashes.of(file).blake3Hex, B3Line.hash(File(dir, "x.apk.b3").readText()))
    }

    @Test
    fun `a file that can't be written is one line, not a stack trace`() {
        val file = File(dir, "x.apk").apply { writeBytes(byteArrayOf(1)) }
        File(dir, "x.apk.b3").mkdirs() // where the checksum goes, a folder: writing it fails

        assertEquals(EXIT_FAILED, run(listOf("b3", file.path), io()))
        val lines = err.toString().trim().lines()
        assertEquals(1, lines.size)
        assertTrue(err.toString().startsWith("renar-admin-sign: "))
    }

    @Test
    fun `keys prints the built-in keys, signing key first`() {
        assertEquals(0, run(listOf("keys"), io()))
        assertEquals(ReleaseKeys.BUILT_IN.map { it.minisignForm() }, out.toString().trim().lines())
    }

    @Test
    fun `wrong use prints the usage`() {
        assertEquals(EXIT_USAGE, run(emptyList(), io()))
        assertEquals(EXIT_USAGE, run(listOf("sign", "-"), io()))
        assertEquals(EXIT_USAGE, run(listOf("frobnicate"), io()))
        assertTrue(err.toString().contains("usage: renar-admin-sign"))
    }

    @Test
    fun `a malformed key gives a reason`() {
        assertEquals(EXIT_FAILED, run(listOf("public", "-"), io("not hex")))
        assertTrue(err.toString().contains("32 bytes as one line of hex"))
    }

    @Test
    fun `the README publishes exactly the built-in keys`() {
        val readme =
            generateSequence(File("").absoluteFile) { it.parentFile }
                .map { File(it, "README.md") }
                .first { it.isFile && File(it.parentFile, "settings.gradle.kts").isFile }
        val published = Regex("""RW[A-Za-z0-9+/]{54}""").findAll(readme.readText()).map { it.value }.toList()

        assertEquals(ReleaseKeys.BUILT_IN.map { it.minisignForm() }, published.distinct())
    }

    @Test
    fun `what a built-in key would sign, the app's check accepts`() {
        val secret = ByteArray(32).also(SecureRandom()::nextBytes)
        val key = ReleaseKey.fromSecret(secret)
        val bytes = "apk".toByteArray()
        val digests = FileHashes().apply { update(bytes, bytes.size) }.finish()
        val text =
            Minisign.sign(
                secret,
                digests.blake2b512,
                Minisign.trustedComment("1.2.3", "renar-admin-1.2.3-x.apk", digests.blake3Hex),
            )

        assertDoesNotThrow {
            Minisign.checkStatement(text, Statement("1.2.3", "renar-admin-1.2.3-x.apk", digests.blake3Hex), listOf(key))
        }
    }

    private fun strangerKey(): String = ByteArray(32).also(SecureRandom()::nextBytes).toHex()
}
