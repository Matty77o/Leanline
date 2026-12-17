# Roadmap

Each stage ships as a signed release that installs over the previous one and keeps data.

## Stage 1: foundation (this release)
- [x] Repo, CI (tests → build → sign → release), in-app updater
- [x] Energy engine without double counting, targets, adaptive maintenance, meal allocation, trend, dynamic prediction (unit-tested)
- [x] Dashboard (customisable), food logging (UK OFF search, barcode, manual with label checks, library), weight, activity/exercise with plausibility checks
- [x] JSON backup/restore, CSV export, delete-all

## Stage 2: device data
- [x] Health Connect: steps, sleep, exercise, weight/body fat (VeSync via Samsung Health), hydration and HR; permissions, source labels, sync status and de-duplication (user-confirmed device checks)
- [x] Hydration tracker with targets, history and reminders, including the dedicated morning water notification (user-confirmed working on device)
- [x] Toilet tracking (urination volume/colour/urgency, Bristol 1–7 bowel movements, multi-event visits) linked to weight and hydration, informational only
- [x] CoFID 2021 generic UK foods bundled offline from the official OGL workbook during CI builds; trace qualifiers are preserved and shown explicitly instead of appearing as measured zero
- [x] Recipes and custom meals with ingredient-based nutrition and portion recalculation
- [x] Encrypted daily on-device backups, optional encrypted folder/cloud copies, portable passphrase mode, restore and 14-backup retention (user-confirmed real-device backup/restore checks)

## Stage 3: insight
- [x] Reports (daily/weekly/monthly, comparisons and custom ranges) and weekly summary
- [x] Chronological daily timeline
- [x] Plateau detection, milestones, home-screen widget and reminders
- [x] Nightscout glucose alongside meals (read-only; no dosing advice; user-confirmed device checks)
- [x] Snack-specific CGM context: each distinct snack time gets its own pre-snack and around-15-minute follow-up reading; main meals retain the two-hour comparison
- [x] On-device screenshot OCR for exercise apps with user approval
- [x] Local weight-loss assistant over saved data (facts / estimates / predictions clearly separated; no external AI upload)
- [x] Weekly planning with explicit active/rest-day targets, balanced seven-day calorie redistribution and safe minimum floors
- [x] Product comparison keeps nutrient values tied to their actual per-100-g or per-100-ml source basis; mixed bases are clearly identified and never silently equated
- [x] Launcher widget shows current weight, goal progress, today's logged calories and recorded steps; progress calculation has edge-case unit tests
- [x] Weekly active/rest-day macro budgets: calorie redistribution is allocated through carbohydrate while protein and fat remain steady
- [x] Product comparison displays the source record's last-updated date where Open Food Facts supplies it
- [x] On-device nutrition-label photo scanning fills per-100-g/ml energy and macro fields for user review; OCR parser has UK label unit tests
- [x] Craving Quest: playable Snack Match memory game with escalating rounds, score and a direct food-logging route; no calorie penalties or rewards for skipping food
- [x] Community-reported UK product price observations from Open Food Facts Open Prices, matched by barcode and labelled with observation date, retailer/location, discount and evidence type. These are historical observations, not live shelf prices or stock.

## Remaining work
- [x] Automatic restore skips damaged or incomplete newest backups and tries older retained local copies. Code-level off-device write/read-back, byte-integrity, decrypt and content validation implemented; user confirmed applicable off-device backup and restore checks work. Keep the passphrase safe; it cannot be recovered.
- [x] Assistant historical nutrition averages and descriptive step/exercise-versus-weight comparisons, with incomplete-data and non-causation caveats; highest-calorie-food routing corrected.
- [x] Assistant weekly summaries for recorded steps, sleep, exercise duration, water intake and weigh-in change; missing days are excluded rather than treated as zero, with unit-tested averaging.
- Live supermarket prices and stock remain unavailable from an official public retailer feed. Leanline does not scrape retailer sites or present community observations as live offers. Community price observations are now available where submitted; manual shelf-price entry remains available.
- [x] User-confirmed real-device checks across the applicable Samsung Galaxy, Health Connect, smart-scale, Nightscout and backup workflows. See [DEVICE-VERIFICATION.md](DEVICE-VERIFICATION.md); detailed model/provider versions were not supplied.

## Navigation and usability
- [x] Quick Add includes direct shortcuts to product comparison, the offline UK CoFID food database, Craving Quest and the weight-loss assistant.


## Stage 4: Lean the Leopard companion
- [x] Initial companion hub with illustrated mascot, level/XP progression, daily check-in streak, daily quests, unlockable outfit slots and appearance preferences (first implementation; visual polish and persistence tests remain).
- [ ] Character art pack: consistent high-quality mascot poses, expressions, outfits and lightweight animations (idle, wave, celebrate, think, sleepy, walk); use the same character model throughout.
- [ ] Context-aware in-app companion moments: opt-in, frequency-capped, quiet-hour-aware tips based on logged progress, meals, hydration, activity and goals; dismiss/snooze controls.
- [ ] Safe game loop: varied daily/weekly quests, achievements, collection/rewards and craving mini-games; no rewards for fasting, skipped meals or unsafe restriction; no streak punishment.
- [ ] Floating Android companion overlay: explicit draw-over permission, draggable/minimisable bubble, app allow-list, pause/quiet modes and battery-conscious lifecycle.
- [x] User-initiated one-shot screen text extraction for Sainsbury's, Deliveroo, Just Eat and Uber Eats: tapping Lean's cave triggers a local accessibility scan, extracts visible product candidates, prices and any nutrition text exposed by the page, and displays a review in Meet Lean. No screenshot or page text is uploaded or retained to disk. Some app screens expose little/no accessibility text; User-triggered screenshot OCR fallback via Android AccessibilityService and on-device ML Kit is now implemented for Android 11+; older Android versions retain accessible-node text scanning. Restaurant official-source links are available for KFC, McDonald's, Burger King and Domino's. Portion estimates can be scaled only after the user enters a meal weight; Lean never invents a serving size. An initial strict exact-match catalogue now covers selected KFC UK menu items (per item) and Domino's UK pizzas (whole pizza and per slice, with size variants shown for the user to choose). The match requires the restaurant brand and exact menu name; no fuzzy substitution is used, and exact official data takes precedence over generic CoFID. Additional restaurant catalogues, automatic selection of a Domino's size/crust when the app does not expose it, and device verification remain. Recognised grocery products are matched against the saved on-device food library. Takeaway menu lines are identified across Deliveroo, Just Eat and Uber Eats and compared offline with CoFID 2021 generic dish references; results show per-100g kcal/macros and explicitly warn that they are not restaurant-specific recipe or serving totals. Any nutrition text exposed directly on the menu page is displayed separately. No page text is sent to an external service.
- [x] Food detective initial exact restaurant catalogue: strict on-device KFC UK and Domino's UK menu-name matches against official published nutrition, serving-level calories/carbohydrates/macros, per-slice pizza values, source date/link and no fuzzy substitutions. Generic CoFID results remain explicitly separate when no exact match exists. Additional chains and device verification remain.
- [ ] Contextual alternatives and comparisons prioritising calories and carbohydrates while considering protein, fibre, portion size, price where sourced, and the user's remaining daily/rolling allowances.
- [ ] Mascot settings: frequency, overlay allow-list, screen-scan consent, quiet hours, accessibility alternatives and full disable controls.
- [ ] Tests for XP/quest idempotency, streaks, reward eligibility, notification throttling, food matching confidence and privacy/data-retention rules; device verification on Samsung Android.
