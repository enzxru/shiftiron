# ShiftIron

Native Android strength log for late sessions at Main Line Gym in Paoli. Programs, exercise diagrams, set logging, reminders, and the read-only ShiftFuel card stay on the phone in Room.

The first plan is a 4-day late-night split for a 45–55 minute window after a 2:30–10:30 shift at GSK Upper Merion. Working sets stop at 1–2 reps in reserve. The ShiftFuel card keeps the daily limits in view: 2,000 kcal, 130 g protein, 212 g carbs, 70 g fat, with an 85 g hard stop.

## Build the APK from GitHub

1. Open Actions → Build ShiftIron Debug APK
2. Open the finished run
3. Download the **ShiftIron-debug-apk** artifact
4. Unzip it and install `app-debug.apk` on the phone. Install it over the copy that is already there. You do not need to uninstall.

A push also builds that artifact. Output of a local build is `app/build/outputs/apk/debug/app-debug.apk`.

## Build locally

```bash
chmod +x gradlew
./gradlew assembleDebug
```

Needs JDK 17 and an Android SDK with platform 36.

## On the phone

Readiness is Day Off, Control Center, 5k Tour, or 10k Patrol. A heavy lower day on a patrol day can be deferred in one tap. Allow notifications in Settings for the 10:15 PM or 10:45 PM reminder that names the queued day.

An update install keeps the Room database. A full uninstall removes it. The app also keeps a copy at Downloads/ShiftIron/shiftiron-log.json and reads that copy back on the next install when the new database has no sessions. Allow all-files access when Android asks, so that copy can be written. Export from Settings still replaces the on-phone log with a chosen file. Archiving or switching a program does not delete session history.
