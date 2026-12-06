# Fajr Alarm

Native Android app (Kotlin + Jetpack Compose, Material 3). No network, no Play Services,
three tiny dependencies (core-ktx, activity-compose, Compose), so the APK stays small and RAM use stays low.

## What it does
- **Fajr time from a degree setting**: pick a convention (MWL 18°, ISNA 15°, Egypt 19.5°, Makkah 18.5°, Karachi 18°, Tehran 17.7°)
  or dial in a custom angle (10 to 22°). Computed offline from solar position.
- **Location**: automatic (coarse location, no Play Services) or manual latitude/longitude.
- **N alarms** (default 10), evenly spaced from **Fajr + 5 min** to **sunrise − 5 min**, both ends included.
- **You can't stop an alarm until you rebuild shuffled sentences** ("Alhamdulillah for waking me up", "I'm heading for Wudu", ...)
  by tapping the words in order. Number of sentences is a setting (default 2). Back button is disabled.
- **Solving it cancels the rest of that day's Fajr alarms.** Tomorrow's alarms are scheduled automatically.
- **14 bundled alarm tracks**, all synthesised by `tools/make_sounds.py` and released as CC0 (public domain).
  Add your own by dropping an `.ogg` into `app/src/main/res/raw/` and adding a line to `Tracks` in `core/Content.kt`.

## Build
Open in Android Studio (Ladybug or newer) and press Run, or:

    ./gradlew testDebugUnitTest      # prayer-time math tests
    ./gradlew assembleRelease        # app/build/outputs/apk/release/*.apk (R8-shrunk, debug-signed for sideloading)

Pushing to GitHub also builds the APKs via `.github/workflows/build-apk.yml` (download them from the Actions run's artifacts).

## Permissions it asks for
Location (coarse), notifications (Android 13+), full-screen alarm over the lock screen (Android 14+).
Alarms are scheduled with `AlarmManager.setAlarmClock`, so they are exact and fire through Doze without a special permission.

## Notes
- Some phone brands (Xiaomi, Oppo, Vivo, Huawei, Samsung "sleeping apps") kill apps aggressively: allow auto-start and
  disable battery optimisation for this app, and test with the **Test an alarm now** button.
- Time zone is the phone's. If you type a manual location in another zone, change the phone's time zone too.
- In the Fajr window the app uses angle-based fallback when the sun never reaches the chosen angle (high-latitude summers).
