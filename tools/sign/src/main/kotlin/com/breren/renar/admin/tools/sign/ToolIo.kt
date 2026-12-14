/*
+ Authors: 	Ran# <ran.hash@proton.me>
+ Created: 	2026/12/01 11:18:09.084832
+ Revised: 	2026/12/14 20:30:38.309280
*/

/*
 * Where renar-admin-sign reads and writes: standard streams, the console
 * (for a pasted key that isn't echoed) and the folder it runs in. Tests
 * pass their own. Also how a secret key and the checkout's version are read.
 */
package com.breren.renar.admin.tools.sign

import com.breren.renar.admin.model.update.signature.ReleaseKey
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.io.PrintStream
import java.util.Properties

/** The tool's streams and folder. */
@Suppress("LongParameterList") // over 4 parameters: the tool's parameter object
class ToolIo(
    val input: InputStream,
    val out: PrintStream,
    val err: PrintStream,
    val workingDir: File,
    val readHidden: (() -> String?)? = null,
) {
    companion object {
        fun system(): ToolIo {
            val console = System.console()
            return ToolIo(
                input = System.`in`,
                out = System.out,
                err = System.err,
                workingDir = File(".").absoluteFile,
                readHidden = console?.let { { it.readPassword("secret key: ")?.let(::String) } },
            )
        }
    }
}

/** Reads a secret key: 32 bytes as one line of hex, from a file or (for `-`) standard input or a hidden prompt. */
object Secrets {
    private const val MAX_INPUT = 4096

    fun read(
        source: String,
        io: ToolIo,
    ): ByteArray {
        val text = if (source == "-") fromInput(io) else File(source).takeIf(File::isFile)?.readText(Charsets.US_ASCII)
        return parse(text ?: throw ToolException("no secret key at $source"))
    }

    /** The key in [text], whitespace around it ignored. */
    fun parse(text: String): ByteArray {
        val hex = text.trim()
        if (hex.length != ReleaseKey.KEY_BYTES * 2 || !hex.all { it in "0123456789abcdefABCDEF" }) {
            throw ToolException("the secret key must be ${ReleaseKey.KEY_BYTES} bytes as one line of hex")
        }
        return hex.chunked(2).map { it.toInt(radix = 16).toByte() }.toByteArray()
    }

    private fun fromInput(io: ToolIo): String {
        io.readHidden?.let { prompt -> return prompt() ?: throw ToolException("no key was entered") }
        val buffer = ByteArrayOutputStream()
        val chunk = ByteArray(MAX_INPUT)
        while (buffer.size() <= MAX_INPUT) {
            val read = io.input.read(chunk)
            if (read < 0) break
            buffer.write(chunk, 0, read)
        }
        return buffer.toString(Charsets.US_ASCII)
    }
}

/** The version of the checkout the tool runs in, from gradle.properties. */
object Checkout {
    const val VERSION_PROPERTY = "renarAdminVersion"

    fun version(root: File): String {
        val file = File(root, "gradle.properties")
        if (!file.isFile) throw ToolException("no gradle.properties in ${root.path}; run from the repository root")
        val properties = Properties().apply { file.reader(Charsets.UTF_8).use(::load) }
        return properties.getProperty(VERSION_PROPERTY)
            ?: throw ToolException("gradle.properties has no $VERSION_PROPERTY")
    }
}
