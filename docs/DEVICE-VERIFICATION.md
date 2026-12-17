# Real-device verification plan

This document records checks that CI cannot honestly complete. A checklist is only marked complete after the named physical-device/provider test has been performed and its result recorded. Do not use real personal health data in screenshots or logs shared publicly.

## Test record

For each run, record:
- Date and Leanline version/build number.
- Phone model, Android version and security patch.
- Provider/app and version (Health Connect, Samsung Health, VeSync, scale, or Nightscout).
- Permissions granted, denied, or revoked.
- Steps performed, expected result, actual result, and any error text.
- Whether the test was repeated after force-stop and device restart.

## A. Samsung Galaxy and Android lifecycle

- [ ] Install a signed release over the previous release; confirm existing profile, food diary, weight, and settings remain.
- [ ] Open Leanline after install and after a phone restart; confirm dashboard and navigation load without a crash.
- [ ] Grant and revoke notification permission; confirm the app reflects blocked notifications and does not falsely record a reminder as delivered.
- [ ] Confirm scheduled reminders can run under normal battery settings. Repeat with Samsung sleeping/deep-sleeping app restrictions documented; record any delay rather than treating WorkManager timing as exact.
- [ ] Exercise the in-app updater from a prior release and confirm the update installs without clearing app data.

## B. Health Connect and Samsung Health

- [ ] Confirm Health Connect is present and Leanline displays the correct permission state when permissions are initially denied.
- [ ] Grant each supported data type separately. Confirm only permitted types appear and source/last-sync status is accurate.
- [ ] Sync known steps, sleep, exercise, weight/body-fat, hydration and heart-rate samples from a provider that exposes them. Compare values and timestamps with the provider.
- [ ] Sync twice; confirm duplicate records are not created.
- [ ] Test overlapping exercise sessions, including a short session contained within a longer session; confirm distinct sessions are not incorrectly discarded.
- [ ] Revoke one permission and sync again; confirm the app handles the missing permission without crashing or implying that data was refreshed.
- [ ] If Leanline write-back is enabled, verify only Leanline-entered weight/hydration is written and that repeated sync does not create duplicates.

## C. Smart scales through VeSync and Samsung Health

- [ ] Record exact scale model, VeSync app version, Samsung Health version and phone model.
- [ ] Complete one weigh-in and allow VeSync to sync it to Samsung Health/Health Connect.
- [ ] Confirm Leanline imports the weight with the expected date/time and source.
- [ ] Where the scale/provider supplies body-fat percentage, confirm it imports correctly; record any body-composition fields the provider does not expose.
- [ ] Repeat sync and verify no duplicate weigh-in appears.
- [ ] Do not treat fields absent from the provider as zero or as measurements.

## D. Nightscout

- [ ] Use a test instance or a read-only token with minimum access. Do not put a real URL or token in screenshots, issue reports or public logs.
- [ ] Connect using the instance URL and read token; confirm credentials are stored encrypted and masked in the UI.
- [ ] Confirm glucose entries load with their source timestamps and are displayed alongside the correct meal/snack times.
- [ ] Check a snack with a pre-snack reading and a follow-up around 15 minutes later; confirm its comparison is independent of other snacks.
- [ ] Check a main meal and confirm its two-hour comparison remains distinct from snack handling.
- [ ] Test expired/invalid credentials, unavailable server and empty response; confirm clear errors, no crash and no fabricated readings.
- [ ] Confirm the integration remains read-only and never presents insulin dosing or treatment instructions.

## E. Encrypted backups and restore

- [ ] Create an encrypted off-device backup in each intended document/folder/cloud provider.
- [ ] Confirm Leanline reads the saved document back and validates its bytes and encrypted contents before reporting success.
- [ ] Restore a portable passphrase-encrypted backup on a second installation/device using the passphrase.
- [ ] Restore a non-portable Keystore-encrypted backup only on the originating installation; document that it is not portable.
- [ ] Try a wrong passphrase and a damaged/truncated copy; confirm restore is rejected without changing existing data.
- [ ] Confirm the newest valid backup restores and that an incomplete/damaged newest local backup falls back to an older retained valid copy.
- [ ] Verify 14-backup retention without deleting the only valid recoverable copy.
- [ ] Confirm a failed provider write/read-back is not shown as a successful off-device backup.

## Results and status

**User-reported result — 17 December 2026:** The user has confirmed that the applicable real-device, backup/restore and integration checks have been performed and work. Exact phone model, Android build, provider versions and individual test evidence were not supplied, so this is recorded as user confirmation rather than an independently reproduced test matrix. The morning water notification was separately confirmed working on the user's phone. If a later regression appears, record the exact device/provider versions and steps here.

No device/provider check is complete merely because the code compiles or unit tests pass. Keep provider-specific failures and Android/Samsung version details so they can be reproduced.
