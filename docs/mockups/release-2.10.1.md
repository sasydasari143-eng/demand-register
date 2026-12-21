# Demand Register 2.10.1

- Added `VillageMatch` and `VillageChoice` to match Gram Panchayat names within a verified mandal across Telugu/English spelling variations (e.g., `లక్ష్మాపూర్` / `Laxmapur` / `Lakshmapur`, `మక్తా` / `Makhta` / `Makta` / `Maktha`, `ఎం` / `M.`), abbreviated prefixes, and joined words.
- When more than one village matches in a mandal, the app prompts you to select the exact GP and remembers the verified `id + name` selection for that profile and source.
- Integrated shared GP matching and selection dialogs across:
  - House Tax Assessee Portal autofill (`HouseTaxPortal`, `house-tax-autofill.js`)
  - House Tax Calculator and revenue village dropdown (`HouseTaxCalc`, `MainActivity`)
  - GP Property Tax Standards (`GpTaxStandards`, `MainActivity`)
  - Registration Land Unit Rates (`MainActivity`, reusing legacy saved village mappings when valid)
  - EPMIS reports with LGD code check and duplicate-row guard (`EpmisSource`, `MainActivity`)
  - Labour Attendance GP selection with duplicate row indicators (`AttendanceGpMatch`, `AttendanceReports`)
  - TLR, Layout, and application report navigation (`TlrSource`, `MainActivity`), storing and re-verifying `verifiedGp` via the official dashboard flow.
- Added `VillageMatchTest` unit tests covering mandal candidate matching, Telugu transliteration, ambiguity handling, and saved-choice re-verification.

Android version code 46 (versionName `2.10.1`). Signed with the permanent release key matching `v2.10`.
