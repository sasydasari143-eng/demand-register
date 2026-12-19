# జలసిరి వర్క్స్ ఎంట్రీ — Android Native UI మాకప్‌లు (`v2.4`+)

వెబ్‌వ్యూ (raw website) చూపించకుండా, బ్యాక్‌గ్రౌండ్‌లో అధికారిక `epanchayat.telangana.gov.in` / `tgprepanchayat.telangana.gov.in` సెషన్‌ను నడుపుతూ (cookies, ViewState, CAPTCHA, OTP అన్నీ సురక్షితంగా పనిచేసేలా), యూజర్‌కు మాత్రం పూర్తిగా సింపుల్ **Android Native స్క్రీన్‌లు** మాత్రమే కనిపించేలా రూపొందించిన 3-స్టెప్ డిజైన్ ఇది.

---

## Step 1: Department Login & OTP Verification

![Step 1 — Department Login and OTP Verification](jalasiri-step1-login-otp.jpg)

- **ఎడమ స్క్రీన్ (Department Login):** `User Name`, `Password` (eye toggleతో), లైవ్ `CAPTCHA` ఇమేజ్ + **Refresh** బటన్ + `Enter Captcha`, **Generate OTP to Login** బటన్.
- **కుడి స్క్రీన్ (Verify OTP):** OTP ఎంట్రీ, **Verify & Continue** బటన్ (లాగిన్ అవ్వగానే ఆటోమేటిక్‌గా `GP Monitoring New` కు కనెక్ట్ అవుతుంది).

---

## Step 2: Auto-Connecting & GP Monitoring Login

![Step 2 — Auto-opening GP Monitoring New and Password Login](jalasiri-step2-gpm-login.jpg)

- **ఎడమ స్క్రీన్ (Connecting):** బ్యాక్‌గ్రౌండ్‌లో `GP Monitoring New` ఓపెన్ అయ్యేటప్పుడు చిన్న ప్రోగ్రెస్ చెక్‌లిస్ట్ మాత్రమే కనిపిస్తుంది.
- **కుడి స్క్రీన్ (GP Monitoring Login):** User Name ఆల్రెడీ `Pre-filled` (read-only లాక్), కేవలం **Password** ఎంటర్ చేసి **Continue to Progress Entry** నొక్కితే చాలు — ఆ తర్వాత `Monitering of Water Conservation works... → Progress Entry` వరకు ఆటోమేటిక్‌గా వెళ్లిపోతుంది.

---

## Step 3: Jalasiri Progress Entry (లైవ్ ఫీల్డ్స్‌తో)

![Step 3 — Jalasiri Progress Entry Top and Scrolled Bottom](jalasiri-step3-progress-entry.jpg)

- **ఎడమ స్క్రీన్ (పై భాగం):** District · Mandal · GP కార్డ్, **Work Type** నేటివ్ డ్రాప్‌డౌన్ (మొత్తం 5 ఆప్షన్లు), **Target**, మరియు **Enter Progress (Editable)** కార్డ్.
- **కుడి స్క్రీన్ (క్రింది భాగం):** **Updated from Backend (Read-Only)** కార్డ్, హెల్పర్ నోట్ + `Last submitted on ...` తేదీ, **Declaration Checkbox**, మరియు **Submit** బటన్ (చెక్‌బాక్స్ టిక్ చేసిన తర్వాతే యాక్టివ్).

---

## మొత్తం 5 Work Types — ఫీల్డ్ మ్యాపింగ్

| Work Type | కోడ్ | ఎడిట్ చేయగల ఫీల్డ్స్ (Editable) | బ్యాకెండ్ / Read-Only ఫీల్డ్స్ |
| :--- | :---: | :--- | :--- |
| Individual Soak Pits | `ISP` | Identified, Sent to MCC, Grounded (Offline)*, Completed (Offline)* | Sanctioned, Grounded (Online), Completed (Online), Payment Made |
| Community Soak Pits (Functioning Borewells) | `CSP` | పై విధంగానే (4 ఫీల్డ్స్) | పై విధంగానే (4 ఫీల్డ్స్) |
| Borewell Recharge Structures (Dried Borewells) | `BRS` | పై విధంగానే (4 ఫీల్డ్స్) | పై విధంగానే (4 ఫీల్డ్స్) |
| Drain-end Soak Pits | `DSP` | **మొత్తం 6 ఫీల్డ్స్ ఎడిట్ చేయవచ్చు** (Offline/Online విభజన లేదు) | లేవు |
| CSC to VO Buildings | `CSCVO` | VO buildings grounded (1 ఫీల్డ్ మాత్రమే) | Sent to MPDO, Sanctioned, Grounded (DRDO), Completed, Payment Made (5 ఫీల్డ్స్) |

## డైనమిక్ పోర్టల్-చేంజ్ డిటెక్షన్ (`v2.4`+)

- వెబ్‌సైట్‌లో భవిష్యత్తులో **లేబుల్స్ మారినా**, **`maxLength`/`readOnly` మారినా**, కొత్త **Text / Number / Date / Textarea / Dropdown (`<select>`) / Radio buttons / Checkbox** యాడ్ చేసినా ఆటోమేటిక్‌గా గుర్తించి నేటివ్ స్క్రీన్‌లోనే చూపిస్తుంది మరియు సబ్‌మిట్‌కు సింక్ చేస్తుంది.
- `Open Web Page` బ్యాకప్ బటన్ పై కుడి కార్నర్‌లో అందుబాటులో ఉంటుంది.
- `v2.6`+: OTP స్క్రీన్ ట్రాన్సిషన్ ఫిక్స్ (`detectOtp()` ముందే రన్), `Submitted Successfully` / వెబ్‌సైట్ పాప్-అప్‌లకు Native `AlertDialog`, `Logout` బటన్, మరియు `ePanchayat Site` తో సింక్డ్ సింగిల్ లాగిన్ (`PortalSession`).
