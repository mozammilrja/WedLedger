# Known limitations

What WedLedger 1.0.0 doesn't do, does differently from the design, or hasn't been proven yet.

## Not proven

- **No physical phone was used.** Everything was tested on Android 12 and Android 16 emulators and with automated tests on a computer. Speed, camera quality, fingerprint readers, battery use and the key stores of different makers can only be judged on real phones. The brief asked for no access to physical phones without separate permission.
- **The release isn't signed.** No signing key existed and none was made, because it decides about all future updates. SIGNING_GUIDE.md says how the owner signs.
- **Reading papers was measured on 119 synthetic documents.** They look like Indian bills, slips and lists, but they are drawn by a program, not photographed. The rules were tuned on 113 documents and evaluated on six fresh ones. OCR_BENCHMARK.md has the numbers, also for documents the rules had never seen. **They depend on the typeface:** 98.5 % of the fields were right in the one the rules were tuned on, 94.1 % and 83.8 % in two others, and up to two wrong values were marked as certain. Real bills will be read worse than the best figure.
- **Reading time on a phone is unknown.** On emulators a full bill took about 1.1 s with four or more processor cores and about 7 s with three.
- **Real handwriting is unmeasured** and will often be read wrongly. The app says so, marks what it isn't sure about, and lets everything be typed.
- **No lawyer, accountant or scholar has checked the texts.** Tax rates, the notice period of the Special Marriage Act and the lists of ceremonies are planning aids, and the app says so where they appear.

- **No live Firebase project and no Google account was used.** Sync, family board and account deletion ran against Firebase's emulators on one computer. Google sign-in, Drive backup, App Check and messages have never run against Google.
- **Android 13, 14, 15 and 17 weren't tested.**
- **The privacy policy and terms are drafts** with `[[…]]` for the owner to fill in, and no lawyer has read them.

## Not possible

- **Urdu and Arabic can't be read** by the recognition that works offline. The photo is kept, and the figures are typed by hand.
- **Speaking an expense** works only on phones whose maker ships Android's on-device speech recognition for English or Hindi. On other phones the page says so and offers typing. Nothing spoken is ever sent anywhere.
- **The offline edition has no sync.** A separate Firebase edition was tested against local emulators. Two families can exchange a backup or an export, but not work on the same books at the same time.
- **No automatic reading of bank or UPI accounts.** Statements can be imported as CSV or as a photo. A screenshot of a payment never counts as proof that the money arrived.
- **A forgotten backup password can't be recovered** by anybody.

## Different from the design, on purpose

- Times are shown as "7:30 PM" everywhere; some drawings used the 24-hour clock.
- Buttons that led from one drawing to the next ("Next: S02 …") lead to the place where the user can do something, or are gone.
- Screen 295 was drawn as Google Drive backup. In this offline edition it saves into a folder the user chooses. If that folder belongs to a cloud app, that app uploads the encrypted file.
- Screen 309 shows how long reading really took on this phone instead of a promised accuracy.
- Screen S02 measures the database on the spot instead of showing a fixed number.
- The interest example on the instalment calculator is worked out correctly; the figure in the drawing was wrong.
- The fourth way of planning, "Independent", was missing in the drawing of screen 017 and has been added.
- Several greys and greens of the dark theme were lightened so that every text reaches a contrast of 4.5 : 1.
- Every list, form and checklist starts empty. The figures in the drawings are examples and appear nowhere in the app.

## Small things

- Lists filled with "Start with the usual ones" are in the language that was on at that moment. They can be renamed; they don't change when the language is switched later.
- On a phone 360 dp wide a day in the calendar is 46 dp wide instead of 48, because seven have to fit.
- With letters set to twice their size a few long words still break.
- A PIN has four digits. Whoever wants more uses the fingerprint or the phone's own lock.
- Automatic posting of scans is off. When it is switched on, it only takes bills up to ₹10,000 whose sums prove themselves and whose vendor is known.
