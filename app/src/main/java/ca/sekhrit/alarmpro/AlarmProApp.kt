package ca.sekhrit.alarmpro

import android.app.Application
import ca.sekhrit.alarmpro.util.Strings

class AlarmProApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Strings.install(this)
    }
}
