# 092 Record Payment
tab: Ledger

<pinned>
  <link>091> aria='Back to Ledger'
    (arrow_back)
  <label-sm grey bg:tone>
    Private Ledger
  button label-md: EN / हिन्दी
  <button> aria='Toggle theme'
    (contrast)
<card>
  label-sm mono caps grey: Payment Amount ⟂ भुगतान राशि
  display: ₹
  [input text value='1,20,000']
  label-sm mono grey: Links directly to vendor milestone & cashbook ⟂ विक्रेता किश्त और रोकड़ बही से सीधे जुड़ता है
<card>
  label-sm mono caps grey: Payee / Vendor ⟂ प्राप्तकर्ता / विक्रेता
  [input text value='Saffron Royal Caterers']
  <grid2>
    label-sm mono caps grey: Rail ⟂ माध्यम
    [select: UPI | NEFT / IMPS | Cash | Cheque]
    label-sm mono caps grey: UTR / Ref ⟂ यूटीआर / संदर्भ
    [input text value='UTR40928173']
<link>093 label-lg bg:dark>
  (check_circle)
  Record Payment ⟂ भुगतान दर्ज करें
