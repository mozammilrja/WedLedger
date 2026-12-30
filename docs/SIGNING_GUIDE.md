# Signing WedLedger for the first time (owner)

**No WedLedger key exists.** On 30 December 2026 the project folder, the build's environment and the home folder were searched by file name: no `release-keystore.properties`, no WedLedger keystore, no `WL_…` variables. None was made, because the key decides for years who may publish updates. BuildLedger's key must not be used: if one key leaks, both apps are lost.

So every APK and AAB in the release folder is **unsigned**. Android refuses to install an unsigned APK and Play refuses an unsigned AAB.

## 1. Make the key once

On your own computer, not in the project folder. `keytool` comes with the JDK and asks for the passwords, so they don't end up in the shell's history.

```bash
umask 077; mkdir -p ~/wedledger-signing
keytool -genkeypair -v -storetype PKCS12 -keystore ~/wedledger-signing/wedledger-upload.jks \
  -alias wedledger -keyalg RSA -keysize 4096 -validity 10000
```

- Use a random password of 20 characters or more from a password manager. With PKCS12 the key and the store share one password.
- The name you enter can be read by everyone in the signed app.

## 2. Keep it safe

1. Two encrypted copies on two separate media, one of them in another place.
2. The password in the password manager, not beside the copies.
3. Open a copy to test it: `keytool -list -v -keystore <copy> -alias wedledger`. Note the SHA-256 fingerprint.
4. Never in git, chat, email or an unencrypted cloud folder.

**If it is lost:** installs from outside Play can never be updated again; people would have to back up, uninstall and start anew. With Play App Signing, Google can replace a lost *upload* key.

## 3. Sign

### Easiest: let the build do it

Write `release-keystore.properties` in the project folder. Git ignores it.

```
storeFile=/home/you/wedledger-signing/wedledger-upload.jks
storePassword=…
keyAlias=wedledger
keyPassword=…
```

Run `chmod 600 release-keystore.properties`, then `scripts/release.sh`. It builds, checks and signs both editions; the file names then lose "unsigned". Delete the properties file afterwards.

### By hand

```bash
T=$(ls -d "$ANDROID_HOME"/build-tools/* | sort -V | tail -1); K=~/wedledger-signing/wedledger-upload.jks
for e in offline firebase; do
  "$T/apksigner" sign --ks $K --ks-key-alias wedledger --out WedLedger-1.0.0-$e.apk WedLedger-1.0.0-$e-release-UNSIGNED.apk
  jarsigner -sigalg SHA256withRSA -digestalg SHA-256 -keystore $K -signedjar WedLedger-1.0.0-$e.aab WedLedger-1.0.0-$e-release-UNSIGNED.aab wedledger
done
```

`apksigner` is for APKs only, `jarsigner` for AABs only. The APKs are already aligned; don't run `zipalign` after signing. Configure Firebase first ([FIREBASE_SETUP.md](FIREBASE_SETUP.md)), otherwise you sign a build whose cloud is off.

## 4. Check the signature

```bash
"$T/apksigner" verify --verbose --print-certs WedLedger-1.0.0-offline.apk   # "Verifies", and your SHA-256
"$T/zipalign" -c -P 16 4 WedLedger-1.0.0-offline.apk && echo aligned
jarsigner -verify WedLedger-1.0.0-offline.aab                               # "jar verified."
sha256sum WedLedger-1.0.0-*.apk WedLedger-1.0.0-*.aab > SHA256SUMS-signed.txt
```

`jarsigner` warns that the certificate is self-signed. That is normal for Android.

## 5. Google Play App Signing

A new app on Play is signed by Google with a key Google keeps. Your key then only proves that uploads come from you. Settle one question **before the first public release**:

| Choice | Effect |
|---|---|
| Google makes the app key (default) | Safest against loss. But APKs you hand out yourself and installs from Play have different certificates and can't update each other. |
| You give Play a copy of your key (Play Console, "Change key", before open testing or production) | One certificate everywhere, so people can move between your APK and Play. You must guard the key. |

Add every certificate shown on the Play app signing page to Firebase, otherwise Google sign-in fails for people who installed from Play.

## 6. Updates later

An update installs over the app and keeps its data only when

- the package is still `com.wedledger.app`,
- the certificate is the same,
- the version code is higher. Now it is **1** (version 1.0.0). Change `versionCode` and `versionName` in `app/build.gradle.kts`.

On Play both editions can't be offered at the same time under one package name. Decide which one goes there. The other can be handed out as an APK, or needs its own package name before its first release.

## 7. Android developer verification

Since 30 September 2026 Google requires verified developers in Brazil, Indonesia, Singapore and Thailand for installs from participating stores; it says it will extend this worldwide in 2027. That also concerns apps handed out outside Play. Register in the Play Console or the Android Developer Console with the package name and certificate. A free account for limited distribution allows up to 50 devices. See <https://developer.android.com/developer-verification>.
