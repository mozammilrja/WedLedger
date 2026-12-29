# 094 Edit Payment
tab: Ledger

<pinned>
  <link>093> aria='Back to Payment Detail'
    (arrow_back)
  <label-sm grey bg:tone>
    Private Ledger
  button label-md: EN / हिन्दी
  <button> aria='Toggle theme'
    (contrast)
<card>
  label-sm mono caps grey: Adjust Payment Entry ⟂ भुगतान प्रविष्टि सुधारें
  display: ₹
  [input text value='1,20,000']
  label-sm mono grey: UTR40928173 · SAFFRON ROYAL CATERERS
<card>
  label-sm mono caps grey: UTR / Reference ⟂ यूटीआर / संदर्भ
  [input text value='UTR40928173']
  label-sm mono caps grey: Settlement Status ⟂ निपटान स्थिति
  [select: Cleared | Pending Verification | Reversed / Refunded]
<link>093 label-lg bg:dark>
  (save)
  Save Changes ⟂ बदलाव सहेजें
