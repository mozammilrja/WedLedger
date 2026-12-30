# Manual test on a Nothing Phone (2a)

**Status: not run.** Nobody has touched or connected the phone. You install and test it yourself, or say explicitly that it may be done for you.

What to install: `tools/WedLedger-1.0.0-offline-TRY-OUT-debug.apk` from the release folder. It is a separate app (`com.wedledger.app.debug`), signed with a test key. It has no internet permission. It is not shrunk, so it is larger and somewhat slower than the real release: judge speed with that in mind.

**Use invented names and amounts only.** Its data cannot move into the real app except through a backup file, and deleting the app deletes its data.

Before you start, note: Nothing OS version, Android version, free storage, battery level, date.

## Install

1. Copy the APK to the phone (USB file transfer or a memory stick) and compare its SHA-256 with `SHA256SUMS.txt` if you can.
2. Open it in Files. Allow "Install unknown apps" for Files only, and switch that off again afterwards.
3. If Play Protect asks, the reason is that Google does not know the app. You can let it scan.

Write **ok**, or what you saw, and take a screenshot when something is wrong. The number in the page's name (for example S081) helps to find it.

## 1. First start and language

| # | Do this | It must happen | Result |
|---|---|---|---|
| 1.1 | Open the app | Start picture without a white flash, then the introduction | |
| 1.2 | Go through the introduction in English | No text cut off, buttons above the gesture bar | |
| 1.3 | Switch to हिन्दी on any page | Everything changes at once; no English left except names; letters are not cut at the top line | |
| 1.4 | Close and reopen | The language stays | |

## 2. Look

| # | Do this | It must happen | Result |
|---|---|---|---|
| 2.1 | Home, Events, Ledger, Scan, More in the light theme | Ivory pages, fine serif titles, calm spacing. Does it look valuable to you? | |
| 2.2 | The same in the dark theme (More › Settings) | Dark blue, gold accents, everything readable; pictures not glaring | |
| 2.3 | Set the theme to follow the phone, then change the phone's theme | The app follows without restarting or losing a half-filled form | |
| 2.4 | Phone's font size and display size to the largest | Pages scroll, nothing overlaps, every button can be reached | |
| 2.5 | Outdoors in the sun, and in a dark room | Still readable | |
| 2.6 | Compare with `visual-gallery/index.html` | The same pages look the same | |

## 3. Wedding, budget, expenses

| # | Do this | It must happen | Result |
|---|---|---|---|
| 3.1 | Create a wedding for both families, date in three months, budget ₹20,00,000, 500 guests | Home shows ₹20,00,000 and the countdown | |
| 3.2 | Give Venue ₹5,00,000 and Clothing ₹2,00,000 in the budget | What is left is ₹13,00,000 | |
| 3.3 | Add "Hall", ₹4,00,000, paid ₹1,00,000 | Actual ₹4,00,000, paid ₹1,00,000, open ₹3,00,000 | |
| 3.4 | Add "Lehenga", ₹2,50,000, all paid | Clothing shows that it is ₹50,000 over | |
| 3.5 | Press "Save" twice quickly | The expense is there once | |
| 3.6 | Leave a half-filled form with a phone call or another app, come back | What you typed is still there | |
| 3.7 | Type with the phone's own keyboard, English and Hindi | Fields and "Save" stay in sight above the keyboard | |

## 4. Payments

| # | Do this | It must happen | Result |
|---|---|---|---|
| 4.1 | Pay ₹1,50,000 more for the hall by UPI with a reference | Open ₹1,50,000 | |
| 4.2 | Try to pay more than is open | The app warns; nothing wrong is stored | |
| 4.3 | Record a refund of ₹10,000 | Totals change by exactly ₹10,000 | |
| 4.4 | Make a PDF report and open it in another app | Same totals as in the app; ₹ and Hindi readable | |

## 5. Guests

| # | Do this | It must happen | Result |
|---|---|---|---|
| 5.1 | Add 5 households by hand, one with a Hindi name | Head count is right | |
| 5.2 | Mark two as coming, one as not coming | The numbers for the food follow | |
| 5.3 | Show an entry pass and scan it at Check-in, for example from a second screen | It is recognised; a second scan says "already here" | |
| 5.4 | Search for part of a name | Found immediately | |

## 6. Catering and groceries

