package ca.sekhrit.alarmpro.manifest

import org.junit.Assert.assertEquals
import org.w3c.dom.Element
import org.junit.Test
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

class ManifestSecurityTest {
    private val manifest: Element = listOf("src/main/AndroidManifest.xml", "app/src/main/AndroidManifest.xml")
        .map(::File).first { it.isFile }
        .let { DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(it).documentElement }

    private fun activity(name: String): Element {
        val activities = manifest.getElementsByTagName("activity")
        return (0 until activities.length).map { activities.item(it) as Element }
            .first { it.getAttribute("android:name") == name }
    }

    @Test
    fun `alarm clock intents need the set alarm permission`() {
        // Exported for voice assistants: only apps holding the permission may use it.
        val command = activity(".AlarmClockCommandActivity")
        assertEquals("true", command.getAttribute("android:exported"))
        assertEquals("com.android.alarm.permission.SET_ALARM", command.getAttribute("android:permission"))
    }
}
