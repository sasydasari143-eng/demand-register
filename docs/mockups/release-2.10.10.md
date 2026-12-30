## GP Server హైబ్రిడ్ రిపోర్ట్స్ & Dual-Write Sync (v2.10.10)

### 1. GP Server SQLite API హైబ్రిడ్ సపోర్ట్ (PR #7)
- **Settings → `GP Server URL (Reports)`:** HTTPS టన్నెల్ URL ను సేవ్, టెస్ట్ (`/health`), లేదా క్లియర్ చేసుకునే ఆప్షన్ జోడించాము (కోడ్‌లో హార్డ్‌కోడెడ్ URL లు లేదా సీక్రెట్లు లేవు).
- **Paid / Unpaid Reports (0 Firestore Reads):** GP Server URL సెట్ చేసి ఉంటే, రిపోర్ట్స్ GP Server (`GET /api/records`) నుండి లోడ్ అయి ఫోన్ లోకల్ క్యాష్‌లో సేవ్ అవుతాయి — నెట్‌వర్క్ లేకపోతే చివరిగా సేవ్ అయిన ఫోన్ క్యాష్ చూపిస్తుంది.
- **Daily Search:** యథావిధిగా Firestore లోనే కొనసాగుతుంది.
- **Dual-Write Payment Sync:** Firestore లో Paid / Mobile అప్‌డేట్ అయ్యాక బ్యాక్‌గ్రౌండ్‌లో GP Server (`POST /api/records/house-update`) కు కూడా సురక్షితంగా సింక్ అవుతుంది (`Arrears` ను ఇతర రికార్డులకు లీక్ చేయకుండా).

### 2. పాలిష్ & యూనిట్ టెస్ట్‌లు
- GP Server ఆన్‌లో ఉన్నప్పుడు రిపోర్ట్ స్క్రీన్ లోపల బటన్ లేబుల్ **`⟳ Refresh GP Server`** గా కనిపిస్తుంది.
- GP Server సింక్ తర్వాత **Firestore Usage** స్క్రీన్‌లోని "చివరి Sync సమయం" (Last Sync Time) సరిగ్గా అప్‌డేట్ అవుతుంది.
- `GpServerClient` కోసం `MockWebServer` యూనిట్ టెస్ట్‌లు (`GpServerClientTest.java`) జోడించి CI లో వెరిఫై చేశాము.

Android version 2.10.10 (55). [PR #7](https://github.com/sasydasari143-eng/demand-register/pull/7) · [డిజైన్లు, మార్పుల గమనికలు](https://github.com/sasydasari143-eng/demand-register/tree/v2.10.10/docs/mockups)
