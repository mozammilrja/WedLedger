# Setting up Firebase (owner)

**State: not set up.** No Firebase project, no Google client and no certificate of a release key exist. Until you finish steps 1 to 6 and build again, the Firebase edition is an app without a cloud, not a cloud app.

For the Firebase edition only. The offline edition needs none of this. Everything here fits the free Spark plan. **Never press "Upgrade", never attach a billing account.**

Limits and rules were read on Google's own pages on 30 December 2026. They can change; check <https://firebase.google.com/pricing> before you start.

| Service | Free on Spark |
|---|---|
| Payment method | not required |
| Authentication | 50,000 monthly active users with email or Google; 1,000 confirmation and 150 password-reset emails a day |
| Cloud Firestore | 1 GiB stored, 50,000 reads, 20,000 writes and 20,000 deletes a day, 10 GiB sent a month |
| Hosting | 10 GB stored, 360 MB sent a day |
| Messaging, Remote Config, Crashlytics, App Check | free (Remote Config: 100,000 fetches a day) |
| Cloud Storage, Cloud Functions, SMS sign-in | not on Spark, and not used by WedLedger |

When a daily limit is reached, sync pauses until the next day. Records on the phones are not affected.

> **The Firebase APK and AAB in the release folder carry no project.** They run, but signing in and syncing stay switched off. After step 4 they have to be built again.

## 1. Make the projects

Make two, so tests never touch real data: `wedledger-test` first, and later `wedledger-prod`.

1. Open <https://console.firebase.google.com> and choose **Create a project**.
2. Switch **Google Analytics off**. The app doesn't use it.
3. The plan shown at the lower left must say **Spark**.

## 2. Register the app

In **Project settings > General > Your apps > Add app > Android**:

| Build | Package name |
|---|---|
| Release | `com.wedledger.app` |
| Debug (for trying it out) | `com.wedledger.app.debug` |

Both editions share `com.wedledger.app`. So only one of them can be installed on a phone, and one can replace the other if both are signed with the same key and the version code isn't lower.

## 3. Add the fingerprints

Google sign-in and App Check only work when Firebase knows the certificate. Under **Your apps > SHA certificate fingerprints** add SHA-1 **and** SHA-256 of:

| Certificate | Where to read it |
|---|---|
| Debug | `keytool -list -v -keystore ~/.android/debug.keystore -alias androiddebugkey` (password `android`) |
| Your app key (APKs you hand out; way B or C in [SIGNING_GUIDE.md](SIGNING_GUIDE.md)) | `keytool -list -v -keystore ~/wedledger-signing/wedledger-app.jks -alias wedledger-app` |
| Google Play's key or keys (installs from Play) | Play Console, on the Play app signing page. New apps may show several certificates; add every one. |

The upload key's fingerprint is not needed: nobody installs anything signed with it.

With way A, Play's certificate differs from yours. Forgetting it is the usual reason why Google sign-in works on your desk and fails for people who installed from Play.

## 4. Put the configuration into the app

1. Switch on the sign-in methods first (step 5), otherwise the Google client is missing from the file.
2. In **Project settings > Your apps** download `google-services.json`. Keep it outside the project folder.
3. Convert it. The app does not read the JSON itself:
   ```bash
   python3 -I scripts/firebase_values.py ~/safe/google-services.json debug
   python3 -I scripts/firebase_values.py ~/safe/google-services.json release
   ```
   This writes `app/src/firebaseDebug/res/values/firebase_client.xml` and the same under `firebaseRelease`. Git ignores both.
4. Build again:
   ```bash
   scripts/gw :app:assembleFirebaseDebug
   scripts/release.sh
   ```

`git status` must show no new file afterwards. If it does, stop: something with your project's values would get into git.

This was tried with invented values: the release builds, starts and shows its sign-in page.

The values in that file only name the project and may be public. A **service account key** (a JSON with `private_key`) is a real secret: never put one near the app. The script refuses it.

## 5. Sign-in

**Authentication > Get started > Sign-in method:**

1. **Email/Password:** on. Leave "Email link" off.
2. **Google:** on, with your support email.
3. **Settings > User actions:** leave "Email enumeration protection" on.
4. **Templates:** set the sender's name; check the confirmation and reset letters in English and Hindi.

The security rules admit only accounts whose email address is confirmed.

## 6. Firestore

1. **Firestore Database > Create database**, Standard edition, database ID `(default)`.
2. Location: `asia-south1` (Mumbai) for users in India. **It can't be changed later.**
3. Choose **production mode**, never test mode.

Then publish the rules and indexes from this repository:

```bash
cd firebase-tests && npm ci && npm test && cd ..      # rules tests on this computer first
firebase-tests/node_modules/.bin/firebase login
firebase-tests/node_modules/.bin/firebase deploy --only firestore:rules,firestore:indexes --project wedledger-test
```

Wait until all indexes read "Enabled". In the console the rules must begin with `rules_version = '2'` and contain no `if true`. Realtime Database isn't used; don't create one.

## 7. App Check

1. **App Check > Apps > com.wedledger.app > Play Integrity**: enter the SHA-256 fingerprints. Play Integrity recognises installs from Google Play.
2. For the debug build: start it, copy the debug token from the log, and add it under **Manage debug tokens**. Treat it like a password and remove it after testing.
3. Leave enforcement **off** at first. Switch it on for Firestore and Authentication only after the metrics show that installs from Play are verified. APKs handed out outside Play may fail the check and would be locked out.

## 8. Optional

- **Remote Config** knows `sync_enabled`, `sync_interval_minutes` (60 to 1440), `maintenance_message_en`, `maintenance_message_hi`, `minimum_version_code`. Without them the app uses safe defaults.
- **Announcements** are off until a user allows them. Never write names or amounts into one.
- **Website** with privacy policy and account deletion: fill in every `[[…]]` in `hosting/public/*.html`, then `firebase deploy --only hosting --project …`.

- **Crash reports** are sent only when a user presses "send". They show shortened names from the shrunk code. `tools/firebase-mapping.txt.gz` of the same release turns them back with Android's `retrace`; nothing is uploaded for it, so keep that file.

## 9. Google sign-in and Drive

See [GOOGLE_DRIVE_SETUP.md](GOOGLE_DRIVE_SETUP.md).

## 10. Check it live

Use [LIVE_CLOUD_VERIFICATION.md](LIVE_CLOUD_VERIFICATION.md) with test accounts and invented weddings.
