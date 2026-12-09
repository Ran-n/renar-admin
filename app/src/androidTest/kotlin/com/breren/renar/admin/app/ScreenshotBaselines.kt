/*
+ Authors: 	Ran# <ran.hash@proton.me>
+ Created: 	2026/12/09 08:58:28.278160
+ Revised: 	2026/12/09 08:58:28.278160
*/

package com.breren.renar.admin.app

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.services.storage.TestStorage
import java.io.FileNotFoundException
import kotlin.math.abs

/**
 * Compares a capture with its reviewed baseline in androidTest/assets/screenshots. Writes the capture to the test
 * outputs first, so a new or changed screen can be reviewed there.
 */

/** Null when [shot] matches the baseline [file]; else why not. Writes [shot] to the test outputs. */
internal fun checkBaseline(
    file: String,
    shot: Bitmap,
): String? {
    TestStorage().openOutputFile("screenshots/$file").use { shot.compress(Bitmap.CompressFormat.PNG, 100, it) }
    val baseline = baseline(file)
    val sameSize = baseline?.takeIf { it.width == shot.width && it.height == shot.height }
    val differing = sameSize?.let { differingPixels(it, shot) }
    return when {
        baseline == null -> "$file: no baseline (review the capture in the test outputs and add it)"
        differing == null -> "$file: ${shot.width}x${shot.height}, baseline ${baseline.width}x${baseline.height}"
        differing <= shot.width * shot.height * MAX_DIFFERING -> null
        else -> "$file: $differing pixels differ"
    }
}

private fun baseline(file: String): Bitmap? =
    try {
        InstrumentationRegistry.getInstrumentation().context.assets.open("screenshots/$file").use {
            BitmapFactory.decodeStream(it)
        }
    } catch (_: FileNotFoundException) {
        null
    }

private fun differingPixels(
    a: Bitmap,
    b: Bitmap,
): Int {
    val first = IntArray(a.width * a.height).also { a.getPixels(it, 0, a.width, 0, 0, a.width, a.height) }
    val second = IntArray(b.width * b.height).also { b.getPixels(it, 0, b.width, 0, 0, b.width, b.height) }
    return first.indices.count { channelsDiffer(first[it], second[it]) }
}

private fun channelsDiffer(
    a: Int,
    b: Int,
): Boolean = CHANNEL_SHIFTS.any { shift -> abs((a shr shift and BYTE) - (b shr shift and BYTE)) > TOLERANCE }

private const val MAX_DIFFERING = 0.002
private const val TOLERANCE = 24
private const val BYTE = 0xFF
private val CHANNEL_SHIFTS = listOf(0, 8, 16, 24)
