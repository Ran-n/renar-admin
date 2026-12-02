/*
+ Authors: 	Ran# <ran.hash@proton.me>
+ Created: 	2026/12/01 11:18:07.997782
+ Revised: 	2026/12/01 11:18:07.997782
*/

/*
 * Release signatures: accepted only for their own statement, file and key;
 * every malformed part named; checked against an independent Ed25519
 * verifier (the JDK's) and reference hash vectors.
 */
package com.breren.renar.admin.model.update.signature

import net.jqwik.api.ForAll
import net.jqwik.api.Property
import net.jqwik.api.constraints.IntRange
import org.junit.jupiter.api.Assertions.assertDoesNotThrow
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import java.util.Base64

class MinisignTest {
    private val signer = TestSigner()
    private val stranger = TestSigner()
    private val bytes = "the apk".toByteArray()
    private val name = "renar-admin-1.2.3-android-universal-portable.apk"
    private val digests = TestSigner.digests(bytes)
    private val statement = Statement("1.2.3", name, digests.blake3Hex)
    private val text = signer.sign(bytes, "1.2.3", name)

    private fun problem(block: () -> Unit): SignatureProblem = assertThrows<SignatureException> { block() }.problem

    @Test
    fun `a genuine signature holds before and after the download`() {
        val (sig, key) = Minisign.checkStatement(text, statement, listOf(signer.key))

        assertEquals(signer.key, key)
        assertDoesNotThrow { Minisign.checkFile(sig, key, digests.blake2b512) }
    }

    @Test
    fun `either trusted key is enough`() {
        assertEquals(signer.key, Minisign.checkStatement(text, statement, listOf(stranger.key, signer.key)).second)
    }

    @Test
    fun `another version, asset or hash is refused`() {
        assertEquals(
            SignatureProblem.OTHER_RELEASE,
            problem {
                Minisign.checkStatement(text, statement.copy(version = "1.2.4"), listOf(signer.key))
            },
        )
        assertEquals(
            SignatureProblem.OTHER_RELEASE,
            problem {
                Minisign.checkStatement(text, statement.copy(fileName = "renar-admin-x.apk"), listOf(signer.key))
            },
        )
        assertEquals(
            SignatureProblem.OTHER_RELEASE,
            problem {
                Minisign.checkStatement(text, statement.copy(blake3Hex = "0".repeat(64)), listOf(signer.key))
            },
        )
    }

    @Test
    fun `the hash's case doesn't matter`() {
        assertDoesNotThrow {
            Minisign.checkStatement(text, statement.copy(blake3Hex = digests.blake3Hex.uppercase()), listOf(signer.key))
        }
    }

    @Test
    fun `a stranger's signature is not signed`() {
        assertEquals(
            SignatureProblem.NOT_SIGNED,
            problem {
                Minisign.checkStatement(stranger.sign(bytes, "1.2.3", name), statement, listOf(signer.key))
            },
        )
    }

    @Test
    fun `a rotated-out key stops counting`() {
        assertEquals(
            SignatureProblem.NOT_SIGNED,
            problem { Minisign.checkStatement(text, statement, listOf(stranger.key)) },
        )
    }

    @Test
    fun `other bytes are refused after the download`() {
        val (sig, key) = Minisign.checkStatement(text, statement, listOf(signer.key))

        assertEquals(
            SignatureProblem.OTHER_FILE,
            problem {
                Minisign.checkFile(sig, key, TestSigner.digests("other".toByteArray()).blake2b512)
            },
        )
    }

    @Test
    fun `a changed key id is refused`() {
        val lines = text.lines().toMutableList()
        val blob = Base64.getDecoder().decode(lines[1]).also { it[2] = (it[2] + 1).toByte() }
        lines[1] = Base64.getEncoder().encodeToString(blob)

        assertEquals(
            SignatureProblem.NOT_SIGNED,
            problem {
                Minisign.checkStatement(lines.joinToString("\n"), statement, listOf(signer.key))
            },
        )
    }

    @Test
    fun `parts of two genuine signatures can't be mixed`() {
        val other = signer.sign("other".toByteArray(), "1.2.3", name).lines()
        val mixed = listOf(text.lines()[0], other[1], text.lines()[2], text.lines()[3]).joinToString("\n")

        assertEquals(
            SignatureProblem.NOT_SIGNED,
            problem { Minisign.checkStatement(mixed, statement, listOf(signer.key)) },
        )
    }

    @Test
    fun `the untrusted comment and windows line ends change nothing`() {
        val edited = text.replace("signature from renar-admin-sign", "anything at all").replace("\n", "\r\n")

        assertDoesNotThrow { Minisign.checkStatement(edited, statement, listOf(signer.key)) }
    }

    @ParameterizedTest
    @ValueSource(
        strings = [
            "",
            "one line",
            "a\nb\nc",
            "untrusted comment: x\nAAAA\ntrusted comment: y\nAAAA",
            "x: x\nRUQ=\ntrusted comment: y\nAAAA",
            "untrusted comment: x\n!!!\ntrusted comment: y\nAAAA",
            "untrusted comment: x\nRUQ=\nno prefix\nAAAA",
        ],
    )
    fun `malformed text is unreadable`(bad: String) {
        assertEquals(SignatureProblem.UNREADABLE, problem { Minisign.parse(bad) })
    }

    @Test
    fun `legacy mode is unreadable`() {
        val lines = text.lines().toMutableList()
        val blob = Base64.getDecoder().decode(lines[1]).also { it[1] = 'd'.code.toByte() }
        lines[1] = Base64.getEncoder().encodeToString(blob)

        assertEquals(SignatureProblem.UNREADABLE, problem { Minisign.parse(lines.joinToString("\n")) })
    }

    @Test
    fun `a trusted comment with a line break can't be signed`() {
        assertThrows<IllegalArgumentException> { Minisign.sign(signer.secret, digests.blake2b512, "a\nb") }
    }

    @Test
    fun `an unreadable key among good ones hides nothing`() {
        val broken = ReleaseKey(ByteArray(ReleaseKey.KEY_BYTES) { 0xFF.toByte() })

        assertEquals(signer.key, Minisign.checkStatement(text, statement, listOf(broken, signer.key)).second)
    }

    @Property(tries = 50)
    fun `changing any byte of the signature lines fails`(
        @ForAll @IntRange(min = 0, max = 73) index: Int,
    ) {
        val lines = text.lines().toMutableList()
        val blob = Base64.getDecoder().decode(lines[1]).also { it[index] = (it[index] + 1).toByte() }
        lines[1] = Base64.getEncoder().encodeToString(blob)
        val tampered = lines.joinToString("\n")

        val result = runCatching { Minisign.checkStatement(tampered, statement, listOf(signer.key)) }
        val held =
            result.getOrNull()?.let { (sig, key) ->
                runCatching { Minisign.checkFile(sig, key, digests.blake2b512) }.isSuccess
            }
                ?: false
        assertTrue(!held)
    }
}
