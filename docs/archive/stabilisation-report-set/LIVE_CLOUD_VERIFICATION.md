# WedLedger V2 — Live Cloud Verification Checklist

**Status:** Emulator-verified (`firebase-tests` 29/29 rules + unit tests + `cloud.DrawCloud` 132 images). Live Firebase Spark and Google Drive verification requires owner-supplied project configuration and isolated test accounts.

> No live production data was modified, no billing was enabled, and no unauthorized accounts were used.

## 1. Required Owner Configuration (Outside Git)

1. Create a **Firebase Spark (free)** project (do **not** enable Blaze billing).
2. Enable **Authentication** providers: Email/Password and Google Sign-In.
3. Enable **Cloud Firestore** and **Firebase App Check** (Play Integrity for release; Debug provider for `firebaseDebug`/`firebaseVerify`).
4. Place the generated client config outside git:
   - `app/src/firebaseRelease/res/values/firebase_client.xml` (or `google-services.json`)
   - `app/src/firebaseDebug/res/values/firebase_client.xml`
5. Register the release **SHA-1 / SHA-256** signing fingerprints (from Play App Signing or your release keystore) in Firebase Console and Google Cloud OAuth consent screen for Google Sign-In and Drive `appDataFolder` scope.
6. Deploy security rules and indexes (`firestore.rules`, `firestore.indexes.json`, `database.rules.json`):
   ```bash
   firebase deploy --only firestore:rules,firestore:indexes,database --project <your-test-project-id>
   ```

## 2. Emulator-Verified vs Live-Service Matrix

| Capability | Emulator / Local | Live Service |
|---|---|---|
| Anonymous & unverified account rejection | **PASS** (Rules suite) | Pending owner test project |
| UID profile isolation & no enumeration | **PASS** (Rules suite) | Pending owner test project |
| Optimistic revision checks & 200-row atomic batching | **PASS** (Rules suite) | Pending owner test project |
| Concurrent write conflict detection (`expenses`, `payments`, `allocations`, `stock_moves`) | **PASS** (Rules suite) | Pending owner test project |
| Role / family / event / module grants & private Mahr isolation | **PASS** (Rules suite) | Pending owner test project |
| Encrypted Drive backup upload/download/SHA-256 check | **PASS** (`DriveStoreTest` HTTP fixtures) | Pending owner Google account |
| Cloud UI (`A01–A04`, `SY01–SY03`, `CO01–CO02`) EN/HI Light/Dark | **PASS** (`DrawCloud` 132 images, `0` problems) | N/A (UI verified on API 36) |

## 3. Live Test Procedure (Isolated Test Accounts Only)

1. **Auth (`A01–A04`):** Create two disposable test accounts (Owner + Family Member), verify email links, test password reset, link/unlink password & Google providers, and verify account deletion clears cloud profile and owned project data.
2. **Sync (`SY01–SY02`):** Sign in on two isolated test devices/emulators, create wedding records offline on Device A, reconnect to verify sync commit, force an offline conflict on Device B, and resolve via Keep Mine / Use Cloud / Join.
3. **Collaboration (`CO01–CO02`):** Invite the Family Member with scoped role (`viewer`/`editor`, family side, event, module), confirm private Mahr and canonical snapshots remain invisible even to admins, then revoke membership and verify access is denied immediately.
4. **Google Drive Backup (`SY03`):** Authorize Drive `appDataFolder`, upload an encrypted `.wlbackup`, verify the file is encrypted and checksummed, restore onto a clean install using the backup password, and confirm records match.
5. **Quota Handling:** Confirm daily Spark quota exhaustion displays the offline-safe warning and preserves local edits without data loss.
