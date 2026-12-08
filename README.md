# ShiftIron

Native Android strength log for late sessions at Main Line Gym in Paoli. Programs, exercise diagrams, set logging, reminders, and the read-only ShiftFuel card stay on the phone in Room.

The first plan is a 4-day late-night split for a 45–55 minute window after a 2:30–10:30 shift at GSK Upper Merion. Working sets stop at 1–2 reps in reserve. The ShiftFuel card keeps the daily limits in view: 2,000 kcal, 130 g protein, 212 g carbs, 70 g fat, with an 85 g hard stop.

## Build the APK from GitHub

1. Open Actions → Build ShiftIron Debug APK
2. Open the finished run
3. Download the **ShiftIron-debug-apk** artifact
4. Unzip it and install `app-debug.apk` on the phone

A push also builds that artifact. Output of a local build is `app/build/outputs/apk/debug/app-debug.apk`.

## Build locally

```bash
chmod +x gradlew
./gradlew assembleDebug
```

Needs JDK 17 and an Android SDK with platform 36.

## On the phone

Tour days (~5,000 steps, 7:30 PM interior) and vehicle-patrol days (~10,000 steps, multi-building) are a toggle on Today. A heavy lower day on a patrol day can be deferred in one tap. Allow notifications in Settings for the 10:15 PM or 10:45 PM reminder that names the queued day.

Export a JSON backup from Settings before clearing app data. Import replaces the on-phone log with that file. Archiving or switching a program does not delete session history.
