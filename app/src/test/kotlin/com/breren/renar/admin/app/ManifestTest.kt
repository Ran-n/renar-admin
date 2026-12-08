/*
+ Authors: 	Ran# <ran.hash@proton.me>
+ Created: 	2026/12/08 17:46:08.245349
+ Revised: 	2026/12/08 17:46:08.245349
*/

/*
 * The rules the manifest's header promises, read from the files themselves:
 * no backups of any kind, no cleartext traffic, the system's certificate
 * authorities only, and one exported screen (the launcher's). The debug
 * build's own network config (cleartext to the computer) is left alone.
 */
package com.breren.renar.admin.app

import org.junit.Assert.assertEquals
import org.junit.Test
import org.w3c.dom.Document
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

class ManifestTest {
    private val root = File(System.getProperty(REPO_ROOT) ?: error("$REPO_ROOT isn't set (app/build.gradle.kts)"))
    private val manifest = read("app/src/main/AndroidManifest.xml")
    private val application = manifest.elements("application").single()

    @Test
    fun nothingIsBackedUp() {
        assertEquals("false", application.android("allowBackup"))
        assertEquals("false", application.android("fullBackupContent"))
        assertEquals("@xml/data_extraction_rules", application.android("dataExtractionRules"))
    }

    @Test
    fun noCleartextAndOnlyTheSystemsAuthorities() {
        assertEquals("false", application.android("usesCleartextTraffic"))
        val config = read("app/src/main/res/xml/network_security_config.xml")
        val base = config.elements("base-config").single()
        assertEquals("false", base.getAttribute("cleartextTrafficPermitted"))
        assertEquals(emptyList<Element>(), config.elements("domain-config"))
        assertEquals(emptyList<Element>(), config.elements("debug-overrides"))
        assertEquals(listOf("system"), config.elements("certificates").map { it.getAttribute("src") })
    }

    @Test
    fun onlyTheLauncherScreenIsExported() {
        val components = listOf("activity", "activity-alias", "service", "receiver", "provider")
        val exported =
            components.flatMap { manifest.elements(it) }.filter { it.android("exported") == "true" }
        assertEquals(listOf(".MainActivity"), exported.map { it.android("name") })
        val actions =
            exported.single().getElementsByTagName("action").let { list ->
                (0 until list.length).map { (list.item(it) as Element).android("name") }
            }
        assertEquals(listOf("android.intent.action.MAIN"), actions)
    }

    private fun read(path: String): Document =
        DocumentBuilderFactory
            .newInstance()
            .apply { isNamespaceAware = true }
            .newDocumentBuilder()
            .parse(File(root, path))

    private fun Document.elements(tag: String): List<Element> =
        getElementsByTagName(tag).let { list -> (0 until list.length).map { list.item(it) as Element } }

    private fun Element.android(name: String): String = getAttributeNS(ANDROID, name)

    private companion object {
        const val REPO_ROOT = "renarAdmin.repoRoot"
        const val ANDROID = "http://schemas.android.com/apk/res/android"
    }
}
