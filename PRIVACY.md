# Leanline privacy policy

_Last updated: 27 December 2026 (version 3)_

Leanline is a calorie, activity and wellbeing app for adults. It is made by Matthew Wood ("we"). Contact: open an issue at https://github.com/Matty77o/Leanline/issues.

## The short version

- Everything you log stays **on your phone**. There is no Leanline account and no Leanline server.
- We never sell your data, and we never use your health information for advertising.
- Some optional features talk to other services. You turn each one on yourself, and only the minimum is sent.
- You can delete everything at any time in **Me → Backup and data → Delete all data**, or by uninstalling the app.

## What Leanline keeps on your phone

Leanline stores the following on your device: your profile (sex, birth year, height, weight goal and activity level), food, drink, weight, body measurements, workouts, steps, sleep, mood, toilet and water logs, and any health details you choose to add. Health details can include conditions, diabetes and glucose information, seizure records and medicines. Progress photos are read on your phone only and are never uploaded. If you choose to tell Leanline your religion, it is used only to set your feast days and stays on your phone.

Android's own backup may include this data if you have turned backup on for your phone. Leanline's optional encrypted backup file is saved where you choose.

## Optional features that send data off your phone

| Feature | What is sent | To |
|---|---|---|
| Food search and barcodes | The search words or barcode | Open Food Facts (uk.openfoodfacts.org, prices.openfoodfacts.org) |
| Barcode scanner | Camera frames are processed on the phone by Google's code scanner | Nothing is uploaded by Leanline |
| Medicine side-effects look-up | Only the medicine names you tap "Look up" for | openFDA (api.fda.gov) |
| Walk maps | Map tile requests for the area shown | OpenStreetMap |
| Health Connect | Steps, exercise, weight and similar data, read from and written to Health Connect **on your phone** | Health Connect (on-device) |
| Nightscout | Glucose readings are read from **your own** Nightscout site | Your Nightscout server |
| Household sync | Your household's shared data | **Your own** database, at the address you enter |
| Food photo estimate | The photo you choose | **Your own** Cloudflare Worker, at the address you enter |
| CamAPS FX glucose | Glucose is read from the CamAPS notification **on your phone** | Nothing is uploaded |

## Crash reports

If Leanline closes unexpectedly, a crash report is sent to Google's Firebase Crashlytics so the problem can be fixed. It contains what went wrong in the app's code, your phone model, Android version, the app version and a random install ID. Nothing you log (food, weight, health or anything else) is included. You can turn this off in **Me → Backup and data → Send crash reports**. See https://firebase.google.com/support/privacy.

## Purchases and adverts

- **Leanline Plus** is bought through Google Play (in both the Google Play and GitHub versions). Google handles payment; we only learn whether you own Plus.
- **Adverts** (Google AdMob) appear only without Plus, and never for under-18s or anyone who has told Leanline about eating-disorder history. Adverts are **never personalised**. AdMob may collect your device's advertising ID, IP address and basic device information to show and measure adverts, as described in Google's policy: https://policies.google.com/technologies/partner-sites. Nothing you log in Leanline is ever given to AdMob. Where the law requires it, you are asked for consent first and can change your choice in **Me → Leanline Plus → Advert privacy choices**.

## Permissions

Leanline asks for permissions only for the features you use. These include location for GPS walks, physical activity for step and walk detection, camera for barcodes and exercise counting (processed on the phone), notifications, the accessibility service so Lemy can help in other apps and run the exercise lock, and notification access to read CamAPS FX glucose. Each one is explained when it is asked for, and each can be turned off in Android's settings.

## Children

Leanline is for adults (18+). It is not designed for children and we do not knowingly collect data from them.

## Not medical advice

Leanline is not a medical device. It does not diagnose conditions, and it never gives insulin or medication doses. Always follow your doctor's or diabetes team's advice.

## Changes

If this policy changes, the new version will be published at this address with a new date.
