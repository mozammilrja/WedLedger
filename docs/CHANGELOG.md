# Changes for 1.0.0

- Licence page: names the fonts that are really in the app, with their copyright lines. The Firebase edition lists its own 221 libraries, with the texts of RE2/J and Animal Sniffer, and has a parts list (SBOM) of its own.
- Signing: a separate upload key for Google Play is possible (`upload-keystore.properties`). The build refuses incomplete signing files and BuildLedger's key.
- Tests: the robot only taps what is in sight. That was the cause of a scenario that failed now and then; `TapWhileKeyboardTest` repeats the situation 20 times.
- Tests: the reading benchmark has a fixed typeface of its own and can print the papers in others; `OcrTiming` measures each step. `CORES=8` sets the emulator's processor cores.
- Fixed: on Android 12 every encrypted backup failed. The compression level now stays the same through the whole archive. Backups made earlier on newer Android versions can still be read.
- Fixed: with a hardware keyboard on Android 12 a form could be squeezed to nothing.
- Fixed: a double tap could open the next page's button. The test robot now measures its pauses correctly, which was the real cause of the earlier flaky onboarding test.
- Fixed: the Firebase edition repeated privacy promises that are true only offline (19 texts, English and Hindi).
- Fixed: a Firebase release with a real configuration could not be built. Google's Crashlytics build plugin is gone; nothing was uploaded through it.
- The accepted screen pictures for automatic comparison are those of design version 2.
- Icon and start screen in the colours of design version 2.
- The website has its privacy, terms, account deletion and Hindi pages.
- `scripts/release.sh` packs both editions; `scripts/firebase_values.py`, `scripts/release_try.sh`, `scripts/compat31.sh` and `scripts/gallery.py` are new.
- Added the offline wedding ledger, stock movements, planning, report exports and encrypted recovery.
- Added English and Hindi layouts in both themes.
- Improved bill column recognition, wrapped product lines, Indian number formats and confidence handling for dates and payment addresses.
- Added local Firebase integration coverage for account creation, synchronization, restoring a project, family permissions and account deletion.
- Made verification scripts propagate failed builds and check the output of the selected test tasks.
