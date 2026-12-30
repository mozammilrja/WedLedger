# What only you can do

Nothing here has been done for you. The offline edition needs steps 1, 2, 3 and 6.

## 1. Look at it and test it on your phone

- [ ] Go through the 16 sections of `visual-gallery/index.html`, in both languages and both themes.
- [ ] Install `tools/WedLedger-1.0.0-offline-TRY-OUT-debug.apk` on your Nothing Phone (2a) and work through [PHYSICAL_DEVICE_CHECKLIST.md](PHYSICAL_DEVICE_CHECKLIST.md). Most important: part 7, bills with the real camera.
- [ ] Say "accepted", or list what bothers you by screen number.

If I am to install or run anything on your phone, say so explicitly.

## 2. Decide the licence and confirm the rights

[LICENCE_AUDIT.md](LICENCE_AUDIT.md)

- [ ] Confirm that no employer or other person holds rights in WedLedger or BuildLedger. The commits carry a company email address.
- [ ] Choose: **A** closed, **B** GPL-3.0-or-later with permission for Google's libraries, or **C** Apache-2.0.
- [ ] Read the terms linked inside Google Stitch and keep a copy.

## 3. Decide the signing

[SIGNING_GUIDE.md](SIGNING_GUIDE.md)

- [ ] Choose: **A** Google makes the app key, **B** you make it and give Play a copy (proposal), or **C** no Play.
- [ ] Make the key or keys yourself, or allow me explicitly to do it.
- [ ] Keep two encrypted copies in two places and test one.

## 4. Firebase (only for the Firebase edition)

- [ ] Set up the test project on the free Spark plan, without a billing account ([FIREBASE_SETUP.md](FIREBASE_SETUP.md)), then Drive ([GOOGLE_DRIVE_SETUP.md](GOOGLE_DRIVE_SETUP.md)).
- [ ] Put in the configuration and build again. **The Firebase files in this folder have no project in them: their cloud is off.**

## 5. Live check of the cloud

- [ ] Go through all 20 lines of [LIVE_CLOUD_VERIFICATION.md](LIVE_CLOUD_VERIFICATION.md) with test accounts. Only then set up the real project.

## 6. Legal texts and release

- [ ] Fill in [OWNER_INFORMATION.md](OWNER_INFORMATION.md): five details, the promises you confirm, and three open questions. Have the texts checked by a lawyer.
- [ ] Decide which edition goes to Google Play. Both share one package name, so Play can carry only one.
- [ ] Fill in Play's forms ([PLAY_DATA_SAFETY.md](PLAY_DATA_SAFETY.md)); register for Android developer verification.
- [ ] Start with Play's internal test track, then approve the release.
