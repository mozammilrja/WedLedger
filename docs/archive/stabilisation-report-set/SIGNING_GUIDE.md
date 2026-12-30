# WedLedger V2 — Owner Signing Guide

**Status:** Unsigned release artifacts ready (`release-keystore.properties` and keystore files are **not** present in this environment; no replacement key was generated).

> **Important:** Never commit `.jks`, `.keystore`, `.p12`, or `release-keystore.properties` to git, and never share passwords in chat. Preserve your existing signing identity for all future upgrades.

## 1. Required Signing Information

| Field | Environment Variable | Property Key (`release-keystore.properties`) |
|---|---|---|
| Keystore path | `WL_KEYSTORE_FILE` | `storeFile` |
| Keystore password | `WL_KEYSTORE_PASSWORD` | `storePassword` |
| Key alias | `WL_KEY_ALIAS` | `keyAlias` |
| Key password | `WL_KEY_PASSWORD` | `keyPassword` |

If this is the very first production release (no existing key), generate one **once** in a secure offline location and back it up safely:

```bash
keytool -genkeypair -v \
  -keystore /secure/path/wedledger-release.jks \
  -alias wedledger \
  -keyalg RSA -keysize 4096 -validity 10000
```

## 2. Automated Signed Build

Create an untracked `release-keystore.properties` in the repository root (git-ignored), or export the 4 `WL_*` environment variables, then run:

```bash
ANDROID_HOME="$HOME/Android/sdk" scripts/release.sh
```

For the Firebase edition:

```bash
scripts/gw :app:assembleFirebaseRelease :app:bundleFirebaseRelease
```

## 3. Manual APK & AAB Signing Commands

### Offline APK & AAB
```bash
TOOLS="$(ls -d "$ANDROID_HOME"/build-tools/* | sort -V | tail -1)"

"$TOOLS/apksigner" sign \
  --ks /secure/path/wedledger-release.jks \
  --ks-key-alias wedledger \
  --out release/WedLedger-1.0.0-offline-release-signed.apk \
  release/WedLedger-1.0.0-release-unsigned.apk

jarsigner -verbose -sigalg SHA256withRSA -digestalg SHA-256 \
  -keystore /secure/path/wedledger-release.jks \
  -signedjar release/WedLedger-1.0.0-offline-release-signed.aab \
  release/WedLedger-1.0.0-release-unsigned.aab \
  wedledger
```

### Firebase APK & AAB
```bash
"$TOOLS/apksigner" sign \
  --ks /secure/path/wedledger-release.jks \
  --ks-key-alias wedledger \
  --out release/WedLedger-1.0.0-firebase-release-signed.apk \
  app/build/outputs/apk/firebase/release/app-firebase-release-unsigned.apk

jarsigner -verbose -sigalg SHA256withRSA -digestalg SHA-256 \
  -keystore /secure/path/wedledger-release.jks \
  -signedjar release/WedLedger-1.0.0-firebase-release-signed.aab \
  app/build/outputs/bundle/firebaseRelease/app-firebase-release.aab \
  wedledger
```

## 4. Signature Verification Commands

```bash
"$TOOLS/apksigner" verify --verbose --print-certs release/WedLedger-1.0.0-offline-release-signed.apk
"$TOOLS/apksigner" verify --verbose --print-certs release/WedLedger-1.0.0-firebase-release-signed.apk
jarsigner -verify -verbose -certs release/WedLedger-1.0.0-offline-release-signed.aab
jarsigner -verify -verbose -certs release/WedLedger-1.0.0-firebase-release-signed.aab
```

## 5. Upgrade & Google Play App Signing Requirements

- **Application ID:** `com.wedledger.app` (`versionCode = 1`, `versionName = "1.0.0"`, `minSdk = 31`, `targetSdk = 37`).
- **Direct APK Upgrades:** Every future update must be signed with the exact same keystore certificate and strictly higher `versionCode` to preserve encrypted Room + SQLCipher user records.
- **Google Play App Signing:** Upload the signed `.aab`. Enroll in Play App Signing (your keystore acts as the upload key; Play re-signs APKs distributed to devices). Record the SHA-1 and SHA-256 fingerprints from Play Console if enabling Firebase Google Sign-In / App Check.
- **16 KB Page Alignment:** Verify signed APKs stay aligned (`"$TOOLS/zipalign" -c -P 16 4 <signed.apk>`).
