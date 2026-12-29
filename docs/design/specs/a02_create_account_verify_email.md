# A02 Create Account & Verify Email
tab: none

<link>A01> aria='Back'
  (arrow_back)
button label-md: EN / हिन्दी
<button> aria='Toggle theme'
  (contrast)
h1 headline-l: Create Family Account ⟂ पारिवारिक खाता बनाएं
body-md grey: Keep your offline wedding ledgers backed up and ready to share with relatives. ⟂ अपने ऑफ़लाइन विवाह लेजर का बैकअप रखें और परिवार के साथ साझा करें।
<card>
  label-md: Your full name ⟂ आपका पूरा नाम
  [input text placeholder='e.g., Farhan Ahmed']
  label-md: Email address ⟂ ईमेल पता
  [input email placeholder='farhan@family.in']
  label-md: Create password ⟂ पासवर्ड बनाएं
  [input password placeholder='At least 8 characters']
  <bg:green>
    (mark_email_read)
    body-md: We will send a 1-tap verification link to your email so only verified family members can join shared ledgers. ⟂ हम आपके ईमेल पर सत्यापन लिंक भेजेंगे ताकि केवल सत्यापित सदस्य ही साझा लेजर में जुड़ सकें।
  link>A04 label-lg bg:primary: Create Free Account ⟂ निःशुल्क खाता बनाएं
link>A01 label-md red: Already have an account? Sign in ⟂ पहले से खाता है? साइन इन करें
