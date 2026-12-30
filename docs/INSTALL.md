# Installing WedLedger

WedLedger runs on phones with Android 12 or newer. It needs no account, no internet and about 200 MB of free space.

## The files

RELEASE_NOTES.md lists them. The APK and AAB files are unsigned, and Android refuses to install an unsigned APK. `sha256sum -c SHA256SUMS.txt` tells whether the files arrived unchanged.

## Trying it on a phone

1. Copy `tools/WedLedger-1.0.0-offline-TRY-OUT-debug.apk` to the phone and open it. It is installed as a separate app ("com.wedledger.app.debug") and never touches the data of the real one.
2. Android asks whether this source may install apps. Allow it for this one time.
3. Open WedLedger. The app starts empty: nothing in it is made up.

## Signing the release

See SIGNING_GUIDE.md.

## Updating and removing

An update with the same key keeps all data. Uninstalling deletes everything, because the data exists only on the phone. Make a backup first (More › Settings › Encrypted backup).
