# Demand Register Gram Panchayat

Demand Register is an Android app for Gram Panchayat staff who maintain village demand registers. It helps staff find household records, record payments and receipts, and see which demands are still unpaid. Staff can work with Excel files on their phones or use Cloud Firestore to share a register across authorized devices.

[Project website](https://sasydasari143-eng.github.io/demand-register/) · [Latest Android release](https://github.com/sasydasari143-eng/demand-register/releases/latest)

![Design preview of the Panchayat profile and household search](docs/images/profile-and-search.png)

*Design previews show sample records and the Telugu-language interface.*

## What staff can do

| Task | How Demand Register helps |
| --- | --- |
| Look up a household | Search local Excel workbooks or Firestore by owner name, house number, or part of a record value. |
| Record a collection | Enter paid status, receipt book number, amount paid, arrears, and mobile number. Matching household records can be updated across sources when signed in. |
| Review collections and arrears | Open paid and unpaid reports for online or offline demand. The paid report shows recorded collections and the demand total separately. |
| Share a register | Sign in to Firebase and import a phone-selected Excel workbook into Firestore as online or offline demand. |
| Remove a cloud import | Re-enter your Firebase credentials, select a workbook, and confirm permanent deletion. Matching online and offline rows and their change history are removed from Firestore. The original Excel file stays on the phone. |
| Review layout applications | Under e-Panchayat Reports, open Layout Report below Trade License TLR Report. The app preloads the Telangana GP dashboard for your profile. Sync Now refreshes this report. Export the five displayed fields to Excel or PDF. |
| Export cloud records | Save a CSV file that can be opened in Excel or Google Sheets. |

## App previews

### Firestore search and staff sign-in

![Design preview of Firestore search and staff sign-in](docs/images/firestore-sign-in.png)

### Paid and unpaid reports

![Design preview of the report menu and the paid and unpaid lists](docs/images/paid-and-unpaid-reports.png)

## Getting started

1. Open the project in Android Studio and let Gradle sync. The app supports Android 7.0 and later.
2. Open the app and sign in, create a Firebase account, or skip to work with local Excel files. Then enter the Panchayat secretary, village, mandal, and district.
3. For local use, add an Excel workbook in `.xlsx` format. For shared use, configure Firebase, sign in, and open the Firestore import screen.

To build a debug APK from this repository on Windows, run:

```powershell
.\gradlew.bat assembleDebug
```

The APK is generated at `app/build/outputs/apk/debug/app-debug.apk`.

## Configure Firebase for a shared register

1. Register the Android package `com.example.demandregistersearch` in your Firebase project and put its `google-services.json` in `app/`.
2. Enable Cloud Firestore and Firebase Authentication with Email/Password. New accounts access only their own data, under their Firebase user ID. If you have a legacy shared register, replace the example legacy account email in `firestore.rules` and the legacy account constant in `MainActivity.java` before deploying.
3. Publish the Firestore rules and indexes from this repository to your Firebase project.

```sh
firebase deploy --only firestore:rules,firestore:indexes --project YOUR_FIREBASE_PROJECT_ID
```

Use the same Firebase account and the same village, mandal, and district spelling on every device that should share the register. If old cloud records do not appear in indexed search, re-import the workbook with the current app to populate its search data.

## Source layout

- [Android app source](app/src/main/)
- [Firestore access rules](firestore.rules)
- [Firestore query indexes](firestore.indexes.json)
- [Gradle build configuration](app/build.gradle)
