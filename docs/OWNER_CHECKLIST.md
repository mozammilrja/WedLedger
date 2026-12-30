# What only you can do

Five steps, in this order. Nothing here has been done for you.

## 1. Look at it

- [ ] Open `visual-gallery/index.html` and go through the 16 sections, in both languages and both themes.
- [ ] Install `tools/WedLedger-1.0.0-offline-TRY-OUT-debug.apk` on a phone of your own and use it for a day with invented figures. Try the camera, the fingerprint and a reminder: no physical phone has been tested so far.
- [ ] Save an encrypted backup there and restore it once.
- [ ] Say "accepted", or list what bothers you by screen number.

## 2. Signing key

- [ ] Decide: one key for APKs you hand out *and* Play, or let Google make Play's key ([SIGNING_GUIDE.md](SIGNING_GUIDE.md), section 5). This can't be changed freely later.
- [ ] Make the key, keep two encrypted copies in two places, test one of them.
- [ ] Decide the app's licence. Parts of the code were adapted from your BuildLedger project (GPLv3 with an exception), and WedLedger has no licence file yet.

## 3. Firebase (only for the Firebase edition)

- [ ] Make the test project on the Spark plan, without a billing account ([FIREBASE_SETUP.md](FIREBASE_SETUP.md)).
- [ ] Set up Drive access ([GOOGLE_DRIVE_SETUP.md](GOOGLE_DRIVE_SETUP.md)).
- [ ] Put in the configuration with `scripts/firebase_values.py` and build again with `scripts/release.sh`. **The Firebase files in this folder have no project in them, so their cloud functions are off.**

## 4. Live check of the cloud

- [ ] Go through all 20 lines of [LIVE_CLOUD_VERIFICATION.md](LIVE_CLOUD_VERIFICATION.md) with test accounts.
- [ ] Only then set up the real project.

## 5. Release

- [ ] Replace every `[[…]]` in `hosting/public/*.html` (name, address, email, date, applicable law), have the texts checked, and publish the pages.
- [ ] Decide which edition goes to Google Play. Both share one package name, so Play can carry only one.
- [ ] Fill in Play's forms ([PLAY_DATA_SAFETY.md](PLAY_DATA_SAFETY.md)); register for Android developer verification.
- [ ] Start with Play's internal test track.
- [ ] Approve the release.

The offline edition needs only steps 1, 2 and 5.
