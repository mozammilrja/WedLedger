# Inventory verification

All eight core inventory tests passed. They exercise purchase, receipt, kitchen consumption, supplier returns, store transfers, invoice cost allocation and randomized checks for negative stock and loss of value. Run `scripts/test.sh core:inventory` to repeat them.

The emulator restore fixture also contains a stock movement and an inventory balance. See [restore verification](BACKUP_RESTORE_VERIFICATION.md) for its separate status.
