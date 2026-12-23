---
description: Project guardrails for ShiftIron updates, exercise selection, and deploys.
---

# ShiftIron Agent Rules

## Git & Deployment
- When the user requests an update to this repo, verify `npm run lint` and `npm run build` pass, then commit and push directly to `main` without asking first (pushes to `main` deploy GitHub Pages via `.github/workflows/deploy.yml`).
- After every pushed update, explicitly clarify whether the user needs to download/install an updated APK over their current version (ShiftIron is a web PWA on GitHub Pages with auto-updating Workbox caching—no APK download is needed unless native Android/APK packaging is added or changed).

## Exercise & Program Updates
- When adding or replacing exercises, prefer movements that do not require specialty machines (use dumbbells, barbells, basic benches, mats, or bodyweight) so workouts never stall if a gym lacks a specific machine.
- Keep replacements accessible, comfortable across body shapes, and moderate in systemic fatigue (avoid high face-down pads, cantilevered bodyweight holds like GHD or Reverse Hyper, and high-heart-rate finishers). Maintain the 45–55 minute late-night window and 1–2 RIR target.

## Seeded Data & IndexedDB Migrations
- Existing phones already have `kv.seeded = true` in IndexedDB (`src/db/db.ts`). Whenever seeded exercises or default program days change in `src/data/seed.ts`, also add a one-time idempotent migration (guarded by a new `kv` key) in `loadSnapshot()` so installed devices pick up the update without losing logged sessions or unrelated user edits.
- Pair every new seeded exercise with a two-frame pose diagram in `src/data/diagrams.ts`, and keep legacy diagram IDs intact so older backups and history stay valid.
