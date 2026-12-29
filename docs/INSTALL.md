# Installing WedLedger

WedLedger runs on phones with Android 12 or newer. It needs no account, no internet and about 200 MB of free space.

## The files

| File | What it is for |
|---|---|
| `WedLedger-1.0.0-release-unsigned.apk` | The finished app. Android only installs it after it has been signed, see below. |
| `WedLedger-1.0.0-release-unsigned.aab` | The same app for Google Play. It has to be signed too. |
| `WedLedger-1.0.0-debug.apk` | The same screens and functions, signed with Android's public test key. Good for trying it out on your own phone, not for passing on. It is installed as a separate app ("com.wedledger.app.debug"), so it never touches the data of the real one. |
| `SHA256SUMS` | Checksums of all files. |

`sha256sum -c SHA256SUMS` tells whether the files arrived unchanged.

## Trying it on a phone

1. Copy the debug APK to the phone and open it, or connect the phone and run `adb install WedLedger-1.0.0-debug.apk`.
2. Android asks whether this source may install apps. Allow it for this one time.
3. Open WedLedger. The app starts empty: nothing in it is made up.

## Signing the release

No signing key was made or used here, because the key decides who may publish updates for years and belongs to the owner alone.

1. Make a key once and keep it and its passwords in a safe place. Without it no update can ever be installed over the app:
   `keytool -genkeypair -v -keystore wedledger.jks -alias wedledger -keyalg RSA -keysize 4096 -validity 10000`
2. Write a file `release-keystore.properties` in the project folder. Git ignores it:
   ```
   storeFile=/path/to/wedledger.jks
   storePassword=…
   keyAlias=wedledger
   keyPassword=…
   ```
3. `scripts/release.sh` then builds signed files. Or sign the finished APK by hand:
   `apksigner sign --ks wedledger.jks --out WedLedger-1.0.0.apk WedLedger-1.0.0-release-unsigned.apk`
4. `apksigner verify --print-certs WedLedger-1.0.0.apk` shows whose key was used.

For Google Play upload the AAB. Play signs what phones receive with its own key; yours only proves that the upload is from you.

## Updating and removing

An update with the same key keeps all data. Uninstalling deletes everything, because the data exists only on the phone. Make a backup first (More › Settings › Encrypted backup).