| # | Do this | It must happen | Result |
|---|---|---|---|
| 6.1 | Hire a cook for ₹15,000 and add 10 helpers at ₹500 a day | Wages for one day: ₹5,000 | |
| 6.2 | Buy 50 kg rice at ₹60, take 30 kg out | Stock 20 kg, value ₹1,200 | |
| 6.3 | Note 2 kg as spoiled | Stock 18 kg | |
| 6.4 | Tick off a shopping list with one hand | Targets are large enough | |

## 7. Bills with the real camera

This is the most important part: so far the app has only read computer-drawn papers.

Prepare 10 papers without private details, or cover those: 3 printed bills, 2 thermal receipts, 1 faded one, 1 Hindi bill, 1 long bill, 1 UPI screenshot, 1 handwritten slip.

| # | Do this | It must happen | Result |
|---|---|---|---|
| 7.1 | Open the scanner | The question for the camera appears only now; the picture is steady | |
| 7.2 | Say no to the camera once | The app offers to choose a file and doesn't get stuck | |
| 7.3 | Photograph each paper on a table by daylight | The edges are found, or can be moved by hand | |
| 7.4 | One again at night with the torch | Readable, or the app says it is too dark or blurred | |
| 7.5 | One sideways and one at an angle | Turned and flattened | |
| 7.6 | For each: note the total, date and vendor it read, and the time in seconds | Compare with the paper; unsure values are marked for checking | |
| 7.7 | The handwritten slip | Handwriting is **not supported** reliably. The app must not present guesses as certain; typing must be possible | |
| 7.8 | Save two bills as expenses | Totals rise by exactly those amounts; the photo is attached | |
| 7.9 | Scan the same bill again | The app points out the double | |
| 7.10 | Scan › OCR engine (S309) › "Test it now" | English and Hindi "read right"; note the milliseconds per page | |

| Paper | Total right? | Date right? | Vendor right? | Seconds |
|---|---|---|---|---|
| 1 | | | | |
| 2 | | | | |
| 3 | | | | |
| 4 | | | | |
| 5 | | | | |
| 6 | | | | |
| 7 | | | | |
| 8 | | | | |
| 9 | | | | |
| 10 | | | | |

## 8. Without a network

| # | Do this | It must happen | Result |
|---|---|---|---|
| 8.1 | Flight mode, Wi-Fi off, restart the phone, open the app | Everything works, scanning too | |
| 8.2 | App info › Permissions / Mobile data | No data used at all | |

## 9. Lock, restart, notifications

| # | Do this | It must happen | Result |
|---|---|---|---|
| 9.1 | Set a PIN and the fingerprint | Both unlock; a wrong finger doesn't | |
| 9.2 | Look at the recent apps while locked | No amounts visible | |
| 9.3 | Swipe the app away, open it again | Everything is there | |
| 9.4 | Restart the phone, open the app | Everything is there | |
| 9.5 | Allow notifications and set a reminder in 5 minutes; lock the phone | It arrives. Note how late | |
| 9.6 | Set one for the next morning, with the app closed overnight | It arrives. If not: App info › Battery › "Unrestricted", then repeat | |
| 9.7 | Tap the reminder | The right page opens, after unlocking | |
| 9.8 | Restart the phone between setting and time | It still arrives | |

## 10. Backup and restore

| # | Do this | It must happen | Result |
|---|---|---|---|
| 10.1 | Write down budget, actual, paid, open, number of guests and papers | | |
| 10.2 | More › Settings › Back up now, with a password | "Saved" after it was read back | |
| 10.3 | Copy the `.wlbackup` file to the computer | | |
| 10.4 | Restore with a wrong password | Refused, nothing changed | |
| 10.5 | Uninstall, install again, restore the file | All figures from 10.1 are the same; a paper opens | |
| 10.6 | "How it was before the last restore" | Brings back the empty state; then restore again | |

## 11. Speed and battery

| # | Do this | Guide value | Result |
|---|---|---|---|
| 11.1 | Start after swiping the app away, five times | Under 2 s | |
| 11.2 | Scroll the longest list fast | No visible stutter | |
| 11.3 | Read 10 bills in a row | Under 3 s each; the phone gets warm at most | |
| 11.4 | Use the app for 30 minutes, then Settings › Battery › WedLedger | Note the percentage | |
| 11.5 | Leave the phone alone overnight | WedLedger near 0 % | |

## When you are done

- Uninstall the debug app, delete the test photos and the backup file.
- Send the list of lines that weren't "ok", with page number and screenshot (invented data only).
- Rows 3, 4, 7.8, 8, 9.3, 9.4 and 10 must all be ok before any release. The rest is your judgement.
