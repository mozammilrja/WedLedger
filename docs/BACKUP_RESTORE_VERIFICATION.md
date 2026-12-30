# Backup and restore

## Android 12, 30 December 2026

The first run on Android 12 showed that **every backup failed there** (`ZipException: invalid block type` while reading it back). The app noticed, reported the failure and kept no damaged file as a good one. After the fix (DEVICE_COMPATIBILITY_REPORT.md) the whole cycle passed: save, erase the app, refuse a wrong password, restore, compare every sum and paper, undo, file picker. A backup of 10,000 bills took 6.4 s to make and check, and 4.4 s to restore up to the question.

## Android 16

The isolated verification build saved a 1,511,557-byte encrypted backup. The fixture included three expenses, two payments, three documents and a stock movement. The harness cleared the verification package before importing the archive into an empty installation.

The rejection and Android file-picker tests passed. Restore acceptance reached the checkpoint after staging and checking that the existing books were unchanged. On restart, the test compared the saved database summary, money and stock totals and document hashes, checked the ₹979,500 dashboard and verified that undo was available. The next launch confirmed that undo returned the previous books.

Android reports process termination during database replacement. The harness now requires explicit checkpoints written immediately before replacement and undo. It also checks the results in the next process. A process exit alone cannot pass those checks.

Run `scripts/restore_check.sh` on the project emulator only. It clears the verification package. See [recovery instructions](BACKUP_AND_RECOVERY.md) for user data.
