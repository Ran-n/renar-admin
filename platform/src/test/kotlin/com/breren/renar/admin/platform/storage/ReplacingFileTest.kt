/*
+ Authors: 	Ran# <ran.hash@proton.me>
+ Created: 	2026/12/08 21:43:42.105711
+ Revised: 	2026/12/08 23:43:20.981973
*/

/*
 * The saved-servers file is replaced whole, one write at a time: no
 * temporary file is left (one that can't be deleted is logged), a failed
 * write keeps the previous content, and concurrent writes never overlap.
 */
package com.breren.renar.admin.platform.storage

import com.breren.renar.admin.model.logging.LogRecord
import com.breren.renar.admin.model.logging.LogSink
import com.breren.renar.admin.model.logging.Logger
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
    private val records = mutableListOf<LogRecord>()
    private val log = Logger("test", LogSink { records += it })

    private fun leftovers() =
        folder.root
            .listFiles()
            .orEmpty()
            .filter { it.name.endsWith(ReplacingFile.TEMPORARY_SUFFIX) }

    @Test
    fun `a write replaces the whole file and leaves no temporary file`() =
        runBlocking {
            val file = ReplacingFile(target, log)
            file.write { "first, longer content".toByteArray() }
            file.write { "second".toByteArray() }

            assertArrayEquals("second".toByteArray(), target.readBytes())
            assertTrue(leftovers().isEmpty())
        }

    @Test
    fun `a failed write keeps the previous content and leaves nothing behind`() =
        runBlocking {
            val file = ReplacingFile(target, log)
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
    fun `a temporary file that can't be deleted is reported, never ignored`() =
        runBlocking {
            // A folder in the file's place makes the move fail after the temporary file is written.
            target.mkdirs()
            target.resolve("inside").writeText("x")
            val file = ReplacingFile(target, log, deleteFile = { false })
            runCatching { file.write { "data".toByteArray() } }

            val warning = records.single { it.event == "temporary_not_deleted" }
            assertTrue(warning.fields["file"].toString().endsWith(ReplacingFile.TEMPORARY_SUFFIX))
        }

    @Test
    fun `a successful write reports no leftover`() =
        runBlocking {
            ReplacingFile(target, log, deleteFile = { false }).write { "ok".toByteArray() }
            assertTrue(records.none { it.event == "temporary_not_deleted" })
        }

    @Test
    fun `concurrent writes never overlap and one whole write stays`() =
        runBlocking {
            val file = ReplacingFile(target, log)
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
