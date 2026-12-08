/*
+ Authors: 	Ran# <ran.hash@proton.me>
+ Created: 	2026/12/01 11:18:08.812093
+ Revised: 	2026/12/08 19:51:10.612531
*/

/*
 * The camera view that reads the pairing QR code: CameraX shows the back
 * camera and ML Kit's bundled barcode model (inside the app, so no Google
 * service is asked) reads QR codes from each frame. The first code read is
 * handed over once; the camera stops with the lifecycle it is bound to.
 * The camera permission is the app's to ask (MainActivity). A camera or a
 * barcode reader that fails to start is logged and reported through
 * `onError`, never thrown: the screen shows it and offers to try again.
 */
package com.breren.renar.admin.platform.scanner

import android.content.Context
import androidx.annotation.OptIn
import androidx.camera.core.CameraSelector
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import com.breren.renar.admin.model.logging.Logger
import com.google.mlkit.vision.barcode.BarcodeScanner
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import java.util.concurrent.Executor
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/** Builds camera views that read one QR code. */
class QrScanner(
    private val log: Logger,
) {
    /**
     * A camera preview bound to [owner]'s lifecycle; [onCode] gets the first QR
     * text, on the main thread. A failure to start the camera or the reader
     * goes to [onError], on the main thread. Call [ScannerSession.stop] when
     * the view leaves the screen.
     */
    fun start(
        context: Context,
        owner: LifecycleOwner,
        onCode: (String) -> Unit,
        onError: (Throwable) -> Unit,
    ): ScannerSession {
        val view = PreviewView(context)
        val main = ContextCompat.getMainExecutor(context)
        val reader =
            runCatching { Reader(log, main, onCode) }
                .getOrElse { return failed(view, main, it, onError) }
        val providerFuture = ProcessCameraProvider.getInstance(context)
        val session =
            ScannerSession(view) {
                ScannerStop.stop(
                    providerReady = providerFuture.isDone,
                    unbind = {
                        // A provider that failed to start throws again here; it was reported then.
                        runCatching { providerFuture.get().unbindAll() }
                            .onFailure { log.warn("camera_unbind_failed", "error" to it::class.simpleName) }
                    },
                    closeReader = reader::close,
                )
            }
        providerFuture.addListener(
            {
                runCatching { bind(providerFuture.get(), view, owner, reader) }.onFailure {
                    reader.close()
                    log.error("camera_failed", it)
                    onError(it)
                }
            },
            main,
        )
        return session
    }

    private fun failed(
        view: PreviewView,
        main: Executor,
        error: Throwable,
        onError: (Throwable) -> Unit,
    ): ScannerSession {
        log.error("reader_failed", error)
        main.execute { onError(error) }
        return ScannerSession(view) {}
    }

    private fun bind(
        provider: ProcessCameraProvider,
        view: PreviewView,
        owner: LifecycleOwner,
        reader: Reader,
    ) {
        if (reader.isClosed) return
        val preview = Preview.Builder().build().also { it.surfaceProvider = view.surfaceProvider }
        val analysis =
            ImageAnalysis
                .Builder()
                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                .build()
                .also { it.setAnalyzer(reader.executor, reader) }
        provider.unbindAll()
        provider.bindToLifecycle(owner, CameraSelector.DEFAULT_BACK_CAMERA, preview, analysis)
        log.info("camera_started")
    }

    /** A running scan: its view, and how to stop the camera and the reader. */
    class ScannerSession internal constructor(
        val view: PreviewView,
        private val stopAll: () -> Unit,
    ) {
        fun stop() = stopAll()
    }

    /** Reads QR codes from frames until one is found. */
    internal class Reader(
        private val log: Logger,
        private val main: Executor,
        private val onCode: (String) -> Unit,
    ) : ImageAnalysis.Analyzer {
        // The scanner first: if ML Kit fails to start, no executor thread is left behind.
        private val scanner: BarcodeScanner =
            BarcodeScanning.getClient(BarcodeScannerOptions.Builder().setBarcodeFormats(Barcode.FORMAT_QR_CODE).build())
        val executor: ExecutorService = Executors.newSingleThreadExecutor()
        private val found = AtomicBoolean(false)
        private val closed = AtomicBoolean(false)

        val isClosed: Boolean
            get() = closed.get()

        @OptIn(ExperimentalGetImage::class)
        override fun analyze(frame: ImageProxy) {
            val image = frame.image
            if (image == null || found.get() || closed.get()) return frame.close()
            scanner
                .process(InputImage.fromMediaImage(image, frame.imageInfo.rotationDegrees))
                .addOnSuccessListener { codes -> codes.firstNotNullOfOrNull { it.rawValue }?.let(::deliver) }
                .addOnFailureListener { log.warn("frame_unreadable", "error" to it::class.simpleName) }
                .addOnCompleteListener { frame.close() }
        }

        private fun deliver(text: String) {
            if (found.compareAndSet(false, true)) {
                log.info("code_read")
                main.execute { onCode(text) }
            }
        }

        fun close() {
            if (!closed.compareAndSet(false, true)) return
            scanner.close()
            executor.shutdown()
        }
    }
}

/**
 * The order a scan stops in, on the main thread and never waiting: with the camera provider ready,
 * the camera is unbound first, so no frame reaches the reader after its thread is shut down; with
 * it not ready yet, nothing is bound, and the closed reader makes the pending bind skip itself (an
 * unbind deferred to then could stop the camera of a newer scan, the provider being shared).
 */
internal object ScannerStop {
    fun stop(
        providerReady: Boolean, // flag-ok: the provider future's own state, read once by the caller
        unbind: () -> Unit,
        closeReader: () -> Unit,
    ) {
        if (providerReady) unbind()
        closeReader()
    }
}
