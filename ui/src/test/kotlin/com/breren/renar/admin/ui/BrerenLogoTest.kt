/*
+ Authors: 	Ran# <ran.hash@proton.me>
+ Created: 	2026/12/01 11:18:09.765199
+ Revised: 	2026/12/01 11:18:09.765199
*/

/*
 * The About screen's Breren logo is the original (assets/breren-logo.svg):
 * both drawables draw the original's ramparts, unchanged, plus one dot per
 * hut, in the original's colours for their look (the light ones, or the dark
 * ones of the SVG's prefers-color-scheme block).
 */
package com.breren.renar.admin.ui

import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File

class BrerenLogoTest {
    private val svg = File(RepoRoot.dir, "assets/breren-logo.svg").readText()
    private val ramparts = Regex("""\sd="([^"]+)"""").findAll(svg).map { normal(it.groupValues[1]) }.toList()
    private val huts = Regex("""<circle\b""").findAll(svg).count()

    @Test
    fun bothDrawablesDrawTheOriginalsRampartsAndHuts() {
        LOOKS.forEach { look ->
            val drawn = pathData(look).map(::normal)
            assertEquals(look, ramparts, drawn.take(ramparts.size))
            assertEquals("$look huts", huts, drawn.size - ramparts.size)
        }
    }

    @Test
    fun eachDrawableUsesItsLooksColours() {
        val style = svg.substringAfter("<style>").substringBefore("</style>")
        val light = colours(style.substringBefore("@media"))
        val dark = colours(style.substringAfter("@media"))
        assertEquals(light, colours(drawable("light")).filter { it in light || it in dark }.toSet())
        assertEquals(dark, colours(drawable("dark")).filter { it in light || it in dark }.toSet())
    }

    private fun drawable(look: String) = File(RepoRoot.dir, "ui/src/main/res/drawable/breren_logo_$look.xml").readText()

    private fun pathData(look: String): List<String> =
        Regex("""android:pathData="([^"]+)"""").findAll(drawable(look)).map { it.groupValues[1] }.toList()

    private fun colours(text: String): Set<String> =
        Regex("""#(?:[0-9a-fA-F]{2})?([0-9a-fA-F]{6})\b""")
            .findAll(text)
            .map { it.groupValues[1].lowercase() }
            .toSet()

    private fun normal(path: String) = path.trim().split(Regex("""\s+""")).joinToString(" ")

    private companion object {
        val LOOKS = listOf("light", "dark")
    }
}
