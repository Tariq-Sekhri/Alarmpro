package ca.sekhrit.alarmpro.wear

/**
 * Messages between the Alarmpro phone app and the Wear OS app.
 *
 * This file exists twice, in `:app` and in `:wear`, and both copies must stay identical
 * (WearProtocolSyncTest checks that). Payloads are plain UTF-8 text so they can be tested
 * without Android classes.
 */
object WearProtocol {
    /** Phone to watch: an alarm started ringing. */
    const val PATH_RINGING = "/alarmpro/ringing"

    /** Phone to watch: the alarm stopped (dismissed, snoozed or timed out). */
    const val PATH_STOPPED = "/alarmpro/stopped"

    /** Watch to phone: the user pressed dismiss or snooze on the watch. */
    const val PATH_ACTION = "/alarmpro/action"

    const val ACTION_DISMISS = "dismiss"
    const val ACTION_SNOOZE = "snooze"

    data class Ringing(
        val alarmId: String,
        val snoozeAllowed: Boolean,
        /** Time as the phone shows it, for example "7:30 AM" or "07:30". */
        val time: String,
        val label: String
    )

    data class Action(val type: String, val alarmId: String)

    fun encodeRinging(ringing: Ringing): ByteArray =
        listOf(ringing.alarmId, ringing.snoozeAllowed.toString(), ringing.time.singleLine(), ringing.label.singleLine())
            .joinToString("\n")
            .toByteArray(Charsets.UTF_8)

    fun decodeRinging(bytes: ByteArray): Ringing? {
        val parts = bytes.toString(Charsets.UTF_8).split("\n", limit = 4)
        if (parts.size < 4 || parts[0].isBlank()) return null
        val snoozeAllowed = parts[1].toBooleanStrictOrNull() ?: return null
        return Ringing(alarmId = parts[0], snoozeAllowed = snoozeAllowed, time = parts[2], label = parts[3])
    }

    fun encodeAlarmId(alarmId: String): ByteArray = alarmId.toByteArray(Charsets.UTF_8)

    fun decodeAlarmId(bytes: ByteArray): String? =
        bytes.toString(Charsets.UTF_8).takeIf { it.isNotBlank() && '\n' !in it }

    fun encodeAction(action: Action): ByteArray =
        "${action.type}\n${action.alarmId}".toByteArray(Charsets.UTF_8)

    fun decodeAction(bytes: ByteArray): Action? {
        val parts = bytes.toString(Charsets.UTF_8).split("\n", limit = 2)
        if (parts.size < 2 || parts[1].isBlank()) return null
        if (parts[0] != ACTION_DISMISS && parts[0] != ACTION_SNOOZE) return null
        return Action(type = parts[0], alarmId = parts[1])
    }

    private fun String.singleLine(): String = replace('\r', ' ').replace('\n', ' ')
}
