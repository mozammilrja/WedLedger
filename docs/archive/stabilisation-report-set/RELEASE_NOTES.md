# WedLedger 1.0.0 — Release Notes (`design-v2.0.0`)

**Visual Design:** *Royal Ivory & Midnight Celebration* (Light: `#FBF7F0` Silk Ivory / `#561930` Royal Burgundy / `#174D43` Royal Emerald; Dark: `#17111B` Midnight Plum / `#E4C28C` Champagne Gold).  
**Typography:** `Playfair Display` + `Noto Serif Devanagari` (headings), `Plus Jakarta Sans` + `Noto Sans Devanagari` (UI), `Spline Sans Mono` (`tabular-nums` currency).

## Highlights

- **456 screens synchronized** with the latest Stitch V2 export across English and Hindi, Light and Dark modes (`447` Offline screens + `9` Firebase cloud/auth/collaboration screens `A01–A04`, `SY01–SY03`, `CO01–CO02`).
- **Offline-first privacy preserved:** The Offline edition (`com.wedledger.app`, `offlineRelease`) declares zero network permissions, keeps all data encrypted via SQLCipher + Android Keystore, and includes on-device English & Hindi OCR.
- **Optional Firebase Spark & Google Drive edition:** Scoped family collaboration, optimistic revision checks, private Mahr isolation, conflict resolution, and encrypted Drive `appDataFolder` backups (requires owner-supplied Firebase project configuration).
- **Stabilization fixes:**
  - Restored `testTag = "screen-001"` / `testTagsAsResourceId = true` on `Splash()` in `Start.kt`.
  - Fixed the intermittent onboarding navigation debounce race in `Navigation.kt` by guarding duplicate taps per back-stack entry and destination instead of globally (`20/20` consecutive `FirstStartTest` passes on API 36).
  - Verified `ButtonsD` passes with proper Robolectric `WorkManager` initialization (`WedLedgerApp` already uses production `Configuration.Provider`).

## Upgrade & Signing

- Before updating, create an encrypted backup (`More > Settings > Encrypted backup`) and store its password separately.
- Release APK and AAB artifacts are unsigned pending the owner's signing key (`SIGNING_GUIDE.md` / `docs/INSTALL.md`).
