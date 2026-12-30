# WedLedger

Native Kotlin and Jetpack Compose wedding planner for Android 12 and later. The offline edition keeps the ledger, inventory, scans and backups on the device. A separate Firebase flavor contains optional accounts, sync and family boards.

## Screenshots

<table>
<tr><td align="center"><img src="docs/screenshots/img/021_en_light.webp" width="200" alt="Home"><br>Home</td><td align="center"><img src="docs/screenshots/img/341_en_dark.webp" width="200" alt="Traditions"><br>Traditions</td><td align="center"><img src="docs/screenshots/img/061_en_light.webp" width="200" alt="Budget"><br>Budget</td><td align="center"><img src="docs/screenshots/img/141_en_dark.webp" width="200" alt="Guests"><br>Guests</td></tr>
<tr><td align="center"><img src="docs/screenshots/img/186_en_light.webp" width="200" alt="Catering"><br>Catering</td><td align="center"><img src="docs/screenshots/img/G01_en_dark.webp" width="200" alt="Groceries"><br>Groceries</td><td align="center"><img src="docs/screenshots/img/301_hi_light.webp" width="200" alt="Bill scanning (Hindi)"><br>Bill scanning (Hindi)</td><td align="center"><img src="docs/screenshots/img/400_hi_dark.webp" width="200" alt="Settlement (Hindi)"><br>Settlement (Hindi)</td></tr>
</table>

**[See all 456 screens](docs/screenshots/README.md)**, each in English and Hindi, light and dark. Taken on an Android emulator with invented names and amounts.

## Build and check

Use JDK 21 and the Android SDK. Set JAVA_HOME and ANDROID_HOME for your installation. The Gradle wrapper is invoked through `scripts/gw`.

- Build the offline app with `scripts/gw :app:assembleOfflineDebug`.
- Run local tests with `scripts/test.sh` and lint with `scripts/gw :app:lintOfflineDebug`.
- Check route coverage with `python3 -I scripts/routes.py "$PWD"`.
- Run the local Firebase suite with `scripts/cloud_check.sh` after installing the dependencies in firebase-tests and the Android 36 emulator image. This uses the isolated verification package and the demo project.
- Build offline distribution files with `scripts/release.sh`. The script replaces the generated release directory. Keep signing material outside the repository.

See [installation](docs/INSTALL.md), [backup and recovery](docs/BACKUP_AND_RECOVERY.md), [current status](docs/DEVELOPMENT_STATUS.md), [verification](docs/TEST_REPORT.md) and [limitations](docs/KNOWN_LIMITATIONS.md).
