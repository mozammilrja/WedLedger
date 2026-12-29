# WedLedger 1.0.0 status

The offline release candidate targets Android API 37 and supports API 31 and later. Distribution remains unsigned. The separate Firebase verification build is for local integration testing.

This update changes bill parsing, payment recognition, family-board loading and the verification scripts. It includes no database migration or dependency upgrade. The app uses Kotlin, Jetpack Compose, an encrypted local database and bundled OCR models.

The [test report](TEST_REPORT.md) records 209 passing local tests, five passing cloud emulator tests and the OCR measurement runs. The [screen matrix](SCREEN_IMPLEMENTATION_MATRIX.csv) covers 447 reachable routes. [Visual verification](VISUAL_VERIFICATION.md) explains the difference between the saved emulator images and the later Compose review.

The [release checklist](RELEASE_CHECKLIST.md) and [remaining work](IMPLEMENTATION_ROADMAP.md) cover physical-device validation, screen review and signing. No production deployment was performed.
