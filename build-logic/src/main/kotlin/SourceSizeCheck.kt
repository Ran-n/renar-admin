/*
+ Authors: 	Ran# <ran.hash@proton.me>
+ Created: 	2026/12/01 11:18:06.319720
+ Revised: 	2026/12/14 19:43:02.966380
*/

import org.gradle.api.DefaultTask
import org.gradle.api.GradleException
import org.gradle.api.file.ConfigurableFileCollection
import org.gradle.api.tasks.InputFiles
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction

/**
 * The clean-code rules detekt and ktlint can't measure: a Kotlin file stays
 * at 500 lines or fewer, and no function takes a `Boolean` flag parameter
 * (split it into two named functions instead). A function that must keep one
 * carries `// flag-ok: <reason>` inside its parameter list; a file over the
 * limit carries `// size-ok: <reason>` in its first 20 lines.
 */
abstract class SourceSizeCheck : DefaultTask() {
    @get:InputFiles
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val sources: ConfigurableFileCollection

    @TaskAction
    fun check() {
        val problems = sources.files.sortedBy { it.path }.flatMap { file -> problemsIn(file.path, file.readText()) }
        if (problems.isNotEmpty()) {
            throw GradleException(problems.joinToString(separator = "\n", prefix = "Clean-code size check failed:\n"))
        }
    }

    private fun problemsIn(
        path: String,
        text: String,
    ): List<String> {
        val lines = text.lines()
        val sizeExempt = lines.take(EXEMPTION_WINDOW).any { SIZE_EXEMPTION in it }
        val tooLong =
            if (lines.size > MAX_FILE_LINES && !sizeExempt) {
                listOf("$path: ${lines.size} lines (max $MAX_FILE_LINES)")
            } else {
                emptyList()
            }
        val flags =
            FUNCTION_START
                .findAll(text)
                .map { match -> match.range.first to parameterList(text, match.range.last) }
                .filter { (_, parameters) ->
                    FLAG_PARAMETER.containsMatchIn(parameters) && FLAG_EXEMPTION !in parameters
                }.map { (start, _) ->
                    "$path:${lineOf(text, start)}: Boolean flag parameter; split it, or add '$FLAG_EXEMPTION <reason>'"
                }
        return tooLong + flags.toList()
    }

    /** The text between the `(` at [open] and its matching `)`. */
    private fun parameterList(
        text: String,
        open: Int,
    ): String {
        var depth = 0
        for (index in open until text.length) {
            when (text[index]) {
                '(' -> depth++
                ')' -> if (--depth == 0) return text.substring(open + 1, index)
            }
        }
        return text.substring(open + 1)
    }

    private fun lineOf(
        text: String,
        offset: Int,
    ): Int = text.substring(0, offset).count { it == '\n' } + 1

    private companion object {
        const val MAX_FILE_LINES = 500
        const val EXEMPTION_WINDOW = 20
        const val SIZE_EXEMPTION = "// size-ok:"
        const val FLAG_EXEMPTION = "// flag-ok:"
        val FUNCTION_START = Regex("""\bfun\s+(?:<[^>]*>\s*)?[\w.`]+\s*\(""")
        val FLAG_PARAMETER = Regex("""\w\s*:\s*Boolean\b""")
    }
}
