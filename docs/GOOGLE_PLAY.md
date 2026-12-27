# Getting Leanline onto Google Play

The app side is done: every CI build now makes two things, and **both have Leanline Plus and adverts**.

- **Leanline.apk**: the GitHub version. It updates itself from GitHub releases.
- **Leanline-GooglePlay.aab**: the Google Play version. It doesn't update itself (Play doesn't allow that).

**Changed copies:** both check, every start, that they're signed with Leanline's own key and aren't debuggable. A copy that's been unpacked, changed and re-signed keeps every safety feature, but Plus (bought or by code) won't switch on and adverts stay on. Access codes are stored only as a check and re-verified every start.

**Purchases in the GitHub version** go through Google Play too. They only work if (1) the app is on Google Play (any track, even internal testing), (2) the phone has Google Play, and (3) Play signs the app with **your own key** (see step 3). If you let Google make its own signing key, add its SHA-256 fingerprint (Play Console → Test and release → App integrity) as a GitHub secret called `PLAY_SIGNING_SHA256`, or the Play version will think it's been changed.

Everything below is done by you in Google Play Console and AdMob. None of it can be done from the code.

## 1. Account and app
1. Make a Google Play developer account (one-off fee). A **personal** account made after November 2023 must run a **closed test with at least 12 testers for 14 days in a row** before it can publish to everyone. Start this early.
2. Create the app. Package name: `uk.matty77o.leanline`. Default language: English (United Kingdom). App, free, with in-app purchases and ads.
3. **App signing: choose to use your own existing key** (upload `leanline-release.jks` with Google's PEPK tool when asked). This matters: it's what lets the GitHub version buy Plus, and lets either version update the other. If you let Google make a new key instead, you'd have to uninstall the GitHub version before installing from Play (deleting its data, so make a backup first).
4. Upload `Leanline-GooglePlay.aab` from the latest GitHub release to an internal test track first.

## 2. Leanline Plus (Monetise → Products)
| Product | ID | Type | Suggested price |
|---|---|---|---|
| Plus monthly | `leanline_plus`, base plan `monthly` | Subscription | £2.99 a month |
| Plus yearly | `leanline_plus`, base plan `yearly` | Subscription | £19.99 a year, with a 7-day free trial offer |
| Plus forever | `leanline_plus_lifetime` | One-time product | £39.99 |

The IDs must match exactly. Prices appear in the app automatically once the products are active.

What Plus unlocks: no adverts, unlimited doctor's reports (one a month free), choosing your own feast days (free: set by religion and region), the meal planner, recipes (from a link and world recipes), eating out (takeaway planner and restaurant mode), deeper insights (food insights and 3-month or custom reports), Lemy's photo booth and show-off GIF, and all seven snack games.

Always free: all logging, targets, steps, water, weight, workouts, the exercise lock, every diabetes, hypo, epilepsy and seizure feature, eating-disorder safeguards, Show my GP on the phone, one doctor's report a month, rewards, feast days for your religion and Lemy.

**Free for you two:** Matt and Sev each have a private access code (Me → Leanline Plus → Have an access code?), which works in both versions. The codes aren't in the repository; only scrambled checks of them are. You can also give anyone Plus with Play's own promo codes, or add Google accounts as **licence testers** so test purchases cost nothing.

## 3. Adverts (AdMob)
1. Make an AdMob account, add the app (Android, linked to the Play listing) and create one **Banner** ad unit.
2. Add two GitHub repository secrets: `ADMOB_APP_ID` (looks like `ca-app-pub-…~…`) and `ADMOB_BANNER_ID` (looks like `ca-app-pub-…/…`). Until these are set, builds use **Google's test adverts**, which is right for testing but must be changed before going live.
3. In AdMob → Privacy & messaging, create a **GDPR (UK/EEA) consent message**. The app shows it automatically.
4. In AdMob → Blocking controls → Sensitive categories, **block**: weight loss, dieting, cosmetic procedures and body modification, alcohol, gambling, dating, and drugs and supplements. Adverts for diet products in a diet app can do real harm.

Where adverts show (both versions): one small banner at the bottom of the Diary and one under the tabs on Progress. Never on Today, the lock and safety screens, setup, the doctor's report, or Lemy. Never personalised, never for under-18s, never for anyone with eating-disorder history set.

## 4. Policy forms (App content)
- **Privacy policy URL:** https://github.com/Matty77o/Leanline/blob/main/PRIVACY.md (also linked in Me → Privacy policy).
- **Target audience:** 18 and over only.
- **Ads:** yes, contains ads.
- **Health apps declaration:** nutrition and weight management, activity and fitness, plus diabetes and seizure tracking. Say that it's not a medical device and doesn't give medication doses.
- **Health Connect:** declare each Health Connect permission and why (steps, exercise, weight and sleep read; weight, hydration, nutrition and exercise written). Google reviews this.
- **Accessibility service declaration:** used by Lemy to help in food and shopping apps and to run the user-chosen exercise lock. It's not an accessibility tool. A video of the in-app explanation and consent is usually requested.
- **Background location declaration:** automatic walk tracking. A video is required. If it's refused, remove automatic walk tracking from the Play version (GPS walks you start yourself still work).
- **Full-screen intent:** Android 14+ only allows this for alarm and calling apps. Declare it for the hourly move alarm and the exercise lock. If Google refuses, it falls back to an ordinary notification.
- **Exact alarms, usage access, display over other apps:** declare for the move alarm and exercise lock.
- **Foreground services:** location (GPS walks) and health. Describe each.
- **Data safety:** see the table below.
- **Content rating questionnaire:** no violence, no gambling. Answer the user-to-user and location questions honestly. It should come out as PEGI 3 / Everyone.

### Data safety answers
| Data | Collected? | Shared? | Notes |
|---|---|---|---|
| Health and fitness, personal info, photos | No | No | Stays on the device (an on-device feature isn't "collection") |
| Device or other IDs (advertising ID) | Yes, by AdMob | Yes, with Google for adverts | Only in the Play version without Plus. Not personalised. Can't be turned off except by buying Plus |
| App activity / diagnostics | Yes, by AdMob | Yes | Advert measurement |
| Crash logs and diagnostics | Yes, by Firebase Crashlytics | No | To fix bugs. Optional: users can turn it off (Me → Backup and data) |
| Purchase history | Yes, by Google Play | No | For Plus |
| Encrypted in transit | Yes | | |
| Deletion | Users can delete everything in the app | | Me → Backup and data → Delete all data |

Optional services the user sets up (Open Food Facts searches, openFDA look-ups, their own Nightscout, database or Worker) send only what the privacy policy lists.

## 5. Before going live: honest risks
- **Medical device rules (UK MHRA):** glucose readings, hypo treatment tracking and the "Possibly Diabetes Induced" seizure label could make Leanline count as medical device software in the UK. Get advice before marketing those features, or keep them out of the store description.
- **Accessibility and app-blocking:** Google is strict about accessibility services. Expect questions, and possibly needing to change the Play version.
- **Household sync to your own MySQL database** needs the database details typed in. It works, but strangers won't have one. Consider hiding it in the Play version.
- **Purchases are checked on the phone only.** That's fine to start with. A server check would stop the rare person who tampers with the app.
