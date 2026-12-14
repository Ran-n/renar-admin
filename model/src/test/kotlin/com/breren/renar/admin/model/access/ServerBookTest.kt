/*
+ Authors: 	Ran# <ran.hash@proton.me>
+ Created: 	2026/12/14 19:36:24.722364
+ Revised: 	2026/12/14 20:31:02.509333
*/

/*
 * The saved list and the keys stay in step when a flow is cancelled in the
 * middle of a save: a server the file names always keeps its key.
 */
package com.breren.renar.admin.model.access

import com.breren.renar.admin.model.RecordingSink
import com.breren.renar.admin.model.Samples
import com.breren.renar.admin.model.servers.ServerList
import com.breren.renar.admin.model.servers.ServerRepository
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.yield
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class ServerBookTest {
    private val keys = FakeKeys()
    private val server = Samples.server()

    /** Writes the list, then the flow is cancelled before the write's own call returns (as a resume from IO). */
    private class CancelledWhileWriting : ServerRepository {
        var saved = ServerList()
        var flow: Job? = null

        override suspend fun load(): ServerList = saved

        override suspend fun save(list: ServerList) {
            saved = list
            flow?.cancel()
            yield()
        }
    }

    @Test
    fun `a cancel landing just after the write keeps the saved server's key`() =
        runTest {
            val repository = CancelledWhileWriting()
            val book = ServerBook(repository, keys, RecordingSink().logger())
            keys.create(server.keyAlias)

            var ranOn = false
            val flow =
                launch(start = CoroutineStart.LAZY) {
                    book.adopt(server)
                    ranOn = true
                }
            repository.flow = flow
            flow.join()

            assertFalse(ranOn, "the cancelled flow stops at the save")
            assertEquals(listOf(server), repository.saved.servers)
            assertEquals(repository.saved, book.current)
            assertTrue(keys.pairs.containsKey(server.keyAlias))
        }

    @Test
    fun `a flow cancelled before the save starts saves nothing and drops the new key`() =
        runTest {
            val repository = CancelledWhileWriting()
            val book = ServerBook(repository, keys, RecordingSink().logger())
            keys.create(server.keyAlias)

            launch {
                cancel()
                book.adopt(server)
            }.join()

            assertTrue(repository.saved.isEmpty)
            assertFalse(keys.pairs.containsKey(server.keyAlias))
        }

    @Test
    fun `a forget cancelled just after the write still deletes the key`() =
        runTest {
            val repository = CancelledWhileWriting().apply { saved = ServerList().withPaired(server) }
            val book = ServerBook(repository, keys, RecordingSink().logger()).apply { load() }
            keys.create(server.keyAlias)

            val flow = launch(start = CoroutineStart.LAZY) { book.forget(server) }
            repository.flow = flow
            flow.join()

            assertTrue(repository.saved.isEmpty)
            assertFalse(keys.pairs.containsKey(server.keyAlias))
        }

    @Test
    fun `pairing again at the same address deletes the replaced key only once saved`() =
        runTest {
            val old = Samples.server("old")
            val repository = CancelledWhileWriting().apply { saved = ServerList().withPaired(old) }
            val book = ServerBook(repository, keys, RecordingSink().logger()).apply { load() }
            keys.create(old.keyAlias)
            keys.create(server.keyAlias)

            val flow = launch(start = CoroutineStart.LAZY) { book.adopt(server) }
            repository.flow = flow
            flow.join()

            assertEquals(listOf(server), repository.saved.servers)
            assertFalse(keys.pairs.containsKey(old.keyAlias))
            assertTrue(keys.pairs.containsKey(server.keyAlias))
        }

    /** Writes and reads only when let through, so a load can overlap a write in progress. */
    private class SlowRepository(
        var saved: ServerList,
    ) : ServerRepository {
        var writeGate = CompletableDeferred<Unit>()
        var readGate = CompletableDeferred<Unit>()

        override suspend fun load(): ServerList {
            val read = saved
            readGate.await()
            return read
        }

        override suspend fun save(list: ServerList) {
            writeGate.await()
            saved = list
        }
    }

    @Test
    fun `a load waits for a change being written, so it never rolls the list back`() =
        runTest {
            val other = Samples.server("dev", Samples.devAddress, cloudflare = null)
            val repository = SlowRepository(ServerList().withPaired(server).withPaired(other))
            val book = ServerBook(repository, keys, RecordingSink().logger())
            repository.readGate.complete(Unit)
            book.load()
            repository.readGate = CompletableDeferred()

            val select = launch { book.select(server.id) }
            testScheduler.runCurrent()
            val reload = launch { book.load() }
            testScheduler.runCurrent()
            repository.writeGate.complete(Unit)
            testScheduler.runCurrent()
            repository.readGate.complete(Unit)
            select.join()
            reload.join()

            assertEquals(server, book.current.selected)
        }
}
