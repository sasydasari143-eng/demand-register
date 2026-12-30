## ఇంటి నంబర్ ఆధారిత Paid Sync & లోకల్ ఫిల్టర్ రిపోర్ట్స్ (v2.10.8)

### 1. 1-Tap Paid నమోదు (Receipt Book No & Paid Amount తొలగింపు)
- సెర్చ్ రిజల్ట్‌లో రికార్డు ఓపెన్ చేసినప్పుడు **`Receipt Book No`** మరియు **`Paid Amount`** ఇన్‌పుట్‌లను తొలగించాము.
- ఇకపై **`Paid → Yes`** (లేదా `No`) ఎంచుకుని **`Submit`** కొట్టగానే ఆ రికార్డు వెంటనే Paid అవుతుంది.

### 2. ఇంటి నంబర్ (House Number) ప్రామాణికంగా ఆటోమేటిక్ Online ↔ Offline Sync
- ఒకే ఇంటి నంబరుకు (ఉదా: `1-1`) Online, Offline లో రికార్డులు ఉన్నా లేదా వేర్వేరు యజమానుల పేర్లతో 2–3 ఎంట్రీలు ఉన్నా, ఏ ఒక్క రికార్డును Paid చేసినా అదే ఇంటి నంబరు ఉన్న **అన్ని రికార్డులూ** (Firestore Online + Offline, లోకల్ Excel ఫైల్స్, ఫోన్ రిపోర్ట్ క్యాష్) ఆటోమేటిక్‌గా Paid గా అప్‌డేట్ అవుతాయి.
- ప్రతి రికార్డు యొక్క స్వంత `Arrears` & `Total` అంకెలు సురక్షితంగా ఉంటాయి.

### 3. లోకల్ క్యాష్ + ఇన్‌స్టంట్ ఫిల్టర్ Paid / Unpaid List రిపోర్ట్స్
- **Paid List** / **Unpaid List** ఓపెన్ చేయగానే డైరెక్ట్‌గా **`All (Total)`** లిస్ట్ మరియు పైన **మొత్తం చెల్లించిన / అన్పెయిడ్ అమౌంట్ (`Arrears + Current`)** సమ్మరీ కనిపిస్తుంది.
- పైభాగంలోని **`All (Total)` | `Online` | `Offline`** ఫిల్టర్లు ఫోన్‌లో సేవ్ అయిన డేటా నుండే **0 సర్వర్ కాల్స్‌తో** తక్షణమే పనిచేస్తాయి (`Sync Firebase` నొక్కినప్పుడు మాత్రమే సర్వర్ నుండి తిరిగి డౌన్‌లోడ్ అవుతుంది).
- ప్రతి కార్డులోనూ మరియు PDF/Excel ఎక్స్‌పోర్ట్‌లోనూ **అసెస్‌మెంట్ నంబర్ (`ASMTNo`)**, **Online/Offline బ్యాడ్జ్**, **అరియర్స్ + ప్రస్తుత డిమాండ్**, మరియు **టోటల్ Paid/Unpaid అమౌంట్** కనిపిస్తాయి.

### UI మాకప్ చిత్రాలు

![1-Tap Paid Sync Flow](https://raw.githubusercontent.com/sasydasari143-eng/demand-register/v2.10.8/docs/mockups/house-number-paid-sync-flow.png)

![Local-Cached Paid & Unpaid Report Filters](https://raw.githubusercontent.com/sasydasari143-eng/demand-register/v2.10.8/docs/mockups/house-number-paid-report-filters.png)

Android version 2.10.8 (53). [డిజైన్లు, మార్పుల గమనికలు](https://github.com/sasydasari143-eng/demand-register/tree/v2.10.8/docs/mockups)
