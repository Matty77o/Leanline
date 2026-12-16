# Roadmap

Each stage ships as a signed release that installs over the previous one and keeps data.

## Stage 1: foundation (this release)
- [x] Repo, CI (tests → build → sign → release), in-app updater
- [x] Energy engine without double counting, targets, adaptive maintenance, meal allocation, trend, dynamic prediction (unit-tested)
- [x] Dashboard (customisable), food logging (UK OFF search, barcode, manual with label checks, library), weight, activity/exercise with plausibility checks
- [x] JSON backup/restore, CSV export, delete-all

## Stage 2: device data
- [ ] Health Connect: steps, sleep, exercise, weight/body fat (VeSync via Samsung Health), hydration, HR; source labels; de-duplication; connection screen
- [ ] Hydration tracker with targets, charts and reminders
- [ ] Toilet tracking (urination volume/colour/urgency, Bristol 1–7 bowel movements, multi-event visits) linked to weight and hydration, informational only
- [ ] CoFID generic UK foods offline
- [ ] Recipes and custom meals (ingredients, portions, recalculation), recurring meals
- [ ] Scheduled automatic backups to a folder you choose

## Stage 3: insight
- [ ] Reports (daily/weekly/monthly, comparisons, custom ranges) and weekly summary
- [ ] Chronological daily timeline
- [ ] Plateau detection, milestones, home-screen widget, reminders
- [ ] Nightscout glucose alongside meals (no dosing advice)
- [ ] Screenshot OCR for exercise apps
- [ ] Weight-loss assistant over your own data (facts / estimates / predictions clearly separated)
- [ ] Weekly planning with active/rest-day targets
