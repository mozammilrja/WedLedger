# Offline document reading

ML Kit read synthetic documents rendered on the project's Android 36 emulator. The scan is a clean bitmap. The simulated photograph uses perspective, shadow, noise and JPEG compression. The thermal simulation uses faint type and noise. These tests do not cover physical cameras, handwriting or production documents.

| Corpus | Rendering | Fields correct | Line items correct | Incorrect fields marked certain |
| --- | --- | ---: | ---: | ---: |
| 65 development documents | Scan | 201/204 | 106/107 | 0 |
| | Photo | 199/204 | 105/107 | 0 |
| | Thermal | 197/204 | 104/107 | 0 |
| 48 additional development documents | Scan | 202/203 | 198/210 | 0 |
| | Photo | 199/203 | 199/210 | 0 |
| | Thermal | 189/203 | 187/210 | 0 |
| 6 fresh documents, first run | Scan | 18/20 | 8/9 | 0 |
| | Photo | 18/20 | 8/9 | 0 |
| | Thermal | 19/20 | 7/9 | 0 |

The first two groups use saved emulator recognition output and the current parser. On the 65-document group, English scans scored 154/156 and Hindi scans scored 41/42. On the 48-document group, the first run before tuning had 161/203 correct fields on both scans and photos and 150/203 on thermal images. Both groups have since informed the parsing rules.

The six fresh examples cover produce, a Hindi grocery bill, catering, a UPI payment, a shopping list and a gift envelope. They were written by the developer after the parser changes. Classification matched all six in every rendering. Twenty fields are too few to validate language-specific targets or estimate real-world reliability. Review all financial values before posting.

## Reproduction

Run `scripts/test.sh core:reading` to replay the recorded words and enforce regression thresholds. To exercise recognition, start the project emulator with `scripts/phone.sh start 36` and run `ARGS="-e set holdout" scripts/on_phone.sh core:scan com.wedledger.core.scan.OcrBenchmark` with a freshly built test APK. Use `-e set unseen` for the 48-document group or omit ARGS for the original 65. The app writes tab-separated records under files/ocr in the scan test package. Columns give document ID, preparation milliseconds, recognition milliseconds, edge status and serialized recognition output.

The six new clean scans took 7.23–13.20 seconds each for recognition alone during concurrent release compilation and emulator tests. This run exceeded the three-second target. Measure again on representative hardware without build contention.

## Review examples

The recognition engine returned 28,750 for a synthetic ₹8,750 payment. The parser flagged the amount for review. A Hindi invoice number was missed, and the catering bill had a wrapped line with a misread label or amount. The thermal shopping list lost one quantity. These errors are included in the results above.

An isolated rerun of the clean pages gave a 4.22-second median for recognition. See [timing details](PERFORMANCE_REPORT.md).
