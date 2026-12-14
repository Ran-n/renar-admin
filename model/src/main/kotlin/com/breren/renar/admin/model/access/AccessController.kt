/*
+ Authors: 	Ran# <ran.hash@proton.me>
+ Created: 	2026/12/01 11:18:06.570696
+ Revised: 	2026/12/14 19:34:21.047423
*/

/*
 * The app's one-way flow into the panel: the screens call these actions,
 * the controller runs pairing and sign-in (session/SignIn.kt) and publishes
 * a new AccessView that every screen redraws from. It owns no Android type;
 * the web view reports navigations back through pageShown/sessionEnded
 * (dispatched by app/PanelBridge.kt). One flow runs at a time: a new action
 * cancels the one before. The server list and keys are ServerBook's.
 */
package com.breren.renar.admin.model.access

import com.breren.renar.admin.model.logging.Logger
import com.breren.renar.admin.model.pairing.InviteReading
import com.breren.renar.admin.model.pairing.PairingInviteReader
import com.breren.renar.admin.model.servers.StorageException
import com.breren.renar.admin.model.session.ApiException
import com.breren.renar.admin.model.session.KeyException
import com.breren.renar.admin.model.session.Pairing
import com.breren.renar.admin.model.session.SessionCookies
import com.breren.renar.admin.model.session.SignIn
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** The services the flow uses. */
class AccessServices(
    val book: ServerBook,
    val pairing: Pairing,
    val signIn: SignIn,
    val cookies: SessionCookies,
)

