# G15 Multi-Item Purchase Invoice
tab: Ledger

<pinned>
  <link>G14.html> aria='Back'
    (arrow_back)
  <label-sm grey bg:tone>
    Private Ledger
  button label-md: EN / हिन्दी
  <button> aria='Toggle theme'
    (contrast)
<card>
  label-sm mono caps grey: Line-Item Breakdown ⟂ आइटम-वार विवरण
  display: 14 Lines
  body-md grey: Itemized wholesale invoice with rate, unit, GST, discount, and arithmetic verification ⟂ दर, इकाई, जीएसटी, छूट और गणितीय सत्यापन के साथ थोक चालान
<card list>
  label-lg: Subtotal (14 Line Items) ⟂ उप-योग (14 आइटम)
  label-sm mono green: ₹64,800
  label-lg: GST + Mandi Cess ⟂ जीएसटी व मंडी शुल्क
  label-sm mono green: ₹3,240
  label-lg: Verified Invoice Total ⟂ सत्यापित चालान कुल
  label-sm mono green: ₹68,040
<link>G16.html label-lg bg:primary>
  (receipt)
  Next: G16 — Grocery Bill Scanner ⟂ आगे: G16 — किराना बिल स्कैनर
