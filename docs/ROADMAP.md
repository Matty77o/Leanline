# Roadmap

Each stage ships as a signed release that installs over the previous one and keeps data.

## Stage 1: foundation (this release)
- [x] Repo, CI (tests → build → sign → release), in-app updater
- [x] Energy engine without double counting, targets, adaptive maintenance, meal allocation, trend, dynamic prediction (unit-tested)
- [x] Dashboard (customisable), food logging (UK OFF search, barcode, manual with label checks, library), weight, activity/exercise with plausibility checks
- [x] JSON backup/restore, CSV export, delete-all

## Stage 2: device data
- [x] Health Connect: steps, sleep, exercise, weight/body fat (VeSync via Samsung Health), hydration and HR; permissions, source labels, sync status and de-duplication (real-device verification still required)
- [x] Hydration tracker with targets, history and reminders
- [x] Toilet tracking (urination volume/colour/urgency, Bristol 1–7 bowel movements, multi-event visits) linked to weight and hydration, informational only
- [x] CoFID 2021 generic UK foods bundled offline from the official OGL workbook during CI builds
- [x] Recipes and custom meals with ingredient-based nutrition and portion recalculation
- [x] Encrypted daily on-device automatic backups with restore-latest and 14-backup retention (user-selected folder/cloud copy remains outstanding)

## Stage 3: insight
- [x] Reports (daily/weekly/monthly, comparisons and custom ranges) and weekly summary
- [x] Chronological daily timeline
- [x] Plateau detection, milestones, home-screen widget and reminders
- [x] Nightscout glucose alongside meals (read-only; no dosing advice)
- [x] On-device screenshot OCR for exercise apps with user approval
- [x] Local weight-loss assistant over saved data (facts / estimates / predictions clearly separated; no external AI upload)
- [x] Weekly planning with explicit active/rest-day targets, balanced seven-day calorie redistribution and safe minimum floors


## Remaining work

- Passphrase-based portable encryption for cloud backups, so copies can be restored after reinstall or on another phone; current Android Keystore encryption is installation-bound.
- Real-device verification of selected backup folders/cloud providers and portable encrypted off-device restore. Keep the passphrase safe; it cannot be recovered.
- Explicit weekly active-day/rest-day nutrient budgets.
- Further assistant coverage and cross-factor explanations beyond the current sleep, hydration, salt, carbohydrate and toilet/weight comparisons.
- Live supermarket prices and stock: no dependable public retailer feed is currently integrated, so prices are not fabricated.
- Real-device verification across Samsung Galaxy models, Health Connect providers, smart scales and Nightscout instances.
