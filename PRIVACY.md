# Lemy privacy policy

_Last updated: 1 January 2027 (version 5)_

Lemy is a calorie, activity and wellbeing app for adults. It is made by Matthew Wood ("we"). Contact: open an issue at https://github.com/Matty77o/Lemy/issues.

## The short version

- Everything you log stays **on your phone**. There is no Lemy account and no Lemy server.
- We never sell your data, and we never use your health information for advertising.
- Some optional features talk to other services. You turn each one on yourself, and only the minimum is sent.
- You can delete everything at any time in **Me → Backup and data → Delete all data**, or by uninstalling the app.

## What Lemy keeps on your phone

Lemy stores the following on your device: your profile (sex, birth year, height, weight goal and activity level), food, drink, weight, body measurements, workouts, steps, sleep, mood, toilet and water logs, and any health details you choose to add. Health details can include conditions, diabetes and glucose information, seizure records and medicines. Progress photos are read on your phone only and are never uploaded. If you choose to tell Lemy your religion, it is used only to set your feast days and stays on your phone.

Android's own backup may include this data if you have turned backup on for your phone. Lemy's optional encrypted backup file is saved where you choose.

## Optional features that send data off your phone

| Feature | What is sent | To |
|---|---|---|
| Food search and barcodes | The search words or barcode | Open Food Facts (uk.openfoodfacts.org, prices.openfoodfacts.org) |
| Barcode scanner | Camera frames are processed on the phone by Google's code scanner | Nothing is uploaded by Lemy |
| Medicine side-effects look-up | Only the medicine names you tap "Look up" for | openFDA (api.fda.gov) |
| Walk maps | Map tile requests for the area shown | OpenStreetMap |
| Health Connect | Steps, exercise, weight and similar data, read from and written to Health Connect **on your phone** | Health Connect (on-device) |
| Nightscout | Glucose readings are read from **your own** Nightscout site | Your Nightscout server |
| Household sync | Your household's shared data | **Your own** database, at the address you enter |
| Food photo estimate | The photo you choose | **Your own** Cloudflare Worker, at the address you enter |
| CamAPS FX glucose | Glucose is read from the CamAPS notification **on your phone** | Nothing is uploaded |
| Weather (off unless you turn it on in Connections) | Only the town you type, and then its rough position rounded to about 10 km. Never your GPS, and nothing about you or your diary | Open-Meteo (geocoding-api.open-meteo.com, api.open-meteo.com) |

Weather data is by Open-Meteo.com (CC BY 4.0). The daily weather it returns is kept on your phone. Turning weather off deletes it.

## LemyPoints recipes

Browsing everyone's recipes reads them from Lemy's recipe database (a MySQL database hosted by filess.io). Nothing about
you is sent to browse. If you choose to **share** one of your recipes, this is uploaded: the recipe's name, cuisine, meal,
portions, minutes, ingredients with their nutrition per 100 g, your method and the nickname you type. Nothing from your
diary, weight or health, and no account. Your phone makes a random ID, kept only on it, so you can delete your own
uploads and like or report a recipe once; only a one-way scrambled form of it is stored. Shared recipes can be seen by
everyone using Lemy. Delete yours any time from LemyPoints → Yours. Star ratings and reports are stored against that
scrambled ID, never your name. Shared restaurant meals contain only the place, the item, its nutrition and your nickname.

## Lemy's learning

Lemy learns from your own data: what you usually eat and how much, your real calorie burn, how your weigh-ins and steps move, and, with a CGM, your glucose patterns. This uses plain statistics that run **on your phone**. There is no AI model, and nothing is sent anywhere to do it. What it learns is deleted along with your data.

## Crash reports

If Lemy closes unexpectedly, a crash report is sent to Google's Firebase Crashlytics so the problem can be fixed. It contains what went wrong in the app's code, your phone model, Android version, the app version and a random install ID. Nothing you log (food, weight, health or anything else) is included. You can turn this off in **Me → Backup and data → Send crash reports**. See https://firebase.google.com/support/privacy.

## Purchases and adverts

- **Lemy Plus** is bought through Google Play (in both the Google Play and GitHub versions). Google handles payment; we only learn whether you own Plus.
- **Adverts** (Google AdMob) appear only without Plus, and never for under-18s or anyone who has told Lemy about eating-disorder history. Adverts are **never personalised**. AdMob may collect your device's advertising ID, IP address and basic device information to show and measure adverts, as described in Google's policy: https://policies.google.com/technologies/partner-sites. Nothing you log in Lemy is ever given to AdMob. Where the law requires it, you are asked for consent first and can change your choice in **Me → Lemy Plus → Advert privacy choices**.

## Permissions

Lemy asks for permissions only for the features you use. These include location for GPS walks, physical activity for step and walk detection, camera for barcodes and exercise counting (processed on the phone), notifications, the accessibility service so Lemy can help in other apps and run the exercise lock, and notification access to read CamAPS FX glucose. Each one is explained when it is asked for, and each can be turned off in Android's settings.

## Children

Lemy is for adults (18+). It is not designed for children and we do not knowingly collect data from them.

## Not medical advice

Lemy is not a medical device. It does not diagnose conditions, and it never gives insulin or medication doses. Always follow your doctor's or diabetes team's advice.

## Changes

If this policy changes, the new version will be published at this address with a new date.
