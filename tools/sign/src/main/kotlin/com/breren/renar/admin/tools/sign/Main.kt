/*
+ Authors: 	Ran# <ran.hash@proton.me>
+ Created: 	2026/12/01 11:18:09.051679
+ Revised: 	2026/12/14 20:04:24.256843
*/

/*
 * renar-admin-sign: makes and checks the release signatures the app's
 * updater trusts (minisign's format, model/update/signature/Minisign.kt).
 *
 *   renar-admin-sign keygen <secret-file>       new secret key (hex), prints its public key; never overwrites
 *   renar-admin-sign public <secret-file>       the public key, in hex and in minisign's form
 *   renar-admin-sign sign <secret-file> <apk>…  writes <apk>.minisig, signed as this checkout's version
 *   renar-admin-sign verify <apk>…              checks each <apk>.minisig against the built-in keys
 *   renar-admin-sign keys                       the built-in keys in minisign's form, signing key first
 *   renar-admin-sign asset-name [<version>]     the release APK's file name (this checkout's version by default)
 *   renar-admin-sign b3 <file>…                 writes <file>.b3 (one b3sum line)
 *
 * <secret-file> may be `-`: the key is read from standard input (a key
 * decrypted by gpg and piped in), so it never rests in a plain file. Run it
 * from the repository root: the version is read from gradle.properties.
 */
package com.breren.renar.admin.tools.sign

import java.io.IOException
import java.io.PrintStream
import kotlin.system.exitProcess

/** One command: how many arguments it takes and what it runs. */
private class CommandSpec(
    val arity: IntRange,
    val action: (List<String>, ToolIo) -> Int,
)

private const val MANY = Int.MAX_VALUE

private val COMMANDS: Map<String, CommandSpec> =
    mapOf(
        "keygen" to CommandSpec(1..1) { args, io -> Commands.keygen(args[0], io) },
        "public" to CommandSpec(1..1) { args, io -> Commands.public(args[0], io) },
        "sign" to CommandSpec(2..MANY) { args, io -> Commands.sign(args[0], args.drop(1), io) },
        "verify" to CommandSpec(1..MANY) { args, io -> Commands.verify(args, io) },
        "keys" to CommandSpec(0..0) { _, io -> Commands.keys(io) },
        "asset-name" to CommandSpec(0..1) { args, io -> Commands.assetName(args.singleOrNull(), io) },
        "b3" to CommandSpec(1..MANY) { args, io -> Commands.b3(args, io) },
    )

/** Runs one command; returns the exit code (0 done, 1 a check failed, 2 wrong use). */
fun run(
    args: List<String>,
    io: ToolIo,
): Int {
    val spec = COMMANDS[args.firstOrNull()]
    val rest = args.drop(1)
    if (spec == null || rest.size !in spec.arity) return usage(io.err)
    return try {
        spec.action(rest, io)
    } catch (error: ToolException) {
        io.err.println("renar-admin-sign: ${error.message}")
        EXIT_FAILED
    } catch (error: IOException) {
        // A file that can't be read or written: said in one line, as every other failure is.
        io.err.println("renar-admin-sign: ${error::class.simpleName}: ${error.message}")
        EXIT_FAILED
    }
}

fun main(args: Array<String>) {
    exitProcess(run(args.toList(), ToolIo.system()))
}

private fun usage(err: PrintStream): Int {
    err.println(
        """
        usage: renar-admin-sign keygen <secret-file>
               renar-admin-sign public <secret-file|->
               renar-admin-sign sign <secret-file|-> <asset>...
               renar-admin-sign verify <asset>...
               renar-admin-sign keys
               renar-admin-sign asset-name [<version>]
               renar-admin-sign b3 <file>...
        """.trimIndent(),
    )
    return EXIT_USAGE
}

const val EXIT_FAILED = 1
const val EXIT_USAGE = 2

/** A command that can't go on; its message says why and what to do. */
class ToolException(
    message: String,
    cause: Throwable? = null,
) : Exception(message, cause)
