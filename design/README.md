# Design source

`stitch_wedledger_universal_os_extension/` is the Stitch export exactly as delivered: 447 screens (`code.html`), 445 renders (`screen.png`; 107 and 157 were delivered without one) and two documents. Nothing in it may be changed.

Check: `cd design && sha256sum --quiet -c SHA256SUMS`

Archive it came from: `stitch_wedledger_universal_os_extension.zip`, SHA-256 `fabef7eb423f80574e19a1de6c9fc9b4e69685e47df30b4ff4adf3f614be266d` (kept outside git).

What the app is built from is extracted into `docs/design/` by `scripts/design/extract_specs.py`: an outline per screen in both languages, the links between screens, all texts and icons.

## Version 2, "Royal Ivory & Midnight Celebration"

`v2/stitch_wedledger_universal_os_extension/` is the second Stitch export exactly as delivered on 29 December 2026: 456 screens (the 447 known ones and nine new ones for account, sync and family), 455 renders (141 was delivered without one), the pictures of the pages and three documents. The app follows this version. Version 1 above stays untouched as the frozen reference.

Check: `cd design/v2 && sha256sum --quiet -c SHA256SUMS`

Archive it came from: `stitch_wedledger_universal_os_extension.zip`, SHA-256 `8e0b50868882521b9d88b4b8e29534e813ea948dbb2891c75416a7ad8130aa8d` (kept outside git).
