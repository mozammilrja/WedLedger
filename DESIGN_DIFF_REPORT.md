# WedLedger V2 — Design Difference Report (`design-v1.0.0` vs `design-v2.0.0` vs Current Android Compose)

**Generated:** 2026-12-29  
**Previous Export:** [design/stitch_wedledger_universal_os_extension](file:///home/l041/Music/WedLedger/design/stitch_wedledger_universal_os_extension) (`447` screens — `WedLedger Universal`, Nothing OS-inspired monochrome + `#D71921` crimson)  
**Latest Export:** `stitch_wedledger_universal_os_extension.zip` (`456` screens — `WedLedger — Royal Ivory & Midnight Celebration`, `design-v2.0.0`)  
**Current Android Implementation:** `:core:designsystem` ([Theme.kt](file:///home/l041/Music/WedLedger/core/designsystem/src/main/kotlin/com/wedledger/core/designsystem/Theme.kt), [Basics.kt](file:///home/l041/Music/WedLedger/core/designsystem/src/main/kotlin/com/wedledger/core/designsystem/Basics.kt), [Sym.kt](file:///home/l041/Music/WedLedger/core/designsystem/src/main/kotlin/com/wedledger/core/designsystem/Sym.kt), [Charts.kt](file:///home/l041/Music/WedLedger/core/designsystem/src/main/kotlin/com/wedledger/core/designsystem/Charts.kt)) & `:core:ui` ([Page.kt](file:///home/l041/Music/WedLedger/core/ui/src/main/kotlin/com/wedledger/core/ui/Page.kt), [Navigation.kt](file:///home/l041/Music/WedLedger/core/ui/src/main/kotlin/com/wedledger/core/ui/Navigation.kt), [Forms.kt](file:///home/l041/Music/WedLedger/core/ui/src/main/kotlin/com/wedledger/core/ui/Forms.kt))

---

## 1. High-Level Inventory Delta

| Dimension | Previous Export (V1) | Latest Export (V2) | Current Android App |
|---|---|---|---|
| **Design System** | `WedLedger Universal` (Nothing OS monochrome + `#D71921`) | `WedLedger — Royal Ivory & Midnight Celebration` (`design-v2.0.0`) | Still using V1 monochrome + `#D71921` tokens & V1 fonts |
| **Total Screens** | `447` (`001–400`, `G01–G30`, `C01–C08`, `S01–S08`, `SUP-T01`) | `456` (`447` upgraded + `9` new: `A01–A04`, `SY01–SY03`, `CO01–CO02`) | `447` registered in `Scr.kt` + Firebase `AccountPanel`/`Authentication`/`Drive` sheets |
| **Modified Screens** | — | `447 / 447` `code.html` and `screen.png` updated | Needs V2 token, typography, component, and screen sync |
| **Component Sheets** | V1 component set | `6` V2 component sheets (`button`, `card`, `badge`, `chip`, `input-field`, `tabs`) verified `CLEAN` | Implemented centrally in `Basics.kt`, `Page.kt`, `Forms.kt` |
| **Developer Badges (`SCR-XXX`)** | Present in V1 | `0` remaining across all `456` screens | Already removed from `Scr.kt` / `Page.kt` |

---

## 2. Design System Token Differences

### 2.1 Color Palette (`Theme.kt` vs V2 `wedledger_design_system.md`)

| Token Role | Current Android (V1) | Latest V2 Light (*Royal Ivory*) | Latest V2 Dark (*Midnight Celebration*) |
|---|---|---|---|
| **Primary** | `#AE0012` (L) / `#FF544C` (D) | `#561930` (`onPrimary: #FFFFFF`) | `#E4C28C` Champagne Gold (`onPrimary: #211A25`) |
| **Accent / Brand** | `#D71921` (L & D) | `#C5A572` / `#722F46` (Burgundy/Gold) | `#C5A572` Champagne Gold |
| **Background / Surface** | `#F7F7F8` (L) / `#121214` (D) | `#FBF7F0` Silk Ivory | `#17111B` Deep Midnight Plum |
| **Card / Surface Lowest** | `#FFFFFF` (L) / `#18181B` (D) | `#FFFFFF` | `#211A25` Midnight Plum |
| **Surface Low / Tone / High** | `#F1F1F3` / `#EAEAEF` / `#E2E2E7` (L)<br>`#18181B` / `#1F1F23` / `#27272C` (D) | `#F7F1E7` / `#F1E9DC` / `#EAE0D0` | `#211A25` / `#29212E` / `#332A38` |
| **Primary Text (`onSurface`)** | `#141416` (L) / `#F4F4F5` (D) | `#211A25` Midnight Plum | `#FBF7F0` Silk Ivory |
| **Soft Text (`onSurfaceVariant`)** | `#52525B` (L) / `#A1A1AA` (D) | `#524346` | `#DCCAD0` |
| **Outline / Hairline** | `#71717A` / `#D4D4D8` (L)<br>`#71717A` / `#2E2E34` (D) | `#7D6B6F` / `#DECED1` | `#A49297` / `#463943` |
| **Success (`good`)** | `#137333` (L) / `#6BCB8B` (D) | `#174D43` Royal Emerald (`box: #E2F2ED`, `onBox: #0B2E27`) | `#9CD1C4` (`box: #133A32`, `onBox: #E2F2ED`) |
| **Warning (`warn`)** | `#9A5B00` (L) / `#F0B455` (D) | `#8F5600` (`box: #FCEFD8`, `onBox: #4D2C00`) | `#F0B455` (`box: #422905`, `onBox: #FCEFD8`) |
| **Error (`bad`)** | `#AE0012` (L) / `#FF7B73` (D) | `#A61B2B` (`box: #FDE8EA`, `onBox: #6E0B17`) | `#FF9AA2` (`box: #5C111B`, `onBox: #FDE8EA`) |
| **Info (`info`)** | `#00598D` (L) / `#97CBFF` (D) | `#2A4E6C` (`box: #E4EEF7`, `onBox: #163047`) | `#9BC4E2` (`box: #173047`, `onBox: #E4EEF7`) |

*(Dark-mode semantic text/box pairs will be verified with `scripts/design/contrast.py` to guarantee WCAG AA `>= 4.5 : 1`.)*

### 2.2 Typography (`Theme.kt` vs V2)

| Role | Current Android (V1) | Latest V2 Specification |
|---|---|---|
| **Display & Headline** | `Wix Madefor Display` (600/700) + `Noto Sans Devanagari` | `Playfair Display` (600/700) + `Noto Serif Devanagari` |
| **Title, Body & Label** | `Instrument Sans` (400/500/600) + `Noto Sans Devanagari` | `Plus Jakarta Sans` (400/500/600) + `Noto Sans Devanagari` |
| **Numeric / Currency (`₹`)** | `Source Code Pro` (500/600) | `Spline Sans Mono` (500/600, `tabular-nums`) |
| **Scale Adjustments** | `display` 40/46, `headlineL` 28/34, `headline` 22/28, `title` 16/22, `bodyL` 15/22 | `display` 38/44, `displayM` 28/34, `headlineL` 26/32, `headline` 21/28, `title` 15/22, `bodyL` 15/23, `label-sm` `12sp` floor |

### 2.3 Shapes, Elevation & Motion

- **Shapes:** V2 uses `sm = 8.dp`, `DEFAULT = 14.dp`, `md = 16.dp`, `lg = 20.dp`, `xl = 24.dp`, and full pill (`50%`) for primary buttons, filter chips, and status badges.
- **Elevation:** Warm tonal layering (`surface` -> `low` -> `tone`) + `1.dp` `hairline` (`#DECED1` / `#463943`) + soft ambient shadow (`shadowElevation`) on featured hero and summary cards in Light mode.
- **Motion:** `state-change` `150ms` (`CubicBezierEasing(0.2f, 0f, 0f, 1f)`), `surface-enter` `240ms` (`CubicBezierEasing(0.16f, 1f, 0.3f, 1f)`), `surface-exit` `180ms` (`CubicBezierEasing(0.3f, 0f, 1f, 1f)`).

---

## 3. Icons & Custom Visual Assets

- **Icons (`Sym.kt` & icon fonts):** Out of `200` Material Symbols used across all `456` V2 HTML screens, `193` are already in `Sym.kt` and `7` are missing:
  - `account_circle`, `add_to_drive`, `dashboard`, `diversity_3`, `event_note`, `inventory_2`, `qr_code_2`.
- **Illustrations / Brand Assets:** V2 introduces:
  - `wedledger_logo_emblem` (interlocking champagne gold & royal burgundy rings emblem) used on Splash (`001`), Home header (`021`), and Auth (`A01`).
  - `hero_wedding_celebration` and `empty_state_celebration` editorial illustrations.

---

## 4. Component Sheets & Shared UI Differences

1. **Header & Brand (`Page.kt`):**
   - V1 `Header` shows a `10.dp` red dot (`brand`) next to `"WedLedger"` and uppercase `caps` status text.
   - V2 `021_home_dashboard` shows the circular brand emblem (`32.dp` with champagne-gold border), `"WedLedger"` in editorial serif (`Playfair Display`), and a live semantic status indicator (`Synced · Private` or `Offline Ready` with emerald dot).
   - Header `EN / हिन्दी` pill and `contrast` theme toggle use `48.dp` touch target, `card` surface, `1.dp` `hairline` border, and full pill/circle shape.
2. **Cards (`Panel` in `Basics.kt`):**
   - V2 cards use `16.dp`–`20.dp` radius, `1.dp` `hairline` border (`#DECED1` / `#463943`), warm `card` (`#FFFFFF` / `#211A25`), and subtle elevation on hero cards.
3. **Buttons (`MainButton`, `SmallButton`, `RoundButton`), `Chip`, `Tag`:**
   - Full pill (`Radius.pill`) everywhere; `MainButton` uses `primary` (`#561930` light / `#E4C28C` dark with `#211A25` ink); `Tag` uses semantic soft containers (`goodBox`, `warnBox`, `badBox`, `infoBox`) without harsh uppercase monospace where V2 uses `Plus Jakarta Sans` `label-sm`.
4. **Bottom Navigation (`TabBar` in `Page.kt`):**
   - 5 tabs preserved (`Home`, `Events`, `Ledger`, `Scan`, `More`), styled with warm `card` surface, `1.dp` `hairline` top divider, `primary` active tint (`#561930` light / `#E4C28C` dark), `soft` inactive tint.

---

## 5. Authentication, Sync & Collaboration Screens (`A01–A04`, `SY01–SY03`, `CO01–CO02`)

- **A01–A04 (Auth & Account):** Brand emblem header, Google Sign-In + Email/Password + Guest/Offline continuation (`A01`), Create Account & Email Verification (`A02`), Password Reset (`A03`), Linked Accounts & Account Switching/Deletion (`A04`).
- **SY01–SY03 (Firebase Spark Sync & Drive):** Sync status card with pending changes badge & last sync timestamp (`SY01`), Sync History & Conflict Resolution (`SY02`), Spark Quota / Google Drive `appDataFolder` encrypted backup auth (`SY03`).
- **CO01–CO02 (Family Collaboration):** Invite Family with email, ledger scope pills (`Both Sides`, `Groom's Side`, `Bride's Side`, `Independent`), and role selector (`CO01`); Member Permissions & Removal (`CO02`).
- Existing Firebase implementation in `app/src/firebase/kotlin/com/wedledger/app/cloud/` (`AccountPanel.kt`, `Authentication.kt`, `Sync.kt`, `Drive.kt`) will be aligned with these V2 layouts and tokens while preserving all Firebase Auth, Firestore, and Drive logic.
