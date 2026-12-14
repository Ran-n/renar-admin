/*
+ Authors: 	Ran# <ran.hash@proton.me>
+ Created: 	2026/12/01 11:18:06.725183
+ Revised: 	2026/12/14 20:20:54.311671
*/

/*
 * The paired servers as the app holds them: the saved list and each
 * server's key kept in step, so forgetting or replacing a server also
 * deletes its key. Used by AccessController; saving is ServerRepository's
 * (:platform, EncryptedServerRepository).
 */
package com.breren.renar.admin.model.access

import com.breren.renar.admin.model.logging.Logger
import com.breren.renar.admin.model.servers.PairedServer
import com.breren.renar.admin.model.servers.ServerList
import com.breren.renar.admin.model.servers.ServerRepository
import com.breren.renar.admin.model.session.DeviceKeys
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** The paired servers and their keys. Every change is saved before it is kept; failures throw StorageException. */
class ServerBook(
    private val repository: ServerRepository,
    private val keys: DeviceKeys,
    private val log: Logger,
) {
    private val changing = Mutex()

    /** The list as last loaded or saved. */
    var current: ServerList = ServerList()
        private set

    /** Reads the saved list, after any change still being written (so it never rolls [current] back). */
    suspend fun load() {
        changing.withLock { current = repository.load() }
        log.info("servers_loaded", "count" to current.servers.size)
    }

    /**
     * Adds [server] and selects it; a server paired before at the same address is replaced and its key deleted.
     * If saving fails, or is cancelled before it starts, [server]'s new key is deleted: nothing could ever use it.
     * Whether it was saved is read from [current], which changes with the file, never from reaching a line after
     * the save: a cancellation that lands just after the write must not delete the key of a saved server.
     */
    suspend fun adopt(server: PairedServer) {
        var replaced = emptyList<PairedServer>()
        try {
            change { list ->
                replaced = list.replacedBy(server)
                list.withPaired(server)
            }
        } finally {
            if (find(server.id) != null) {
                replaced.forEach { keys.delete(it.keyAlias) }
            } else {
                keys.delete(server.keyAlias)
                log.warn("new_key_dropped", "server" to server.address.origin)
            }
        }
    }

    /** Removes [server] and deletes its key (also when the flow is cancelled once the list is written). */
    suspend fun forget(server: PairedServer) {
        try {
            change { it.without(server.id) }
        } finally {
            if (find(server.id) == null) keys.delete(server.keyAlias)
        }
        log.info("server_forgotten", "server" to server.address.origin)
    }

    /** Selects the server [id]. */
    suspend fun select(id: String) {
        change { it.selecting(id) }
    }

    /** The server [id], if paired. */
    fun find(id: String): PairedServer? = current.servers.firstOrNull { it.id == id }

    /**
     * Applies [transform] to the list and saves it, one change at a time: a change derives its list from the
     * one the last change saved, never from a list another change is still writing. A started write finishes,
     * and [current] follows it, even when the flow is cancelled meanwhile; the cancelled flow then stops here,
     * before the code after the change runs.
     */
    private suspend fun change(transform: (ServerList) -> ServerList) {
        currentCoroutineContext().ensureActive()
        changing.withLock {
            val list = transform(current)
            withContext(NonCancellable) {
                repository.save(list)
                current = list
            }
        }
        currentCoroutineContext().ensureActive()
    }
}
