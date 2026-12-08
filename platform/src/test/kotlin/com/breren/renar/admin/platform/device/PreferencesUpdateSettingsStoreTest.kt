/*
+ Authors: 	Ran# <ran.hash@proton.me>
+ Created: 	2026/12/08 19:46:03.986671
+ Revised: 	2026/12/08 19:46:03.986671
*/

/*
 * The update settings survive a restart as they were saved, start with
 * automatic checks on and no last check, and a skipped version that isn't
 * one (edited or corrupted preferences) is dropped instead of trusted.
 */
package com.breren.renar.admin.platform.device

import android.content.SharedPreferences
import com.breren.renar.admin.model.update.UpdateSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class PreferencesUpdateSettingsStoreTest {
    private val preferences = MemoryPreferences()
    private val store = PreferencesUpdateSettingsStore(preferences)

    @Test
    fun `nothing saved means automatic checks and never checked`() {
        val settings = store.load()
        assertTrue(settings.checkAutomatically)
        assertNull(settings.lastCheck)
        assertNull(settings.skippedVersion)
    }

    @Test
    fun `what is saved comes back`() {
        val saved = UpdateSettings(false, Instant.ofEpochSecond(1_765_000_000), "1.2.3")
        store.save(saved)
        assertEquals(saved, PreferencesUpdateSettingsStore(preferences).load())
    }

    @Test
    fun `clearing the skipped version and the last check is kept`() {
        store.save(UpdateSettings(true, Instant.ofEpochSecond(1), "1.2.3"))
        store.save(UpdateSettings(true, null, null))
        assertEquals(UpdateSettings(true, null, null), store.load())
    }

    @Test
    fun `a skipped version that isn't a version is dropped`() {
        preferences.edit().putString("skipped_version", "not-a-version").apply()
        assertNull(store.load().skippedVersion)
        preferences.edit().putString("skipped_version", "1." + "9".repeat(100) + ".0").apply()
        assertNull(store.load().skippedVersion)
    }
}

/** SharedPreferences in memory, for what the store uses. */
private class MemoryPreferences : SharedPreferences {
    val values = mutableMapOf<String, Any?>()

    override fun getAll(): Map<String, *> = values.toMap()

    override fun getString(
        key: String,
        defValue: String?,
    ): String? = values[key] as String? ?: defValue

    override fun getStringSet(
        key: String,
        defValues: Set<String>?,
    ): Set<String>? = defValues

    override fun getInt(
        key: String,
        defValue: Int,
    ): Int = values[key] as Int? ?: defValue

    override fun getLong(
        key: String,
        defValue: Long,
    ): Long = values[key] as Long? ?: defValue

    override fun getFloat(
        key: String,
        defValue: Float,
    ): Float = values[key] as Float? ?: defValue

    override fun getBoolean(
        key: String,
        defValue: Boolean, // flag-ok: SharedPreferences' own signature
    ): Boolean = values[key] as Boolean? ?: defValue

    override fun contains(key: String): Boolean = key in values

    override fun edit(): SharedPreferences.Editor = Editor()

    override fun registerOnSharedPreferenceChangeListener(
        listener: SharedPreferences.OnSharedPreferenceChangeListener,
    ) = Unit

    override fun unregisterOnSharedPreferenceChangeListener(
        listener: SharedPreferences.OnSharedPreferenceChangeListener,
    ) = Unit

    private inner class Editor : SharedPreferences.Editor {
        private val changes = mutableMapOf<String, Any?>()

        override fun putString(
            key: String,
            value: String?,
        ) = apply { changes[key] = value }

        override fun putStringSet(
            key: String,
            values: Set<String>?,
        ) = apply { changes[key] = values }

        override fun putInt(
            key: String,
            value: Int,
        ) = apply { changes[key] = value }

        override fun putLong(
            key: String,
            value: Long,
        ) = apply { changes[key] = value }

        override fun putFloat(
            key: String,
            value: Float,
        ) = apply { changes[key] = value }

        override fun putBoolean(
            key: String,
            value: Boolean, // flag-ok: SharedPreferences.Editor's own signature
        ) = apply { changes[key] = value }

        override fun remove(key: String) = apply { changes[key] = null }

        override fun clear() = apply { values.clear() }

        override fun commit(): Boolean {
            apply()
            return true
        }

        override fun apply() {
            changes.forEach { (key, value) -> if (value == null) values.remove(key) else values[key] = value }
            changes.clear()
        }
    }
}
