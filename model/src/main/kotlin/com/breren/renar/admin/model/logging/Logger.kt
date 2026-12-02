/*
+ Authors: 	Ran# <ran.hash@proton.me>
+ Created: 	2026/12/01 11:18:06.782308
+ Revised: 	2026/12/01 11:18:06.782308
*/

/*
 * Structured logging for every layer: a named logger writes one record per
 * event (an event name plus key=value fields) to a sink. The Android sink
 * lives in :platform (AndroidLogSink); tests use a recording sink. Fields
 * never carry secrets: no pairing code, challenge, signature, cookie or
 * Cloudflare secret is ever passed to a logger (docs/design-decisions.md,
 * "Logging").
 */
package com.breren.renar.admin.model.logging

/** How serious a record is: DEBUG for flow detail, INFO for done work, WARN for expected failures, ERROR for bugs. */
enum class LogLevel { DEBUG, INFO, WARN, ERROR }

/** One log line: which logger, how serious, what happened, its fields and the error behind it, if any. */
data class LogRecord(
    val logger: String,
    val level: LogLevel,
    val event: String,
    val fields: Map<String, Any?>,
    val error: Throwable? = null,
) {
    /** `event key=value key=value`, the text every sink writes. */
    fun message(): String =
        buildString {
            append(event)
            fields.forEach { (key, value) -> append(' ').append(key).append('=').append(value) }
            error?.let { append(" error=").append(it::class.simpleName).append(": ").append(it.message) }
        }
}

/** Where records go. */
fun interface LogSink {
    fun write(record: LogRecord)
}

/** A named logger (`renar-admin.<part>`); [child] names a part of it. */
class Logger(
    val name: String,
    private val sink: LogSink,
) {
    fun debug(
        event: String,
        vararg fields: Pair<String, Any?>,
    ) = sink.write(LogRecord(name, LogLevel.DEBUG, event, fields.toMap()))

    fun info(
        event: String,
        vararg fields: Pair<String, Any?>,
    ) = sink.write(LogRecord(name, LogLevel.INFO, event, fields.toMap()))

    fun warn(
        event: String,
        vararg fields: Pair<String, Any?>,
    ) = sink.write(LogRecord(name, LogLevel.WARN, event, fields.toMap()))

    /** An unexpected failure, with the error that caused it. */
    fun error(
        event: String,
        error: Throwable?,
        vararg fields: Pair<String, Any?>,
    ) = sink.write(LogRecord(name, LogLevel.ERROR, event, fields.toMap(), error))

    fun child(part: String): Logger = Logger("$name.$part", sink)

    companion object {
        const val ROOT = "renar-admin"

        fun root(sink: LogSink): Logger = Logger(ROOT, sink)
    }
}
