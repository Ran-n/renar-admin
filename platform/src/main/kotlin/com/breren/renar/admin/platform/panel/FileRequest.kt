/*
+ Authors: 	Ran# <ran.hash@proton.me>
+ Created: 	2026/12/08 19:37:33.226139
+ Revised: 	2026/12/08 19:37:33.226139
*/

/*
 * What an upload field asks the picker for: one file or several, and the
 * kinds it accepts. A field's `accept` mixes MIME types (`image/png`) and
 * extensions (`.pdf`); the system picker takes only MIME types, so each
 * extension is looked up, and one with no known type opens the picker to
 * every file rather than hiding the files the field wants.
 */
package com.breren.renar.admin.platform.panel

/** How many files an upload field takes. */
enum class FileCount { ONE, MANY }

/** An upload field's request to the picker. */
data class FileRequest(
    val mimeTypes: List<String>,
    val count: FileCount,
)

/** Turns an `accept` list into MIME types the system picker understands. */
object AcceptTypes {
    const val ANY = "*/*"

    /** [accept]'s tokens as MIME types, extensions through [typeOfExtension]; [ANY] when one can't be named. */
    fun mimeTypes(
        accept: List<String>,
        typeOfExtension: (String) -> String?,
    ): List<String> {
        val tokens =
            accept
                .flatMap { it.split(',') }
                .map { it.trim().lowercase() }
                .filter(String::isNotEmpty)
        val types = tokens.map { if (it.startsWith('.')) typeOfExtension(it.drop(1)) else it.takeIf(::isMimeType) }
        return if (types.isEmpty() || types.any { it == null }) listOf(ANY) else types.filterNotNull().distinct()
    }

    private fun isMimeType(token: String): Boolean = token.indexOf('/') in 1 until token.length - 1
}
