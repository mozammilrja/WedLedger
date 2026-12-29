# 081 Add Expense
tab: Ledger

<pinned>
  <link>061> aria='Back to Budget'
    (arrow_back)
  <label-sm grey bg:tone>
    Private Ledger
  button label-md: EN / हिन्दी
  <button> aria='Toggle theme'
    (contrast)
<card>
  label-sm mono caps grey: Expense Amount ⟂ खर्च राशि
  display: ₹
  [input text value='48,500']
  button label-md mono bg:tone: +₹5,000
  button label-md mono bg:tone: +₹25,000
  button label-md mono bg:tone: +₹50,000
<card>
  label-sm mono caps grey: Description ⟂ विवरण
  [input text value='Floral Mandap & Stage Decor Advance']
  <grid2>
    label-sm mono caps grey: Category ⟂ श्रेणी
    [select: Decor & Florals | Catering | Venue | Photography]
    label-sm mono caps grey: Ceremony ⟂ समारोह
    [select: Main Ceremony | Sangeet / Mehfil | Reception | Shared / General]
  <grid2>
    label-sm mono caps grey: Payment Mode ⟂ भुगतान माध्यम
    [select: UPI | Bank Transfer | Cash | Card]
    label-sm mono caps grey: Paid By ⟂ भुगतानकर्ता
    [select: Shared Pool | Host Side A | Host Side B]
<grid2>
  <link>024 label-lg>
    (qr_code_scanner)
    Scan Bill ⟂ बिल स्कैन
  <link>082 label-lg bg:dark>
    (check)
    Save Expense ⟂ खर्च सहेजें
