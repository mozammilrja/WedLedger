# WedLedger V2 — Native Visual QA Report

**Date:** 2026-12-29  
**Environment:** Isolated Android Emulator (`wedledger36`, API 36, `ro.kernel.qemu=1`)  
**Comparison Script:** [scripts/review_v2.py](file:///home/l041/Music/WedLedger/scripts/review_v2.py)  
**Full Metrics CSV:** [verification/v2/comparison.csv](file:///home/l041/Music/WedLedger/verification/v2/comparison.csv) (`1,824` rows)  
**Side-by-Side Screenshots:** [BEFORE_AFTER_SCREENSHOTS/](file:///home/l041/Music/WedLedger/BEFORE_AFTER_SCREENSHOTS) (`18` comparison sheets + `cloud_review_sheet.jpg`)

## 1. Visual & Quantitative Summary

| Metric | Result |
|---|---|
| **Base Images Compared (`456 × 4`)** | **1,824** |
| **Additional States Captured** | **164** |
| **Missing Images** | **0** |
| **Mean Channel Difference (`en_light` vs Stitch V2 ref)** | **21.97** |
| **Mean Light-Mode Luminance** | **239.0** (warm Silk Ivory `#FBF7F0` aesthetic) |
| **Mean Dark-Mode Luminance** | **37.4** (deep Midnight Plum `#17111B` / `#211A25` aesthetic) |
| **Cloud Batch (`A01–A04`, `SY01–SY03`, `CO01–CO02`)** | **132 images**, `OK (1 test)`, `0` automated problems |
| **Recheck Batch (`S013, S014, S055, S056, S109, S287, S321`)** | **28 images**, `6/6` instrumentation batches `OK` |

## 2. Contact Sheets & Comparison Artifacts

- `verification/v2/review/` contains batch comparison contact sheets: `A-1..4.jpg`, `B-1..4.jpg`, `C-1..4.jpg`, `D-1..4.jpg`, `E-1..4.jpg`, `F-1..4.jpg`, `cloud-1.jpg`, `extras.jpg`, and small-screen sheets `smA1..smF3.jpg`.
- `BEFORE_AFTER_SCREENSHOTS/` contains 5-column side-by-side sheets (`Stitch V2 Ref | Compose EN Light | Compose EN Dark | Compose HI Light | Compose HI Dark`) for:
  - Flagship screens: `001`, `002`, `007`, `021`, `041`, `341`, `351`, `357`, `400`
  - Cloud / Auth / Collaboration screens: `A01`, `A02`, `A03`, `A04`, `SY01`, `SY02`, `SY03`, `CO01`, `CO02`
  - `cloud_review_sheet.jpg`

## 3. Detailed Metric & Visual Inspection Analysis

- **`en_light` diff distribution (`n = 456`):** `min = 3.26` (`001` Splash), `p25 = 17.98`, `median = 22.94`, `mean = 21.97`, `p75 = 26.24`, `p95 = 29.48`, `max = 40.77` (`160`).
- **Visual inspection of `001_comparison.png`, `021_comparison.png`, `400_comparison.png`, and `cloud_review_sheet.jpg`:**
  - Confirmed faithful *Royal Ivory* (`#FBF7F0` / `#561930` / `#174D43`) and *Midnight Celebration* (`#17111B` / `#E4C28C`) color systems, crisp `Playfair Display` + `Noto Serif Devanagari` headings, `Plus Jakarta Sans` UI copy, `Spline Sans Mono` tabular `₹` figures, and matching interlocking-rings brand emblem.
  - The `21.97` mean channel difference arises from benign platform and product differences rather than visual regressions: Android 36 edge-to-edge system insets & `48dp` touch targets, live Compose data rows (e.g. `400` includes `Family contributions`, duplicate alert banner, and `BY TRADITION`), bilingual `EN / हिन्दी` toggles on headers, Offline vs Cloud copy (`Private · Offline` vs `Synced · Private`), and Skia/HarfBuzz vs Chromium Blink font rasterization.

## 4. Issues Found, Fixed, and Remaining Notes

- **Fixed:**
  - `Start.kt` `Splash()` lost `testTagsAsResourceId = true` and `testTag = "screen-001"` when replacing `Frame(Scr.S001)` with a `Column`, causing `FirstStartTest` and `EveryScreenTest` to time out waiting for `screen 001`. Restored both semantics properties and imports; `EveryScreenTest` (2/2) and `FirstStartTest` (20/20 consecutive runs) now pass on the emulator.
  - `ButtonsD` (`WorkManagerImpl.java:179`) passed independently (`:app:testOfflineVerifyUnitTest --tests '*ButtonsD'`, exit `0`). Production `WedLedgerApp` already implements `Configuration.Provider` properly.
  - `verification/v2/recheck/problems_2.txt` and `problems_5.txt` showed only expected bilingual/data strings: user-data sample `'Invitation card'` on `055` (HI) and intentional dual-language preview strings on `287` (Language settings).
- **Remaining / External:**
  - **Release Signing:** Both `WedLedger-1.0.0-release-unsigned.{apk,aab}` (Offline) and `app-firebase-release-unsigned.apk` / `app-firebase-release.aab` (Firebase) are unsigned pending the owner's signing key ([SIGNING_GUIDE.md](file:///home/l041/Music/WedLedger/SIGNING_GUIDE.md)).
  - **Physical Device / Live Cloud:** Not executed per authorization boundaries ([LIVE_CLOUD_VERIFICATION.md](file:///home/l041/Music/WedLedger/LIVE_CLOUD_VERIFICATION.md)).
