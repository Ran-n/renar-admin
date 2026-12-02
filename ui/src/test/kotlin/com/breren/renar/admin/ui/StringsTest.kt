/*
+ Authors: 	Ran# <ran.hash@proton.me>
+ Created: 	2026/12/01 11:18:09.855185
+ Revised: 	2026/12/01 11:18:09.855185
*/

/*
 * English and Spanish stay in step: the same string names in both, with
 * the same placeholders, in every module that has strings.
 */
package com.breren.renar.admin.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

class StringsTest {
    @Test
    fun spanishHasEveryEnglishStringWithTheSamePlaceholders() {
        val modules = listOf("ui", "platform", "app").map { File(RepoRoot.dir, "$it/src/main/res") }
        val checked = modules.filter { File(it, "values/strings.xml").isFile }
        checked.forEach { res ->
            val english = strings(File(res, "values/strings.xml"))
            val spanish = strings(File(res, "values-es/strings.xml"))
            assertEquals("$res: names", english.keys, spanish.keys)
            spanish.forEach { (name, text) ->
                assertEquals("$res: placeholders of $name", placeholders(english.getValue(name)), placeholders(text))
            }
        }
        assertTrue(checked.size >= 2)
    }

    private fun strings(file: File): Map<String, String> {
        val document = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file)
        val nodes = document.getElementsByTagName("string")
        return (0 until nodes.length).map { nodes.item(it) }.associate {
            it.attributes.getNamedItem("name").nodeValue to it.textContent
        }
    }

    private fun placeholders(text: String): List<String> =
        PLACEHOLDER
            .findAll(text)
            .map { it.value }
            .sorted()
            .toList()

    private companion object {
        val PLACEHOLDER = Regex("""%\d+\$[sd]""")
    }
}

/** The repository's root folder (unit tests run in the module's folder). */
object RepoRoot {
    val dir: File =
        generateSequence(File("").absoluteFile) { it.parentFile }.first { File(it, "settings.gradle.kts").isFile }
}
