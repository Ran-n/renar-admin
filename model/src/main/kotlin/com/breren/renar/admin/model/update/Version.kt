/*
+ Authors: 	Ran# <ran.hash@proton.me>
+ Created: 	2026/12/01 11:18:07.506938
+ Revised: 	2026/12/01 11:18:07.506938
*/

/*
 * Semantic versions (semver.org 2.0.0): parsing with or without a leading
 * `v`, and precedence, so the updater never offers an older or equal
 * version. Build metadata is read and ignored, as the spec says.
 */
package com.breren.renar.admin.model.update

/** A semantic version. Ordered by semver precedence. */
data class Version(
    val major: Long,
    val minor: Long,
    val patch: Long,
    val preRelease: List<String> = emptyList(),
) : Comparable<Version> {
    val isPreRelease: Boolean
        get() = preRelease.isNotEmpty()

    override fun compareTo(other: Version): Int =
        compareValuesBy(this, other, Version::major, Version::minor, Version::patch).takeIf { it != 0 }
            ?: comparePreRelease(preRelease, other.preRelease)

    override fun toString(): String =
        "$major.$minor.$patch" + if (isPreRelease) "-" + preRelease.joinToString(".") else ""

    companion object {
        private const val NUMBER = """(0|[1-9]\d*)"""
        private const val IDENTIFIER = """(?:0|[1-9]\d*|\d*[A-Za-z-][0-9A-Za-z-]*)"""
        private const val BUILD = """(?:\+[0-9A-Za-z-]+(?:\.[0-9A-Za-z-]+)*)?"""
        private val PATTERN = Regex("""^v?$NUMBER\.$NUMBER\.$NUMBER(?:-($IDENTIFIER(?:\.$IDENTIFIER)*))?$BUILD$""")
        private const val MAJOR = 1
        private const val MINOR = 2
        private const val PATCH = 3
        private const val PRE_RELEASE = 4
        private const val NUMBER_PARTS = 3
        private const val MAX_LENGTH = 64

        /** The version in [text] (`1.2.3`, `v1.2.3-rc.1+build`), or null when it isn't one. */
        fun parse(text: String): Version? {
            val match = PATTERN.matchEntire(text.trim())?.takeIf { text.length <= MAX_LENGTH } ?: return null
            val parts = match.groupValues
            val numbers = listOf(parts[MAJOR], parts[MINOR], parts[PATCH]).mapNotNull(String::toLongOrNull)
            if (numbers.size != NUMBER_PARTS) return null
            val pre = parts[PRE_RELEASE]
            return Version(numbers[0], numbers[1], numbers[2], if (pre.isEmpty()) emptyList() else pre.split('.'))
        }

        private fun comparePreRelease(
            left: List<String>,
            right: List<String>,
        ): Int =
            when {
                left.isEmpty() && right.isEmpty() -> 0
                left.isEmpty() -> 1
                right.isEmpty() -> -1
                else -> compareIdentifiers(left, right)
            }

        private fun compareIdentifiers(
            left: List<String>,
            right: List<String>,
        ): Int {
            left.zip(right).forEach { (a, b) ->
                val order = compareIdentifier(a, b)
                if (order != 0) return order
            }
            return left.size.compareTo(right.size)
        }

        private fun compareIdentifier(
            a: String,
            b: String,
        ): Int {
            val numberA = a.toBigIntegerOrNull()
            val numberB = b.toBigIntegerOrNull()
            return when {
                numberA != null && numberB != null -> numberA.compareTo(numberB)
                numberA != null -> -1
                numberB != null -> 1
                else -> a.compareTo(b)
            }
        }
    }
}
