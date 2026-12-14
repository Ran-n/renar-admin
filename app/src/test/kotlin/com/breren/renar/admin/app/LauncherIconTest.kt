/*
+ Authors: 	Ran# <ran.hash@proton.me>
+ Created: 	2026/12/14 19:27:07.079639
+ Revised: 	2026/12/14 20:02:19.312213
*/

/*
 * The launcher icon's promises (docs/design-decisions.md, "The app icon"),
 * read from the files themselves: the adaptive icon's themed layer is its
 * own one-colour drawing, not the colour foreground; both layers place the
 * shared 512-unit geometry the same way; the tile behind them is the README
 * icon's slate; and the colour layer draws the README icon's shapes.
 */
package com.breren.renar.admin.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Document
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

class LauncherIconTest {
    private val root = File(System.getProperty(REPO_ROOT) ?: error("$REPO_ROOT isn't set (app/build.gradle.kts)"))
    private val foreground = read("$RES/drawable/ic_launcher_foreground.xml")
    private val monochrome = read("$RES/drawable/ic_launcher_monochrome.xml")
    private val readmeIcon = read("assets/renar-admin-icon.svg")

    @Test
    fun themedIconsUseTheOneColourLayer() {
        val adaptive = read("$RES/mipmap-anydpi-v26/ic_launcher.xml")
        assertEquals("@color/launcher_background", adaptive.layer("background"))
        assertEquals("@drawable/ic_launcher_foreground", adaptive.layer("foreground"))
        assertEquals("@drawable/ic_launcher_monochrome", adaptive.layer("monochrome"))
    }

    @Test
    fun bothLayersPlaceTheGeometryTheSameWay() {
        assertEquals(foreground.placement(), monochrome.placement())
    }

    @Test
    fun theTileIsTheReadmeIconsSlate() {
        val themes = read("$RES/values/themes.xml")
        val launcherBackground =
            themes.elements("color").single { it.getAttribute("name") == "launcher_background" }.textContent
        val tile = readmeIcon.elements("rect").single().getAttribute("fill")
        assertEquals("#FF" + tile.removePrefix("#").uppercase(), launcherBackground.trim().uppercase())
    }

    @Test
    fun theColourLayerDrawsTheReadmeIconsShapes() {
        val readmeShapes = readmeIcon.elements("path").map { it.getAttribute("d") }
        val launcherShapes = foreground.elements("path").map { it.android("pathData") }
        assertEquals(readmeShapes.size, launcherShapes.size)
        // The Renar mark's line is the one shape drawn with fewer points in the launcher layers.
        val differing = launcherShapes.filterNot { it in readmeShapes }
        assertEquals("shapes not in the README icon: $differing", 1, differing.size)
        assertTrue(differing.single().startsWith(MARK_LINE_START))
    }

    private fun read(path: String): Document =
        DocumentBuilderFactory
            .newInstance()
            .apply { isNamespaceAware = true }
            .newDocumentBuilder()
            .parse(File(root, path))

    private fun Document.elements(tag: String): List<Element> =
        getElementsByTagName(tag).let { list -> (0 until list.length).map { list.item(it) as Element } }

    private fun Document.layer(tag: String): String = elements(tag).single().android("drawable")

    private fun Document.placement(): List<String> =
        elements("group").first().let { group ->
            listOf("translateX", "translateY", "scaleX", "scaleY").map { group.android(it) }
        }

    private fun Element.android(name: String): String = getAttributeNS(ANDROID, name)

    private companion object {
        const val REPO_ROOT = "renarAdmin.repoRoot"
        const val ANDROID = "http://schemas.android.com/apk/res/android"
        const val RES = "app/src/main/res"
        const val MARK_LINE_START = "M160,82 191,71 "
    }
}
