# WedLedger V2 — Test Report

**Date:** 2026-12-30  
**Environment:** Linux host (JDK 21, Gradle 9.9.4, Node.js Firebase Emulator Suite) + isolated emulator `wedledger36` (Android API 36, `ro.kernel.qemu=1`).

## 1. JVM & Robolectric Unit Tests (`scripts/test.sh`)

| Module | Tests | Failed | Skipped | Duration |
|---|---:|---:|---:|---:|
| `app` (`testOfflineVerifyUnitTest --tests '*Test'`) | 13 | 0 | 0 | 8.7 s |
| `core/backup` | 13 | 0 | 0 | 79.4 s |
| `core/camera` | 2 | 0 | 0 | 0.2 s |
| `core/data` | 48 | 0 | 0 | 22.6 s |
| `core/finance` | 35 | 0 | 0 | 4.1 s |
| `core/inventory` | 8 | 0 | 0 | 0.6 s |
| `core/model` | 13 | 0 | 0 | 1.3 s |
| `core/notifications` | 14 | 0 | 0 | 10.5 s |
| `core/reading` | 40 | 0 | 0 | 16.6 s |
| `core/reporting` | 8 | 0 | 0 | 10.8 s |
| `core/security` | 9 | 0 | 0 | 3.1 s |
| `feature/guests` | 4 | 0 | 0 | 0.1 s |
| `feature/stay` | 2 | 0 | 0 | 0.1 s |
| **TOTAL** | **209** | **0** | **0** | — |

- **`ButtonsD` independent re-run** (`:app:testOfflineVerifyUnitTest --tests '*ButtonsD'`): **PASS (exit `0`)**
- **Firebase Unit Tests** (`:app:testFirebaseVerifyUnitTest --tests '*Test'`): **PASS (exit `0`)**

## 2. OCR & Performance Measurements (from `scripts/test.sh`)

- **Books of 10,000 bills & 10,000 payments:** `170 ms`
- **Thermal (65 docs):** kind `100.0%`, fields `197/204` (`96.6%`), lines `104/107` (`97.2%`), wrong-but-certain `0`
- **Scan (65 docs):** kind `100.0%`, fields `201/204` (`98.5%`), lines `106/107` (`99.1%`), wrong-but-certain `0`
- **Photo (65 docs):** kind `100.0%`, fields `199/204` (`97.5%`), lines `105/107` (`98.1%`), wrong-but-certain `0`
- **Unseen words scan (48 docs):** kind `100.0%`, fields `202/203` (`99.5%`), lines `198/210` (`94.3%`), wrong-but-certain `0`

## 3. Firebase Emulator Suite (`firebase-tests`)

- **`auth`, `firestore`, `database` on `127.0.0.1` (`demo-wedledger`):** **34/34 passed** (`0` failed, `0` skipped, `8.4 s`), including owner-only invitations, verified-addressee lookup, one-time accept, withdrawal, post cleanup, revision conflict detection, and private Mahr isolation.

## 4. Android Instrumentation Tests (`wedledger36`, API 36)

| Suite | Result | Notes |
|---|---|---|
| `FirstStartTest` (20 consecutive runs) | **20/20 PASS** (`28.0–29.5s` each) | After `Navigation.kt` per-entry/per-target fix |
| `EveryScreenTest` | **OK (2/2)** | After `Start.kt` `screen-001` testTag fix |
| `ScenarioTest` | **OK (10/10)** | Full wedding scenarios |
| `BigDataTest` | **OK (5/5)** | Large dataset performance |
| `SystemTest` (6 tests) | **OK (6/6)** | IME, encryption, lock, reminders, isolation, tampered backup warning |
| `cloud.DrawCloud` | **OK (1/1)** | `132` images, `0` problems |

## 5. Compatibility Note

- Declared `minSdk = 31` (Android 12), `targetSdk = 37`, `compileSdk = 37`.
- Local AVDs present: `buildledger31` (API 31), `buildledger36` (API 36), `island37` (API 37). Only `wedledger36` (API 36) was executed in this run; physical device access was intentionally skipped.
