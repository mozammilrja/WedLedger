# WedLedger V2 — Android Developer Handover

**Design System Version:** `design-v2.0.0` (*Royal Ivory & Midnight Celebration*)
**Baseline Frozen Archive:** `design-reference/` (`design-v1.0.0`, 497/497 SHA-256 verified, untouched)

---

## 1. Visual Identity & Design Tokens (`DESIGN.md` + `tailwind.config.js`)

- **Theme Modes:**
  - **Light — Royal Ivory:** `#FBF7F0` Silk Ivory surface, `#FFFFFF` elevated cards, `#561930` / `#722F46` Royal Burgundy primary, `#174D43` Royal Emerald settled/success, `#211A25` Midnight Plum ink.
  - **Dark — Midnight Celebration:** `#17111B` / `#211A25` Midnight Plum surfaces, `#E4C28C` / `#C5A572` Champagne Gold primary with `#211A25` dark ink, `#9CD1C4` emerald secondary, `#FBF7F0` ivory ink.
- **Typography:**
  - **Display / Headlines:** `Playfair Display` (EN) + `Noto Serif Devanagari` (HI)
  - **Body / UI Labels:** `Plus Jakarta Sans` (EN) + `Noto Sans Devanagari` (HI)
  - **Numeric / Currency:** `Spline Sans Mono` + `tabular-nums` (`₹15,00,000` Indian numbering format)
- **Component Kit (`components/`):** `button.html`, `card.html`, `badge.html`, `chip.html`, `input-field.html`, `tabs.html` — all verified `CLEAN` via `design-checker --mode=component-kit`.

---

## 2. Screen Inventory (`456` Total Application Screens)

- **400 Primary Screens (`001–400`):** Arranged in 40 rows x 10 columns on the Stitch canvas, preserving all canonical IDs, titles, bilingual EN/HI toggles, Light/Dark toggles, 4 family scopes (`Both Sides`, `Groom's Side`, `Bride's Side`, `Independent`), Mahr isolation, and planning-only Halwai lists.
- **47 Core Supporting Screens:** `G01–G30` (Grocery), `C01–C08` (Catering), `S01–S08` (States), `SUP-T01` (Universal Ceremony Timeline Sync).
- **9 New V2 Supporting Screens (`supporting/{auth,sync,collaboration}/`):**
  - `A01–A04`: Google/Email Sign In & Guest Mode, Create Account & Email Verification, Password Reset, Linked Accounts & Switching/Deletion.
  - `SY01–SY03`: Firebase Spark Sync Status, Sync History & Conflict Resolution, Spark Quota Exhaustion & Google Drive `appDataFolder` Auth.
  - `CO01–CO02`: Family Invite & Scope/Role Assignment, Member Permissions & Removal.
  - Zero paid/subscription screens.

---

## 3. Custom Visual Assets (`images/`)

- `images/wedledger_logo_emblem.jpg` — Non-denominational interlocking champagne gold & royal burgundy rings inside botanical arch.
- `images/hero_wedding_celebration.jpg` — Golden-hour luxury courtyard celebration banner.
- `images/empty_state_celebration.jpg` — Linen-bound wedding keepsake ledger with wax seal.

---

## 4. Android Implementation Mapping

- Map `DESIGN.md` light/dark color roles directly to Material 3 `ColorScheme` in `:core:designsystem`.
- Load `Playfair Display`, `Plus Jakarta Sans`, `Spline Sans Mono`, `Noto Serif Devanagari`, and `Noto Sans Devanagari` as downloadable/bundled `FontFamily` resources.
- Never display internal screen codes (`SCR-XXX`) in user-facing Compose UI.
- Preserve offline-first Room + SQLCipher storage and existing Phase 01.1 verified POCs (`/workspace/android-poc/`).
