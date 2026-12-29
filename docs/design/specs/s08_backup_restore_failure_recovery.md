# S08 Backup & Restore Failure Recovery
tab: More

<pinned>
  <link>S07.html> aria='Back'
    (arrow_back)
  <label-sm grey bg:tone>
    Private Ledger
  button label-md: EN / हिन्दी
  <button> aria='Toggle theme'
    (contrast)
<card>
  label-sm mono caps grey: Checksum & Rollback ⟂ चेकसम व रोलबैक
  display: Protected
  body-md grey: Detect wrong passphrase, interrupted Drive upload, or corrupt backup without touching live data ⟂ गलत पासवर्ड या बाधित बैकअप पर लाइव डेटा को सुरक्षित रखते हुए पुनर्प्राप्ति विकल्प दें
<card list>
  label-lg: Live SQLite Rollback ⟂ लाइव SQLite रोलबैक
  label-sm mono green: INTACT
  label-lg: Encrypted Backup Checksum ⟂ एन्क्रिप्टेड बैकअप चेकसम
  label-sm mono amber: FAILED
  label-lg: Retry Local Export ⟂ स्थानीय निर्यात पुनः प्रयास
  label-sm mono green: READY
<link>400 label-lg bg:primary>
  (cloud_off)
  Return to Universal Settlement (400) ⟂ सार्वभौमिक निपटान (400) पर लौटें
