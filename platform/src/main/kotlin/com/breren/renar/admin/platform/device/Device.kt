/*
+ Authors: 	Ran# <ran.hash@proton.me>
+ Created: 	2026/12/01 11:18:08.349264
+ Revised: 	2026/12/01 11:18:08.349264
*/

/*
 * Small facts about the phone the model asks for: its name for the panel's
 * Phones page, new ids for paired servers, the clocks (monotonic for the
 * lock and download limits, so changing the date can't unlock the app; the
 * wall clock for "checked at" times), and where update settings are kept.
 */
package com.breren.renar.admin.platform.device

import android.content.SharedPreferences
import android.os.Build
import android.os.SystemClock
import androidx.core.content.edit
import com.breren.renar.admin.model.session.PhoneIdentity
import com.breren.renar.admin.model.time.Clock
import com.breren.renar.admin.model.update.UpdateSettings
import com.breren.renar.admin.model.update.UpdateSettingsStore
import com.breren.renar.admin.model.update.Version
import java.time.Instant
import java.util.UUID

/** The phone's maker and model, as the panel lists it. */
class AndroidPhoneIdentity : PhoneIdentity {
    override val name: String = "${Build.MANUFACTURER} ${Build.MODEL}".trim()

    override fun newServerId(): String = UUID.randomUUID().toString()
}

/** Time since boot: never goes back, unaffected by the phone's date. */
object MonotonicClock : Clock {
    override fun now(): Instant = Instant.ofEpochMilli(SystemClock.elapsedRealtime())
}

/** The phone's date and time, for times saved across runs. */
object WallClock : Clock {
    override fun now(): Instant = Instant.now()
}

/** [UpdateSettings] in shared preferences (excluded from backups like everything else). */
class PreferencesUpdateSettingsStore(
    private val preferences: SharedPreferences,
) : UpdateSettingsStore {
    override fun load(): UpdateSettings =
        UpdateSettings(
            checkAutomatically = preferences.getBoolean(AUTOMATIC, true),
            lastCheck = preferences.getLong(LAST_CHECK, NEVER).takeIf { it != NEVER }?.let(Instant::ofEpochSecond),
            skippedVersion =
                preferences
                    .getString(SKIPPED, null)
                    ?.takeIf { it.length <= MAX_VERSION_LENGTH && Version.parse(it) != null },
        )

    override fun save(settings: UpdateSettings) {
        preferences.edit {
            putBoolean(AUTOMATIC, settings.checkAutomatically)
            putLong(LAST_CHECK, settings.lastCheck?.epochSecond ?: NEVER)
            putString(SKIPPED, settings.skippedVersion)
        }
    }

    private companion object {
        const val AUTOMATIC = "check_automatically"
        const val LAST_CHECK = "last_check"
        const val SKIPPED = "skipped_version"
        const val NEVER = -1L
        const val MAX_VERSION_LENGTH = 64
    }
}
