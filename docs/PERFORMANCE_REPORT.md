# Performance evidence

30 December 2026, final code, 10,000 bills and payments. Emulators on a computer, not phones.

| | Android 12 | Android 16 |
|---|---:|---:|
| Opening the home page | 183 ms | 200 ms |
| Totals of the first page | 88 ms | 45 ms |
| Saving one more bill | 979 ms | 943 ms |
| Backup, with reading it back | 6.4 s | 6.1 s |
| Restore up to the question | 4.4 s | 4.0 s |
| Memory in use | 172 MB | 185 MB |
| Cold start, shrunk release | 1.3 to 2.0 s | about 1.0 to 1.1 s; the first start after installing took 4.1 s |

The rest of this page is the earlier record.

These are earlier emulator measurements from verification/reports/measured.txt. They have not been reproduced on physical hardware or the current minified build.

| Operation | Recorded time |
| --- | ---: |
| Home screen navigation, median | 200 ms |
| Select one bill among 10,000, median | 0.4 ms |
| Read all 10,000 bills, median | 155.4 ms |
| Dashboard totals for 10,000 bills, median | 44.4 ms |
| Backup with readback, 10.2 MB | 6.53 s |
| Restore validation | 4.22 s |

Memory in use was 175.9 MB, including 34.1 MB Java heap. Home navigation excludes process startup. Cold start and camera capture latency remain unverified for this release.

## Current OCR timing

An isolated repeat after warmup on the Android 36 emulator took 4,391, 3,923, 4,803, 4,361, 4,079 and 3,904 ms for recognition of the six clean pages. Median recognition time was 4.22 seconds, excluding 0–35 ms of preparation. This exceeds the three-second target even without a concurrent build. These timings include both Latin and Devanagari recognizers. They do not predict latency on a particular physical phone.

## Verification APK startup

Three Android 36 emulator launches after force-stop had a median of 1,870 ms and a maximum of 1,891 ms. Three returns from Home had a median of 67 ms and a maximum of 68 ms. These are Android Activity Manager TotalTime measurements of the verification build. They exclude time until every background task completes.
