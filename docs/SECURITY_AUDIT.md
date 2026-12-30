# Security review

As of 30 December 2026. What is claimed here was either tested on Android 12 and 16 emulators (marked *phone*) or by automated tests on a computer (marked *computer*). No outside company has looked at the app, and no physical phone was used.

The optional Firebase edition uses network access. Five automated workflows passed against local Authentication and Firestore emulators, including rejection of unauthorized ledger reads, posts outside a relative's grant and access after removal. This does not establish production Firebase configuration or live service security.

## The Firebase edition

- **What leaves the phone:** nothing of the ledger until a verified user switches on sync for a wedding. Then all records of that wedding go to Firestore, **including names, amounts and private Mahr entries**. Scanned pictures don't.
- **Not end-to-end encrypted.** Google and whoever administers the Firebase project could technically read synced records. The security rules keep out every other user: only the owner's account can read the ledger; relatives see only board messages of their area. 34 tests of the rules and 6 workflows ran against local emulators, none against Google.
- **Permissions beyond the offline edition:** `INTERNET`, `ACCESS_NETWORK_STATE`, and two that Google's messaging needs. No advertising ID.
- **Visible to other apps:** also two pages for signing in through a browser, and two entries that only Google Play services may call.
- **Statistics:** crash reports, performance data and announcements are off until the user acts. ML Kit may report technical usage figures without contents, and that can't be switched off. PRIVACY_POLICY.md says so.
- **Secrets:** the release holds no emulator address, debug App Check provider, demo project or key.

## What is to be protected, and from whom

Budgets, debts, gifts, guests with their addresses, papers with identity numbers, and private agreements such as Mahr.

| Threat | What stands against it |
|---|---|
| Somebody finds or steals the phone | The phone's own lock; the app's PIN or fingerprint; database and papers are encrypted with a key that never leaves the phone's key store |
| Somebody copies the app's files, for example from a rooted phone or a repair shop | The files are unreadable without that key |
| Somebody looks over the shoulder or at the list of recent apps | "Hide amounts"; the preview in recent apps is blocked unless the user allows it; notifications show no amount on the lock screen |
| Another app on the phone asks for data | Only the start page and a file provider exist. The provider hands out single papers the user shares, and nobody else can reach it |
| The network | There is none: the app has no permission to use the internet |
| A stolen backup file | Encrypted with a key made from the password by 600,000 rounds of PBKDF2-HMAC-SHA256; the rest is up to the strength of the password |
| A manipulated backup or template file | Every part is authenticated; sizes, names and counts are checked; the ledger's own sums are the last test before anything is replaced |
| A relative who shares the phone | PIN; Mahr asks for the phone's lock again; Mahr and private papers are left out of search, shared reports and exports |

**Out of reach:** an attacker who controls the unlocked phone itself, or who knows the PIN and the phone's lock. The app's PIN hides the app. It is not what encrypts the data; the key store is.

## Encryption at rest

- **Database:** SQLCipher 4 (AES-256-CBC with HMAC-SHA512 for each page) with a random 256-bit key. The key is stored only wrapped by an AES-256-GCM key inside the Android Keystore.
- **Papers and photos:** AES-256-GCM in 1 MB segments (Google Tink's streaming AEAD) under a second random key, wrapped the same way.
- **PIN:** never stored. Only a salted PBKDF2 value is kept, itself wrapped by the key store. After five wrong tries the app waits 30 seconds, then twice as long each time, up to 30 minutes; restarting the phone doesn't shorten it.
- **Backups:** AES-256-GCM streaming with a key from the password (PBKDF2-HMAC-SHA256, 600,000 rounds, random salt).
- *Phone:* `SystemTest.everythingOnTheDiskIsEncrypted` writes unusual words into names, bills, references and Mahr, then searches every file of the app for them in two text encodings and finds none. The database doesn't open without a key or with a wrong one.
- *Phone:* `RestoreTest` finds none of the words in the backup file.

## Permissions

| Permission | Why | Without it |
|---|---|---|
| Camera | Photographing bills | Choose photos or type |
| Microphone | Speaking an expense, only with Android's on-device recogniser | Type |
| Notifications | Reminders | Dues are shown when the app is open |
| Fingerprint/face | Opening the app | PIN |
| Start after boot, wake lock | Setting the reminder alarm again after a restart, finishing background work | – |

`INTERNET` and `ACCESS_NETWORK_STATE` are taken out of the merged manifest, although libraries ask for them. No exact alarms, no access to contacts, location, or storage as a whole.

## Components other apps can see

`MainActivity` (needed to start the app) takes only the number of an existing screen and a short text from an intent; it opens that screen and nothing else, and only after unlocking. The file provider, the reminder receivers and the start-up provider are not exported. *Computer:* `scripts/manifest_check.py` reads the manifest out of the finished release APK and stops the release when anything else is visible or any other permission is asked for.

## Input that comes from outside

Bills, CSV files, templates, QR codes and backups are treated as hostile: sizes are limited, archives can't write outside their folder, JSON is read with fixed types, and nothing read from a paper is posted without a person's yes (unless the user switched on automatic posting for small, fully proven bills). A UPI screenshot never counts as proof of a payment.

## Logs, trackers, secrets

The release writes no names, amounts or keys to the log. There is no analytics or crash reporting library. No password, key or token is in the source code or the APK; the release signing key doesn't exist yet (see INSTALL.md).

ML Kit, which reads the text on papers, contains code that would send usage statistics to Google. Without the internet permission it can't. The parts that would collect and send them are taken out of the manifest as well.

## Found and fixed during the audit

1. A half-typed PIN was kept in the saved state of the lock screen. It is now forgotten when the screen is left.
2. The encrypted copy for a backup used several database connections and failed on a real Android. It now runs on one.
3. Two lists used the same internal name, so entries of one page could have shown up in another.

## Open

- No review by an independent specialist and no test on physical phones, in particular of fingerprint readers and of key stores of different makers.
- Android's key store is only as good as the phone. On phones with a manipulated system no app can protect its data.
- The app relies on the user to choose a good backup password. It demands eight characters and says how to choose better ones.
