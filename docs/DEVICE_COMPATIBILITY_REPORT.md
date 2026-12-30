# Device compatibility

30 December 2026 · WedLedger 1.0.0 (version code 1) · package `com.wedledger.app` · needs Android 12 (API 31) · targets Android 17 (API 37)

**No physical phone was used.** All results come from emulators on a computer. They say nothing about a real camera, fingerprint reader, battery, maker-specific background limits or true speed.

## Android 12 (API 31), the oldest supported version

Run on the existing emulator `buildledger31`, started read-only. Its files were compared by checksum before and after: unchanged. It has no Google Play services.

### Three defects found and fixed

| Defect | Effect | Cause | Proof |
|---|---|---|---|
| **No backup could be made on Android 12** | Every encrypted backup, by hand or automatic, ended with an error. No data was lost: the app reads each backup back and refused the damaged one | The ZIP writer changed its compression level between two files; Android 12's library then writes an unreadable stream | Failed before, passes now, also with 10,000 bills; full cycle save, erase, restore, compare, undo |
| **Empty page while typing with a hardware keyboard** | With a Bluetooth keyboard connected, a form could turn blank and its buttons vanish | Android 12 reports the hidden on-screen keyboard as high as the whole window, and the app made room for it | Failed before with that report from Android; passes with the same report now |
| **A double tap skipped a page** (all versions) | A quick second tap landed on the next page's button, for example past the wedding dates | A change made in the previous phase to stop lost taps | New test failed before, passes now |

### Results after the fixes

| Area | Offline | Firebase edition |
|---|---|---|
| Installation, cold start | passed | passed |
| Onboarding, English with PIN and Hindi without | 2 of 2 | 2 of 2 |
| Wedding creation, expenses, payments, settlement, guests, kitchen, jewellery, Mahr, switching weddings | 10 of 10 scenarios | 9 of 10, see note |
| Bill scanning with the built-in reader (in the scenarios) | passed | passed |
| Encryption on disk, app lock, reminder, separate weddings, keyboard, double tap, backup warning | 7 of 7 | 7 of 7 |
| Every screen opened, empty and filled | 447 of 447 | 456 of 456 |
| 10,000 bills and payments, with backup, restore, PDF, Excel, CSV | 5 of 5 | not repeated, same code |
| Backup, erase, restore into an empty app, undo, file picker | 6 of 6 steps | not repeated, same code |
| Register, sync, conflict, new phone, family, account deletion, offline edit | – | 6 of 6, against emulators of Firebase on this computer |
| Main screens in English and Hindi, light and dark | 56 pictures, 0 findings | – |
| Shrunk release build: onboarding, wedding, three forced stops | passed | passed |
| Crashes and "not responding" in the logs | 0 | 0 |

*Note:* in one scenario of the Firebase edition a selection list didn't open for the test robot. The same test then passed five times out of five there, and in both full offline runs. The cause was found later, see below.

Not possible on this emulator, because it has no Google Play services: choosing a Google account and connecting Drive. Their entry pages open.

The notification permission doesn't exist before Android 13. The app doesn't ask for it on Android 12, and reminders arrive.

### Repeated with the final code, 30 December, afternoon

The run was **stopped by the owner before the end**, so the Firebase edition is only partly repeated.

| | Offline | Firebase edition |
|---|---|---|
| Onboarding | 2 of 2 | 2 of 2 |
| System | 7 of 7 | 7 of 7 |
| Scenarios | 10 of 10 | 10 of 10 |
| Every screen | 2 of 2 | **not repeated** |
| Two lists with the keyboard open, 20 rounds | passed | **not repeated on the final build**; 20 of 20 on the build before |
| 10,000 bills | 5 of 5 | – |
| Backup cycle | 6 of 6 | – |
| Cloud against local emulators | – | **not repeated** |
| Crashes, "not responding" | 0 | not counted |

**The scenario that failed once is explained: a fault of the test, not of the app.** It was provoked again in 1 of 18 rounds. After a list closes, the keyboard comes back at a moment that varies and covers the next field. In the failing round that field had a visible height of 0, and the robot tapped it all the same. A person can't tap what is hidden. The robot now waits until a field is in sight and still; it never repeats a tap, so a tap the app swallows would still fail.

### Speed on this emulator

| | |
|---|---|
| Cold start, shrunk release | 1.32 to 1.97 s |
| Opening the home page with 10,000 bills | 183 ms (middle), 200 ms (slowest) |
| Totals of the first page, 10,000 bills | 88 ms |
| Saving one more bill among 10,000 | 979 ms |
| Backup of 10,000 bills, with reading it back | 6.4 s (10.2 MB) |
| Memory in use | 172 MB |

## Other versions

| Android | API | Status |
|---|---|---|
| 13, 14, 15 | 33, 34, 35 | **not tested** (no emulator set up; system images are on the computer) |
| 16 | 36 | main test platform. Repeated on 30 December with the final code: onboarding 2 of 2, system 7 of 7, scenarios 10 of 10, large data 5 of 5, every screen (447 and 456), backup cycle 6 of 6, cloud 6 of 6 against local emulators; no crash, nothing "not responding". A Firebase release with an invented configuration starts and shows its sign-in page |
| 17 | 37 | **not tested**; the app is built for it |

## Hardware

- The release files hold code for `arm64-v8a` and `armeabi-v7a`, which is what phones use. The try-out on the emulator needed a separate build with the emulator's processor added; that build is not handed over.
- 64-bit libraries are aligned for phones with 16 KB memory pages, and the APKs pass `zipalign -P 16`.
- Layouts are made for phones; a tablet shows the same column in the middle.
