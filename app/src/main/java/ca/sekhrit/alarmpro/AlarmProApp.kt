package ca.sekhrit.alarmpro

import android.app.Application
import ca.sekhrit.alarmpro.util.Storage
import ca.sekhrit.alarmpro.util.Strings

class AlarmProApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Strings.install(this)
        // Moves data from credential-protected storage once. Skipped while the phone is still locked.
        Storage.onUserUnlocked(this)
    }
}
