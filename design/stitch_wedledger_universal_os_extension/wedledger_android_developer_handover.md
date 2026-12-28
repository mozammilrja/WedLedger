# WedLedger — Native Android Developer Handover & Architecture Specification

## 1. Target Native Stack
- **Language & UI:** Kotlin, Jetpack Compose, Material 3 (`material3`), Edge-to-Edge (`WindowCompat.setDecorFitsSystemWindows(window, false)`), 48dp minimum touch targets.
- **Architecture:** MVVM + Clean Architecture (`domain` use-cases, `data` repositories, `ui` StateFlow screens).
- **DI & Persistence:** Hilt, Room Database (SQLite with SQLCipher optional for encrypted local vault), Proto DataStore (preferences: language `en`/`hi`, theme `light`/`dark`/`system`, active `weddingId`, `managementScope`).
- **Offline Intelligence & Hardware:** CameraX (document capture & perspective crop), bundled on-device ML Kit / Tesseract OCR (English + Devanagari Hindi only; Urdu/Arabic stored as original image for manual entry), WorkManager (background batch OCR & optional Google Drive encrypted backup), Android Keystore (PIN/Biometric key wrapping).

## 2. Screen Inventory & Module Mapping (400 Primary + 47 Supporting)
- **001–020:** Foundation & Onboarding (Language, Theme, Offline Setup, Permissions, PIN/Biometric, First Wedding)
- **021–040:** Dashboard & Wedding Projects (Home, Switcher, Overview, Quick Actions, Profile, Archive)
- **041–060:** Events & Ceremonies (Events Dashboard, Add/Edit Ceremony, Schedule, Budget, Vendors, Guests, Reports)
- **061–090:** Budget & Expense Management (Overview, Category Detail, Allocation, Variance, Forecasting, Add/Edit Expense)
- **091–115:** Ledger & Payments (Cashbook, UPI/Bank, Advances, Dues, Refunds, Reimbursements)
- **116–140:** Vendors & Contracts (Directory, Quotes, Contracts, Milestones, Settlements)
- **141–165:** Guests & Invitations (Guest List, RSVP, Dietary, Seating, Invites)
- **166–190:** Shopping, Jewellery & Attire (Troussseau, Gold/Jewellery, Tailoring, Receipts)
- **191–220:** Logistics, Stay & Transport (Accommodation, Fleet, Outstation Travel, Summary Export)
- **221–240:** Gifts, Family Contributions & Calculators (Cash/UPI/Physical Gifts, Contributions, Per-Guest & Food/Grocery Calculators)
- **241–270:** Analytics, Audit & Reports (Variance, Cashflow, Tax/GST, Printable/PDF Statements)
- **271–300:** Security, Backup, Settings & Help (PIN/Biometric, Local Encrypted Backup, Restore Preview, Optional Drive Sync)
- **301–340:** Smart Scan & Offline Intelligence (Camera, Crop, OCR Review, Batch Queue, Duplicate Detector, UPI UTR Reconciliation, Voice Parser)
- **341–350:** Universal Personalization Engine (Tradition, Optional Denomination, Regional/Community, Multi-Tradition, Dynamic Categories, Dietary)
- **351–362:** Muslim Wedding Module (Nikah, Walima, Mehendi/Mayun, Nikahnama, Qazi/Witness, Mahr Prompt/Deferred, Sadaqah, Salami, Settlement)
- **363–370:** Hindu Wedding Module (Haldi/Sangeet, Baraat/Jaimala, Mandap/Havan, Pandit/Muhurat, Shagun/Tika, HMA Registration, Settlement)
- **371–378:** Buddhist Wedding Module (Vihara/Monk, Panchsheel/Triratna, Dana/Sangha, Vegetarian Feast, Gifts, Registration, Settlement)
- **379–386:** Christian Wedding Module (Church/Parish, Banns/Pre-Cana, Roce/Haldi, Choir/Liturgy, Reception/Cake, Gifts, Settlement)
- **387–392:** Sikh, Jain & Parsi Modules (Anand Karaj, Gurdwara/Langar, Milni/Chooda, Jain Sattvic, Parsi Lagan/Baug, Settlement)
- **393–400:** Civil, Interfaith, Custom & Universal Settlement (Court Marriage, SMA 30-Day Notice, Interfaith Dual-Ceremony, Secular Vows, Custom Builder, Dietary Matrix, Ceremony Template Import/Export `399`, Universal Financial Settlement `400`)
- **Supporting Workflows (Separate from 001–400):** `SUP-T01` Universal Ceremony Timeline Sync, `G01–G30` Grocery & Ration Management, `C01–C08` Self-Managed Catering, `S01–S08` Supporting States.

## 3. Five-Tab Destination Navigation
1. **Home** (`021`) — `home`
2. **Events** (`041`) — `event`
3. **Ledger** (`400`) — `receipt_long`
4. **Scan** (`024` / `301`) — `qr_code_scanner`
5. **More** (`027`) — `apps`

## 4. Financial Integrity & Anti-Double-Counting Rules
- **Single-Side Management Scope (`GROOM_SIDE`, `BRIDE_SIDE`, `BOTH_SIDES`, `INDEPENDENT`):** Filter all queries by `weddingSideScope`. Never require other family's data or force 50/50 splits.
- **Strict Ledger Separation:**
  - `EstimatedBudget` != `CommittedCost` != `ActualExpense` != `AllocatedPayment`.
  - `Payment` reduces `OutstandingDue` and `AvailableCash`; it NEVER creates a second `Expense`.
  - `GroceryRequirement` (including OCR'd Halwai lists) is a planning entity; it NEVER creates an `Expense`.
  - `StockConsumption` deducts `StoreInventory`; it NEVER creates a second `Expense`.
  - `PurchaseReturn` reduces `NetGrocerySpend` and `SupplierPayable`.
  - `RefundableDeposit` is tracked as an asset/receivable, not an operational expense.
  - `GiftReceived` and `PromisedContribution` are strictly separate from operational expenses; promised contributions are not available cash until received.
  - `MahrObligation` (Prompt/Deferred) is private, excluded from shared reports, and never classified as an operational wedding expense or voluntary gift.
  - Unknown values display `—`, never `₹0`.

## 5. Localization, Theme & Accessibility Contract
- **Languages:** English (`en`) and Hindi (`hi` with `Noto Sans Devanagari`, `tabular-nums`, Indian numbering `₹XX,XX,XXX`). Language toggle preserves current screen state and unsaved form inputs via `SavedStateHandle`.
- **Themes:** Light & Dark semantic tokens (`DESIGN.md`, `tailwind.config.js`), WCAG AA contrast, no pure `#000000` dark background (`#121214` surface).
- **Responsive Widths:** Verified at 360dp, 390dp/393dp, 412dp, and 432dp via `design-checker`.
