# 143 Add Guest & Household
tab: More

<pinned>
  <link>141> aria='Back to Guests'
    (arrow_back)
  <label-sm grey bg:tone>
    Private Ledger
  button label-md: EN / हिन्दी
  <button> aria='Toggle theme'
    (contrast)
<card>
  label-sm mono caps grey: New Household ⟂ नया परिवार
  label-md: Primary Guest / Family Name ⟂ मुख्य अतिथि / परिवार का नाम
  [input text value='Dr. Kabir & Sana Mirza']
  <grid2>
    label-md: Seats ⟂ सदस्य संख्या
    [input number value='4']
    label-md: Family Side ⟂ परिवार पक्ष
    [select: Side A | Side B | Mutual]
  label-md: WhatsApp / Phone ⟂ व्हाट्सएप / फोन
  [input tel value='+91 98100 22334']
<link>144 label-lg bg:primary>
  (save)
  Save Household ⟂ परिवार सहेजें
