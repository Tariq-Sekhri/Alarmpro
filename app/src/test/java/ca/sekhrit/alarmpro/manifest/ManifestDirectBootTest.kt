package ca.sekhrit.alarmpro.manifest

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

/** Everything that has to run before the first unlock must be marked direct boot aware. */
class ManifestDirectBootTest {
    private val manifest: Element = listOf("src/main/AndroidManifest.xml", "app/src/main/AndroidManifest.xml")
        .map(::File).first { it.isFile }
        .let { DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(it).documentElement }

    private fun component(tag: String, name: String): Element {
        val nodes = manifest.getElementsByTagName(tag)
        return (0 until nodes.length).map { nodes.item(it) as Element }
            .first { it.getAttribute("android:name") == name }
    }

    @Test
    fun `components of the ring chain are direct boot aware`() {
        listOf(
            "receiver" to ".receiver.BootReceiver",
            "receiver" to ".receiver.AlarmReceiver",
            "service" to ".service.AlarmRingingService",
            "activity" to ".AlarmRingActivity",
            // Alarms and timers can be set or deleted by intent before the first unlock.
            "activity" to ".AlarmClockCommandActivity"
        ).forEach { (tag, name) ->
            assertEquals("$name must be directBootAware", "true", component(tag, name).getAttribute("android:directBootAware"))
        }
    }

    @Test
    fun `boot receiver listens for the locked boot`() {
        val actions = component("receiver", ".receiver.BootReceiver").getElementsByTagName("action")
        val names = (0 until actions.length).map { (actions.item(it) as Element).getAttribute("android:name") }
        assertTrue(names.toString(), "android.intent.action.LOCKED_BOOT_COMPLETED" in names)
        assertTrue(names.toString(), "android.intent.action.BOOT_COMPLETED" in names)
    }
}
