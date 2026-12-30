# Privacy policy

WedLedger is a wedding ledger. It has no ads, sells no data and needs no account. Version 1.0.0, both editions. Effective: [[DATE]].

Responsible: [[OWNER_NAME]], [[OWNER_ADDRESS]], [[CONTACT_EMAIL]].

## What stays on your phone

Everything you enter: weddings, budgets, expenses, payments, guests, gifts, private Mahr records, scanned papers and photos. The database and the papers are encrypted with a key held by the phone’s own key store. Bills are read on the phone. Pictures of them are not sent to anyone for reading.

## Offline edition

It has no permission to use the internet, so it cannot send us or anyone else anything. Data leaves the phone only when you share or save a file yourself.

## Firebase edition without signing in

Your ledger stays on the phone. Google’s libraries inside the app can still contact Google: Firebase assigns this installation an identifier, and ML Kit, which reads the text on papers, may report technical usage figures such as device model, app version and speed. These do not contain your papers or what was read from them.

## Firebase edition when you sign in

- **Account:** your email address, a user ID, whether the address is confirmed, and with Google sign-in the basic profile Google passes on. Google Firebase Authentication keeps these. We never see your password.
- **Sync, only for weddings you switch on:** the records of that wedding are stored in Google Cloud Firestore. That includes amounts, names, telephone numbers and addresses of guests, the tradition you chose and private entries such as Mahr. Only your account can read them through the app. Scanned pictures and documents are not uploaded by sync.
- **Family board:** relatives you invite by email see only the short messages posted for their area and side. They cannot open your ledger.
- **Google Drive backup, only when you start it:** one encrypted file goes into the app’s private folder in your own Drive. It is encrypted on the phone with your backup password. Neither Google nor we know that password.
- **Announcements and performance measurements:** both are off until you switch them on. Crash reports are kept on the phone and sent only if you press “send”.

Data travels over encrypted connections and Google encrypts it at rest. Synced records are **not end-to-end encrypted**: Google, and whoever administers this app’s Firebase project, could technically access them. If that is not acceptable, use the offline edition or leave sync off.

## Permissions

Camera for bills and entry passes, microphone for speaking an expense with Android’s on-device recognition, notifications for reminders, fingerprint or face to unlock. Each can be refused; the rest keeps working.

## Who receives data

Google, as our service provider for Firebase, and Google Drive if you connect it. Nobody else. We do not use data for advertising or profiling. Google may process data outside your country.

## How long, and how to delete

Records in the cloud stay until you delete the cloud copy or your account. Both are in the app; see deleting your account (`/delete-account`). Records on the phone stay until you delete them or uninstall.

## Other people’s data

You enter details about guests, relatives and vendors. Enter only what you need, and tell people if you sync it.

## Children

WedLedger is meant for adults planning a wedding and is not directed at children.

## Your rights and changes

You can export, correct and delete your data in the app at any time. For any question or complaint write to [[CONTACT_EMAIL]]. If this policy changes, the new version appears here with its date.

---
The same text as `hosting/public/privacy.html`. The owner replaces every `[[…]]` before publishing.
