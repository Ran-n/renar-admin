/*
+ Authors: 	Ran# <ran.hash@proton.me>
+ Created: 	2026/12/14 20:02:45.921853
+ Revised: 	2026/12/14 20:06:01.845651
*/

/*
 * About's Install update: shown on a known offer, hidden while a download
 * or an install runs (the banner above has its progress and Cancel then).
 */
package com.breren.renar.admin.ui

import com.breren.renar.admin.model.update.BuildKind
import com.breren.renar.admin.model.update.ReleaseOffer
import com.breren.renar.admin.model.update.ReleaseTarget
import com.breren.renar.admin.model.update.UpdateBanner
import com.breren.renar.admin.model.update.UpdateFailure
import com.breren.renar.admin.model.update.UpdateSettings
import com.breren.renar.admin.model.update.UpdateStatus
import com.breren.renar.admin.model.update.UpdateView
import com.breren.renar.admin.model.update.Version
import com.breren.renar.admin.ui.update.offersInstall
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class InstallOfferTest {
    private val version = Version(1, 1, 0)
    private val offer =
        ReleaseOffer(
            version,
            "GitHub",
            "https://a",
            "https://a/x.apk",
            "https://a/x.b3",
            "https://a/x.sig",
        )

    private fun view(
        offer: ReleaseOffer?,
        banner: UpdateBanner?,
    ) = UpdateView(
        BuildKind.Release(ReleaseTarget.ANDROID_UNIVERSAL),
        Version(1, 0, 0),
        UpdateStatus.NotChecked,
        UpdateSettings(),
        banner,
        offer,
    )

    @Test
    fun aKnownOfferIsOffered() {
        assertTrue(offersInstall(view(offer, UpdateBanner.Offer(offer))))
        assertTrue(offersInstall(view(offer, null)))
    }

    @Test
    fun afterAFailureItIsOfferedAgain() {
        assertTrue(offersInstall(view(offer, UpdateBanner.Failed(version, UpdateFailure.Cancelled))))
    }

    @Test
    fun notWhileItDownloadsOrInstalls() {
        assertFalse(offersInstall(view(offer, UpdateBanner.Downloading(version, 40, 1L))))
        assertFalse(offersInstall(view(offer, UpdateBanner.Installing(version))))
    }

    @Test
    fun nothingWithoutAnOffer() {
        assertFalse(offersInstall(view(null, null)))
    }
}
