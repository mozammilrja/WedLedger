# Final acceptance report

30 December 2026 · WedLedger 1.0.0, version code 1 · `com.wedledger.app` · Android 12 to 17 · design version 2, Royal Ivory and Midnight Celebration

## Verdict

**Technically finished on this computer, not ready for the public yet.** The offline edition lacks your visual acceptance, a signature and a trial on a real phone. The Firebase edition also lacks its project and any test against Google's servers.

| | Offline | Firebase |
|---|---|---|
| Built, shrunk, checked | yes | yes |
| Android 12 and Android 16 emulators | passed | passed |
| Signed | **no** | **no** |
| Real phone | **not tested** | **not tested** |
| Live cloud | not needed | **not tested; its cloud is off until configured** |

## Defects found and fixed in this phase

| # | Defect | Severity |
|---|---|---|
| 1 | On Android 12 no encrypted backup could be made | critical |
| 2 | The Firebase edition promised inside the app that it has no internet access, no account and no server | critical for release |
| 3 | A Firebase release with a real configuration couldn't be built | high |
| 4 | A quick double tap skipped a page (introduced in the previous phase) | medium |
| 5 | On Android 12 a form could turn blank with a hardware keyboard | medium |
| 6 | The website linked to privacy, terms, account deletion and Hindi pages that didn't exist | medium |
| 7 | Icon and start screen still had the colours of the first design | low |
| 8 | The licence page left out three fonts and all libraries that only the Firebase edition has | medium, legal |

Details and proof: DEVICE_COMPATIBILITY_REPORT.md.

## Tests

| Test | Result |
|---|---|
| `:app:testOfflineVerifyUnitTest`, complete and unfiltered | **25 of 25**, 0 skipped: all 447 screens drawn and compared, 3,312 buttons pressed |
| `:app:testFirebaseVerifyUnitTest`, complete and unfiltered | **44 of 44**, 0 skipped, including the cloud pages |
| Unit tests of all modules | 209 of 209 |
| Firestore security rules, local emulator | 34 of 34 |
| On Android 12 and 16 | see DEVICE_COMPATIBILITY_REPORT.md; the one failure on Android 12 is explained there |
| Android lint | 0 errors in both editions (267 and 27 warnings) |
| Crashes and "not responding" on the emulators | 0 |

**Correction to the earlier report:** its suites had been run with a filter. Unfiltered they failed, because the pictures for comparison still showed the first design. All changed screens were looked at beside the new design before the pictures were renewed. Five pages that show live measurements, the time of day or the app's size (S02, 309, 265, 293, 338) are left out of the picture comparison, but not out of the other checks. Pressing the buttons doesn't fail for a button without a visible effect; it lists them. The list was read: they are choices already made, reminders of the phone's settings, or buttons that need a real phone.

## Visual review

- 1,856 pictures of 447 screens, in English and Hindi, light and dark: 0 cut off, overlapping or too small.
- The 24 screens with the largest measured difference were compared one by one. The difference comes from content: the design shows a short example, the app shows the working page with lists and fields. Colours, type, cards, buttons and navigation match.
- `visual-gallery/index.html` has 240 native screenshots in 16 sections for your acceptance.

## Release files

Exact sizes and checksums are in SHA256SUMS.txt. For both editions `scripts/release.sh` checked: package and version, permissions, visible components, no test code, made-up data, development setup or secrets, 16 KB alignment, and that they are unsigned.

| | Permissions |
|---|---|
| Offline | camera, microphone, notifications, fingerprint, start after boot, wake lock. **No internet** |
| Firebase | the same, and internet, network state and two for Google's messages. No advertising ID |

## Not done

- No physical phone, no live Firebase project, no Google account, no publication, no signing key.
- Android 13, 14, 15 and 17 weren't tested.
- Reading a full bill takes about 1.1 s on an emulator with four or more cores and about 7 s with three (PERFORMANCE_REPORT.md). On a phone it is unknown.
- How well bills are read depends on their typeface: 98.5 %, 94.1 % or 83.8 % of the fields, with up to two wrong values marked as certain (OCR_BENCHMARK.md). Handwriting is not supported.
- WedLedger has no licence yet (LICENCE_AUDIT.md).
- Saving one more bill in a ledger of 10,000 takes about 1 s.

What you have to do: OWNER_CHECKLIST.md.
