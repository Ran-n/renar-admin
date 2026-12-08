/*
+ Authors: 	Ran# <ran.hash@proton.me>
+ Created: 	2026/12/08 19:30:09.282763
+ Revised: 	2026/12/08 19:30:09.282763
*/

/*
 * Each PackageInstaller answer becomes a fixed reason the screens word in
 * every language; the installer's own text never reaches them.
 */
package com.breren.renar.admin.platform.install

import android.content.pm.PackageInstaller
import com.breren.renar.admin.model.update.InstallReason
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.IOException

class InstallStatusesTest {
    @Test
    fun `each refusal Android names has its own reason`() {
        mapOf(
            PackageInstaller.STATUS_FAILURE_ABORTED to InstallReason.REFUSED,
            PackageInstaller.STATUS_FAILURE_STORAGE to InstallReason.NO_SPACE,
            PackageInstaller.STATUS_FAILURE_CONFLICT to InstallReason.CONFLICT,
            PackageInstaller.STATUS_FAILURE_INCOMPATIBLE to InstallReason.INCOMPATIBLE,
            PackageInstaller.STATUS_FAILURE_INVALID to InstallReason.INVALID,
            PackageInstaller.STATUS_FAILURE_BLOCKED to InstallReason.BLOCKED,
        ).forEach { (status, reason) -> assertEquals(reason, InstallStatuses.reasonOf(status)) }
    }

    @Test
    fun `any other status is a plain failure`() {
        assertEquals(InstallReason.FAILED, InstallStatuses.reasonOf(PackageInstaller.STATUS_FAILURE))
        assertEquals(InstallReason.FAILED, InstallStatuses.reasonOf(UNKNOWN_STATUS))
    }

    @Test
    fun `a session that couldn't be written for space says so, anything else is a failure`() {
        assertEquals(InstallReason.NO_SPACE, InstallStatuses.reasonOf(IOException("No space left on device")))
        assertEquals(InstallReason.FAILED, InstallStatuses.reasonOf(IOException("Broken pipe")))
        assertEquals(InstallReason.FAILED, InstallStatuses.reasonOf(IOException()))
    }

    private companion object {
        const val UNKNOWN_STATUS = 99
    }
}
