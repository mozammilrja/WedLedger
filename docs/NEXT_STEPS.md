# Where the work stopped

30 December 2026. The owner stopped the work to switch the computer off. Remaining, in this order:

1. Android 12, Firebase edition: `EveryScreenTest`, `TapWhileKeyboardTest`, `c_bothFamilies` ten times, and the six cloud tests.
2. Both complete suites, unfiltered: `scripts/gw :app:testOfflineVerifyUnitTest :app:testFirebaseVerifyUnitTest`. They haven't run since the licence page changed.
3. Unit tests of all modules, lint, and `python3 -I scripts/...` checks as in `scripts/release.sh`.
4. Try the new signing setup with a throwaway key outside the project (upload key separate, half-filled file refused, BuildLedger refused). Written, not yet tried.
5. `scripts/release.sh`. **The folder `release/` still holds the files from before these changes**; it lacks the new documents and the corrected licence page.

Then only the owner's steps in [OWNER_CHECKLIST.md](OWNER_CHECKLIST.md) are left.
