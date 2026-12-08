/*
+ Authors: 	Ran# <ran.hash@proton.me>
+ Created: 	2026/12/08 21:43:42.105711
+ Revised: 	2026/12/08 21:43:42.105711
*/

/*
 * The saved-servers file is replaced whole, one write at a time: no
 * temporary file is left, a failed write keeps the previous content, and
 * concurrent writes never overlap.
 */
package com.breren.renar.admin.platform.storage

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.IOException
import java.util.concurrent.atomic.AtomicInteger

class ReplacingFileTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val target by lazy { folder.root.resolve("servers.bin") }

    private fun leftovers() =
        folder.root
            .listFiles()
            .orEmpty()
            .filter { it.name.endsWith(ReplacingFile.TEMPORARY_SUFFIX) }

    @Test
    fun `a write replaces the whole file and leaves no temporary file`() =
        runBlocking {
            val file = ReplacingFile(target)
            file.write { "first, longer content".toByteArray() }
            file.write { "second".toByteArray() }

            assertArrayEquals("second".toByteArray(), target.readBytes())
            assertTrue(leftovers().isEmpty())
        }

    @Test
    fun `a failed write keeps the previous content and leaves nothing behind`() =
        runBlocking {
            val file = ReplacingFile(target)
            file.write { "kept".toByteArray() }
            try {
                file.write { throw IOException("encryption broke") }
                fail("the write succeeded")
            } catch (_: IOException) {
                // expected: the caller turns it into a StorageException
            }

            assertArrayEquals("kept".toByteArray(), target.readBytes())
            assertTrue(leftovers().isEmpty())
        }

    @Test
    fun `concurrent writes never overlap and one whole write stays`() =
        runBlocking {
            val file = ReplacingFile(target)
            val inside = AtomicInteger()
            val most = AtomicInteger()
            (1..WRITES)
                .map { n ->
                    async(Dispatchers.IO) {
                        file.write {
                            most.accumulateAndGet(inside.incrementAndGet(), ::maxOf)
                            Thread.sleep(2)
                            inside.decrementAndGet()
                            "write $n".toByteArray()
                        }
                    }
                }.awaitAll()

            assertEquals(1, most.get())
            assertTrue(target.readText().matches(Regex("write [0-9]+")))
            assertTrue(leftovers().isEmpty())
        }

    private companion object {
        const val WRITES = 20
    }
}
