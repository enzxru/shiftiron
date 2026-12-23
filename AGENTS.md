---
description: Project guardrails for ShiftIron native Android + Wear OS updates, exercise selection, and APK builds.
---

# ShiftIron Agent Rules

## Git & APK Delivery
- ShiftIron on `main` is a native Android (Jetpack Compose) + Wear OS companion app built via `.github/workflows/build-apk.yml` (`ShiftIron-debug-apk` and `ShiftIron-watch-debug-apk`).
- When the user requests an update to this repo, verify `./gradlew :app:testDebugUnitTest assembleDebug` passes, then commit and push directly to `main` without asking first.
- After every pushed update, wait for or link the `Build ShiftIron Debug APK` GitHub Actions run and explicitly clarify whether the user needs to download and install the updated phone APK (`ShiftIron-debug-apk`) and/or watch APK (`ShiftIron-watch-debug-apk`) over their current version (any change under `app/` requires installing the updated phone APK; any change under `watch/` or `shared/` requires installing the watch APK too; docs-only changes do not require an APK reinstall).

## Exercise & Program Updates
- When adding or replacing exercises, prefer movements that do not require specialty machines (use dumbbells, barbells, basic benches, mats, or bodyweight) so workouts never stall if a gym lacks a specific machine.
- Keep replacements accessible, comfortable across body shapes, and moderate in systemic fatigue (avoid high face-down pads, cantilevered bodyweight holds like GHD or Reverse Hyper, and high-heart-rate finishers). Maintain the 45–55 minute late-night window and 1–2 RIR target.

## Seeded Data & Room Migrations
- Existing phones already have Room database state (`app/src/main/java/com/shiftiron/app/data/Repository.kt`) and `Downloads/ShiftIron` JSON archives. Whenever seeded exercises or default program days change in `Seed.kt`, also add a one-time idempotent migration in `Repository.kt` (guarded by a new key in `shiftiron_migrations` SharedPreferences, and run after `syncArchive()` restores) so installed phones pick up the update cleanly without losing logged sessions, ShiftFuel meals, or unrelated user edits.
- Pair every new seeded exercise with a pose entry in `shared/src/main/assets/diagrams.json` (bundled into both phone and watch APKs), and keep legacy diagram IDs intact so older backups and history stay valid.
