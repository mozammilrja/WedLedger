# Live cloud verification

**Status: not run.** No Firebase project was available, so nothing below has been proven against Google's real servers. What passed ran against the Firebase emulators on one computer, which is not the same thing.

Preparation: [FIREBASE_SETUP.md](FIREBASE_SETUP.md) and [GOOGLE_DRIVE_SETUP.md](GOOGLE_DRIVE_SETUP.md), project `wedledger-test`, three throwaway Google accounts (owner, relative, stranger), two emulators or test phones with the configured debug build, and invented weddings only.

Write date, result and what you saw behind each line.

| # | Do this | It must happen | Result |
|---|---|---|---|
| A1 | Register with email and password | A letter arrives; sync stays locked until its link is opened | |
| A2 | Ask for a password reset, also for an unknown address | The same answer for both; a letter only for the real one | |
| A3 | Sign in with Google, link and unlink a password | Works; the last way to sign in can't be removed | |
| A4 | Sign out and sign in with another account | Nothing of the first account is visible | |
| S1 | Phone 1: switch on sync for a wedding with 20 bills | State "synced"; the console shows it under `projects` | |
| S2 | Phone 2: bring it here | Same total, paid and open amounts to the rupee | |
| S3 | Phone 1 in flight mode: add 3 bills, then go online | They arrive once each | |
| S4 | Change the same bill differently on both phones | A conflict is shown; nothing is overwritten by itself | |
| S5 | Resolve it by joining both sides | Both phones have the same sums | |
| S6 | Kill the app during a sync | It continues; no bill is there twice | |
| F1 | Owner invites the relative by email for one area | Only that address sees the invitation | |
| F2 | Relative joins and writes a message | Owner sees it; the relative can't open the ledger | |
| F3 | Stranger signs in | Sees neither wedding, board nor invitation | |
| F4 | Owner removes the relative | Access ends at once | |
| D1 | Encrypted Drive backup, then restore on the empty phone | Same sums, papers open | |
| D2 | Wrong backup password | Refused, nothing changed | |
| D3 | Remove the app's access in the Google account, then back up again | The app asks for access again | |
| X1 | Delete the account | Projects, invitations, board and user are gone from the console; the wedding stays on the phone | |
| X2 | App Check metrics after installs from Play's internal test | Requests are shown as verified | |
| Q1 | Usage page after a day of tests | Far below the Spark limits; the plan still says Spark | |

If S2, S4, S5, F3 or D1 fails, do not release the Firebase edition.

Afterwards remove the test accounts, the project's data and all App Check debug tokens.
