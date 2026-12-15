# Wear OS: vibrate the watch when an alarm rings

Alarmpro can make a paired Wear OS watch vibrate while an alarm rings and let you
dismiss or snooze the alarm from the watch. It needs the small watch app in the
`:wear` module on the watch, and Google Play Services on both devices.

## How it works

1. **Settings > Default alarm settings > Vibrate watch** switches the feature on
   (default: off). It only applies to alarms that vibrate (the per-alarm
   "Vibrate during alarm" switch must be on, too).
2. When such an alarm starts ringing, `AlarmRingingService` sends a message to the
   watch over the Wearable Data Layer (`WearBridge`, path `/alarmpro/ringing`).
3. On the watch, `RingListenerService` starts a vibration pattern (about two minutes
   at most), posts a high-priority notification with a full-screen intent, and shows
   `RingActivity` with **Dismiss** and **Snooze**.
4. When the alarm stops on the phone (dismissed, snoozed, timed out), the phone sends
   `/alarmpro/stopped` and the watch stops vibrating.
5. **Dismiss** or **Snooze** on the watch sends `/alarmpro/action` to the phone.
   `WearActionListenerService` runs the same broadcast as the notification buttons,
   but only if that alarm is the one ringing right now.

The messages are plain text (`WearProtocol`). The phone and the watch each carry a
copy of that file; `WearProtocolSyncTest` fails if the two copies differ.

## Install for testing

Both apps use the application id `ca.sekhrit.alarmpro`. This is required: the Data
Layer only delivers messages between apps with the same package name and signing
key. Debug builds from the same machine share the debug keystore, so they match.

1. Pair the watch with the phone (Wear OS app) and enable ADB debugging on the watch
   (Developer options, "Debug over Wi-Fi"), then `adb connect <watch-ip>:<port>`.
2. Install each app on its own device. With several devices connected, Gradle
   installs on all of them, so select one:
   ```sh
   ANDROID_SERIAL=<phone-serial> ./gradlew :app:installDebug
   ANDROID_SERIAL=<watch-serial> ./gradlew :wear:installDebug
   ```
   `adb devices` lists the serials.
3. Open the watch app once. It explains itself and asks for the notification
   permission (needed for the Dismiss/Snooze buttons).
4. On the phone, switch on **Vibrate watch** and set an alarm for the next minute.

`./gradlew assembleDebug` now builds both modules. To build only the phone app use
`./gradlew :app:assembleDebug`.

## Limits

- Delivery is best effort. If the watch is not connected (out of range, Bluetooth or
  airplane mode), the watch does not vibrate and the phone is not told. The phone
  still rings as usual, so treat the watch as an addition, not the only alarm.
- A watch in deep sleep can receive the message a little later than the phone rings.
- Wear OS may restrict vibration from the background. The vibration uses the alarm
  usage for this reason, but how strictly a given watch handles it has to be tried.
- A watch that is not on the wrist, or in a mode that blocks vibration, will not buzz.
- Only alarms are sent to the watch, not timers.
- Without Google Play Services (phone or watch) nothing is sent.

## Signing a release build

The watch app is signed with the same key as the phone app. It reads the same
settings: `keystore.properties` in the project root (`storeFile`, `storePassword`,
`keyAlias`, `keyPassword`) or the environment variables `ANDROID_KEYSTORE_PATH`,
`ANDROID_KEYSTORE_PASSWORD`, `ANDROID_KEY_ALIAS` and `ANDROID_KEY_PASSWORD`. Without
them `:wear:assembleRelease` produces an unsigned APK that cannot be installed.

```sh
./gradlew :app:assembleRelease :wear:assembleRelease
apksigner verify --print-certs app/build/outputs/apk/release/app-release.apk
apksigner verify --print-certs wear/build/outputs/apk/release/wear-release.apk
```

The two `SHA-256 digest` lines of the certificates must be identical. If they differ, the
watch and the phone do not exchange messages. Debug builds always match when they are
built on the same machine, because both use its debug keystore. The CI workflow only
builds the phone app (`:app:bundleRelease`).

## Publishing

The watch app is a separate APK with the same application id as the phone app. On
Google Play it has to be added to the same app as a Wear OS form factor. The Gradle
setup here is meant for local use; the Play configuration is not part of it.
`PRIVACY_POLICY.md` has not been changed. The messages go from phone to watch
through Play Services and not to a server of this app, but check the wording of the
policy before releasing.
