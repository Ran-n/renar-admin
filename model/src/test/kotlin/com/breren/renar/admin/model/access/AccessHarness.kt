/*
+ Authors: 	Ran# <ran.hash@proton.me>
+ Created: 	2026/12/01 11:18:07.660634
+ Revised: 	2026/12/01 11:18:07.660634
*/

/*
 * One AccessController wired to the fakes in AccessFakes.kt, for the
 * access tests.
 */
package com.breren.renar.admin.model.access

import com.breren.renar.admin.model.RecordingSink
import com.breren.renar.admin.model.Samples
import com.breren.renar.admin.model.pairing.PairingInviteReader
import com.breren.renar.admin.model.pairing.TransportPolicy
import com.breren.renar.admin.model.servers.PairedServer
import com.breren.renar.admin.model.servers.ServerList
import com.breren.renar.admin.model.session.Pairing
import com.breren.renar.admin.model.session.SignIn
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle

@OptIn(ExperimentalCoroutinesApi::class)
class AccessHarness {
    val scope = TestScope()
    val sink = RecordingSink()
    val keys = FakeKeys()
    val api = FakeApi()
    val cookies = FakeCookies()
    val repository = MemoryRepository()
    private val log = sink.logger()
    private val services =
        AccessServices(
            book = ServerBook(repository, keys, log),
            pairing = Pairing(keys, api, FakePhone(), log),
            signIn = SignIn(keys, api, cookies, log),
            cookies = cookies,
        )
    val controller = AccessController(PairingInviteReader(TransportPolicy.HTTPS_ONLY), services, scope, log)

    /** The state once every launched flow has run. */
    fun state(): AccessState {
        scope.advanceUntilIdle()
        return controller.view.value.state
    }

    /** Saves [servers] (selecting the last) with their keys, as a phone that paired them before. */
    fun paired(vararg servers: PairedServer) {
        repository.saved = servers.fold(ServerList()) { list, server -> list.withPaired(server) }
        servers.forEach { runBlocking { keys.create(it.keyAlias) } }
    }

    /** The production sample, paired and open. */
    fun openProd() {
        paired(Samples.server())
        controller.start()
        state()
    }

    companion object {
        const val INVITE =
            """{"v":1,"server":"https://panel.example.org/admin-path","code":"one-use",""" +
                """"cf_client_id":"i","cf_client_secret":"cf-s"}"""
    }
}
