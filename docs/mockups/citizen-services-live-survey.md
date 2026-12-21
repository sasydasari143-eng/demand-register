# Citizen Services — Live Portal Verified Survey (`epanchayat.telangana.gov.in`)

Read-only verification completed on the live authenticated **House Tax** module (`/htax/menuForm.do`). No portal data was modified; all personal citizen rows, tokens, and session parameters are omitted.

## Auto-Discovery Architecture
`epanchayat-hub.js` parses the live `/htax/menuForm.do` `dTree` dynamically on every visit. When entering **Citizen Services**, `EpanchayatHub` locates the live **Citizen Services** node and renders its exact headings, nested folders, and links as native Android cards. Any future portal heading additions or renames appear automatically with no hardcoded URLs.

## Exact Verified `Citizen Services` Hierarchy
- **Layout Permissions**
  - `Applications From Citizens` (`/htax/LOUT/layoutCitizenList.do`)
  - `Reverted Applications` (`/htax/LOUT/layoutRevCitizenList.do`)
  - `Payment Completed List Above 5 Acre` (`/htax/LOUT/layoutPayList.do`)
  - `Payment Completed List Below 5 Acre` (`/htax/LOUT/layoutPayListBelow.do`)
- **Building Permissions**
  - `Applications From Citizens` (`/htax/BPER/buildingPermisionApplList.do`)
  - `Reverted Applications` (`/htax/BPER/buildingPermisionRevApplList.do`)
  - `Download Certificate` (`/htax/BPER/bplicensecert.do`) — Lookup form: `Application No *` + `Submit` / `Exit`
  - `Payment Completed List` (`/htax/BPER/buildingPermisionPayList.do`) — 9-column clickable table (`Appl Unique Id`, `Appl No`, `Date of Application`, `Applicant Name`, `Plot No.`, `Sanction LayOut No.`, `Survey No.`, `Payment Date`, `Fee Paid`) → opens `/htax/BPER/viewBPerDetailsupload.do` (Personal/Location/Construction Details, Enclosures 1–17 `view` buttons, Approve/Reject/Revert, Upload Certificate, `Back` / `Submit` / `Exit`)
- **House Tax Assessments**
  - **Assessment**: `Create Assessment Details`, `Modify Assessment Details`, `View Assessment Details`
  - **Assessment Citizen List**: `Citizen Submitted List`, `List of Citizen to Upload Special Notice`
  - **Assessment Revision**: `Revision of Assessment Details`
  - **Assessment Confirmation**: `Field Inspection`, `Assessment Approval`, `Assessment Special Notice`, `Spl. Notice Acknowledgement`, `Assessment confirmation`
  - **Aadhaar Confirmation**: `Aadhaar Confirmation`
  - **Transactions**:
    - **BackLog Data**: `View Htax Back Log` (`/htax/HTAX/viewhtaxbacklogjsp.do`) — Radios: `Asmt No`, `Owner`, `Ward + Block + Door Number 1` + `Search` / `Exit` (**`🖨 A4 PDF` button enabled here**)
    - **Arrears**: `Create`, `View`, `Modify`, `Delete Htax Arrears`
    - **Rcpt Book Entry Collections**: `Rcpt Book Entry` (`/htax/HTAX/addRcptBookEntry.do`) — `Resource Type *` + `Resource Name *` (`House Tax` lookup or receipt entry form), plus `Tax Collection Approval` and `Non-Tax Collection Approval`
    - **Year End Process**: `Demand Computation`, `Closure of Registers`
  - **Registers**: `Demand Registers`, `Collection Register`, `Arrear Demand`
  - **Reports**: 22 report links (`Search Assessee Demand`, `Demand Collection Balance`, `Demand Notice`, `Reprint of Online Receipt`, etc.)
  - **Assessment Reports**: 6 status/pending links
  - **Aadhaar Seeding**: `Aadhaar Seeding`, `View Seeded Aadhaar Details`
- **`No Due Certificate`** (`/htax/HTAX/noduecert.do`) — Field: `Assessment No *` + `Submit` / `Exit` (**`🖨 A4 PDF` button enabled here**)
- **Building Mutations**: `Applications From Citizens`, `Payment Completed List`
- **Trade License**: `Trade License New`, `Trade License Renewal`, `Transactions`, `Reports / Queries`
- **Cell Tower**: `Cell Tower New`, `Cell Tower Renewal`
- **Applications Status**: 8 status pages (`Layout Permissions`, `Building Permissions`, `House Tax Assessments`, `Building Mutations`, `Trade License New`, `Trade License Renewal`, `Cell Tower New`, `Cell Tower Renewal`)
- **`Property Tax Payment Report`** (`/htax/AssessmentReportGP.jsp`)
- **`Meeseva Transactions GP Report`** (`/htax/GPMSevaTransRep.do`)

## Controls Behavior
- **`Open Web` ↔ `Native View`** + **`Logout`** appear consistently on every screen inside `EpanchayatHub` (and `JalasiriPortal`).
- **`🖨 A4 PDF`** appears **only** on **`View Htax Back Log` (Backlog Data)** and **`No Due Certificate`**.
- Official portal downloads (e.g., `Download Certificate`) use Android `DownloadManager` with the active session cookie.
