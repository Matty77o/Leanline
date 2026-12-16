# Leanline

A UK-first, science-led weight-loss app for Android, built with Kotlin and Jetpack Compose in a Samsung One UI style.

Leanline tracks what you eat, estimates what your body uses, and separates **real fat loss** from the water, glycogen and gut-content swings that make the scales jump. It predicts when you'll reach your target (70 kg by default) with a dynamic model, not a fixed 7,700 kcal per kg.

## Install

1. On your phone, open **https://github.com/Matty77o/leanline/releases/latest/download/Leanline.apk**.
2. If Android asks, allow your browser to install apps, then open the downloaded file.
3. Follow the set-up screen. It asks for your measurements and doesn't guess them.

## Updates

Leanline checks GitHub Releases every few hours, the same way BudgetApp does. When a new build is out it offers **Update now**, and you can skip it up to 3 times. The first time, Android asks you to allow Leanline to install updates. Updates install over the top and **keep all your data**. Every release is signed with the same key and uses the same package name (`uk.matty77o.leanline`), with a higher version code each time.

You can also install any newer `Leanline.apk` from the Releases page by hand.

## What's in this release (Stage 1)

- **Dashboard**: journey ring, scale reading vs trend vs estimated fat lost vs short-term water, today's calories and remaining, an estimated expenditure breakdown labelled measured/estimated/included, nutrients, adaptive meal budgets, target-date prediction with conservative and best-case ranges. Cards can be reordered and hidden.
- **Food**: UK-only Open Food Facts search, barcode scanner, manual label entry with energy consistency checks, personal food library with favourites and recents that works offline, copy yesterday's meal.
- **Weight**: weigh-ins with optional body fat, trend chart with forecast, and an explanation of what the scales mean.
- **Activity**: steps, sleep, exercise with MET or heart-rate estimates and a plausibility check on app-reported calories. Walks already counted in steps aren't counted twice.
- **Settings**: profile and targets, manual overrides, meal split, JSON backup and restore, CSV export, delete all data, update check, and "how the numbers work".

See [docs/ROADMAP.md](docs/ROADMAP.md) for what comes next (Health Connect, toilet/hydration tracking, reports, timeline, Nightscout, assistant).

## Build

CI does everything. Every push to `main` runs the unit tests, builds a release APK, signs it and publishes a GitHub Release.

Repository secrets required for signed releases (Settings → Secrets and variables → Actions):

| Secret | What |
|---|---|
| `LEANLINE_KEYSTORE_BASE64` | base64 of the release keystore (`.jks`) |
| `LEANLINE_STORE_PASSWORD` | keystore password |
| `LEANLINE_KEY_PASSWORD` | key password (same as the store password for this PKCS12 keystore) |
| `LEANLINE_KEY_ALIAS` | `leanline` |

Without the secrets, CI still tests and builds an unsigned APK artifact but doesn't publish a release. **Keep the keystore safe and never commit it.** If it's lost, future builds can't update the installed app.

Local build (needs JDK 17 + Android SDK 35): `gradle testDebugUnitTest assembleDebug`.

## Privacy

All data stays on the phone (Room database, `allowBackup=false`). The only network calls are: Open Food Facts (your search words or barcode) and GitHub (update check). No personal data or keys are in this repository.

## Docs

- [Architecture and database](docs/ARCHITECTURE.md)
- [Integrations research](docs/INTEGRATIONS.md)
- [Roadmap](docs/ROADMAP.md)

Leanline is an estimation tool, not medical advice. It never gives insulin or medication dosing advice.
