# Architecture

Native Android, Kotlin 2.1, Jetpack Compose (Material 3 styled to Samsung One UI), Room, coroutines/Flow. Single activity, single `AppViewModel`.

```
app/src/main/java/uk/matty77o/leanline/
  engine/      Pure Kotlin, no Android imports, fully unit-tested
    Energy.kt          BMR, steps, exercise (MET + Keytel HR), thermic effect, daily expenditure breakdown
    BodyComposition.kt Deurenberg body-fat estimate, Forbes partition, energy density of tissue change (Hall 2008)
    Nutrition.kt       UK label nutrients, EU/UK energy factors, consistency + impossibility checks
    Targets.kt         Maintenance, deficit (capped), protein/fat/sat/carbs/sugars/fibre/salt, adaptive TDEE
    Meals.kt           Meal allocation that adapts as meals are eaten
    Trend.kt           Gap-aware exponential trend + least-squares rate with standard error
    Prediction.kt      Dynamic day-by-day projection, conservative/expected/best scenarios
    WeightMeaning.kt   Scale vs trend vs fat vs short-term water
  data/        Room entities, DAO, database, JSON/CSV backup, UK date helpers
  net/         Open Food Facts client (UK-filtered) + parser
  update/      GitHub Releases updater
  ui/          Theme, components, view model, dashboard model, screens
```

## Avoiding double counting

| Component | Rule |
|---|---|
| Resting (BMR) | Mifflin-St Jeor. Covers breathing, heart, brain, organs, temperature. Nothing physiological is added separately. |
| Sleep | Shown as resting kcal/h × hours, tagged *Already included*, **never added**. |
| Steps | Net walking cost (above resting). Uses typical steps until today's are entered (tagged *Estimated*). |
| Other NEAT | Share of BMR from the activity level, which describes non-walking movement only, so there's no overlap with steps. |
| Exercise | Net of resting during the session. Step-based activities (walk/run/hike) default to *counted in steps* and are excluded. |
| Thermic effect | Computed from logged macros. Not double-counted because no activity multiplier is used. |
| Targets | Planned exercise is built into maintenance, so remaining calories = target − eaten. Exercise isn't "eaten back". |

Unit tests assert each rule (`EngineTest`).

## Database (Room, schema v1, `leanline.db`)

| Table | Purpose |
|---|---|
| `profile` | Single row: sex, birth year, height, start weight/date, target, activity, typical steps, pace, weekly exercise estimate, insulin flag, overrides, meal split, active weekdays and active-day calorie allowance |
| `food` | Personal library, per 100 g/ml UK nutrients, source, reliability, UK-confirmed, barcode, favourite, last used |
| `food_log` | Portions eaten with a nutrient snapshot (editing a food doesn't rewrite history) |
| `weight` | Weigh-ins (+ optional body fat %, source) |
| `day` | Steps, sleep hours, water per day |
| `exercise` | Sessions: type, intensity, minutes, distance, HR, app-reported kcal, counted-in-steps flag |

Schemas are exported to `app/schemas/`. **Every future schema change ships an explicit `Migration`; destructive migration is never enabled**, so updates keep data.

## Updates and signing

`versionCode = GITHUB_RUN_NUMBER + 100`. Release tag `v<version>-build<run>`, asset `Leanline.apk`. The app compares the tag's build number with `versionCode − 100`. The APK is downloaded to cache and handed to the system installer through a `FileProvider`.
