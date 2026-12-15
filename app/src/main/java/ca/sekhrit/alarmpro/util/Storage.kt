package ca.sekhrit.alarmpro.util

import android.content.Context
import android.content.SharedPreferences
import android.os.UserManager

/**
 * Where the app keeps its data.
 *
 * The preference files live in device-protected storage, which Android can read right after
 * boot, before the user unlocks the phone for the first time. That is what lets alarms be
 * rescheduled and ring after an unattended restart (see docs/direct-boot.md).
 *
 * Auto Backup only saves credential-protected storage, so a copy of each file is kept there:
 * data is moved over once ([migrate]) and the copy is refreshed from time to time
 * ([syncBackupCopy]). The device-protected file is always the master.
 */
object Storage {
    const val MAIN_PREFS = "alarmpro_prefs"
    const val STOPWATCH_PREFS = "stopwatch_runtime"

    /** Every preference file of the app. */
    val allPrefs = listOf(MAIN_PREFS, STOPWATCH_PREFS)

    fun prefs(context: Context, name: String): SharedPreferences =
        deviceProtected(context).getSharedPreferences(name, Context.MODE_PRIVATE)

    /** False between boot and the first unlock, when credential-protected storage is unavailable. */
    fun isUnlocked(context: Context): Boolean =
        context.getSystemService(UserManager::class.java)?.isUserUnlocked ?: true

    /** Moves old data over and refreshes the backup copy. Does nothing while the phone is locked. */
    fun onUserUnlocked(context: Context) {
        if (!isUnlocked(context)) return
        val app = context.applicationContext ?: context
        for (name in allPrefs) {
            migrate(app.getSharedPreferences(name, Context.MODE_PRIVATE), prefs(app, name))
        }
        refreshBackupCopy(context)
    }

    /** Refreshes the credential-protected copy that Auto Backup reads. */
    fun refreshBackupCopy(context: Context) {
        if (!isUnlocked(context)) return
        val app = context.applicationContext ?: context
        for (name in allPrefs) {
            syncBackupCopy(prefs(app, name), app.getSharedPreferences(name, Context.MODE_PRIVATE))
        }
    }

    /**
     * Copies [credential] into [deviceProtected], but only while the latter has no data yet,
     * so data that was already moved is never overwritten. Returns true if data was copied.
     */
    fun migrate(credential: SharedPreferences, deviceProtected: SharedPreferences): Boolean {
        if (deviceProtected.all.isNotEmpty() || credential.all.isEmpty()) return false
        copyAll(credential, deviceProtected)
        return true
    }

    /**
     * Replaces [credential] with the content of [deviceProtected]. An empty master never
     * wipes the copy, and nothing is written when both already match.
     */
    fun syncBackupCopy(deviceProtected: SharedPreferences, credential: SharedPreferences): Boolean {
        val master = deviceProtected.all
        if (master.isEmpty() || master == credential.all) return false
        copyAll(deviceProtected, credential)
        return true
    }

    private fun copyAll(from: SharedPreferences, to: SharedPreferences) {
        val editor = to.edit().clear()
        for ((key, value) in from.all) {
            when (value) {
                is String -> editor.putString(key, value)
                is Int -> editor.putInt(key, value)
                is Long -> editor.putLong(key, value)
                is Float -> editor.putFloat(key, value)
                is Boolean -> editor.putBoolean(key, value)
                is Set<*> -> editor.putStringSet(key, value.filterIsInstance<String>().toSet())
            }
        }
        editor.apply()
    }

    private fun deviceProtected(context: Context): Context {
        val app = context.applicationContext ?: context
        return if (app.isDeviceProtectedStorage) app else app.createDeviceProtectedStorageContext()
    }
}
