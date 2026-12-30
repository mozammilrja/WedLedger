# Google Play: Data safety and other declarations

Answers for the form under **Play Console > App content**, taken from what version 1.0.0 really does. Play has one form for each package, and both editions share `com.wedledger.app`. **Fill in only the part for the edition you publish.** Google's definitions were read on 30 December 2026; check the form's own wording when you fill it in. You, the publisher, answer for it.

## Offline edition

| Question | Answer |
|---|---|
| Does the app collect or share any of the required user data types? | **No** |
| Privacy policy | still required: the address of your published `privacy` page |

Why: the app has no `INTERNET` permission. `scripts/manifest_check.py` stops the release if it ever gets one. Processing on the device isn't "collecting". Files the user shares or saves are the user's own action.

## Firebase edition

| Question | Answer |
|---|---|
| Collects or shares required data types? | **Yes, collects** |
| Encrypted in transit? | **Yes** |
| Way to create an account | Email and password; Google sign-in |
| Can users ask for deletion? | **Yes**, in the app and at your published `delete-account` page |
| Is anything shared with third parties? | **No**. Google processes the data as a service provider. A backup into the user's own Drive and invitations are started by the user. |

| Data type | Collected | Required or optional | Purpose |
|---|---|---|---|
| Email address | yes | optional (only with an account) | account management, app functionality |
| Name | yes, of guests, relatives and vendors in synced weddings | optional | app functionality |
| User IDs | yes | optional | account management, app functionality |
| Address, phone number | yes, of guests and vendors in synced weddings | optional | app functionality |
| Political or religious beliefs | yes: the wedding traditions chosen | optional | app functionality |
| Other personal info | yes: dietary needs and notes in synced weddings | optional | app functionality |
| Other financial info | yes: budgets, expenses, payments, gifts, Mahr | optional | app functionality |
| Files and documents | yes: details such as the name of a synced paper. The encrypted Drive backup goes to the user's own Drive | optional | app functionality |
| Crash logs | only when the user presses "send" | optional | app functionality |
| Diagnostics, other performance data | yes: ML Kit's technical usage figures; performance measurements only when switched on | **required** (ML Kit can't be switched off) | analytics |
| Device or other IDs | yes: Firebase installation ID, message token only when announcements are on | **required** | app functionality |
| Photos, videos, audio, location, contacts, messages, browsing | no | | |

- "Processed ephemerally" is **No**: records are stored.
- Don't claim end-to-end encryption. Only the Drive backup is encrypted with a password of the user; synced records aren't.
- Check the ML Kit row against <https://developers.google.com/ml-kit/android-data-disclosure> and the Firebase rows against <https://firebase.google.com/docs/android/play-data-disclosure> on the day you submit.

## Other declarations

| Section | Answer |
|---|---|
| Privacy policy | needed for both editions. Replace every `[[…]]` first. |
| Ads | No |
| App access | Offline: everything is open. Firebase: give Google's reviewers a test account |
| Target audience | 18 and over; not designed for children |
| Financial features | It keeps records. It moves no money, gives no credit and has no payment service |
| Government, health, news | No |
| Content rating | fill in the questionnaire; no violence, gambling or user content open to the public |
| Permissions | Camera, microphone and notifications are asked for when first needed. No SMS, call, location, contacts, all-files or exact-alarm permission |
