# WedLedger V2 — Remaining Issues & External Blockers

**Date:** 2026-12-30

## Resolved in Final Stabilization

- **RESOLVED:** `ButtonsD > press` (`WorkManagerImpl.java:179`) — passes cleanly (`EXIT 0`).
- **RESOLVED:** `FirstStartTest` / `EveryScreenTest` missing `screen-001` test tag on `Splash()` — restored in [Start.kt](file:///home/l041/Music/WedLedger/feature/start/src/main/kotlin/com/wedledger/feature/start/Start.kt#L83-L87).
- **RESOLVED:** `FirstStartTest` intermittent `S002 -> S003` navigation debounce race — fixed in [Navigation.kt](file:///home/l041/Music/WedLedger/core/ui/src/main/kotlin/com/wedledger/core/ui/Navigation.kt#L35-L83) (`20/20` consecutive passes).

## Open External Blockers (Require Owner Action / Authorization)

| # | Item | Severity | Action Required |
|---|---|---|---|
| 1 | **Production Signing** | **Blocker for release** | Supply existing keystore / `release-keystore.properties` (or generate once offline) and sign APKs/AABs per [SIGNING_GUIDE.md](file:///home/l041/Music/WedLedger/SIGNING_GUIDE.md). |
| 2 | **Live Firebase Spark & Google Drive Verification** | **Blocker for Firebase launch** | Provide isolated Firebase Spark test project config (`firebase_client.xml` / `google-services.json`), OAuth fingerprints, and run checklist in [LIVE_CLOUD_VERIFICATION.md](file:///home/l041/Music/WedLedger/LIVE_CLOUD_VERIFICATION.md). |
| 3 | **API 31 (`minSdk`) & Physical Device Checks** | **Recommended** | `buildledger31.avd` (API 31) is available locally for spot-checking after stopping `wedledger36`. Physical phone testing intentionally skipped per authorization. |

## Non-Blocking Notes

- `verification/v2/recheck/problems_2.txt` and `problems_5.txt` list only expected strings: synthetic data `'Invitation card'` on `055` (HI) and intentional dual-language preview strings on `287` (Language settings).
- OCR synthetic benchmark (`core/reading`, `40/40` tests passed): `0` wrong-but-marked-certain on `scan`, `photo`, `thermal`, `unseen_words_*`, and `holdout_*`.
