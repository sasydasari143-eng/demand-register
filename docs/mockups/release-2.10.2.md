# Demand Register 2.10.2

## Summary of Changes

1. **Startup & Menu Reorganization (`MainActivity.java`)**
   - Removed the forced Firebase Firestore sign-in screen on app launch; users go straight to profile setup (or the main search screen when profile is already saved).
   - Inside the **Firebase / Firestore** menu, tapping `Firebase ఖాతా తెరవండి / Sign in` now opens **Account Creation** first (`showAccountEntry(true)`), with a quick toggle to Sign In.
   - Added a new **`DCB రిపోర్ట్`** menu group containing:
     - `డేటా సోర్స్`
     - `ఫైర్‌స్టోర్ డిమాండ్ సోర్స్`
     - `ఎక్సెల్ ఫైళ్లు`
     - `ఫైర్‌బేస్ / ఫైర్‌స్టోర్`
     - `Error Report`

2. **ePanchayat `/cs` CAPTCHA Session Sync Fix (`jalasiri-navigation.js`, `epanchayat-hub.js`, `JalasiriPortal.java`, `EpanchayatHub.java`)**
   - Fixed the live portal race where `onload_captcha()` requested `#img1` and then immediately `#img2` (hidden Demo Login modal), overwriting the session CAPTCHA and causing `Invalid Captcha`.
   - Scoped all login selectors (`userId`, `npwd`, `cp`, `img1`, `submit1`, `pvals`) inside `#myModal` to avoid the duplicate `id="cp"` in `#myModal1`.
   - Synced only `#img1` once after page load with a live `● Synced` indicator and auto-cleared CAPTCHA input on error.

3. **Citizen Services (Auto-Discovery from Live Portal)**
   - Added **`Citizen Services / సిటిజన్ సర్వీసెస్`** under **e-Panchayat Reports**.
   - Reuses the improved ePanchayat login / `PortalSession`, opens **House Tax**, and dynamically extracts the exact live **Citizen Services** `dTree` from `/htax/menuForm.do` with no hardcoded URLs (future portal heading additions or renames appear automatically).
   - Covers `Layout Permissions`, `Building Permissions` (`Applications From Citizens`, `Reverted Applications`, `Download Certificate`, `Payment Completed List` → detail view), `House Tax Assessments` (`Assessment`, `Transactions` → `BackLog Data` / `Rcpt Book Entry`, `Registers`, `Reports`, etc.), `No Due Certificate`, `Building Mutations`, `Trade License`, `Cell Tower`, `Applications Status`, and more.

4. **Universal Controls, Downloads, A4 PDF & File Uploads**
   - Added a persistent utility bar on every screen inside `EpanchayatHub` (and `Logout` across `JalasiriPortal` screens) with **`Open Web` ↔ `Native View`** toggle, **`Logout`** (with confirmation), and **`⌂ Services` / `⌂ Hub`**.
   - **`🖨 A4 PDF`** appears **only** on **`View Htax Back Log` / `BackLog Data`** and **`No Due Certificate`**.
   - Added Android `DownloadManager` `DownloadListener` for official PDF certificate downloads (e.g., `Download Certificate`) using the active session cookie.
   - Added WebView **`onShowFileChooser`** file upload support across both `EpanchayatHub` and `JalasiriPortal` (`MainActivity.openWebFileChooser`), enabling **`Upload Certificate`**, **`Attachment (PDF)`**, and other portal `<input type="file">` fields.

## Visual Mockups & Verified Survey
- [Live Portal Verified Survey](citizen-services-live-survey.md)
- [Citizen Services & Fixed Login Flow](citizen-services-flow.jpg)
- [Verified Live Portal — BackLog Data, No Due Certificate & Rcpt Book Entry](citizen-services-verified-htax.jpg)
- [Verified Live Portal — Building Permissions & Detail View](citizen-services-verified-building.jpg)
- [Universal Controls & Receipt Book Entry](universal-controls-receipt-book.jpg)

Android version code `47` (`versionName 2.10.2`). Signed with the permanent release key matching `v2.10` / `v2.10.1`.
