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

## Galaxy Watch

ShiftIron Watch is the Wear OS companion for a paired Galaxy Watch. It uses the same package, `com.shiftiron.app`, so it talks to the phone app. The phone keeps the log. The watch shows the exercise you are on, the set, and the rest timer. Logging a set on the watch writes it on the phone, and a set logged on the phone shows up on the watch.

The phone sends that session to Samsung Health through Health Connect, which is how Samsung Health takes a workout from another app. Heart rate and calories are shown on the phone and the watch only when Samsung Health already has them for that session. If it has nothing, those numbers stay blank.

Install the new phone APK over the copy that is already there. That is an in-place update: same app, same signature, newer version code. Do not uninstall. The Room log stays.

### Where the APKs are

A local `./gradlew assembleDebug` writes:

- Phone: `app/build/outputs/apk/debug/app-debug.apk`
- Watch: `watch/build/outputs/apk/debug/watch-debug.apk`

GitHub Actions uploads those as **ShiftIron-debug-apk** and **ShiftIron-watch-debug-apk**.

### On the watch

1. Install the phone APK over the existing ShiftIron app and open it. Allow the health permission when it asks.
2. On the phone, open Samsung Health, then Settings, then Health Connect. Allow Samsung Health to read and write exercise and heart rate.
3. On the watch, open Settings, then About watch, then Software information. Tap Software version until developer mode turns on.
4. Open Settings, then Developer options. Turn on ADB debugging and Debug over Wi-Fi, and note the IP and port.
5. With the computer on that same Wi-Fi, run `adb connect IP:PORT`, then update the watch app in place:

   `adb -s IP:PORT install -r watch-debug.apk`

   That replaces the installed ShiftIron watch app. Do not uninstall it.

The watch and phone need to be paired, with Bluetooth on, or the workout cannot sync.

