# WedLedger V2 — Final Acceptance Report

**Date:** 2026-12-30  
**Design System:** `WedLedger — Royal Ivory & Midnight Celebration` (`design-v2.0.0`)  
**Application Identity:** `com.wedledger.app` · `versionName = "1.0.0"` · `versionCode = 1` · `minSdk = 31` · `targetSdk = 37`  
**Release Status:** **CODE-VERIFIED & BUILD-COMPLETE — NOT YET SIGNED / LIVE-CLOUD-PENDING**

## 1. Defects Resolved in Stabilization

| Defect | Root Cause | Resolution | Verification |
|---|---|---|---|
| **`Splash()` missing test tag** | `Start.kt` replaced `Frame(Scr.S001)` with a `Column`, dropping `testTagsAsResourceId = true` and `testTag = "screen-001"`. | Restored both semantics properties and imports in [Start.kt](file:///home/l041/Music/WedLedger/feature/start/src/main/kotlin/com/wedledger/feature/start/Start.kt#L83-L87). | `EveryScreenTest` **2/2**, `FirstStartTest` **2/2** |
| **`ButtonsD` `WorkManager` failure** | `ButtonsCheck.kt` was patched with Robolectric `WorkManager.initialize(...)` 15 s *after* `retry-buttons.log` finished and had not been re-run. Production [WedLedgerApp.kt](file:///home/l041/Music/WedLedger/app/src/main/kotlin/com/wedledger/app/WedLedgerApp.kt) already implements `Configuration.Provider` properly. | Re-ran independently without modifying production code or disabling the test. | `:app:testOfflineVerifyUnitTest --tests '*ButtonsD'` **EXIT 0** |
| **Onboarding `S002 -> S003` debounce race** | `Go.once()` in `Navigation.kt` used a single global `350ms` timer across *all* destinations, dropping valid taps when the next screen rendered in `< 350ms`. | Replaced with per-back-stack-entry and per-target duplicate-tap protection in [Navigation.kt](file:///home/l041/Music/WedLedger/core/ui/src/main/kotlin/com/wedledger/core/ui/Navigation.kt#L35-L83) (cleared on `back()`). | **`FirstStartTest`: 20/20 PASS** (`28.0–29.5s` each) |

## 2. Verification Summary

- **Unit Tests (`scripts/test.sh`):** **209/209 passed** (`0` failed, `0` skipped)
- **Firebase Unit Tests (`:app:testFirebaseVerifyUnitTest --tests '*Test'`):** **PASS** (exit `0`)
- **Firebase Emulator Suite (`firebase-tests`):** **34/34 passed** (`0` failed, `0` skipped)
- **Emulator Journeys (`wedledger36`, API 36):** `FirstStartTest` **20/20**, `EveryScreenTest` **2/2**, `ScenarioTest` **10/10**, `BigDataTest` **5/5**, `SystemTest` **6/6**
- **Native Visual Coverage (`review_v2.py`):** **456/456 screens**, **1,824 base images** (`EN/HI × Light/Dark`), **164 additional states**, **0 missing**
- **Release Security & Alignment:** Offline (`manifest_check.py`: `14 components; nothing unexpected`, zero network permissions) and Firebase APKs/AABs passed `release_check.py` (`nothing that must not be there`) and `zipalign -c -P 16 4` (16 KB page-size aligned).

## 3. Production Artifacts & Sizes

| Edition | Artifact | Size | Checksum File |
|---|---|---|---|
| **Offline** | `release/WedLedger-1.0.0-release-unsigned.apk` | `34,743,855` bytes (34 MB) | [SHA256SUMS.txt](file:///home/l041/Music/WedLedger/SHA256SUMS.txt) |
| **Offline** | `release/WedLedger-1.0.0-release-unsigned.aab` | `26,432,906` bytes (26 MB) | [SHA256SUMS.txt](file:///home/l041/Music/WedLedger/SHA256SUMS.txt) |
| **Firebase** | `app/build/outputs/apk/firebase/debug/app-firebase-debug.apk` | `137 MB` | [SHA256SUMS.txt](file:///home/l041/Music/WedLedger/SHA256SUMS.txt) |
| **Firebase** | `app/build/outputs/apk/firebase/release/app-firebase-release-unsigned.apk` | `37 MB` | [SHA256SUMS.txt](file:///home/l041/Music/WedLedger/SHA256SUMS.txt) |
| **Firebase** | `app/build/outputs/bundle/firebaseRelease/app-firebase-release.aab` | `29 MB` | [SHA256SUMS.txt](file:///home/l041/Music/WedLedger/SHA256SUMS.txt) |

## 4. Remaining External Blockers Before Production Distribution

1. **Owner Release Signing:** No keystore or `release-keystore.properties` is present. See [SIGNING_GUIDE.md](file:///home/l041/Music/WedLedger/SIGNING_GUIDE.md).
2. **Live Firebase Spark & Google Drive Verification:** Emulator-verified; requires owner-supplied Firebase project config and isolated test accounts. See [LIVE_CLOUD_VERIFICATION.md](file:///home/l041/Music/WedLedger/LIVE_CLOUD_VERIFICATION.md).
3. **Physical Device / Intermediate API Verification:** API 36 emulator verified; `buildledger31.avd` (API 31 = `minSdk`) is present on disk for optional compatibility spot-checks when `wedledger36` is stopped. Physical phone access was intentionally skipped.

## 5. Report Index

- [DESIGN_DIFF_REPORT.md](file:///home/l041/Music/WedLedger/DESIGN_DIFF_REPORT.md)
- [UI_IMPLEMENTATION_STATUS.md](file:///home/l041/Music/WedLedger/UI_IMPLEMENTATION_STATUS.md)
- [SCREEN_COVERAGE.md](file:///home/l041/Music/WedLedger/SCREEN_COVERAGE.md)
- [NATIVE_VISUAL_QA_REPORT.md](file:///home/l041/Music/WedLedger/NATIVE_VISUAL_QA_REPORT.md)
- [TEST_REPORT.md](file:///home/l041/Music/WedLedger/TEST_REPORT.md)
- [SECURITY_AUDIT.md](file:///home/l041/Music/WedLedger/SECURITY_AUDIT.md)
- [REMAINING_ISSUES.md](file:///home/l041/Music/WedLedger/REMAINING_ISSUES.md)
- [RELEASE_NOTES.md](file:///home/l041/Music/WedLedger/RELEASE_NOTES.md)
- [SIGNING_GUIDE.md](file:///home/l041/Music/WedLedger/SIGNING_GUIDE.md)
- [LIVE_CLOUD_VERIFICATION.md](file:///home/l041/Music/WedLedger/LIVE_CLOUD_VERIFICATION.md)
- [SHA256SUMS.txt](file:///home/l041/Music/WedLedger/SHA256SUMS.txt)
