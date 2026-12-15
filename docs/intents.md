# External intents

Alarmpro handles the standard Android alarm-clock intents so that voice
assistants (Google Assistant, Gemini) and automation tools can create and delete
alarms without opening the app.

All intents are handled by `AlarmClockCommandActivity`, a separate
`Theme.NoDisplay` activity. It reads and writes the same storage as the app and
schedules through `AlarmScheduler`, so it works while the app is in the
background or not running at all. If the app is open in the background, its
alarm list refreshes the next time it comes to the foreground.

## Who may send these intents

`AlarmClockCommandActivity` is protected by the platform permission
`com.android.alarm.permission.SET_ALARM`, like the system clock. Without it any
installed app could create or delete alarms, and `DELETE_ALARM` with
`android.all` removes every alarm. Voice assistants and automation apps that
send these intents declare the permission in their manifest (it is granted
automatically at install time):

```xml
<uses-permission android:name="com.android.alarm.permission.SET_ALARM" />
```

An app without it gets a `SecurityException` ("Permission Denial") when it tries
to start the activity. Calls from `adb shell` are normally allowed; if one is
denied, that is the cause.

## Supported actions

| Action | Purpose |
| --- | --- |
| `android.intent.action.SET_ALARM` | Create an alarm |
| `android.intent.action.DELETE_ALARM` | Delete one or more alarms |
| `android.intent.action.SET_TIMER` | Start a timer |
| `android.intent.action.SHOW_ALARMS` / `SHOW_TIMERS` | Open the alarm or timer tab |
| `com.android.deskclock.action.START_STOPWATCH` / `STOP_STOPWATCH` / `RESET_STOPWATCH` | Control the stopwatch |

## Create an alarm (`SET_ALARM`)

| Extra | Type | Description |
| --- | --- | --- |
| `android.intent.extra.alarm.HOUR` | int | Hour, 0-23. Required. |
| `android.intent.extra.alarm.MINUTES` | int | Minute, 0-59. Required. |
| `android.intent.extra.alarm.MESSAGE` | string | Alarm label. |
| `android.intent.extra.alarm.DAYS` | int array list | Repeat days using `java.util.Calendar` constants. Creates a weekly alarm. |
| `android.intent.extra.alarm.VIBRATE` | boolean | Overrides the default vibration setting. |
| `android.intent.extra.alarm.SKIP_UI` | boolean | If `true`, show only a toast and do not open the app. |

**Same name overwrites.** If a named alarm (`MESSAGE`) already exists, it is
overwritten instead of adding a duplicate. The name is compared ignoring case and
surrounding spaces and must match completely ("Gym" does not match "Gym class").
Archived alarms are ignored, and an alarm without a name is always added as a new
one. If several alarms share the name, the first one in the list is overwritten.
The existing alarm gets the new time and repeat rule, is switched on again, and a
pending skip or snooze is cleared. Everything the intent does not carry (sound,
snooze settings, group) keeps the user's values; `VIBRATE` is applied only if it
is sent. The toast then says `Alarm updated for HH:MM`.

Without `DAYS` the alarm is a one-time alarm. It rings today if the time is
still ahead, otherwise tomorrow. All other settings (snooze, sound, wake check,
delete after dismiss) come from the app's default alarm settings. If hour or
minute is missing or out of range, the app opens on the alarm tab and nothing is
created.

## Delete alarms (`DELETE_ALARM`)

`android.intent.action.DELETE_ALARM` is hidden in the public SDK
(`AlarmClock.ACTION_DELETE_ALARM` is `@hide`), so the action string is used
directly.

Alarms are selected with `android.intent.extra.alarm.SEARCH_MODE`:

| Search mode | Selects | Extras used |
| --- | --- | --- |
| `android.all` | Every alarm | none |
| `android.next` | The enabled alarm that rings next | none |
| `android.time` | Alarms with this time | `HOUR`, `MINUTES`, optional `IS_PM` |
| `android.label` | Alarms whose label contains the text (case-insensitive) | `MESSAGE` |

If no search mode is given it is inferred: hour and minute present means
`android.time`, otherwise a label means `android.label`. With neither, the app
opens on the alarm tab and nothing is deleted.

`HOUR` is read as a 24-hour value. If `android.intent.extra.alarm.IS_PM` is
present and `HOUR` is 1-12, the hour is converted (`9` + PM = 21:00,
`12` + AM = 00:00).

Behavior:

- Deleting cancels the alarm's schedule and notifications, removes it from
  storage and removes groups that became empty.
- Archived alarms are never matched.
- The app does not open. A toast reports `Alarm deleted`, `N alarms deleted` or
  `No matching alarm found`.
- An alarm that is ringing at that moment is not stopped. Only its notification
  is removed.

## Testing with adb

```sh
# Create an alarm at 07:30 without opening the app
adb shell am start -p ca.sekhrit.alarmpro -a android.intent.action.SET_ALARM \
  --ei android.intent.extra.alarm.HOUR 7 --ei android.intent.extra.alarm.MINUTES 30 \
  --es android.intent.extra.alarm.MESSAGE "Gym" --ez android.intent.extra.alarm.SKIP_UI true

# Delete by label
adb shell am start -p ca.sekhrit.alarmpro -a android.intent.action.DELETE_ALARM \
  --es android.intent.extra.alarm.SEARCH_MODE android.label \
  --es android.intent.extra.alarm.MESSAGE "Gym"

# Delete by time (21:15)
adb shell am start -p ca.sekhrit.alarmpro -a android.intent.action.DELETE_ALARM \
  --es android.intent.extra.alarm.SEARCH_MODE android.time \
  --ei android.intent.extra.alarm.HOUR 9 --ei android.intent.extra.alarm.MINUTES 15 \
  --ez android.intent.extra.alarm.IS_PM true

# Delete the next alarm / all alarms
adb shell am start -p ca.sekhrit.alarmpro -a android.intent.action.DELETE_ALARM \
  --es android.intent.extra.alarm.SEARCH_MODE android.next
adb shell am start -p ca.sekhrit.alarmpro -a android.intent.action.DELETE_ALARM \
  --es android.intent.extra.alarm.SEARCH_MODE android.all

# Check which alarms are scheduled
adb shell dumpsys alarm | grep -i alarmpro
```

Note: `adb shell am force-stop` removes all of an app's scheduled alarms from
Android and puts the app in the stopped state. Saved alarms are rescheduled when
the app is started again or after a reboot, once the device is unlocked. Use a
reboot or swiping the app from recents for realistic tests.

## Implementation notes

- `AlarmClockCommandActivity` has `taskAffinity=""` so that launching it does not
  bring the app's task to the foreground. `openMain()` therefore starts
  `MainActivity` with `FLAG_ACTIVITY_NEW_TASK`.
- Search logic lives in `util/AlarmSearch.kt` and is unit tested in
  `AlarmSearchTest`. Deletion lives in `AlarmActions.delete()`.
