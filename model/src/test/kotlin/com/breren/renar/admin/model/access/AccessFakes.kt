/*
+ Authors: 	Ran# <ran.hash@proton.me>
+ Created: 	2026/12/01 11:18:07.617762
+ Revised: 	2026/12/08 19:13:08.036639
*/

/*
 * Stand-ins for the phone in AccessController tests: a software P-256 key
 * store, a scripted panel, a cookie jar and an in-memory server list.
 */
package com.breren.renar.admin.model.access

import com.breren.renar.admin.model.servers.CloudflareToken
import com.breren.renar.admin.model.servers.PairedServer
import com.breren.renar.admin.model.servers.ServerAddress
import com.breren.renar.admin.model.servers.ServerList
import com.breren.renar.admin.model.servers.ServerRepository
import com.breren.renar.admin.model.servers.StorageException
import com.breren.renar.admin.model.session.ApiException
import com.breren.renar.admin.model.session.ApiFailure
import com.breren.renar.admin.model.session.DeviceKeys
import com.breren.renar.admin.model.session.KeyException
import com.breren.renar.admin.model.session.KeyProblem
import com.breren.renar.admin.model.session.PanelApi
import com.breren.renar.admin.model.session.PhoneIdentity
import com.breren.renar.admin.model.session.SessionCookie
import com.breren.renar.admin.model.session.SessionCookies
import kotlinx.coroutines.CompletableDeferred
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.Signature
import java.security.spec.ECGenParameterSpec

class FakeKeys : DeviceKeys {
    val pairs = mutableMapOf<String, KeyPair>()
    var nextProblem: KeyProblem? = null
    val signed = mutableListOf<ByteArray>()

    override suspend fun create(alias: String): ByteArray {
        val generator = KeyPairGenerator.getInstance("EC").apply { initialize(ECGenParameterSpec("secp256r1")) }
        val pair = generator.generateKeyPair()
        pairs[alias] = pair
        return pair.public.encoded
    }

    override suspend fun sign(
        alias: String,
        message: ByteArray,
    ): ByteArray {
        nextProblem?.let { throw KeyException(it) }
        val pair = pairs[alias] ?: throw KeyException(KeyProblem.INVALIDATED)
        signed += message
        return Signature.getInstance("SHA256withECDSA").run {
            initSign(pair.private)
            update(message)
            sign()
        }
    }

    override fun delete(alias: String) {
        pairs.remove(alias)
    }
}

class FakeApi : PanelApi {
    var pairFailure: ApiFailure? = null
    var pairGate: CompletableDeferred<Unit>? = null
    var challengeFailure: ApiFailure? = null
    var challengeCrash: RuntimeException? = null
    var deviceId = 41
    val calls = mutableListOf<String>()

    override suspend fun pair(
        server: ServerAddress,
        cloudflare: CloudflareToken?,
        body: String,
    ): Int {
        calls += "pair ${server.base}"
        pairGate?.await()
        pairFailure?.let { throw ApiException(it) }
        return deviceId
    }

    override suspend fun challenge(server: PairedServer): String {
        calls += "challenge ${server.deviceId}"
        challengeFailure?.let { throw ApiException(it) }
        challengeCrash?.let { throw it }
        return "challenge-${calls.size}"
    }

    override suspend fun openSession(
        server: PairedServer,
        body: String,
    ): SessionCookie {
        calls += "session ${server.deviceId}"
        return SessionCookie("renar_admin=session-${calls.size}; Path=${server.address.adminPath}")
    }
}

class FakeCookies : SessionCookies {
    val installed = mutableListOf<String>()
    var clears = 0
    var refusing = false

    override suspend fun install(
        server: PairedServer,
        cookie: SessionCookie,
    ) {
        if (refusing) throw ApiException(ApiFailure.CookieRefused)
        installed += server.id
    }

    override suspend fun clear() {
        clears++
    }
}

class MemoryRepository(
    var saved: ServerList = ServerList(),
) : ServerRepository {
    var failing = false

    override suspend fun load(): ServerList {
        if (failing) throw StorageException("unreadable")
        return saved
    }

    override suspend fun save(list: ServerList) {
        if (failing) throw StorageException("full")
        saved = list
    }
}

class FakePhone : PhoneIdentity {
    private var count = 0
    override val name: String = "Test phone"

    override fun newServerId(): String = "server-${++count}"
}