/** Runs pairing, unlocking, locking and switching servers; publishes [view]. */
class AccessController(
    private val reader: PairingInviteReader,
    private val services: AccessServices,
    private val scope: CoroutineScope,
    private val log: Logger,
) {
    private val book = services.book
    private val mutableView = MutableStateFlow(AccessView(AccessState.Loading, book.current))
    private var job: Job? = null
    private var stateBeforeScan: AccessState = AccessState.Welcome()
    private var shownUrl: String? = null
    private var visits = 0

    // Session ends since the panel last showed a page: a second one in a row means signing in doesn't stick
    // (a cookie the panel doesn't take back), and prompting again would only loop.
    private var endsWithoutPage = 0

    /** What the screen draws. */
    val view: StateFlow<AccessView> = mutableView.asStateFlow()

    /** The page the panel showed last, kept across a lock (and saved by the app across process death). */
    val lastPageUrl: String?
        get() = shownUrl

    /**
     * Loads the servers; with one paired, asks to unlock and opens [returnUrl]
     * (or the panel's home). A session left from before is ended first.
     */
    fun start(returnUrl: String? = null) =
        launchFlow {
            shownUrl = returnUrl
            services.cookies.clear()
            book.load()
            if (book.current.isEmpty) show(AccessState.Welcome()) else unlockSelected()
        }

    /** Opens the camera to scan a pairing code. */
    fun scan() {
        job?.cancel()
        val current = mutableView.value.state
        if (current !is AccessState.Scanning) stateBeforeScan = current
        show(AccessState.Scanning)
    }

    /** Closes the camera and goes back to where the person was. */
    fun cancelScan() {
        job?.cancel()
        show(if (book.current.isEmpty) AccessState.Welcome() else stateBeforeScan)
    }

    /**
     * The camera read [text]: pairs with it ([scanned]) only while the camera is still open. A code
     * read just before the person cancelled reaches the main thread after the cancel, and is dropped.
     */
    fun codeRead(text: String) {
        if (mutableView.value.state is AccessState.Scanning) {
            scanned(text)
        } else {
            log.info("code_read_after_scan_closed")
        }
    }

    /** A code was scanned: reads it, pairs, saves the server and signs in. */
    fun scanned(text: String) =
        launchFlow {
            when (val reading = reader.read(text)) {
                is InviteReading.Invalid -> {
                    log.warn("invite_refused", "problem" to reading.problem)
                    show(AccessState.Welcome(reading.problem))
                }
                is InviteReading.Valid -> {
                    show(AccessState.Pairing)
                    val server = attempt(Step.PAIRING) { services.pairing.pair(reading.invite) }
                    if (server != null) {
                        book.adopt(server)
                        shownUrl = null
                        unlockSelected()
                    }
                }
            }
        }

    /** Asks to unlock again and signs in to the selected server. */
    fun unlock() =
        launchFlow {
            endsWithoutPage = 0
            unlockSelected()
        }

    /**
     * The panel sent the person to its login page: the session ended. Signs in again and returns to
     * [returnUrl]; when that happens twice with no page in between, stops with a problem instead.
     */
    fun sessionEnded(returnUrl: String?) =
        launchFlow {
            log.info("session_ended", "has_return" to (returnUrl != null))
            if (returnUrl != null) shownUrl = returnUrl
            if (++endsWithoutPage > 1) {
                log.error("session_not_kept", null, "ends" to endsWithoutPage)
                show(AccessState.Locked(Problem.APP_FAILURE))
                return@launchFlow
            }
            unlockSelected()
        }

    /** The web view shows [url] (a page of the panel). */
    fun pageShown(url: String) {
        shownUrl = url
        endsWithoutPage = 0
    }

    /** The page couldn't load: shows [problem] over the panel, with Retry. */
    fun pageProblem(problem: Problem) {
        val current = mutableView.value.state
        if (current is AccessState.Open) show(current.copy(problem = problem))
    }

    /** Reloads the page that is open (after a page problem). */
    fun reload() {
        val current = mutableView.value.state
        if (current is AccessState.Open) show(AccessState.Open(shownUrl ?: current.url, ++visits))
    }

    /** Locks: ends the session (clears the cookies) and waits for an unlock. */
    fun lock() =
        launchFlow {
            services.cookies.clear()
            log.info("locked")
            show(if (book.current.isEmpty) AccessState.Welcome() else AccessState.Locked())
        }

    /** Back after the lock timeout: ends the session and asks to unlock again, returning to the same page. */
    fun relock() =
        launchFlow {
            services.cookies.clear()
            log.info("locked_after_timeout")
            if (book.current.isEmpty) show(AccessState.Welcome()) else unlockSelected()
        }

    /** Switches to the server [id]: ends the current session and signs in there. */
    fun select(id: String) =
        launchFlow {
            if (id == book.current.selected?.id) return@launchFlow
            services.cookies.clear()
            shownUrl = null
            book.select(id)
            unlockSelected()
        }

    /** Forgets the selected server (its key, its pairing on this phone) and opens the camera for a new code. */
    fun pairAgain() =
        launchFlow {
            val server = book.current.selected ?: return@launchFlow
            services.cookies.clear()
            shownUrl = null
            book.forget(server)
            stateBeforeScan = AccessState.Welcome()
            show(AccessState.Scanning)
        }

    /** Forgets the server [id] on this phone (the panel keeps its record until it is removed there). */
    fun forget(id: String) =
        launchFlow {
            val server = book.find(id) ?: return@launchFlow
            services.cookies.clear()
            shownUrl = null
            book.forget(server)
            if (book.current.isEmpty) show(AccessState.Welcome()) else unlockSelected()
        }

    private suspend fun unlockSelected() {
        val server = book.current.selected ?: return show(AccessState.Welcome())
        show(AccessState.Unlocking)
        attempt(Step.SIGNING_IN) { services.signIn.into(server) } ?: return
        show(AccessState.Open(shownUrl ?: server.address.home, ++visits))
    }

    /** Runs [action]; on a panel or key failure logs it, shows its problem and returns null. */
    private suspend fun <T> attempt(
        step: Step,
        action: suspend () -> T,
    ): T? {
        val problem =
            try {
                return action()
            } catch (error: ApiException) {
                Problems.of(error.failure, step).also {
                    log.warn(
                        "call_failed",
                        "step" to step,
                        "failure" to error.failure,
                    )
                }
            } catch (error: KeyException) {
                Problems.of(error.problem).also { log.warn("key_refused", "step" to step, "problem" to error.problem) }
            }
        if (problem == Problem.APP_FAILURE) log.error("step_failed_by_app", null, "step" to step)
        show(if (step == Step.PAIRING) AccessState.Welcome(problem) else AccessState.Locked(problem))
        return null
    }

    private fun show(state: AccessState) {
        mutableView.value = AccessView(state, book.current)
    }

    /**
     * Runs [block] as the one current flow, cancelling the one before. A storage failure, or anything else
     * no step expected, is logged and shows APP_FAILURE instead of closing the app.
     */
    private fun launchFlow(block: suspend () -> Unit) {
        job?.cancel()
        job =
            scope.launch {
                runCatching { block() }.onFailure(::flowFailed)
            }
    }

    private fun flowFailed(error: Throwable) {
        when (error) {
            is CancellationException -> throw error
            is StorageException -> {
                log.error("servers_storage_failed", error)
                show(AccessState.Welcome(Problem.APP_FAILURE))
            }
            else -> {
                log.error("flow_failed_unexpectedly", error)
                show(
                    if (book.current.isEmpty) {
                        AccessState.Welcome(
                            Problem.APP_FAILURE,
                        )
                    } else {
                        AccessState.Locked(Problem.APP_FAILURE)
                    },
                )
            }
        }
    }
}
