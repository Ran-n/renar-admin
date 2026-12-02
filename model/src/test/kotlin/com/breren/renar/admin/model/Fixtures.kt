/*
+ Authors: 	Ran# <ran.hash@proton.me>
+ Created: 	2026/12/01 11:18:07.769342
+ Revised: 	2026/12/01 11:18:07.769342
*/

/*
 * Test stand-ins shared by the model's tests: a recording log sink, a
 * settable clock and sample servers.
 */
package com.breren.renar.admin.model

import com.breren.renar.admin.model.logging.LogLevel
import com.breren.renar.admin.model.logging.LogRecord
import com.breren.renar.admin.model.logging.LogSink
import com.breren.renar.admin.model.logging.Logger
import com.breren.renar.admin.model.servers.CloudflareToken
import com.breren.renar.admin.model.servers.PairedServer
import com.breren.renar.admin.model.servers.ServerAddress
import com.breren.renar.admin.model.time.Clock
import java.time.Duration
import java.time.Instant

/** Keeps every record written. */
class RecordingSink : LogSink {
    val records = mutableListOf<LogRecord>()

    override fun write(record: LogRecord) {
        records += record
    }

    fun events(level: LogLevel): List<String> = records.filter { it.level == level }.map { it.event }

    fun logger(): Logger = Logger.root(this)

    /** Every message written, for secret checks. */
    fun allText(): String = records.joinToString("\n") { it.message() }
}

/** A clock the test moves. */
class TestClock(
    var instant: Instant = Instant.parse("2026-12-01T10:00:00Z"),
) : Clock {
    override fun now(): Instant = instant

    fun advance(duration: Duration) {
        instant = instant.plus(duration)
    }
}

object Samples {
    val prodAddress = ServerAddress("https", "panel.example.org", 443, "/admin-path")
    val devAddress = ServerAddress("http", "10.0.2.2", 8000, "/admin-dev")
    val token = CloudflareToken("client.access", "very-secret-value")

    fun server(
        id: String = "prod",
        address: ServerAddress = prodAddress,
        cloudflare: CloudflareToken? = token,
    ): PairedServer =
        PairedServer(id, address, deviceId = 7, keyAlias = "renar-admin-server-$id", cloudflare = cloudflare)
}
