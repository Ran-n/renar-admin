/*
+ Authors: 	Ran# <ran.hash@proton.me>
+ Created: 	2026/12/01 11:18:07.832652
+ Revised: 	2026/12/14 20:04:02.379384
*/

/*
 * Reading the QR code of the panel's Phones page (renar-backend
 * routers/admin/devices.py, qr_payload).
 */
package com.breren.renar.admin.model.pairing

import com.breren.renar.admin.model.access.Problem
import com.breren.renar.admin.model.servers.CloudflareToken
import com.breren.renar.admin.model.servers.ServerAddress
import net.jqwik.api.ForAll
import net.jqwik.api.Property
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource

class PairingInviteReaderTest {
    private val strict = PairingInviteReader(TransportPolicy.HTTPS_ONLY)
    private val debug = PairingInviteReader(TransportPolicy.HTTP_ALLOWED)

    @Test
    fun `reads the invite the backend writes`() {
        val reading = strict.read("""{"v": 1, "server": "https://panel.example.org/admin-x", "code": "AbC_12-x"}""")

        val invite = (reading as InviteReading.Valid).invite
        assertEquals(ServerAddress("https", "panel.example.org", 443, "/admin-x"), invite.server)
        assertEquals("AbC_12-x", invite.code)
        assertEquals(null, invite.cloudflare)
    }

    @Test
    fun `reads the cloudflare token when both parts are there`() {
        val reading =
            strict.read(
                """{"v":1,"server":"https://a.example.com/p","code":"c",""" +
                    """"cf_client_id":"id.access","cf_client_secret":"s3cret"}""",
            )

        assertEquals(CloudflareToken("id.access", "s3cret"), (reading as InviteReading.Valid).invite.cloudflare)
    }

    @ParameterizedTest
    @ValueSource(
        strings = [
            """{"v":1,"server":"https://a.example.com/p","code":"c","cf_client_id":"id"}""",
            """{"v":1,"server":"https://a.example.com/p","code":"c","cf_client_secret":"s"}""",
            """{"v":1,"server":"https://a.example.com/p","code":"c","cf_client_id":"","cf_client_secret":"s"}""",
            """{"v":1,"server":"https://a.example.com/p","code":"c","cf_client_id":null,"cf_client_secret":"s"}""",
            """{"v":1,"server":"https://a.example.com/p","code":"c","cf_client_id":"id","cf_client_secret":"s\nx"}""",
            """{"v":1,"server":"https://a.example.com/p","code":"c","cf_client_id":"i d","cf_client_secret":"s"}""",
            """{"v":1,"server":"https://a.example.com/p","code":"c","cf_client_id":"id","cf_client_secret":"sé"}""",
            """{"v":1,"server":"https://a.example.com/p","code":""}""",
            """{"v":1,"server":"https://a.example.com/p"}""",
            """{"v":1,"code":"c"}""",
            """{"v":1,"server":"https://a.example.com","code":"c"}""",
            """{"v":1,"server":42,"code":"c"}""",
            """{"v":"1","server":"https://a.example.com/p","code":"c"}""",
            """{"v":0,"server":"https://a.example.com/p","code":"c"}""",
            """{"server":"https://a.example.com/p","code":"c"}""",
            """["v",1]""",
            """https://a.example.com/p""",
            "",
            "{",
        ],
    )
    fun `anything else is not an invite`(text: String) {
        assertEquals(InviteReading.Invalid(Problem.NOT_AN_INVITE), strict.read(text))
    }

    @Test
    fun `a code longer than the backend makes is refused`() {
        val code = "x".repeat(PairingInviteReader.MAX_CODE_LENGTH + 1)

        assertEquals(
            InviteReading.Invalid(Problem.NOT_AN_INVITE),
            strict.read("""{"v":1,"server":"https://a.b/p","code":"$code"}"""),
        )
    }

    @Test
    fun `a newer invite asks for an app update`() {
        assertEquals(
            InviteReading.Invalid(Problem.NEWER_INVITE),
            strict.read("""{"v":2,"server":"https://a.b/p","code":"c"}"""),
        )
    }

    @Test
    fun `release builds refuse a plain http server`() {
        assertEquals(
            InviteReading.Invalid(Problem.NOT_HTTPS),
            strict.read("""{"v":1,"server":"http://10.0.2.2:8000/p","code":"c"}"""),
        )
    }

    @Test
    fun `debug builds accept a plain http server`() {
        val reading = debug.read("""{"v":1,"server":"http://10.0.2.2:8000/p","code":"c"}""")

        assertEquals("10.0.2.2:8000", (reading as InviteReading.Valid).invite.server.hostHeader)
    }

    @Test
    fun `the code and secret never show in text`() {
        val reading =
            strict.read(
                """{"v":1,"server":"https://a.b/p","code":"pairing-code",""" +
                    """"cf_client_id":"i","cf_client_secret":"cf-secret"}""",
            )

        val text = (reading as InviteReading.Valid).invite.toString()
        assertFalse("pairing-code" in text || "cf-secret" in text, text)
    }

    @Property
    fun `never throws on any text`(
        @ForAll text: String,
    ) {
        assertNotNull(strict.read(text))
    }
}
