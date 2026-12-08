# ShiftIron

Offline strength log for late sessions at Main Line Gym in Paoli. It is a Progressive Web App: programs, exercise demos, set logging, and reminders stay on the phone.

The first plan is a 4-day late-night split aimed at a 45–55 minute window after a 2:30–10:30 shift. Working sets stop at 1–2 reps in reserve. A compact ShiftFuel card keeps the daily limits in view: 2,000 kcal, 130 g protein, 212 g carbs, 70 g fat, with an 85 g hard stop.

## Run it

```bash
npm install
npm run dev
```

Open the local URL Vite prints. The app is served under `/shiftiron/`, the same path as GitHub Pages. `npm run build` writes the static site to `dist/`. `npm run preview` serves that build.

## Phone

In Chrome on a Galaxy, use the menu and choose **Add to Home screen**. The app opens full screen, uses a dark obsidian theme, and keeps working with no network. Allow notifications in Settings if you want the 10:15 PM or 10:45 PM nudge that names the next day.

Tour days (~5,000 steps) and vehicle-patrol days (~10,000 steps) are a toggle on the home screen. A heavy lower day on a patrol day can be deferred in one tap.

Export a JSON backup from Settings before clearing browser data. Import replaces the on-phone log with that file.

## GitHub Pages

The site is published at [https://enzxru.github.io/shiftiron/](https://enzxru.github.io/shiftiron/). In the repository settings, set Pages to deploy from GitHub Actions. A push to `main` runs `.github/workflows/deploy.yml`, which builds with `npm ci` and `npm run build` and deploys `dist`. The build copies `index.html` to `404.html` so GitHub Pages can open the app on paths it does not have as files.

## Stack

React, TypeScript, Vite, Tailwind CSS, and a Workbox service worker. Programs, exercises, sessions, and settings are stored in IndexedDB.
