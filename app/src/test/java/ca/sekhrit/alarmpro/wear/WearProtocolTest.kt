package ca.sekhrit.alarmpro.wear

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WearProtocolTest {
    @Test
    fun `ringing message survives a round trip`() {
        val ringing = WearProtocol.Ringing("id-1", snoozeAllowed = true, time = "7:30 AM", label = "Gym")
        assertEquals(ringing, WearProtocol.decodeRinging(WearProtocol.encodeRinging(ringing)))
    }

    @Test
    fun `an empty label is kept`() {
        val ringing = WearProtocol.Ringing("id-1", snoozeAllowed = false, time = "07:30", label = "")
        assertEquals(ringing, WearProtocol.decodeRinging(WearProtocol.encodeRinging(ringing)))
    }

    @Test
    fun `line breaks in a label are flattened`() {
        val ringing = WearProtocol.Ringing("id-1", snoozeAllowed = true, time = "07:30", label = "Gym\nLegs\r\nDay")
        assertEquals("Gym Legs  Day", WearProtocol.decodeRinging(WearProtocol.encodeRinging(ringing))?.label)
    }

    @Test
    fun `broken ringing messages are rejected`() {
        assertNull(WearProtocol.decodeRinging(ByteArray(0)))
        assertNull(WearProtocol.decodeRinging("id\ntrue\n07:30".toByteArray()))
        assertNull(WearProtocol.decodeRinging("\ntrue\n07:30\nGym".toByteArray()))
        assertNull(WearProtocol.decodeRinging("id\nmaybe\n07:30\nGym".toByteArray()))
    }

    @Test
    fun `alarm id round trip`() {
        assertEquals("id-1", WearProtocol.decodeAlarmId(WearProtocol.encodeAlarmId("id-1")))
        assertNull(WearProtocol.decodeAlarmId(ByteArray(0)))
        assertNull(WearProtocol.decodeAlarmId("a\nb".toByteArray()))
    }

    @Test
    fun `actions survive a round trip`() {
        val dismiss = WearProtocol.Action(WearProtocol.ACTION_DISMISS, "id-1")
        val snooze = WearProtocol.Action(WearProtocol.ACTION_SNOOZE, "id-2")
        assertEquals(dismiss, WearProtocol.decodeAction(WearProtocol.encodeAction(dismiss)))
        assertEquals(snooze, WearProtocol.decodeAction(WearProtocol.encodeAction(snooze)))
    }

    @Test
    fun `unknown or incomplete actions are rejected`() {
        assertNull(WearProtocol.decodeAction("delete\nid-1".toByteArray()))
        assertNull(WearProtocol.decodeAction("dismiss".toByteArray()))
        assertNull(WearProtocol.decodeAction("dismiss\n ".toByteArray()))
    }
}
