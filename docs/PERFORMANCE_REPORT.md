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

## Reading a bill (OCR)

Measured on 30 December 2026 with `OcrTiming`, step by step as the app does it. Photo of 3000 × 4000 pixels, on Android 12.

| Step | Time |
|---|---:|
| Open the photo and make it smaller | 46 to 78 ms |
| Judge light and sharpness, find the edges | 20 to 43 ms |
| Flatten, clean, enlarge | 30 to 110 ms |
| English and Hindi recognition by ML Kit | see below |

Everything the app does itself takes **about 0.2 s**; the rest is ML Kit.

| Processor cores given to the emulator | Full bill | Short slip | First page after starting the app |
|---|---:|---:|---:|
| 3 (the setting so far) | **6.9 to 7.4 s** | 4.9 to 5.5 s | 8.4 to 8.8 s |
| 4 | **1.1 s** | 0.3 to 0.5 s | 3.3 s |
| 6 | 1.1 s | 0.3 to 0.5 s | 2.9 s |
| 8, as many as the Nothing Phone (2a) has | 1.1 s | 0.3 to 0.5 s | 2.9 to 3.0 s |

On Android 16 with 8 cores the 119 clean pages took 1.3 s (middle); 18 of them more than 3 s, the slowest 6.3 s. The first page took 7.0 s.

**What this means.** The miss of the three-second target came mostly from the emulator having three cores. ML Kit's engine slows down out of proportion with fewer than four. The app's code is unchanged, so there is no "before and after" of the app: only of the measuring setup. Whether a phone stays under 3 s must be measured on the phone: Scan › OCR engine (S309) shows it. Emulated cores are not phone cores.

### Tried and not taken over

| Idea | Result |
|---|---|
| Both recognisers at the same time | 2 to 6 % faster, same words. Not worth more load on the phone |
| Smaller pictures | From 1700 to 800 pixels wide: 0 to 11 % faster. A blank page takes nearly as long as a full one |
| Leave out Hindi when the English recogniser is sure of itself | Would save about 60 % on English papers. But it can't tell reliably: in 357 readings every useful threshold also lost Hindi words, up to 63 changed readings. Rejected, because it costs accuracy |
| Load the recognisers when the camera page opens | No gain with a blank page; the first page stayed at 2.8 s |

The recognisers are kept once loaded; that was so before.

## Verification APK startup

Three Android 36 emulator launches after force-stop had a median of 1,870 ms and a maximum of 1,891 ms. Three returns from Home had a median of 67 ms and a maximum of 68 ms. These are Android Activity Manager TotalTime measurements of the verification build. They exclude time until every background task completes.
