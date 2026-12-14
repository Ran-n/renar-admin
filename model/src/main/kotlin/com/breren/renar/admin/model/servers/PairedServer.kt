/*
+ Authors: 	Ran# <ran.hash@proton.me>
+ Created: 	2026/12/01 11:18:06.914471
+ Revised: 	2026/12/14 19:29:38.411944
*/

/*
 * A panel this phone is paired with, and the list of them with the one that
 * is open. Kept in encrypted storage by :platform (EncryptedServerRepository)
 * behind ServerRepository.
 */
package com.breren.renar.admin.model.servers

import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

/** One paired panel: its address, the device id the server gave this phone, the name of its key in the key store. */
@Serializable
data class PairedServer(
    val id: String,
    val address: ServerAddress,
    val deviceId: Int,
    val keyAlias: String,
    val cloudflare: CloudflareToken? = null,
) {
    val kind: ServerKind
        get() = ServerKind.of(address)

    /** The name shown in the server switch. */
    val label: String
        get() = address.hostHeader
}

/** Every paired panel and the one selected; pure values, saved whole. */
@Serializable
data class ServerList(
    val servers: List<PairedServer> = emptyList(),
    val selectedId: String? = null,
) {
    /** The selected server, or the first one when the selection is gone. */
    val selected: PairedServer?
        get() = servers.firstOrNull { it.id == selectedId } ?: servers.firstOrNull()

    val isEmpty: Boolean
        get() = servers.isEmpty()

    /** With [server] added and selected; a server already paired at the same address is replaced. */
    fun withPaired(server: PairedServer): ServerList =
        ServerList(servers.filterNot { it.address.base == server.address.base } + server, server.id)

    /** Without the server [id]; the selection moves to the first one left. */
    fun without(id: String): ServerList {
        val left = servers.filterNot { it.id == id }
        val selection = selectedId.takeIf { selected -> left.any { it.id == selected } } ?: left.firstOrNull()?.id
        return ServerList(left, selection)
    }

    /** With [id] selected; unchanged when no such server is paired. */
    fun selecting(id: String): ServerList = if (servers.any { it.id == id }) copy(selectedId = id) else this

    /** The servers sharing an address with [server], other than itself (a new pairing replaces them). */
    fun replacedBy(server: PairedServer): List<PairedServer> =
        servers.filter { it.address.base == server.address.base && it.id != server.id }
}

/** Saves and loads the server list. Implementations keep it encrypted and out of backups. */
interface ServerRepository {
    /** The saved list, empty when nothing was saved; [StorageException] when what is saved can't be read. */
    suspend fun load(): ServerList

    /** Replaces the saved list with [list]; [StorageException] when it can't be written. */
    suspend fun save(list: ServerList)
}

/** The saved form of a [ServerList] (JSON), so storage needs no serializer of its own. */
object ServerListCodec {
    private val json = Json { ignoreUnknownKeys = true }

    fun encode(list: ServerList): String = json.encodeToString(ServerList.serializer(), list)

    /**
     * The list in [text]; [StorageException] when it isn't one. The exception names only the
     * kind of failure: a JSON error's message quotes the text it read, which holds the admin path
     * and any Cloudflare secret, and the exception is logged.
     */
    fun decode(text: String): ServerList =
        try {
            json.decodeFromString(ServerList.serializer(), text)
        } catch (error: SerializationException) {
            throw unreadable(error)
        } catch (error: IllegalArgumentException) {
            throw unreadable(error)
        }

    private fun unreadable(error: Exception) =
        StorageException("the saved servers can't be read (${error::class.simpleName})")
}

/** The server list couldn't be read or written. */
class StorageException(
    message: String,
    cause: Throwable? = null,
) : Exception(message, cause)
