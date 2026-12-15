package ca.sekhrit.alarmpro.util

import ca.sekhrit.alarmpro.testutil.FakePrefs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StorageTest {
    private val sample = mapOf(
        "alarms" to "[{\"id\":\"a\"}]",
        "snooze" to 10,
        "lastRun" to 1_700_000_000_000L,
        "speed" to 1.5f,
        "silent" to true,
        "tags" to setOf("x", "y")
    )

    @Test
    fun `migrate copies every value type into an empty device storage`() {
        val credential = FakePrefs(sample)
        val device = FakePrefs()
        assertTrue(Storage.migrate(credential, device))
        assertEquals(sample, device.data)
    }

    @Test
    fun `migrate never overwrites data that is already in device storage`() {
        val credential = FakePrefs(mapOf("alarms" to "old"))
        val device = FakePrefs(mapOf("alarms" to "new"))
        assertFalse(Storage.migrate(credential, device))
        assertEquals("new", device.getString("alarms", null))
    }

    @Test
    fun `migrate does nothing when there is nothing to move`() {
        val device = FakePrefs()
        assertFalse(Storage.migrate(FakePrefs(), device))
        assertTrue(device.data.isEmpty())
        assertEquals(0, device.writes)
    }

    @Test
    fun `backup copy follows the master and drops keys that are gone`() {
        val device = FakePrefs(mapOf("alarms" to "[]", "snooze" to 5))
        val credential = FakePrefs(mapOf("alarms" to "stale", "removed" to true))
        assertTrue(Storage.syncBackupCopy(device, credential))
        assertEquals(device.data, credential.data)
    }

    @Test
    fun `an empty master never wipes the backup copy`() {
        val credential = FakePrefs(mapOf("alarms" to "[]"))
        assertFalse(Storage.syncBackupCopy(FakePrefs(), credential))
        assertEquals(mapOf<String, Any?>("alarms" to "[]"), credential.data)
    }

    @Test
    fun `nothing is written when both sides already match`() {
        val device = FakePrefs(sample)
        val credential = FakePrefs(sample)
        assertFalse(Storage.syncBackupCopy(device, credential))
        assertEquals(0, credential.writes)
    }

    @Test
    fun `app data keeps working through the whole upgrade`() {
        // Before the update everything is in credential storage.
        val credential = FakePrefs(sample)
        val device = FakePrefs()
        Storage.migrate(credential, device)
        // After the move the app only touches the device copy.
        device.edit().putString("alarms", "[{\"id\":\"b\"}]").apply()
        Storage.syncBackupCopy(device, credential)
        assertEquals("[{\"id\":\"b\"}]", credential.getString("alarms", null))
        // A second start must not bring the old data back.
        assertFalse(Storage.migrate(credential, device))
        assertEquals("[{\"id\":\"b\"}]", device.getString("alarms", null))
    }
}
