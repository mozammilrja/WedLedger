# Tests

**The results that count for the release are in FINAL_ACCEPTANCE_REPORT.md and DEVICE_COMPATIBILITY_REPORT.md (30 December 2026).** What follows is the earlier record.

# Verification on 29 December 2026

## Local checks

The first run lost its camera worker to a connection timeout during concurrent builds. The final `scripts/test.sh` run completed successfully using Gradle's up-to-date results where applicable. The reporter now reads only the requested task directories, excluding stale rendering results from other variants. It counted 209 tests, 209 passed, zero failed and zero skipped.

| Module | Passed |
| --- | ---: |
| Offline app | 13 |
| Backup | 13 |
| Camera | 2 |
| Data | 48 |
| Finance | 35 |
| Inventory | 8 |
| Model | 13 |
| Notifications | 14 |
| Reading | 40 |
| Reporting | 8 |
| Security | 9 |
| Guests | 4 |
| Stay | 2 |

Android lint for offlineDebug completed with zero errors and 267 warnings. Of these, 246 were unused resource reports. The release build completed and the [artifact checks](RELEASE_CHECKLIST.md) passed after correcting the scanner's handling of a reflection probe.

## Android 36 emulator

- All five tests in `scripts/cloud_check.sh` passed against the local demo services. They cover registration, reconciling changes, restoring a project, invitation and revocation, and deletion with local data retained. The family board test also passed separately. No live Firebase project was used.
- All three holdout rendering runs completed. These runs measure extraction and do not enforce a production accuracy threshold. See [OCR results](OCR_BENCHMARK.md). Separate synthetic character substitution tests yielded two incorrect high-confidence fields at 1% corruption and three at 3%.
- The offline smart-scan scenario passed. It reviewed a ₹122,080 invoice, created a vendor, posted one unpaid expense, checked the duplicate warning and opened grocery review. The restore harness also passed its save, refusal, post-restart comparison, undo and file-picker checks.
- See [backup and restore](BACKUP_RESTORE_VERIFICATION.md) and [screen checks](VISUAL_VERIFICATION.md) for their separate evidence.

No physical device, production credentials or release key were used. The local test total excludes instrumentation, archived emulator results and individual OCR fields.
