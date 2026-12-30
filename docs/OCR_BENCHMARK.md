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

## The typeface matters: a correction

Up to now this page left out something important. The test papers were printed in the app's own typeface of design 1, Instrument Sans, and the reading rules were tuned on that. On 30 December 2026 the same clean papers were read again on Android 16 in other typefaces:

| Typeface of the papers | 65 documents: fields | Lines | Wrong but marked certain |
|---|---:|---:|---:|
| Instrument Sans (as in the table above) | 201/204 (98.5 %) | 106/107 | 0 |
| Roboto, a common plain typeface | 192/204 (94.1 %) | 105/107 | **1** |
| Plus Jakarta Sans, where "1" is easily lost | 171/204 (83.8 %) | 97/107 | **2** |

The 48 additional documents in Plus Jakarta Sans: 181/203 fields (89.2 %), 182/210 lines, 1 wrong but marked certain.

Three consequences:

- **Expect real bills to be read worse than the first table says.** Its numbers are the best case.
- **"Marked as certain" is not a guarantee.** A date read as 1 instead of 11 December was marked certain. Every amount and date has to be compared with the paper before saving; the app asks for that.
- The app itself didn't get worse: with the old typeface the numbers are exactly the same as before.

The benchmark now has a fixed typeface of its own; `-e print roboto` and `-e print jakarta` choose the others.

**Handwriting is not supported.** It was never measured, and no claim is made.

## Reproduction

Run `scripts/test.sh core:reading` to replay the recorded words and enforce regression thresholds. To exercise recognition, start the project emulator with `scripts/phone.sh start 36` and run `ARGS="-e set holdout" scripts/on_phone.sh core:scan com.wedledger.core.scan.OcrBenchmark` with a freshly built test APK. Use `-e set unseen` for the 48-document group or omit ARGS for the original 65. The app writes tab-separated records under files/ocr in the scan test package. Columns give document ID, preparation milliseconds, recognition milliseconds, edge status and serialized recognition output.

Times are in [PERFORMANCE_REPORT.md](PERFORMANCE_REPORT.md).

## Review examples

The recognition engine returned 28,750 for a synthetic ₹8,750 payment. The parser flagged the amount for review. A Hindi invoice number was missed, and the catering bill had a wrapped line with a misread label or amount. The thermal shopping list lost one quantity. These errors are included in the results above.

