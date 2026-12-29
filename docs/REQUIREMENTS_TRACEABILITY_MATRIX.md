# Requirements and evidence

| Area | Implementation | Verification evidence |
| --- | --- | --- |
| Navigation, localization, themes | core/ui, core/localization, feature modules | [Screen matrix](SCREEN_IMPLEMENTATION_MATRIX.json), [visual checks](VISUAL_VERIFICATION.md) |
| Expenses, payments, transfers, jewellery, settlements | core/finance and core/data | [Financial tests](FINANCIAL_VERIFICATION.md) |
| Purchases, catering and stores | core/inventory and feature modules | [Inventory tests](INVENTORY_VERIFICATION.md) |
| Camera, document reading and review | core/camera, core/scan and core/reading | [OCR measurements](OCR_BENCHMARK.md) |
| Local privacy and recovery | core/security, core/backup | [Security review](SECURITY_AUDIT.md), [restore evidence](BACKUP_RESTORE_VERIFICATION.md) |
| Accounts and family boards | Firebase flavor | CloudTest against local auth and Firestore emulators |
| Packaging | Offline flavor and scripts/release.sh | [Release checklist](RELEASE_CHECKLIST.md) |

The screen matrix links individual routes to Kotlin files, source designs and test references. Execution results and exceptions are in the [test report](TEST_REPORT.md).
