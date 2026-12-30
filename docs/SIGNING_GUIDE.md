# Signing WedLedger for the first time (owner)

**No WedLedger key exists.** On 30 December 2026 the project folder, the build's environment and the home folder were searched by file name: no `release-keystore.properties`, no WedLedger keystore, no `WL_…` variables. None was made, because the key decides for years who may publish updates. BuildLedger's key must not be used: if one key leaks, both apps are lost.

So every APK and AAB in the release folder is **unsigned**. Android refuses to install an unsigned APK and Play refuses an unsigned AAB.

## Decide first: three ways to sign

**Words.** The *app signing key* signs what people install; Android accepts an update only with the same certificate. The *upload key* only proves to Google Play that a file comes from you; nobody who installs the app ever sees it.

| | A. Google makes the app key | B. You make it and give Play a copy (**proposal**) | C. APKs only, no Play |
|---|---|---|---|
| Who holds the app key | Google only. You can never get a copy | You and Google | You only |
| Keys you make | upload key | app key and upload key | app key |
| APKs you hand out yourself | have another certificate than Play's | the same certificate everywhere | your certificate |
| Moving between your APK and Play without losing data | not possible, except through a backup file | possible, if the version code is not lower | – |
| Upload key lost or stolen | Google resets it | Google resets it | – |
| App key lost | can't happen to you | Play goes on, your own APKs can't be updated | no update ever again |
| App key stolen | very unlikely | somebody could sign false APKs; keep it offline | the same |
| AAB, and new apps on Play | yes | yes | Play takes neither from new apps without Play App Signing |

Why B: you want to hand out APKs *and* perhaps use Play, and with B neither blocks the other. If you will only ever use Play, A is simpler and safer.

**It can't be freely changed later.** On Play the choice has to be made before the first release to open testing or production. An "upgrade" of the key on Play works only for Android 13 and later; older phones keep the old key. Outside Play, `apksigner rotate` can pass on to a new key, but only while you still have the old one.

Don't choose Play's option "Use the same key as another app in this account": that would tie WedLedger to BuildLedger.

**Tell me: A, B or C.** Until then no key is made. If I am to make it, say so explicitly; the passwords are then entered in a private field, never in the chat.

## 1. Make the keys once

On your own computer, not in the project folder. `keytool` comes with the JDK and asks for the passwords, so they don't end up in the shell's history.

```bash
umask 077; mkdir -p ~/wedledger-signing
# B and C: the app's own key
keytool -genkeypair -v -storetype PKCS12 -keystore ~/wedledger-signing/wedledger-app.jks \
  -alias wedledger-app -keyalg RSA -keysize 4096 -validity 10950
# A and B: the key for uploads to Play
keytool -genkeypair -v -storetype PKCS12 -keystore ~/wedledger-signing/wedledger-upload.jks \
  -alias wedledger-upload -keyalg RSA -keysize 4096 -validity 10950
```

- A different random password of 20 characters or more for each, from a password manager. With PKCS12 the key and the store share one password.
- 10,950 days are 30 years. Google asks for at least 25.
- The name you enter can be read by everyone in the signed app.

## 2. Keep it safe

1. Two encrypted copies on two separate media, one of them in another place.
2. The password in the password manager, not beside the copies.
3. Open a copy to test it: `keytool -list -v -keystore <copy> -alias wedledger-app`. Note the SHA-256 fingerprint.
4. Never in git, chat, email or an unencrypted cloud folder.

**If it is lost:** installs from outside Play can never be updated again; people would have to back up, uninstall and start anew. With Play App Signing, Google can replace a lost *upload* key.

## 3. Sign

### Easiest: let the build do it

Copy `signing.properties.example` in the project folder. Git ignores both copies.

| File | Key | Signs |
|---|---|---|
| `release-keystore.properties` | app key (B, C) | the APKs; the AABs too when the second file is missing |
| `upload-keystore.properties` | upload key (A, B) | the AABs for Play |

```bash
cp signing.properties.example release-keystore.properties; cp signing.properties.example upload-keystore.properties
chmod 600 *-keystore.properties      # then fill in both
scripts/release.sh
```

It builds, checks and signs both editions; the file names then lose "UNSIGNED". Delete the properties files afterwards. The build refuses half-filled files and any key whose file or alias is called BuildLedger. With A only the second file exists: the APKs then stay unsigned, and you get installable ones from Play.

### By hand

```bash
T=$(ls -d "$ANDROID_HOME"/build-tools/* | sort -V | tail -1); S=~/wedledger-signing
for e in offline firebase; do
  "$T/apksigner" sign --ks $S/wedledger-app.jks --ks-key-alias wedledger-app --out WedLedger-1.0.0-$e.apk WedLedger-1.0.0-$e-release-UNSIGNED.apk
  jarsigner -sigalg SHA256withRSA -digestalg SHA-256 -keystore $S/wedledger-upload.jks -signedjar WedLedger-1.0.0-$e.aab WedLedger-1.0.0-$e-release-UNSIGNED.aab wedledger-upload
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

New apps on Play must use it: Google signs what people install, you sign the upload. When you create the first release, in the section **App signing**:

- **A:** change nothing. The key that signed your first upload becomes the upload key.
- **B:** **Change app signing key**, then one of the "Export and upload" options, with `wedledger-app.jks`. Do this *before* the first release to open testing or production.

Source: <https://developer.android.com/studio/publish/app-signing>, read on 30 December 2026.

Add every certificate shown on the Play app signing page to Firebase, otherwise Google sign-in fails for people who installed from Play.

## 6. Updates later

An update installs over the app and keeps its data only when

- the package is still `com.wedledger.app`,
- the certificate is the same,
- the version code is higher. Now it is **1** (version 1.0.0). Change `versionCode` and `versionName` in `app/build.gradle.kts`.

On Play both editions can't be offered at the same time under one package name. Decide which one goes there. The other can be handed out as an APK, or needs its own package name before its first release.

## 7. Android developer verification

Since 30 September 2026 Google requires verified developers in Brazil, Indonesia, Singapore and Thailand for installs from participating stores; it says it will extend this worldwide in 2027. That also concerns apps handed out outside Play. Register in the Play Console or the Android Developer Console with the package name and certificate. A free account for limited distribution allows up to 50 devices. See <https://developer.android.com/developer-verification>.
