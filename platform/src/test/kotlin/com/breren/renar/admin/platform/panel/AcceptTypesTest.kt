/*
+ Authors: 	Ran# <ran.hash@proton.me>
+ Created: 	2026/12/08 19:37:33.404938
+ Revised: 	2026/12/08 19:37:33.404938
*/

/*
 * An upload field's accept list reaches the system picker as MIME types:
 * extensions are looked up, and anything unnamed opens every file.
 */
package com.breren.renar.admin.platform.panel

import org.junit.Assert.assertEquals
import org.junit.Test

class AcceptTypesTest {
    private val known = mapOf("pdf" to "application/pdf", "png" to "image/png", "csv" to "text/csv")

    private fun types(vararg accept: String) = AcceptTypes.mimeTypes(accept.toList(), known::get)

    @Test
    fun `mime types pass through`() {
        assertEquals(listOf("image/*", "application/pdf"), types("image/*", "application/pdf"))
    }

    @Test
    fun `extensions become their mime types, in any case`() {
        assertEquals(listOf("application/pdf", "image/png"), types(".pdf", ".PNG"))
    }

    @Test
    fun `a comma separated list is split and repeats dropped`() {
        assertEquals(listOf("text/csv", "application/pdf"), types(".csv, application/pdf,.pdf"))
    }

    @Test
    fun `nothing accepted or blank means any file`() {
        assertEquals(listOf(AcceptTypes.ANY), types())
        assertEquals(listOf(AcceptTypes.ANY), types("", " "))
    }

    @Test
    fun `an unknown extension or a malformed type opens every file instead of hiding the wanted one`() {
        assertEquals(listOf(AcceptTypes.ANY), types(".pdf", ".weird"))
        assertEquals(listOf(AcceptTypes.ANY), types("image"))
        assertEquals(listOf(AcceptTypes.ANY), types("/png"))
    }
}
