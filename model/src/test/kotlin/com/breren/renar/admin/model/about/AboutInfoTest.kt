/*
+ Authors: 	Ran# <ran.hash@proton.me>
+ Created: 	2026/12/01 11:18:07.538439
+ Revised: 	2026/12/01 11:18:07.538439
*/

/*
 * About names the license the repository actually carries: its title and
 * the version on the LICENSE file's second line.
 */
package com.breren.renar.admin.model.about

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import java.io.File

class AboutInfoTest {
    @Test
    fun `the license About names is the LICENSE file's title and version`() {
        val root = generateSequence(File("").absoluteFile) { it.parentFile }.first { File(it, "LICENSE").isFile }
        val (title, version) = File(root, "LICENSE").readLines().take(2).map(String::trim)

        assertEquals("$title v${version.removePrefix("Version ")}", AboutInfo.LICENSE)
    }
}
