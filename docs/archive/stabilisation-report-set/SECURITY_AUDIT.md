# WedLedger V2 — Release Security Audit

**Date:** 2026-12-30  
**Scope:** Offline & Firebase `1.0.0` release APK and AAB artifacts, manifest permissions, DEX contents, native library alignment, and Firestore/RTDB security rules.

## 1. Artifact Identity & Permissions

| Property | Offline Release (`offlineRelease`) | Firebase Release (`firebaseRelease`) |
|---|---|---|
| **Application ID** | `com.wedledger.app` | `com.wedledger.app` |
| **Version** | `1.0.0` (`versionCode = 1`) | `1.0.0` (`versionCode = 1`) |
| **SDK Range** | `minSdk = 31`, `targetSdk = 37`, `compileSdk = 37` | `minSdk = 31`, `targetSdk = 37`, `compileSdk = 37` |
| **Network Permissions** | **NONE** (strict offline isolation) | `INTERNET`, `ACCESS_NETWORK_STATE`, `READ_GSERVICES`, `c2dm.RECEIVE` |
| **Local Permissions** | `CAMERA`, `POST_NOTIFICATIONS`, `RECORD_AUDIO`, `RECEIVE_BOOT_COMPLETED`, `USE_BIOMETRIC`, `WAKE_LOCK`, `DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION` | Same + network permissions above |
| **Android Cloud Backup** | Disabled (`allowBackup = false`) | Disabled (`allowBackup = false`) |
| **Exported Components** | Only `MainActivity` + guarded system receivers/services (`manifest_check.py`: `14 components; nothing unexpected`) | Standard Firebase + guarded components |

## 2. Production DEX, R8 & Secrets Checks (`scripts/release_check.py`)

| Check | Offline APK | Offline AAB | Firebase APK | Firebase AAB |
|---|---|---|---|---|
| **Test Code Exclusion** | PASS (`0` hits) | PASS (`0` hits) | PASS (`0` hits) | PASS (`0` hits) |
| **Sample / Made-Up Data** | PASS (`0` hits) | PASS (`0` hits) | PASS (`0` hits) | PASS (`0` hits) |
| **Hardcoded API Keys / Secrets** | PASS (`0` hits) | PASS (`0` hits) | PASS (`0` hits) | PASS (`0` hits) |
| **Unexpected Files (`.db`, `.jks`, `.tsv`)** | PASS (`0` hits) | PASS (`0` hits) | PASS (`0` hits) | PASS (`0` hits) |
| **R8 Minification & Resource Shrinking** | Enabled (`10,216` classes kept, `1` DEX) | Enabled | Enabled (`14,080` classes kept, `1` DEX) | Enabled |
| **ABIs & Native Libs** | `arm64-v8a`, `armeabi-v7a` (`12` `.so`) | `arm64-v8a`, `armeabi-v7a` (`12` `.so`) | `arm64-v8a`, `armeabi-v7a` (`12` `.so`) | `arm64-v8a`, `armeabi-v7a` (`12` `.so`) |
| **16 KB Page-Size Alignment (ELF + `zipalign -c -P 16 4`)** | **PASS** | **PASS** | **PASS** | **PASS** |

## 3. Firebase Security Rules (`firebase-tests`)

- Verified against the Firebase Emulator Suite (`auth`, `firestore`, `database` on `127.0.0.1` loopback, `demo-wedledger`):
  - Anonymous and unverified accounts rejected.
  - UID-only self profiles; no user enumeration or credential fields.
  - Optimistic revision checks prevent concurrent overwrite across `expenses`, `payments`, `allocations`, and `stock_moves`.
  - Role, family side, event, and module scope enforced server-side.
  - Private **Mahr** and canonical snapshots remain **owner-only** even for admin grants.
  - `database.rules.json` locked down.

## 4. Signing Status

- No keystore or `release-keystore.properties` is present in this environment.
- No replacement key was generated and no signing credentials were committed.
- See [SIGNING_GUIDE.md](file:///home/l041/Music/WedLedger/SIGNING_GUIDE.md) for owner signing and verification commands.
