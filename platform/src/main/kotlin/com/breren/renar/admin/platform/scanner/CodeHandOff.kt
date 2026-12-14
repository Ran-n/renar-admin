/*
+ Authors: 	Ran# <ran.hash@proton.me>
+ Created: 	2026/12/14 19:29:15.802243
+ Revised: 	2026/12/14 19:29:15.802243
*/

/*
 * The first QR code a scan reads, handed to the main thread once
 * (QrScanner.kt reads the frames; ScannerStop there stops the camera).
 */
package com.breren.renar.admin.platform.scanner

import java.util.concurrent.Executor
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Hands the first code read to the main thread, once. A scan stopped (cancelled) after the read
 * but before the hand-off runs keeps the code to itself, so a cancelled scan never starts a pairing.
 * [offer] comes from the reader's threads; [stop] and the hand-off itself run on the main thread.
 */
internal class CodeHandOff(
    private val main: Executor,
    private val onCode: (String) -> Unit,
) {
    private val found = AtomicBoolean(false)
    private val stopped = AtomicBoolean(false)

    /** A code was handed over, or the scan stopped: no more frames are needed. */
    val isDone: Boolean
        get() = found.get() || stopped.get()

    /** Hands [text] over unless a code already was or the scan stopped; true when it is the one handed over. */
    fun offer(text: String): Boolean {
        if (stopped.get() || !found.compareAndSet(false, true)) return false
        main.execute { if (!stopped.get()) onCode(text) }
        return true
    }

    /** The scan stopped: nothing more is handed over, not even a code already on its way. */
    fun stop() = stopped.set(true)
}
