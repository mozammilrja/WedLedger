# Setting up Google Drive backup (owner)

Drive backup is part of the Firebase edition. The app encrypts the backup on the phone and stores one file in a hidden folder of the user's own Drive that only this app can see. Finish [FIREBASE_SETUP.md](FIREBASE_SETUP.md) steps 1 to 5 first; both use the same Google project.

Read on Google's pages on 30 December 2026: the Drive API is free on the Standard Tier, which is the default and never leads to charges. The separate "Scaled Tier" is paid from 1 April 2027: **don't enrol in it**. Too many requests are refused, not billed. The files count against the user's own Drive storage.

## 1. Switch on the API

1. Open <https://console.cloud.google.com> and choose the Firebase project at the top.
2. **APIs & Services > Library > Google Drive API > Enable**. If you are asked for billing, stop: it isn't needed.

## 2. Consent screen

Under **Google Auth Platform** (formerly "OAuth consent screen"):

1. **Branding:** app name WedLedger, support email, and the links to the home page, privacy policy and terms on your domain.
2. **Audience:** *External*, status **Testing**.
3. **Data access > Add scopes:** only `https://www.googleapis.com/auth/drive.appdata`. Google lists it as non-sensitive, so no security assessment is needed. Never add `drive` or `drive.readonly`.
4. **Audience > Test users:** add your test accounts, at most 100.

In "Testing", permission for Drive ends after 7 days and the app asks again. That is normal. Before the public release choose **Publish app** and complete the brand verification if Google asks for it.

## 3. Clients

**Clients** must list these. Firebase makes them when the fingerprints and the Google provider are set:

| Type | For |
|---|---|
| Android, `com.wedledger.app` | one for each SHA-1: your own key and every Google Play certificate |
| Android, `com.wedledger.app.debug` | the debug certificate |
| Web application | made by Firebase; its ID gets into the app through `firebase_values.py` |

If an Android client is missing, connecting Drive fails although Google sign-in may work.

## 4. Try it

1. Sign in with a test account that has Google linked, and confirm the email address.
2. More > Settings > Google Drive encrypted backup > **Connect Drive**. Google must ask only for access to the app's own data.
3. Enter a backup password twice and choose **Encrypt and upload**.
4. On a second emulator with an empty app, sign in, connect Drive, choose the copy, enter the password. Names and counts are shown before anything is replaced.
5. Compare the total, paid and open amounts on both.
6. Try a wrong password: the app must refuse it and change nothing.
