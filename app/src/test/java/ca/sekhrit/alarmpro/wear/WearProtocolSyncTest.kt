package ca.sekhrit.alarmpro.wear

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** The phone and watch apps each carry a copy of WearProtocol. They must not drift apart. */
class WearProtocolSyncTest {
    private val relativePath = "src/main/java/ca/sekhrit/alarmpro/wear/WearProtocol.kt"

    private fun find(vararg candidates: String): File =
        candidates.map(::File).firstOrNull { it.isFile }
            ?: error("WearProtocol.kt not found, tried: ${candidates.toList()}")

    private fun File.normalizedText() = readText().replace("\r\n", "\n")

    @Test
    fun `phone and watch use the same protocol file`() {
        val phone = find(relativePath, "app/$relativePath")
        val watch = find("../wear/$relativePath", "wear/$relativePath")
        assertTrue("Empty protocol file", phone.length() > 0)
        assertEquals("WearProtocol.kt differs between :app and :wear", phone.normalizedText(), watch.normalizedText())
    }
}
