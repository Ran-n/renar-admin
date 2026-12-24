/*
+ Authors: 	Ran# <ran.hash@proton.me>
+ Created: 	2026/12/24 09:03:54.820933
+ Revised: 	2026/12/24 09:03:54.820933
*/

/*
 * A workflow action named by a tag runs whatever its owner points the tag
 * at, with the release job's rights. This test reads every GitHub workflow
 * and fails on an action that isn't pinned to a full commit, with the
 * version it belongs to in a comment.
 */
package com.breren.renar.admin.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class WorkflowPinTest {
    private val root = File(System.getProperty(REPO_ROOT) ?: error("$REPO_ROOT isn't set (app/build.gradle.kts)"))

    @Test
    fun everyActionIsPinnedToACommit() {
        val uses =
            File(root, ".github/workflows")
                .walk()
                .filter { it.extension in YAML }
                .flatMap { file -> file.readLines().filter { USES in it }.map { "${file.name}: ${it.trim()}" } }
                .toList()

        assertTrue("no action found in .github/workflows", uses.isNotEmpty())
        assertEquals(emptyList<String>(), uses.filterNot(::isPinned))
    }

    @Test
    fun aTagABranchOrAMissingVersionIsNotPinned() {
        val commit = "0123456789abcdef0123456789abcdef01234567"

        assertTrue(isPinned("- uses: actions/checkout@$commit # v7.0.1"))
        listOf("v7", "main", "0123456 # v7.0.1", "v7.0.1 # $commit", commit).forEach {
            assertTrue("$it counts as pinned", !isPinned("- uses: actions/checkout@$it"))
        }
    }

    private fun isPinned(line: String): Boolean = PINNED.containsMatchIn(line)

    private companion object {
        const val REPO_ROOT = "renarAdmin.repoRoot"
        const val USES = "uses:"
        val YAML = setOf("yml", "yaml")
        val PINNED = Regex("""uses: [\w./-]+@[0-9a-f]{40} # v\d+\.\d+\.\d+$""")
    }
}
