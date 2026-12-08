/*
+ Authors: 	Ran# <ran.hash@proton.me>
+ Created: 	2026/12/01 11:18:06.725183
+ Revised: 	2026/12/08 17:46:08.971320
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

/** The paired servers and their keys. Every change is saved before it is kept; failures throw StorageException. */
class ServerBook(
    private val repository: ServerRepository,
    private val keys: DeviceKeys,
    private val log: Logger,
) {
    /** The list as last loaded or saved. */
    var current: ServerList = ServerList()
        private set

    /** Reads the saved list. */
    suspend fun load() {
        current = repository.load()
        log.info("servers_loaded", "count" to current.servers.size)
    }

    /**
     * Adds [server] and selects it; a server paired before at the same address is replaced and its key deleted.
     * If saving fails or is cancelled, [server]'s new key is deleted: nothing could ever use it.
     */
    suspend fun adopt(server: PairedServer) {
        val replaced = current.replacedBy(server)
        var saved = false
        try {
            save(current.withPaired(server))
            saved = true
        } finally {
            if (!saved) {
                keys.delete(server.keyAlias)
                log.warn("new_key_dropped", "server" to server.address.origin)
            }
        }
        replaced.forEach { keys.delete(it.keyAlias) }
    }

    /** Removes [server] and deletes its key. */
    suspend fun forget(server: PairedServer) {
        save(current.without(server.id))
        keys.delete(server.keyAlias)
        log.info("server_forgotten", "server" to server.address.origin)
    }

    /** Selects the server [id]. */
    suspend fun select(id: String) {
        save(current.selecting(id))
    }

    /** The server [id], if paired. */
    fun find(id: String): PairedServer? = current.servers.firstOrNull { it.id == id }

    private suspend fun save(list: ServerList) {
        repository.save(list)
        current = list
    }
}
