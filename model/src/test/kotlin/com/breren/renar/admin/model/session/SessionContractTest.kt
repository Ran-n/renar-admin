/*
+ Authors: 	Ran# <ran.hash@proton.me>
+ Created: 	2026/12/01 11:18:07.913764
+ Revised: 	2026/12/14 19:34:10.004792
*/

/*
 * The signed bytes against renar-backend's own function, and the JSON of the
 * phone routes.
 */
package com.breren.renar.admin.model.session

import com.breren.renar.admin.model.update.signature.toHex
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import java.util.Base64

class SignedMessageTest {
    @Test
    fun `matches the backend's test vector`() {
        // renar-backend: admin_devices.signed_message("testserver", 1, "abc").hex()
        val expected = "72656e61722d61646d696e2d70686f6e650074657374736572766572003100616263"

        assertEquals(expected, SignedMessage.bytes("testserver", 1, "abc").toHex())
    }

    @Test
    fun `matches the backend with a port and the largest device id`() {
        // The same bytes renar-backend's admin_devices.signed_message("panel.example.org:8443",
        // 2147483647, "Zx-_9").hex() gives (its own vector uses the real host, which this public repo doesn't name).
        val expected =
            "72656e61722d61646d696e2d70686f6e6500" +
                "70616e656c2e6578616d706c652e6f72673a3834343300" +
                "3231343734383336343700" +
                "5a782d5f39"

        assertEquals(expected, SignedMessage.bytes("panel.example.org:8443", Int.MAX_VALUE, "Zx-_9").toHex())
    }
}

class PanelContractTest {
    @Test
    fun `pair body carries the code, the name and the key as base64url without padding`() {
        val body = PanelContract.pairBody("code-1", "Pixel 8", byteArrayOf(-1, -2, -3, 0))

        assertEquals("""{"code":"code-1","name":"Pixel 8","public_key":"__79AA"}""", body)
    }

    @Test
    fun `a long phone name is cut to the backend's limit`() {
        val body = PanelContract.pairBody("c", "x".repeat(300), byteArrayOf(1))

        assertEquals(PanelContract.MAX_NAME_LENGTH, Regex("x+").find(body)!!.value.length)
    }

    @Test
    fun `a name is cut by characters as the backend counts them, never inside an emoji`() {
        val name = "x".repeat(PanelContract.MAX_NAME_LENGTH - 1) + "🔒" + "tail"

        val body = PanelContract.pairBody("c", name, byteArrayOf(1))

        assertTrue(body.contains("\"name\":\"" + "x".repeat(PanelContract.MAX_NAME_LENGTH - 1) + "🔒\""))
    }

    @Test
    fun `challenge and session bodies`() {
        assertEquals("""{"device_id":7}""", PanelContract.challengeBody(7))
        assertEquals(
            """{"device_id":7,"challenge":"ch","signature":"AQID"}""",
            PanelContract.sessionBody(7, "ch", byteArrayOf(1, 2, 3)),
        )
    }

    @Test
    fun `reads the answers`() {
        assertEquals(12, PanelContract.deviceId("""{"device_id": 12}"""))
        assertEquals("abc", PanelContract.challenge("""{"challenge":"abc","extra":1}"""))
    }

    @Test
    fun `an unexpected answer is named, not thrown raw`() {
        assertThrows<PanelContract.UnreadableAnswer> { PanelContract.deviceId("""{"detail":"Refused"}""") }
        assertThrows<PanelContract.UnreadableAnswer> { PanelContract.challenge("<html>") }
    }

    @Test
    fun `base64url matches the backend's decoder`() {
        val bytes = ByteArray(256) { it.toByte() }

        assertEquals(bytes.toList(), Base64.getUrlDecoder().decode(PanelContract.base64Url(bytes)).toList())
    }
}
