# Alarms after a restart (Direct Boot)

After a restart Android keeps the phone in a locked state until the user enters the
PIN for the first time. Before that, credential-encrypted storage is not readable and
`BOOT_COMPLETED` has not been sent. An alarm app that only reacts after the unlock does
not ring if the phone restarted on its own during the night (update, empty battery).

## What Alarmpro does

- **Data lives in device-protected storage.** All preference files (`alarmpro_prefs`,
  `stopwatch_runtime`) are read and written through `Storage.prefs`, which uses the
  device-protected storage that Android can read right after boot.
- **The ring chain is direct boot aware** in the manifest: `BootReceiver`, `AlarmReceiver`,
  `AlarmRingingService` and `AlarmRingActivity`.
- **Alarm intents work before the unlock, too.** `AlarmClockCommandActivity` is direct boot
  aware, so `SET_ALARM`, `DELETE_ALARM` and `SET_TIMER` save and schedule as usual. The app
  is not opened in that state (the main screen needs the unlock); only the confirmation toast
  is shown. Stopwatch commands and "show alarms or timers" do nothing until the unlock.
- **`BootReceiver` also listens for `LOCKED_BOOT_COMPLETED`.** It reschedules alarms,
  timers and stopwatches before the first unlock. `BOOT_COMPLETED` follows after the
  unlock and schedules everything again, which is harmless.
- **Settings are available too**, because they are in the same file as the alarms, so
  vibration, snooze and the other defaults apply as usual.

## Migration and backup

- On the first start after the update (and on every start), `Storage.onUserUnlocked` copies
  the old credential-protected files to device-protected storage if the latter is still
  empty. It never overwrites data that was already moved.
- Auto Backup only saves credential-protected storage. To keep cloud backup and device
  transfer working, a copy of each file is kept there. It is refreshed when the app starts,
  when the main screen is left, after an import, and after a restart. The device-protected
  file is always the master; an empty master never wipes the copy.
- On a new phone the restored credential-protected files are moved over at the first start.

## Limits

- A custom alarm sound from a file or the media library may not be readable before the
  unlock. The service then plays the system default alarm sound.
- Text-to-speech and the Wear OS bridge (Play Services) may not be available before the
  unlock, so the spoken time and the watch can be missing for that alarm.
- Device-protected storage is encrypted with the device key but not with the lock-screen
  credential. Alarm times, labels and settings are therefore readable by the app itself
  before the unlock. They are not accessible to other apps.
- The Auto Backup copy can be a little behind: changes made by background components
  after the app was last open reach it at the next start.
- Manufacturers that block auto-start of apps can still prevent the receivers from
  running. That is outside the app.

## Test on a device

1. Set a PIN or pattern lock screen.
2. Set an alarm for about three minutes from now.
3. Restart the phone and **do not unlock it**.
4. At the alarm time the alarm should ring and show the ring screen over the lock screen.
   To test the intents, run `SET_ALARM` or `DELETE_ALARM` with `adb shell am start` at this
   point (see docs/intents.md). The toast appears and the alarm list is updated.
5. Unlock afterwards: the alarm list, groups and settings should be unchanged, and the
   next alarms are still scheduled (`adb shell dumpsys alarm | grep alarmpro`).

Also check the upgrade: install the previous version, create alarms, install this
version over it without uninstalling, and confirm that all alarms and settings are
still there.
