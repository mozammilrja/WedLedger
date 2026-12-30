# WedLedger 1.0.0

Version code 1 · package `com.wedledger.app` · Android 12 and newer · English and Hindi, light and dark

**Not signed yet, so it can't be installed or uploaded as it is.** See SIGNING_GUIDE.md.

| File | What it is |
|---|---|
| `WedLedger-1.0.0-offline-release-UNSIGNED.apk` / `.aab` | The offline edition: no internet permission, no account |
| `WedLedger-1.0.0-firebase-release-UNSIGNED.apk` / `.aab` | The same app with optional account, sync, family board and Drive backup. **Built without a Firebase project: its cloud functions stay off** until it is built again as FIREBASE_SETUP.md says |
| `tools/WedLedger-1.0.0-offline-TRY-OUT-debug.apk` | For trying out only, signed with Android's public test key, installed as a separate app |

## What it does

Plans a wedding and keeps its books on the phone: ceremonies of ten traditions, budget, bills, payments, deposits, vendors, guests, rooms, catering, kitchen stock, jewellery, gifts, private Mahr, tasks and papers. It reads printed English and Hindi bills on the phone, makes PDF, Excel and CSV reports, and saves encrypted backups.

## Fixed in the final checks

- Android 12: encrypted backups work. Before, every one failed.
- Android 12: a form no longer turns blank when a hardware keyboard is connected.
- A quick double tap no longer skips a page.
- The Firebase edition no longer shows the offline edition's privacy statement. It says what goes to Google and that sync isn't end-to-end encrypted.
- App icon and start screen use the colours of the new design.

## Before you rely on it

- Compare amounts, dates and names read from a paper with the original. A payment screenshot proves nothing about the bank.
- Make a backup and keep its password apart. Nobody can recover it.
- No physical phone and no live Firebase project has been tested. KNOWN_LIMITATIONS.md has the rest.
