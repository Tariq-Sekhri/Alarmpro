# Localization

Alarmpro follows the system language. English is the default (`res/values`),
German is provided in `res/values-de`. Android picks the matching folder
automatically; any other language falls back to English.

## How texts are used

- **Compose and Android code:** every user-visible text is a string resource.
  Code that has no `Context` (formatters, enums, receivers, view models) uses
  `Strings.get(R.string.x, args)` and `Strings.plural(R.plurals.x, n, args)`.
  `AlarmProApp` installs it at startup.
- **Counts and units** use `plurals` (`unit_minutes`, `alarms_count`, ...).
  German `unit_days` is in the dative ("in 2 Tagen") because days are only shown
  after "in".
- **Enum labels** (sort mode, time picker style, speech rate, ...) store a string
  resource id and expose `label` as a getter, so they always follow the language.
- **Date patterns** that need a different order per language are resources too
  (`pattern_card_date`, `pattern_clock_date`, `pattern_month_day`).
- **Not translated:** log and exception messages in `BackupRestore`, intent
  extras, preference keys and routes.

## Spoken texts

The default texts for alarm and timer speech are translated
(`default_*_speech_*`). A saved text that still equals the English default counts
as "never customized" and follows the language
(`resolveSpeechTemplate`). A text the user has edited is never replaced. Speech
output uses the device's text-to-speech language.

## Adding a language

1. Copy `res/values/strings.xml` to `res/values-<code>/strings.xml` and translate
   it. Keep the placeholders (`%1$d`, `%2$s`) and add the plural forms your
   language needs.
2. Run `./gradlew :app:testDebugUnitTest`. `StringResourcesTest` currently checks
   `values-de`; add the new folder to it to get the same checks.

## Testing

Unit tests use `TestStrings.install("values-de", Locale.GERMAN)` to run code
against the real translations without a device. `StringResourcesTest` checks
that every English string has a German translation with identical placeholders.

## Checking on a device

Change the system language to German (or use the per-app language on
Android 13+). The activity is recreated, so open screens switch immediately.
Notification channel names and descriptions are updated the next time a notification of that type is shown.
