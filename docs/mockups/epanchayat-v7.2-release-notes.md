# Demand Register 7.2 — `ePanchayat Site` పూర్తి నేటివ్ UI, Sliding Tabs & Synced Session

Android version **`7.2` (`versionCode 43`)**.

## ప్రధాన మార్పులు & బగ్ ఫిక్స్‌లు

### 1. `ePanchayat Site` ↔ `Jalasiri Works Entry` సింక్ అయిన లాగిన్ & బ్యాక్‌గ్రౌండ్ కీప్-అలైవ్
- **ఒకే లాగిన్ — రెండింటిలోనూ:** మీరు `ePanchayat Site` లో లాగిన్ అయినా లేదా `Jalasiri Works Entry` లో లాగిన్ అయినా, రెండూ ఒకే `PortalSession` + `CookieManager` సెషన్‌ను వెంటనే షేర్ చేసుకుంటాయి.
- **యాప్ క్లోజ్ చేసినా కొనసాగే సెషన్:** లాగిన్ స్టేట్ ఫ్లాగ్‌లు (`primary_logged_in`, `gpm_logged_in`, `last_sync_ms`) మరియు కుకీలు `SharedPreferences("portal_session_sync")` + `CookieManager.flush()` ద్వారా సేవ్ అవుతాయి — **ఎలాంటి పాస్‌వర్డ్‌లు లేదా OTPలు సేవ్ చేయబడవు**.
- **బ్యాక్‌గ్రౌండ్ Keep-Alive (`PortalKeepAliveJobService`):** మీరు లాగిన్ అయి ఉన్నంత వరకు ప్రతి 15 నిమిషాలకు ఒకసారి Android `JobScheduler` ద్వారా తేలికపాటి HTTPS సెషన్ చెక్ రన్ అవుతుంది (ఆఫ్‌లైన్‌లో ఉన్నప్పుడు యూజర్‌ను లాగౌట్ చేయదు; సర్వర్ సెషన్ గడువు ముగిస్తే మాత్రమే మళ్లీ లాగిన్ అడుగుతుంది).
- **ఒకచోట లాగౌట్ → రెండింటిలోనూ లాగౌట్:** `ePanchayat Site` లేదా `Jalasiri Works Entry` — ఎక్కడ లాగౌట్ చేసినా ఫ్లాగ్‌లు, కుకీలు, మరియు బ్యాక్‌గ్రౌండ్ జాబ్ రెండూ వెంటనే క్లియర్ అవుతాయి.
- **స్మార్ట్ నావిగేషన్:**
  - `Jalasiri` లో లాగిన్ అయ్యాక `ePanchayat Site` తెరిస్తే మళ్లీ లాగిన్ అడగకుండా నేరుగా **10 మాడ్యూళ్ల Hub** ఓపెన్ అవుతుంది (`Session synced` బ్యాడ్జ్‌తో).
  - `ePanchayat Site` లో `GP Monitoring New` ఓపెన్ చేశాక `Jalasiri Works Entry` తెరిస్తే 1st & 2nd లాగిన్ రెండూ స్కిప్ చేసి నేరుగా **Progress Entry** ఓపెన్ అవుతుంది.

### 2. `ePanchayat Site` ఖాళీ స్క్రీన్ (Blank Screen) బగ్ ఫిక్స్
- `EpanchayatHub.java:210` లో `bodyHost` ను `new LayoutParams(-1, 0, 1)` (`FrameLayout.LayoutParams`) తో యాడ్ చేయడం వల్ల దాని ఎత్తు **`0px`** అయిపోయి ప్రతి స్క్రీన్ ఖాళీగా కనిపించింది. దానిని `new LinearLayout.LayoutParams(-1, 0, 1)` గా మార్చి పూర్తిగా ఫిక్స్ చేశాం.
- `restartLogin` loop guard, `goToHubHome()` flicker fix, `openLeafPage()` హెడర్ టైటిల్ ఆర్డర్ ఫిక్స్, links tile `WRAP_CONTENT` + `minHeight`, మరియు `epanchayat-hub.js` లో `nav ul` ఫాల్‌బ్యాక్ సెలెక్టర్లు జోడించాం.

### 3. మొత్తం 10 మాడ్యూళ్లకు Sliding Heading Tabs & Sub-Heading Cards
- **Hub:** `All (10) | Direct (7) | 2nd Login (3)` ఫిల్టర్ ట్యాబ్స్.
- **ప్రతి మాడ్యూల్ (House Tax, House Tax New, eGramSwaraj, PRIS, GP Monitoring, GP Monitoring New, Grant Releases, EPMIS, HRMS, Support):** ప్రతి హెడ్డింగ్ పైన స్లైడింగ్ ట్యాబ్ పిల్‌గా కనిపిస్తుంది; నొక్కగానే దాని సబ్-హెడ్డింగ్స్ నేటివ్ కార్డులుగా తెరుచుకుంటాయి.
- **Universal Native Page Viewer (`native_page`):** `All Sections | Links | Form | Tables | Summary` స్లైడింగ్ సెక్షన్ ట్యాబ్స్.

## పూర్తి మాకప్‌లు (`docs/mockups/`)

![1. Blank Screen Bug Fix and 10-Module Native Hub](epanchayat-site-01-bugfix-and-hub.png)

![2. House Tax and House Tax New Sliding Heading Tabs](epanchayat-site-02-housetax-and-new.png)

![3. eGramSwaraj Dashboard and GP Monitoring New](epanchayat-site-03-egramswaraj-and-gpm-new.png)

![4. PRIS and GP Monitoring Old](epanchayat-site-04-pris-and-gpm-old.png)

![5. EPMIS, Grants, HRMS, Support, Profile and Universal Native Page Viewer](epanchayat-site-05-remaining-and-viewer.png)

## టెస్ట్‌లు
- `EpanchayatNavHelperTest`, `JalasiriRouteTest`, `LayoutReportTest`, `PortalSessionSyncTest` — అన్నీ పాస్ అయ్యాయి.
