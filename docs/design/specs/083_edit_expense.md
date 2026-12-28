# 083 Edit Expense
tab: Ledger

<pinned>
  <link>082> aria='Back to Expense Detail'
    (arrow_back)
  label-sm mono bg:tone: SCR-083 · OFFLINE
  button label-md: EN / हिन्दी
  <button> aria='Toggle theme'
    (contrast)
<card>
  label-sm mono caps grey: Modify Amount ⟂ राशि बदलें
  display: ₹
  [input text value='48,500']
  label-sm mono grey: TXN-2026-0842 · ORIGINAL ₹48,500
<card>
  label-sm mono caps grey: Description ⟂ विवरण
  [input text value='Floral Mandap & Stage Decor Advance']
  label-sm mono caps grey: Audit Note ⟂ ऑडिट नोट
  [input text value='Includes 18% GST invoice from Gulab Decorators']
  label-lg: Split 50/50 across both host sides ⟂ दोनों पक्षों में 50/50 विभाजित करें
  [input checkbox checked]
<grid2>
  <link>082 label-lg accent>
    (delete)
    Delete ⟂ हटाएं
  <link>082 label-lg bg:dark>
    (save)
    Update ⟂ अपडेट करें
