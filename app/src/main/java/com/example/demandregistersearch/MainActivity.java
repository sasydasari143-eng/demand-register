package com.example.demandregistersearch;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.AssetFileDescriptor;
import android.database.Cursor;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.OpenableColumns;
import android.util.Xml;
import android.view.Gravity;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.*;

import org.json.JSONArray;
import org.json.JSONObject;
import org.xmlpull.v1.XmlPullParser;

import com.google.firebase.FirebaseApp;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.EmailAuthProvider;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FieldPath;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.ListenerRegistration;
import com.google.firebase.firestore.QuerySnapshot;
import com.google.firebase.firestore.WriteBatch;
import com.google.android.gms.tasks.Task;
import com.google.android.gms.tasks.Tasks;

import java.io.*;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.file.Files;
import java.util.*;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;
import java.util.zip.ZipInputStream;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.nio.charset.StandardCharsets;

public class MainActivity extends Activity {
    private static final int DEFAULT_APP_COLOR = 0xff18694c;
    private static final String APPEARANCE = "appearance";
    private boolean darkTheme;

    private static final int SAVE_REPORT = 4202;
    private static final int FIRST_STORAGE_PERMISSION = 4214;
    private static final int FIRST_NOTIFICATION_PERMISSION = 4215;
    private static final String PROFILE_LGD = "profile_lgd";
    private final OfficialReportPreload reportPreload = new OfficialReportPreload();
    private String preloadProfile = "";
    private LinearLayout preloadedHouseTax;
    private HouseTaxPortal preloadedHouseTaxPortal;
    private String preloadedHouseTaxProfile = "";
    private android.webkit.WebView tlrTableView;
    private android.webkit.WebView tlrDashboardView;
    private ReportData pendingReportExport;
    private boolean exportAsPdf;
    private Runnable reportBack;

    private static final String XLSX_MIME = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";
    private static final int BACK_TOOLBAR_TOP_PADDING_DP = 20;
    private static final int PICK_XLSX = 4101;
    private static final int CREATE_FIRESTORE_REPORT = 4102;
    private static final int PICK_FIRESTORE_XLSX = 4103;
    private static final int WEB_FILE_CHOOSER = 4105;
    private android.webkit.ValueCallback<Uri[]> pendingWebFileCallback;
    private static final String PROFILE_SECRETARY = "profile_secretary";
    private static final String PROFILE_VILLAGE = "profile_village";
    private static final String PROFILE_MANDAL = "profile_mandal";
    private static final String PROFILE_DISTRICT = "profile_district";
    private static final String PROFILE_STATE = "profile_state";
    private static final int SOURCE_EXCEL = 0;
    private static final int SOURCE_FIRESTORE = 1;
    private static final int SOURCE_ALL = 2;
    private static final String PREF_SEARCH_SOURCE = "search_source";
    private static final String PREF_FIRESTORE_DEMAND_FILTER = "firestore_demand_filter";
    private static final int CLOUD_IMPORT_BATCH_SIZE = 25;
    private static final int CLOUD_DELETE_BATCH_SIZE = 20;
    private static final int CLOUD_HISTORY_DELETE_BATCH_SIZE = 200;
    private static final int CLOUD_PAYMENT_SYNC_BATCH_SIZE = 200;
    private static final String LEGACY_FIRESTORE_ACCOUNT_EMAIL = "staff@example.com";
    private static final String BLANK_HEADER_PREFIX = "_blank_header_col_";
    private final ArrayList<Book> books = new ArrayList<>();
    private LinearLayout results;
    private EditText search;
    private TextView status;
    private int selectedBook = -1; // -1 means search every uploaded workbook
    private SharedPreferences prefs;
    private boolean excelSetupRequired;
    private int selectedSource = SOURCE_FIRESTORE;
    private String firestoreDemandFilter = "All";
    private FirebaseAuth firebaseAuth;
    private FirebaseFirestore cloudDb;
    private ListenerRegistration cloudListener;
    private String cloudListenerDemandFilter = "";
    private Book cloudBook;
    private boolean cloudLoading;
    private static final int FIRESTORE_SEARCH_TERM_MAX_LENGTH = 32;
    private static final int FIRESTORE_SEARCH_SUBSTRING_LIMIT = 2500;
    private String activeFirestoreSearch = "";
    private int firestoreSearchGeneration;
    private final ArrayList<SearchHit> firestoreSearchHits = new ArrayList<>();
    private Boolean pendingDemandReport;
    private String pendingDemandReportType = "";
    private boolean firebaseConfigured;
    private String pendingCloudReport = "";
    private View mainScreenView;
    private View currentScreenView;
    private Runnable currentPageBackAction;
    private View menuScreenView;
    private MenuSection openMenuSection;

    private enum MenuSection {
        DCB_REPORT("DCB రిపోర్ట్"),
        DATA_SOURCE("డేటా సోర్స్"),
        FIRESTORE_DEMAND("ఫైర్‌స్టోర్ డిమాండ్ సోర్స్"),
        REPORTS("రిపోర్ట్స్"),
        EXCEL_FILES("ఎక్సెల్ ఫైళ్లు"),
        FIREBASE("ఫైర్‌బేస్ / ఫైర్‌స్టోర్"),
        ERROR_REPORT("Error Report"),
        EPANCHAYAT_REPORTS("e-Panchayat Reports"),
        LABOUR_ATTENDANCE("Labour Attendance"),
        TLR("Trade License TLR Report", "TLR"),
        LAYOUT("Layout Report", "LP"),
        MUTATION("Mutation Report", "MP"),
        ASSESSMENT("House Tax Assessment Report", "AS"),
        BUILDING_PERMISSION("Building Permission", "BP"),
        EPMIS("EPMIS Report"),
        HOUSE_TAX("House Tax Assessee Details"),
        JALASIRI("జలసిరి వర్క్స్ ఎంట్రీ"),
        EPANCHAYAT_SITE("ePanchayat Site"),
        CITIZEN_SERVICES("Citizen Services / సిటిజన్ సర్వీసెస్"),
        SETTINGS("Settings");

        final String title;
        final String service;

        MenuSection(String title) {
            this(title, null);
        }

        MenuSection(String title, String service) {
            this.title = title;
            this.service = service;
        }

        boolean cachedDashboard() {
            return this == TLR || this == LAYOUT;
        }

        boolean underDcbReport() {
            return this == DATA_SOURCE || this == FIRESTORE_DEMAND
                    || this == EXCEL_FILES || this == FIREBASE || this == ERROR_REPORT;
        }

        String dashboardLabel() {
            return this == TLR ? "TLR" : "Layout";
        }

        String cachePrefix() {
            return service.toLowerCase(Locale.ROOT) + "_";
        }
    }
    private View menuExcelStatusCard;
    private TextView menuExcelStatus;
    private ProgressBar menuExcelProgress;
    private String excelUploadStatusText = "";
    private boolean excelUploadInProgress;
    private View firestoreImportScreen;
    private TextView firestoreImportStatus;
    private TextView firestoreImportUploadButton;
    private ProgressBar firestoreImportProgress;
    private CheckBox firestoreImportSelectAll;
    private final ArrayList<FirestoreImportChoice> firestoreImportChoices = new ArrayList<>();
    private boolean firestoreImportInProgress;
    private boolean cloudDeleteInProgress;
    private boolean firestoreSelectionSync;
    private LinearLayout firestoreDeleteWorkbookList;
    private TextView firestoreDeleteStatus;
    private ProgressBar firestoreDeleteProgress;
    private TextView firestoreDeleteWorkbookButton;
    private TextView firestoreDeleteRecordButton;
    private CheckBox firestoreDeleteSelectAll;
    private final ArrayList<CloudDeleteRecord> firestoreDeleteRecords = new ArrayList<>();
    private final HashSet<String> selectedCloudWorkbooks = new HashSet<>();
    private final HashSet<String> selectedCloudRecordIds = new HashSet<>();
    private String firestoreDeleteType = "Online";
    private boolean workbookSelectionSync;

    // Exact 10 fixed column headers specified by user
    private static final String[] FIXED_COLUMN_NAMES = {
        "S.NO",
        "ASMTNo",
        "House Number",
        "Owner Name",
        "Father/Husband name",
        "Arrears",
        "House Tax",
        "Library Cess",
        "Lighting Tax (5 %)",
        "Total"
    };
    private static final String[] FIXED_COLUMN_NAMES_WITH_MOBILE = {
        "S.NO",
        "ASMTNo",
        "House Number",
        "Owner Name",
        "Father/Husband name",
        "Mobile Number",
        "Arrears",
        "House Tax",
        "Library Cess",
        "Lighting Tax (5 %)",
        "Total"
    };

    private static class Book {
        String name, file, sourceUri;
        JSONArray rows;
        ArrayList<String> headers;
        boolean firestore;
        String collectionPath;
        Book(String n, String f, JSONArray r, ArrayList<String> h) { name=n; file=f; rows=r; headers=h; }
    }

    private static class SearchHit {
        final JSONObject record;
        final Book book;
        String sourceLabel;
        SearchHit(JSONObject r, Book b) { record=r; book=b; sourceLabel=""; }
    }

    private static class FirestoreImportChoice {
        final Book book;
        final CheckBox checkbox;
        final Spinner demandType;
        FirestoreImportChoice(Book b, CheckBox c, Spinner s) { book=b; checkbox=c; demandType=s; }
    }

    private static class CloudDeleteRecord {
        final String id;
        final String workbook;
        final String demandType;
        final String row;
        final Map<String,Object> fields;
        CloudDeleteRecord(String documentId, String sourceWorkbook, String type, String sourceRow, Map<String,Object> rowFields) {
            id=documentId; workbook=sourceWorkbook; demandType=type; row=sourceRow; fields=rowFields;
        }
    }

    private UpdatePrompt updatePrompt;

    @Override public void onCreate(Bundle state) {
        CrashReports.install(this);
        PortalSession.init(this);
        SharedPreferences appearance = getSharedPreferences(APPEARANCE, MODE_PRIVATE);
        darkTheme = appearance.getBoolean("dark", false);
        if (darkTheme) setTheme(R.style.AppThemeDark);
        super.onCreate(state);
        getWindow().setStatusBarColor(uiFill(Color.WHITE));
        getWindow().setNavigationBarColor(uiFill(Color.WHITE));
        int flags = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            flags |= View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
        }
        getWindow().getDecorView().setSystemUiVisibility(darkTheme ? 0 : flags);

        prefs = getSharedPreferences("uploaded_books", MODE_PRIVATE);
        selectedSource = prefs.getInt(PREF_SEARCH_SOURCE, SOURCE_FIRESTORE);
        firestoreDemandFilter = prefs.getString(PREF_FIRESTORE_DEMAND_FILTER,"All");
        if(!"Online".equals(firestoreDemandFilter) && !"Offline".equals(firestoreDemandFilter) && !"All".equals(firestoreDemandFilter)) firestoreDemandFilter="All";
        prefs.edit().putString(PREF_FIRESTORE_DEMAND_FILTER,firestoreDemandFilter).apply();
        // Migrate saved choices once: old 2 was Google Sheet; old 3 was All.
        if (!prefs.getBoolean("source_choice_migrated_no_google", false)) {
            if (selectedSource == 2) selectedSource = SOURCE_FIRESTORE;
            else if (selectedSource == 3) selectedSource = SOURCE_ALL;
            prefs.edit().putBoolean("source_choice_migrated_no_google", true).apply();
        }
        if (selectedSource < SOURCE_EXCEL || selectedSource > SOURCE_ALL) selectedSource = SOURCE_FIRESTORE;
        prefs.edit().putInt(PREF_SEARCH_SOURCE, selectedSource).apply();
        updatePrompt = new UpdatePrompt(this);
        ReleaseUpdates.schedule(this);
        initializeFirebaseIfAvailable();
        loadSavedBooks();
        if (!hasProfile()) {
            showProfileSetup();
        } else {
            buildScreen();
            if (state != null) {
                String query = state.getString("search_query", "");
                if (search != null && !query.isEmpty()) {
                    search.setText(query);
                    runSearch();
                }
                if (state.getBoolean("settings_open")) showMenu(MenuSection.SETTINGS);
            }
        }
        getWindow().getDecorView().post(this::requestInitialPermissions);
    }

    private void requestInitialPermissions() {
        if (isFinishing() || isDestroyed()) return;
        if (Build.VERSION.SDK_INT <= 28 && !prefs.getBoolean("initial_storage_permission_prompted", false)) {
            prefs.edit().putBoolean("initial_storage_permission_prompted", true).apply();
            if (checkSelfPermission(android.Manifest.permission.WRITE_EXTERNAL_STORAGE)
                    != android.content.pm.PackageManager.PERMISSION_GRANTED) {
                requestPermissions(new String[]{android.Manifest.permission.WRITE_EXTERNAL_STORAGE},
                        FIRST_STORAGE_PERMISSION);
            }
        }
        if (Build.VERSION.SDK_INT >= 33 && !prefs.getBoolean("initial_permissions_prompted", false)) {
            prefs.edit().putBoolean("initial_permissions_prompted", true).apply();
            if (checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)
                    != android.content.pm.PackageManager.PERMISSION_GRANTED) {
                requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS},
                        FIRST_NOTIFICATION_PERMISSION);
            }
        }
    }

    private void showCrashReport() {
        String report = CrashReports.read(this);
        AlertDialog.Builder dialog = new AlertDialog.Builder(this).setTitle("Crash Report")
                .setMessage(report.isEmpty() ? "No crash report saved yet. Reopen the app after it closes unexpectedly." : report)
                .setNegativeButton("Close", null);
        if (!report.isEmpty()) {
            dialog.setPositiveButton("Share", (view, which) -> startActivity(Intent.createChooser(
                    new Intent(Intent.ACTION_SEND).setType("text/plain")
                            .putExtra(Intent.EXTRA_TEXT, report), "Share crash report")));
            dialog.setNeutralButton("Save", (view, which) -> saveCrashReport(report));
        }
        dialog.show();
    }

    private void saveCrashReport(String report) {
        try {
            String location = CrashReports.export(this, report);
            Toast.makeText(this, "Crash report saved to " + location + ".", Toast.LENGTH_LONG).show();
        } catch (IOException | RuntimeException error) {
            Toast.makeText(this, "Could not export the crash report. You can still share it.",
                    Toast.LENGTH_LONG).show();
        }
    }

    @Override protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        state.putBoolean("settings_open", isMenuScreenOpen() && openMenuSection == MenuSection.SETTINGS);
        if (search != null) state.putString("search_query", search.getText().toString());
    }

    private void showAccountEntry(boolean creatingAccount) {
        ScrollView page = new ScrollView(this);
        page.setFillViewport(true);
        page.setBackgroundColor(uiFill(Color.rgb(244,248,245)));
        applySafeWindowInsets(page,20,24,18);
        LinearLayout form = new LinearLayout(this);
        form.setOrientation(LinearLayout.VERTICAL);
        page.addView(form);
        TextView heading = label(creatingAccount ? "కొత్త ఫైర్‌బేస్ ఖాతా" : "డిమాండ్ రిజిస్టర్",25,Color.rgb(24,92,65),true);
        form.addView(heading);
        TextView intro = label(creatingAccount ? "మీ సొంత క్లౌడ్ రిజిస్టర్ కోసం ఇమెయిల్ ఖాతాను సృష్టించండి." : "ఫైర్‌స్టోర్ కోసం సైన్ ఇన్ చేయండి. ఫోన్‌లోని ఎక్సెల్ ఫైళ్ల కోసం స్కిప్ చేయవచ్చు.",15,Color.rgb(46,66,56),false);
        intro.setPadding(0,dp(8),0,dp(22));
        form.addView(intro);

        EditText email = addProfileField(form,"ఇమెయిల్","ఇమెయిల్ నమోదు చేయండి","");
        email.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS);
        EditText password = addProfileField(form,"పాస్‌వర్డ్","పాస్‌వర్డ్ నమోదు చేయండి","");
        password.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD);
        TextView message = label("",14,Color.rgb(160,45,45),false);
        form.addView(message);
        TextView submit = createFirestoreDeleteButton(creatingAccount ? "ఖాతా సృష్టించండి" : "సైన్ ఇన్ చేసి కొనసాగించండి",true);
        form.addView(submit,new LinearLayout.LayoutParams(-1,-2));
        TextView switchMode = addFormItem(form, creatingAccount ? "సైన్ ఇన్‌కు తిరిగి వెళ్లండి" : "కొత్త ఖాతా సృష్టించండి",
                () -> showAccountEntry(!creatingAccount));
        TextView skip = addFormItem(form,"స్కిప్",() -> {
            selectExcelSource();
            if (hasProfile()) buildScreen();
            else showProfileSetup();
        });
        showFullScreenPage(page,null);
        submit.setOnClickListener(v -> {
            if (firebaseAuth == null) {
                message.setText("ఫైర్‌బేస్ అమరికలు అందుబాటులో లేవు. స్కిప్ ద్వారా కొనసాగవచ్చు.");
                return;
            }
            String address = email.getText().toString().trim();
            String secret = password.getText().toString();
            if (address.isEmpty() || secret.isEmpty()) {
                message.setText("ఇమెయిల్, పాస్‌వర్డ్ రెండూ నమోదు చేయండి.");
                return;
            }
            if (creatingAccount && secret.length() < 6) {
                password.setError("కనీసం ఆరు అక్షరాల పాస్‌వర్డ్ ఇవ్వండి.");
                return;
            }
            submit.setEnabled(false);
            skip.setEnabled(false);
            switchMode.setEnabled(false);
            message.setText("");
            (creatingAccount ? firebaseAuth.createUserWithEmailAndPassword(address,secret)
                    : firebaseAuth.signInWithEmailAndPassword(address,secret)).addOnCompleteListener(this, task -> {
                if (currentScreenView != page) {
                    if (task.isSuccessful()) firebaseAuth.signOut();
                    return;
                }
                submit.setEnabled(true);
                skip.setEnabled(true);
                switchMode.setEnabled(true);
                if (!task.isSuccessful()) {
                    message.setText(creatingAccount ? "ఖాతా సృష్టించలేకపోయాం. ఇమెయిల్, పాస్‌వర్డ్, ఇంటర్నెట్‌ను తనిఖీ చేయండి."
                            : "సైన్ ఇన్ కాలేదు. ఖాతా వివరాలు, ఇంటర్నెట్‌ను తనిఖీ చేయండి.");
                    return;
                }
                password.setText("");
                selectedSource = SOURCE_FIRESTORE;
                prefs.edit().putInt(PREF_SEARCH_SOURCE, selectedSource).apply();
                ((InputMethodManager)getSystemService(Context.INPUT_METHOD_SERVICE))
                        .hideSoftInputFromWindow(submit.getWindowToken(),0);
                if (hasProfile()) buildScreen();
                else showProfileSetup();
            });
        });
    }

    private void initializeFirebaseIfAvailable() {
        try {
            FirebaseApp app = FirebaseApp.getInstance();
            firebaseAuth = FirebaseAuth.getInstance(app);
            cloudDb = FirebaseFirestore.getInstance(app);
            firebaseConfigured = true;
        } catch (IllegalStateException notConfigured) {
            firebaseAuth = null;
            cloudDb = null;
            firebaseConfigured = false;
        }
    }

    private int mixColor(int base, int tint, float amount) {
        return Color.rgb(
                Math.round(Color.red(base) + (Color.red(tint) - Color.red(base)) * amount),
                Math.round(Color.green(base) + (Color.green(tint) - Color.green(base)) * amount),
                Math.round(Color.blue(base) + (Color.blue(tint) - Color.blue(base)) * amount));
    }

    private int uiFill(int color) {
        if (Color.alpha(color) == 0) return color;
        int green = Color.green(color);
        boolean branded = green - Color.red(color) >= 8 && green - Color.blue(color) >= 4;
        if (darkTheme && Color.luminance(color) > .48f) {
            return mixColor(0xff181a1b, branded ? DEFAULT_APP_COLOR : color, .14f);
        }
        return color;
    }

    private int contrastAccent() {
        return Color.luminance(DEFAULT_APP_COLOR) > .18f ? mixColor(DEFAULT_APP_COLOR, Color.BLACK, .44f) : DEFAULT_APP_COLOR;
    }

    private int uiText(int color) {
        if (color == Color.WHITE) return color;
        boolean branded = Color.green(color) - Color.red(color) >= 8
                && Color.green(color) - Color.blue(color) >= 4;
        if (darkTheme) return branded ? mixColor(DEFAULT_APP_COLOR, Color.WHITE, .70f) : mixColor(color, Color.WHITE, .75f);
        return color;
    }

    private GradientDrawable shape(int color, int radius, int stroke) {
        GradientDrawable d = new GradientDrawable(); d.setColor(uiFill(color)); d.setCornerRadius(radius);
        if (stroke != 0) d.setStroke(1, uiFill(stroke)); return d;
    }
    private TextView label(String s, int size, int color, boolean bold) {
        TextView t = new TextView(this); t.setText(s); t.setTextSize(size); t.setTextColor(uiText(color));
        if (bold) t.setTypeface(Typeface.DEFAULT, Typeface.BOLD); return t;
    }
    private ImageView createEditIcon(){
        ImageView icon=new ImageView(this); icon.setImageResource(R.drawable.ic_edit);
        icon.setScaleType(ImageView.ScaleType.CENTER_INSIDE); icon.setPadding(dp(9),dp(9),dp(9),dp(9));
        icon.setBackground(shape(Color.rgb(232,245,237),dp(12),Color.rgb(204,225,211)));
        icon.setContentDescription("Edit Owner Name and Father/Husband name");
        icon.setClickable(true); icon.setFocusable(true);
        return icon;
    }
    private ImageView createExcelDeleteIcon(String workbookName){
        ImageView icon=new ImageView(this); icon.setImageResource(R.drawable.ic_delete);
        icon.setScaleType(ImageView.ScaleType.CENTER_INSIDE); icon.setPadding(dp(10),dp(10),dp(10),dp(10));
        icon.setBackground(shape(Color.rgb(255,239,239),dp(12),Color.rgb(244,211,211)));
        icon.setContentDescription("Delete Excel file "+workbookName);
        icon.setClickable(true); icon.setFocusable(true);
        return icon;
    }
    private int dp(float v) { return (int)(v * getResources().getDisplayMetrics().density + .5f); }

    private void applySafeWindowInsets(View view,int horizontalDp,int minTopDp,int minBottomDp){
        view.setOnApplyWindowInsetsListener((target,insets)->{
            int top=Math.max(dp(minTopDp),insets.getSystemWindowInsetTop()+dp(6));
            int bottom=Math.max(dp(minBottomDp),insets.getSystemWindowInsetBottom()+dp(4));
            target.setPadding(dp(horizontalDp),top,dp(horizontalDp),bottom);
            return insets;
        });
        view.requestApplyInsets();
    }

    private boolean hasProfile(){
        return !prefs.getString(PROFILE_SECRETARY,"").trim().isEmpty()
                && !prefs.getString(PROFILE_VILLAGE,"").trim().isEmpty()
                && !prefs.getString(PROFILE_MANDAL,"").trim().isEmpty()
                && !prefs.getString(PROFILE_DISTRICT,"").trim().isEmpty();
    }

    private EditText addProfileField(LinearLayout parent,String title,String hint,String value){
        LinearLayout group=new LinearLayout(this); group.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams groupParams=new LinearLayout.LayoutParams(-1,-2); groupParams.bottomMargin=dp(14);
        TextView fieldTitle=label(title,14,Color.rgb(46,66,56),true);
        fieldTitle.setPadding(dp(3),0,dp(3),dp(7)); group.addView(fieldTitle);
        EditText field=new EditText(this); field.setSingleLine(true); field.setTextSize(16);
        field.setTextColor(uiText(Color.rgb(34,48,41))); field.setHint(hint); field.setHintTextColor(uiText(Color.rgb(145,157,150)));
        field.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        field.setPadding(dp(16),dp(13),dp(16),dp(13)); field.setBackground(shape(Color.WHITE,dp(16),Color.rgb(218,229,221)));
        if(value!=null && !value.isEmpty()) field.setText(value);
        group.addView(field,new LinearLayout.LayoutParams(-1,dp(54)));
        parent.addView(group,groupParams);
        return field;
    }

    private void showProfileSetup(){
        LinearLayout root=new LinearLayout(this); root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(uiFill(Color.rgb(244,248,245))); root.setPadding(dp(20),dp(18),dp(20),dp(18));
        applySafeWindowInsets(root,20,18,18);

        LinearLayout brand=new LinearLayout(this); brand.setOrientation(LinearLayout.HORIZONTAL);
        brand.setGravity(Gravity.CENTER_VERTICAL); brand.setPadding(dp(4),dp(5),dp(4),dp(18));
        brand.addView(new PanchayatMarkView(this),new LinearLayout.LayoutParams(dp(48),dp(48)));
        LinearLayout brandText=new LinearLayout(this); brandText.setOrientation(LinearLayout.VERTICAL);
        TextView brandTitle=label("గ్రామ పంచాయతీ",18,Color.rgb(24,92,65),true);
        TextView brandSubtitle=label("ప్రాథమిక వివరాలు",13,Color.rgb(99,116,105),false);
        brandText.addView(brandTitle); brandText.addView(brandSubtitle);
        LinearLayout.LayoutParams brandTextParams=new LinearLayout.LayoutParams(0,-2,1); brandTextParams.leftMargin=dp(10);
        brand.addView(brandText,brandTextParams);
        ImageView emblem=new ImageView(this); emblem.setImageResource(R.drawable.telangana_emblem);
        emblem.setScaleType(ImageView.ScaleType.FIT_CENTER);
        brand.addView(emblem,new LinearLayout.LayoutParams(dp(48),dp(48)));
        root.addView(brand);

        ScrollView scroll=new ScrollView(this); scroll.setFillViewport(true);
        LinearLayout form=new LinearLayout(this); form.setOrientation(LinearLayout.VERTICAL);
        form.setPadding(dp(2),dp(4),dp(2),dp(14));
        TextView heading=label("మీ వివరాలు నమోదు చేయండి",21,Color.rgb(32,52,42),true);
        heading.setPadding(0,dp(3),0,dp(4)); form.addView(heading);
        TextView intro=label("ఈ వివరాలు యాప్ తెరిచిన ప్రతిసారీ పైభాగంలో కనిపిస్తాయి.",13,Color.rgb(105,120,111),false);
        intro.setPadding(0,0,0,dp(20)); form.addView(intro);

        EditText secretary=addProfileField(form,"పంచాయతీ కార్యదర్శి పేరు","పేరు నమోదు చేయండి",prefs.getString(PROFILE_SECRETARY,""));
        EditText village=addProfileField(form,"పనిచేసే గ్రామం పేరు","గ్రామం పేరు నమోదు చేయండి",prefs.getString(PROFILE_VILLAGE,""));
        EditText mandal=addProfileField(form,"పనిచేసే మండలం పేరు","మండలం పేరు నమోదు చేయండి",prefs.getString(PROFILE_MANDAL,""));
        EditText district=addProfileField(form,"పనిచేసే జిల్లా పేరు","జిల్లా పేరు నమోదు చేయండి",prefs.getString(PROFILE_DISTRICT,""));
        EditText state=addProfileField(form,"రాష్ట్రం","రాష్ట్రం నమోదు చేయండి",prefs.getString(PROFILE_STATE,"Telangana"));

        EditText lgd=addProfileField(form,"LGD Code","Enter Gram Panchayat LGD code",prefs.getString(PROFILE_LGD,""));
        lgd.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);

        TextView submit=label("సమర్పించండి",17,Color.WHITE,true); submit.setGravity(Gravity.CENTER);
        submit.setBackground(shape(Color.rgb(24,105,76),dp(17),0)); submit.setPadding(dp(16),dp(15),dp(16),dp(15));
        submit.setElevation(dp(2)); form.addView(submit,new LinearLayout.LayoutParams(-1,dp(54)));
        scroll.addView(form); root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        if (mainScreenView != null) showFullScreenPage(root,null);
        else { currentScreenView=root; setContentView(root); }

        submit.setOnClickListener(v->{
            String secretaryName=secretary.getText().toString().trim();
            String villageName=village.getText().toString().trim();
            String mandalName=mandal.getText().toString().trim();
            String districtName=district.getText().toString().trim();
            if(secretaryName.isEmpty()){ secretary.setError("కార్యదర్శి పేరు నమోదు చేయండి"); secretary.requestFocus(); return; }
            if(villageName.isEmpty()){ village.setError("గ్రామం పేరు నమోదు చేయండి"); village.requestFocus(); return; }
            if(mandalName.isEmpty()){ mandal.setError("మండలం పేరు నమోదు చేయండి"); mandal.requestFocus(); return; }
            if(districtName.isEmpty()){ district.setError("జిల్లా పేరు నమోదు చేయండి"); district.requestFocus(); return; }
            String stateName = state.getText().toString().trim();
            if(stateName.isEmpty()){ state.setError("రాష్ట్రం నమోదు చేయండి"); state.requestFocus(); return; }
            boolean saved=prefs.edit().putString(PROFILE_STATE,stateName)
                    .putString(PROFILE_SECRETARY,secretaryName).putString(PROFILE_VILLAGE,villageName)
                    .putString(PROFILE_MANDAL,mandalName).putString(PROFILE_DISTRICT,districtName)
                    .putString(PROFILE_LGD,lgd.getText().toString().trim()).commit();
            if(!saved){ Toast.makeText(this,"వివరాలు సేవ్ కాలేదు. మళ్లీ ప్రయత్నించండి.",Toast.LENGTH_LONG).show(); return; }
            ((InputMethodManager)getSystemService(Context.INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(submit.getWindowToken(),0);
            continueAfterProfile();
        });
    }

    private void continueAfterProfile(){
        excelSetupRequired = false;
        buildScreen();
    }

    private void showExcelSetup(){
        excelSetupRequired=true;
        LinearLayout root=new LinearLayout(this); root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.CENTER_HORIZONTAL); root.setBackgroundColor(uiFill(Color.rgb(244,248,245)));
        root.setPadding(dp(22),dp(20),dp(22),dp(20)); applySafeWindowInsets(root,22,20,20);

        LinearLayout brand=new LinearLayout(this); brand.setOrientation(LinearLayout.HORIZONTAL);
        brand.setGravity(Gravity.CENTER_VERTICAL); brand.setPadding(dp(4),dp(5),dp(4),dp(24));
        brand.addView(new PanchayatMarkView(this),new LinearLayout.LayoutParams(dp(48),dp(48)));
        LinearLayout brandText=new LinearLayout(this); brandText.setOrientation(LinearLayout.VERTICAL);
        brandText.addView(label("గ్రామ పంచాయతీ",18,Color.rgb(24,92,65),true));
        brandText.addView(label("Excel నమోదు",13,Color.rgb(99,116,105),false));
        LinearLayout.LayoutParams brandTextParams=new LinearLayout.LayoutParams(0,-2,1); brandTextParams.leftMargin=dp(10);
        brand.addView(brandText,brandTextParams);
        ImageView emblem=new ImageView(this); emblem.setImageResource(R.drawable.telangana_emblem);
        emblem.setScaleType(ImageView.ScaleType.FIT_CENTER); brand.addView(emblem,new LinearLayout.LayoutParams(dp(48),dp(48)));
        root.addView(brand,new LinearLayout.LayoutParams(-1,-2));

        LinearLayout card=new LinearLayout(this); card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(20),dp(22),dp(20),dp(20)); card.setBackground(shape(Color.WHITE,dp(20),Color.rgb(218,229,221)));
        TextView heading=label("Excel ఫైల్‌ను జోడించండి",21,Color.rgb(32,52,42),true);
        heading.setGravity(Gravity.CENTER); card.addView(heading);
        TextView message=label("ప్రొఫైల్ వివరాలు సేవ్ అయ్యాయి. యాప్‌లోకి వెళ్లే ముందు మీ Demand Excel (.xlsx) ఫైల్‌ను ఎంచుకోండి.",15,Color.rgb(92,108,98),false);
        message.setGravity(Gravity.CENTER); message.setPadding(0,dp(12),0,dp(20)); card.addView(message);
        TextView choose=label("Excel ఫైల్ ఎంచుకోండి",16,Color.WHITE,true); choose.setGravity(Gravity.CENTER);
        choose.setPadding(dp(14),dp(15),dp(14),dp(15)); choose.setBackground(shape(Color.rgb(24,105,76),dp(16),0));
        card.addView(choose,new LinearLayout.LayoutParams(-1,dp(54)));
        root.addView(card,new LinearLayout.LayoutParams(-1,-2));
        TextView required=label("Excel source ఎంచుకుంటే ముందుగా మీ ఫైల్ జోడించండి.",13,Color.rgb(105,120,111),false);
        required.setGravity(Gravity.CENTER); required.setPadding(dp(8),dp(18),dp(8),dp(6)); root.addView(required);
        TextView useCloud=label("లేదా Firestore Cloud ద్వారా కొనసాగండి",15,Color.rgb(24,92,65),true);
        useCloud.setGravity(Gravity.CENTER); useCloud.setPadding(dp(12),dp(14),dp(12),dp(14));
        useCloud.setBackground(shape(Color.WHITE,dp(16),Color.rgb(210,225,215)));
        root.addView(useCloud,new LinearLayout.LayoutParams(-1,dp(54)));
        choose.setOnClickListener(v->openPicker());
        useCloud.setOnClickListener(v->{
            selectedSource = SOURCE_FIRESTORE;
            prefs.edit().putInt(PREF_SEARCH_SOURCE, SOURCE_FIRESTORE).apply();
            excelSetupRequired = false; buildScreen();
            if (firebaseConfigured) activateFirestoreMode(true); else showFirebaseSetupMessage();
        });
        if (mainScreenView != null) showFullScreenPage(root,null);
        else { currentScreenView=root; setContentView(root); }
    }

    private void addProfileBanner(LinearLayout root){
        LinearLayout banner=new LinearLayout(this); banner.setOrientation(LinearLayout.HORIZONTAL);
        banner.setGravity(Gravity.CENTER_VERTICAL); banner.setPadding(dp(10),dp(10),dp(10),dp(10));
        banner.setBackground(shape(Color.WHITE,dp(18),Color.rgb(226,234,228)));
        banner.addView(new PanchayatMarkView(this),new LinearLayout.LayoutParams(dp(46),dp(46)));
        LinearLayout details=new LinearLayout(this); details.setOrientation(LinearLayout.VERTICAL);
        TextView village=label("గ్రామ పంచాయతీ: "+prefs.getString(PROFILE_VILLAGE,""),15,Color.rgb(24,92,65),true);
        TextView secretary=label("కార్యదర్శి: "+prefs.getString(PROFILE_SECRETARY,""),12,Color.rgb(56,73,63),false);
        TextView location=label("మండలం: "+prefs.getString(PROFILE_MANDAL,"")+"  ·  జిల్లా: "+prefs.getString(PROFILE_DISTRICT,""),12,Color.rgb(90,108,97),false);
        details.addView(village); details.addView(secretary); details.addView(location);
        LinearLayout.LayoutParams detailsParams=new LinearLayout.LayoutParams(0,-2,1); detailsParams.leftMargin=dp(9); detailsParams.rightMargin=dp(4);
        banner.addView(details,detailsParams);
        ImageView emblem=new ImageView(this); emblem.setImageResource(R.drawable.telangana_emblem);
        emblem.setScaleType(ImageView.ScaleType.FIT_CENTER);
        banner.addView(emblem,new LinearLayout.LayoutParams(dp(44),dp(44)));
        LinearLayout.LayoutParams bannerParams=new LinearLayout.LayoutParams(-1,-2); bannerParams.setMargins(dp(14),dp(12),dp(14),0);
        root.addView(banner,bannerParams);
    }

    private class PanchayatMarkView extends View {
        private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
        PanchayatMarkView(Context context){ super(context); setContentDescription("పంచాయతీరాజ్ చిహ్నం"); }
        @Override protected void onDraw(Canvas canvas){
            super.onDraw(canvas);
            float scale=Math.min(getWidth(),getHeight())/48f;
            canvas.save(); canvas.translate((getWidth()-48f*scale)/2f,(getHeight()-48f*scale)/2f); canvas.scale(scale,scale);
            paint.setStyle(Paint.Style.FILL); paint.setColor(Color.rgb(24,105,76)); canvas.drawCircle(24,24,23,paint);
            paint.setColor(Color.WHITE);
            Path roof=new Path(); roof.moveTo(8,19); roof.lineTo(24,9); roof.lineTo(40,19); roof.close(); canvas.drawPath(roof,paint);
            canvas.drawRect(11,19,37,22,paint);
            canvas.drawRect(13,22,35,34,paint);
            paint.setColor(Color.rgb(24,105,76));
            canvas.drawRect(16,23,18,33,paint); canvas.drawRect(22,23,24,33,paint); canvas.drawRect(28,23,30,33,paint); canvas.drawRect(34,23,36,33,paint);
            canvas.drawRect(20,28,28,34,paint);
            paint.setColor(Color.WHITE); canvas.drawRect(9,34,39,37,paint); canvas.drawRect(7,38,41,40,paint);
            canvas.restore();
        }
    }

    private void buildScreen() {
        LinearLayout root = new LinearLayout(this); root.setOrientation(LinearLayout.VERTICAL); root.setBackgroundColor(uiFill(Color.rgb(248,249,250)));
        applySafeWindowInsets(root,0,4,8);
        addProfileBanner(root);
        LinearLayout toolbar = new LinearLayout(this); toolbar.setGravity(Gravity.CENTER_VERTICAL); toolbar.setPadding(dp(14),dp(12),dp(14),dp(12));
        TextView menu = label("⋮", 30, Color.rgb(35,45,42), true); menu.setGravity(Gravity.CENTER); menu.setBackground(shape(Color.WHITE,dp(12),Color.rgb(230,233,232)));
        toolbar.addView(menu,new LinearLayout.LayoutParams(dp(46),dp(46)));
        LinearLayout searchBox = new LinearLayout(this); searchBox.setGravity(Gravity.CENTER_VERTICAL); searchBox.setPadding(dp(14),0,dp(6),0); searchBox.setBackground(shape(Color.WHITE,dp(16),Color.rgb(224,229,226)));
        LinearLayout.LayoutParams searchBoxParams = new LinearLayout.LayoutParams(0,-2,1); searchBoxParams.leftMargin=dp(10); toolbar.addView(searchBox,searchBoxParams);
        search = new EditText(this); search.setSingleLine(true); search.setTextSize(16); search.setHint("Search name, number or any word"); search.setHintTextColor(uiText(Color.rgb(145,151,148))); search.setBackgroundColor(Color.TRANSPARENT); search.setPadding(0,dp(14),0,dp(14)); search.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        searchBox.addView(search,new LinearLayout.LayoutParams(0,-2,1));
        TextView go = label("⌕",28,Color.WHITE,true); go.setGravity(Gravity.CENTER); go.setBackground(shape(Color.rgb(24,105,76),dp(12),0));
        searchBox.addView(go,new LinearLayout.LayoutParams(dp(44),dp(44)));
        root.addView(toolbar);

        status = label("",13,Color.rgb(95,105,100),false); status.setPadding(dp(18),dp(3),dp(18),dp(8)); status.setVisibility(View.GONE); root.addView(status);
        ScrollView scroll = new ScrollView(this); results = new LinearLayout(this); results.setOrientation(LinearLayout.VERTICAL); results.setPadding(dp(14),dp(4),dp(14),dp(20)); scroll.addView(results);
        FrameLayout searchBody = new FrameLayout(this);
        ImageView watermark = new ImageView(this);
        watermark.setImageResource(R.drawable.telangana_emblem);
        watermark.setScaleType(ImageView.ScaleType.FIT_CENTER);
        watermark.setAlpha(darkTheme ? 0.15f : 0.10f);
        watermark.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        searchBody.addView(watermark, new FrameLayout.LayoutParams(dp(184), dp(184), Gravity.CENTER));
        searchBody.addView(scroll, new FrameLayout.LayoutParams(-1, -1));
        results.setOnHierarchyChangeListener(new android.view.ViewGroup.OnHierarchyChangeListener() {
            @Override public void onChildViewAdded(View parent, View child) {
                watermark.setVisibility(View.INVISIBLE);
            }

            @Override public void onChildViewRemoved(View parent, View child) {
                watermark.setVisibility(((android.view.ViewGroup) parent).getChildCount() == 0
                        ? View.VISIBLE : View.INVISIBLE);
            }
        });
        root.addView(searchBody, new LinearLayout.LayoutParams(-1, 0, 1));
        TextView footer=label("Copyright © Designed by D Praveen Kumar, Mobile Number 990859 5543",12,Color.rgb(91,108,99),false);
        footer.setGravity(Gravity.CENTER); footer.setPadding(dp(12),dp(9),dp(12),dp(9));
        footer.setBackgroundColor(uiFill(Color.WHITE)); footer.setMinimumHeight(dp(42));
        root.addView(footer,new LinearLayout.LayoutParams(-1,-2));
        mainScreenView = root;
        currentScreenView = root;
        currentPageBackAction = null;
        setContentView(root);

        menu.setOnClickListener(v -> showMenu());
        go.setOnClickListener(v -> runSearch());
        search.setOnEditorActionListener((v, action, event) -> { if(action==EditorInfo.IME_ACTION_SEARCH){ runSearch(); return true;} return false; });
        search.addTextChangedListener(new android.text.TextWatcher() {
            @Override public void beforeTextChanged(CharSequence text, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence text, int start, int before, int count) {
                if (text.toString().trim().isEmpty()) clearSearchResults();
            }
            @Override public void afterTextChanged(android.text.Editable text) {}
        });
        status.setText(String.format(Locale.ROOT, "%d Excel file(s) ready", books.size()));
        if (selectedSource == SOURCE_FIRESTORE || selectedSource == SOURCE_ALL) {
            status.setVisibility(View.VISIBLE);
            status.setText(selectedSource == SOURCE_ALL ? "All sources · Excel + Firestore · Firestore filter: "+firestoreDemandFilter : "Firebase Firestore · "+firestoreDemandFilter+" demand");
            if (firebaseConfigured) activateFirestoreMode(false);
        }
    }

    private void showFullScreenPage(View page, Runnable onBack) {
        currentScreenView = page;
        currentPageBackAction = onBack;
        setContentView(page);
    }

    private void returnToMainScreen() {
        Runnable onBack = currentPageBackAction;
        currentPageBackAction = null;
        if (onBack != null) onBack.run();
        if (mainScreenView != null) {
            currentScreenView = mainScreenView;
            setContentView(mainScreenView);
        }
    }

    @Override public void onBackPressed() {
        if (reportBack != null) {
            Runnable back = reportBack;
            reportBack = null;
            back.run();
            return;
        }
        if (isMenuScreenOpen() && openMenuSection != null) {
            if (openMenuSection.underDcbReport()) {
                showMenu(MenuSection.DCB_REPORT);
            } else {
                showMenu(openMenuSection.service != null || openMenuSection == MenuSection.EPMIS
                        ? MenuSection.EPANCHAYAT_REPORTS : null);
            }
            return;
        }
        if (mainScreenView != null && currentScreenView != null && currentScreenView != mainScreenView) {
            returnToMainScreen();
            return;
        }
        if (currentScreenView == mainScreenView && search != null && search.length() > 0) {
            search.setText("");
            search.clearFocus();
            return;
        }
        super.onBackPressed();
    }

    private void selectSource(int next, boolean promptForLogin) {
        if (next < SOURCE_EXCEL || next > SOURCE_ALL) return;
        boolean changed = next != selectedSource;
        selectedSource = next;
        prefs.edit().putInt(PREF_SEARCH_SOURCE, selectedSource).apply();
        if (changed && results != null) results.removeAllViews();
        if (selectedSource == SOURCE_EXCEL) {
            stopFirestoreListener();
            if (books.isEmpty()) { showExcelSetup(); return; }
            status.setVisibility(View.VISIBLE);
            status.setText(String.format(Locale.ROOT, "Excel selected · %d file(s) ready", books.size()));
        } else if (selectedSource == SOURCE_FIRESTORE) {
            status.setVisibility(View.VISIBLE);
            status.setText("Firebase Firestore · "+firestoreDemandFilter+" demand");
            activateFirestoreMode(promptForLogin);
        } else {
            status.setVisibility(View.VISIBLE);
            status.setText("All sources · Excel + Firestore · Firestore filter: "+firestoreDemandFilter);
            activateFirestoreMode(false);
        }
        if (search != null && !search.getText().toString().trim().isEmpty()) runSearch();
    }

    private TextView addMenuItem(LinearLayout panel, String text, Runnable action) {
        return addActionTile(panel, text.trim(), R.drawable.report_epmis, action);
    }

    private TextView addActionTile(LinearLayout panel, String title, int icon, Runnable action) {
        ReportMenuDesign design = new ReportMenuDesign(this, darkTheme);
        TextView tile = design.tile(title, icon, action);
        design.addTile(panel, tile);
        return tile;
    }

    private TextView addFormItem(LinearLayout panel, String text, Runnable action) {
        TextView item = label(text, 15, Color.rgb(43, 66, 54), true);
        item.setGravity(Gravity.CENTER_VERTICAL);
        item.setPadding(dp(10), dp(9), dp(10), dp(9));
        item.setBackground(shape(Color.WHITE, dp(10), Color.rgb(235, 240, 236)));
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.topMargin = dp(5);
        panel.addView(item, params);
        item.setOnClickListener(v -> action.run());
        return item;
    }

    private boolean isMenuScreenOpen() {
        return menuScreenView != null && currentScreenView == menuScreenView;
    }

    private void updateMenuExcelStatus() {
        if (menuExcelStatusCard != null) {
            menuExcelStatusCard.setVisibility(excelUploadStatusText.isEmpty() && !excelUploadInProgress ? View.GONE : View.VISIBLE);
        }
        if (menuExcelStatus != null) {
            menuExcelStatus.setText(excelUploadStatusText);
            menuExcelStatus.setVisibility(excelUploadStatusText.isEmpty() ? View.GONE : View.VISIBLE);
        }
        if (menuExcelProgress != null) {
            menuExcelProgress.setVisibility(excelUploadInProgress ? View.VISIBLE : View.GONE);
        }
    }

    private void showMenu() {
        showMenu(null);
    }

    private void showMenu(MenuSection section) {
        if (section == MenuSection.LABOUR_ATTENDANCE) {
            openLabourAttendance();
            return;
        }
        if (section == MenuSection.EPMIS) {
            openEpmisReport(EpmisLevel.PANCHAYAT);
            return;
        }
        if (section == MenuSection.HOUSE_TAX) {
            openHouseTax();
            return;
        }
        if (section == MenuSection.EPANCHAYAT_SITE) {
            openHubEntry(PortalSession.isPrimaryLoggedIn());
            return;
        }
        if (section == MenuSection.CITIZEN_SERVICES) {
            openCitizenServices(PortalSession.isPrimaryLoggedIn(), null, "");
            return;
        }
        if (section == MenuSection.JALASIRI) {
            destroyTlrViews();
            LinearLayout page = new LinearLayout(this);
            page.setOrientation(LinearLayout.VERTICAL);
            applySafeWindowInsets(page, 0, 0, 0);
            Runnable exitJalasiri = () -> showMenu(MenuSection.EPANCHAYAT_REPORTS);
            JalasiriPortal portal = new JalasiriPortal(this, darkTheme, exitJalasiri);
            page.addView(portal, new LinearLayout.LayoutParams(-1, 0, 1));
            showFullScreenPage(page, null);
            final Runnable[] handleBack = new Runnable[1];
            handleBack[0] = () -> {
                if (portal.handleSystemBack()) {
                    reportBack = handleBack[0];
                    return;
                }
                exitJalasiri.run();
            };
            reportBack = handleBack[0];
            return;
        }
        destroyTlrViews();
        reportBack = null;
        // Returning from a detail page must reuse the work already started for this visit.
        boolean enteringPanchayatReports = section == MenuSection.EPANCHAYAT_REPORTS && openMenuSection == null;
        openMenuSection = section;
        menuExcelStatusCard = null;
        menuExcelStatus = null;
        menuExcelProgress = null;
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setBackgroundColor(uiFill(Color.rgb(248,249,250)));
        applySafeWindowInsets(page,0,4,8);
        ReportMenuDesign design = new ReportMenuDesign(this, darkTheme);
        page.setBackgroundColor(design.pageColor(false));
        page.addView(design.header(section == null ? "మెనూ" : section.title,
                reportPlace(), false, this::onBackPressed));

        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(dp(18), dp(8), dp(18), dp(18));

        if (section == null) {
            for (MenuSection entry : MenuSection.values()) {
                if (entry != MenuSection.SETTINGS && !entry.underDcbReport() && entry.service == null
                        && entry != MenuSection.EPMIS && entry != MenuSection.HOUSE_TAX
                        && entry != MenuSection.JALASIRI && entry != MenuSection.EPANCHAYAT_SITE
                        && entry != MenuSection.CITIZEN_SERVICES) {
                    addMenuTile(panel, entry);
                }
            }
            addActionTile(panel, "కార్యదర్శి వివరాలు మార్చండి", R.drawable.report_person, () -> {
                returnToMainScreen();
                showProfileSetup();
            });
            addMenuTile(panel, MenuSection.SETTINGS);
        } else {
            switch (section) {
                case DCB_REPORT: addDcbReportMenu(panel); break;
                case DATA_SOURCE: addDataSourceMenu(panel); break;
                case FIRESTORE_DEMAND: addFirestoreDemandMenu(panel); break;
                case REPORTS: addReportsMenu(panel); break;
                case EXCEL_FILES: addExcelFilesMenu(panel); break;
                case FIREBASE: addFirebaseMenu(panel); break;
                case SETTINGS: addSettingsMenu(panel); break;
                case ERROR_REPORT: addErrorReportMenu(panel, page); break;
                case EPANCHAYAT_REPORTS:
                    addPanchayatGrid(panel);
                    break;
                case TLR:
                case LAYOUT: addDashboardReport(panel, section); break;
                case MUTATION:
                case ASSESSMENT:
                case BUILDING_PERMISSION:
                    addMenuItem(panel, "Sync Now", () -> syncApplicationReport(panel, section, true));
                    panel.addView(new LinearLayout(this), new LinearLayout.LayoutParams(-1, 0, 1));
                    break;
            }
        }

        if (section != null && section.service != null) {
            page.addView(panel, new LinearLayout.LayoutParams(-1, 0, 1));
        } else {
            ScrollView scroll = new ScrollView(this);
            scroll.addView(panel);
            page.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        }
        menuScreenView = page;
        showFullScreenPage(page, null);
        if (section == MenuSection.REPORTS || section == MenuSection.EPANCHAYAT_REPORTS) {
            if (section == MenuSection.EPANCHAYAT_REPORTS && layoutStateMatches()) {
                prepareLandRates(false);
                loadGpTax(enteringPanchayatReports, (report, message) -> {});
            }
            preloadOfficialReports(enteringPanchayatReports);
            preloadHouseTax();
        }
        if (section != null && section.service != null) {
            if (section.cachedDashboard()) syncDashboard(panel, section, false);
            else syncApplicationReport(panel, section, false);
        }
    }

    private void openHouseTax() {
        LinearLayout panel = openPanchayatReportPage("House Tax Assessee Details",
                () -> showMenu(MenuSection.EPANCHAYAT_REPORTS));
        preloadHouseTax();
        if (preloadedHouseTax == null) {
            panel.addView(label("Set District, Mandal and Gram Panchayat in your GP profile.",
                    15, 0xff34483b, false));
            return;
        }
        panel.addView(preloadedHouseTax, new LinearLayout.LayoutParams(-1, 0, 1));
        preloadedHouseTaxPortal.openSelections();
        preloadedHouseTax = null;
        preloadedHouseTaxPortal = null;
    }

    private void preloadHouseTax() {
        String profile = tlrProfile();
        if (preloadedHouseTax != null && profile.equals(preloadedHouseTaxProfile)) return;
        clearHouseTaxPreload();
        String district = prefs.getString(PROFILE_DISTRICT, "").trim();
        String mandal = prefs.getString(PROFILE_MANDAL, "").trim();
        String village = prefs.getString(PROFILE_VILLAGE, "").trim();
        if (district.isEmpty() || mandal.isEmpty() || village.isEmpty()) return;
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        TextView searchAgain = addMenuItem(content, "Search Another Record", this::openHouseTax);
        searchAgain.setEnabled(false);
        TextView status = label("Matching your GP profile on e-Panchayat…", 15, 0xff34483b, false);
        content.addView(status);
        HouseTaxPortal portal = new HouseTaxPortal(this, status, searchAgain,
                () -> showMenu(MenuSection.EPANCHAYAT_REPORTS), district, mandal, village);
        content.addView(portal, new LinearLayout.LayoutParams(-1, 0, 1));
        preloadedHouseTax = content;
        preloadedHouseTaxPortal = portal;
        preloadedHouseTaxProfile = profile;
        portal.loadUrl(HouseTaxPortal.URL);
    }

    private void clearHouseTaxPreload() {
        if (preloadedHouseTaxPortal != null) preloadedHouseTaxPortal.close();
        preloadedHouseTaxPortal = null;
        preloadedHouseTax = null;
    }

    private static final class ReportData {
        final String title;
        final List<String> headers;
        final List<List<String>> rows = new ArrayList<>();
        boolean spreadsheetPdf;
        boolean showTotals;
        boolean styledExcel;

        ReportData(String title, String... headers) {
            this.title = title;
            this.headers = Arrays.asList(headers);
        }

        void add(String... cells) {
            rows.add(Arrays.asList(cells));
        }
    }

    private String reportPlace() {
        String district = prefs.getString(PROFILE_DISTRICT, "").trim();
        String mandal = prefs.getString(PROFILE_MANDAL, "").trim();
        if (district.isEmpty()) return mandal;
        return mandal.isEmpty() ? district : district + " · " + mandal;
    }

    private void addPanchayatGrid(LinearLayout panel) {
        ReportMenuDesign design = new ReportMenuDesign(this, darkTheme);
        MenuSection[] sections = {MenuSection.TLR, MenuSection.MUTATION, MenuSection.LAYOUT,
                MenuSection.ASSESSMENT, MenuSection.BUILDING_PERMISSION, MenuSection.EPMIS,
                MenuSection.HOUSE_TAX, MenuSection.JALASIRI};
        int[] icons = {R.drawable.report_shop, R.drawable.report_mutation, R.drawable.report_layout,
                R.drawable.report_home, R.drawable.report_building, R.drawable.report_epmis,
                R.drawable.report_person, R.drawable.report_water};
        String[] names = {"Trade License (TLR)", "Mutation Report", "Layout Report", "House Tax Assessment",
                "Building Permission", "EPMIS Report", "House Tax Assessee Details", "Jalasiri Works Entry"};
        panel.setPadding(dp(7), dp(4), dp(7), dp(12));
        addActionTile(panel, "Citizen Services / సిటిజన్ సర్వీసెస్", R.drawable.report_person, () -> showMenu(MenuSection.CITIZEN_SERVICES));
        for (int i = 0; i < sections.length; i++) {
            MenuSection section = sections[i];
            addActionTile(panel, names[i], icons[i], () -> showMenu(section));
        }
        addActionTile(panel, LAND_TITLE, R.drawable.report_layout, () -> openLandRates(false));
        addActionTile(panel, GP_TAX_TITLE, R.drawable.report_home, () -> openGpTax(false));
        addActionTile(panel, HOUSE_TAX_CALC_TITLE, R.drawable.report_home, this::openHouseTaxCalc);
    }

    private static final String HOUSE_TAX_CALC_TITLE = "ఇంటి పన్ను లెక్కింపు / Property Tax Value";

    private GradientDrawable taxCalcBox(boolean readOnly) {
        GradientDrawable bg = new GradientDrawable();
        if (darkTheme) {
            bg.setColor(readOnly ? 0xff2f241d : 0xff433126);
            bg.setStroke(dp(1), readOnly ? 0xff7e5f49 : 0xffd89865);
        } else {
            bg.setColor(readOnly ? 0xffefe3cf : 0xffffffff);
            bg.setStroke(dp(1), readOnly ? 0xffb89f82 : 0xffa04620);
        }
        bg.setCornerRadius(dp(9));
        return bg;
    }

    private TextView taxCalcLabel(LinearLayout parent, String text) {
        TextView view = label(text, 14, darkTheme ? 0xffffe7cf : 0xff2b1f16, true);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.topMargin = dp(10);
        params.bottomMargin = dp(3);
        parent.addView(view, params);
        return view;
    }

    private TextView taxCalcReadOnlyField(LinearLayout parent, String initial) {
        TextView view = label(initial, 15, darkTheme ? 0xfff5e8d8 : 0xff1e1915, true);
        view.setPadding(dp(12), dp(11), dp(12), dp(11));
        view.setBackground(taxCalcBox(true));
        view.setMinHeight(dp(44));
        view.setGravity(Gravity.CENTER_VERTICAL);
        parent.addView(view, new LinearLayout.LayoutParams(-1, -2));
        return view;
    }

    private EditText taxCalcInput(LinearLayout parent, String hint, boolean allowDecimal) {
        EditText input = new EditText(this);
        input.setHint(hint);
        input.setTextSize(15);
        input.setSingleLine(true);
        input.setTextColor(darkTheme ? 0xfffff4e8 : 0xff1e1915);
        input.setHintTextColor(darkTheme ? 0xffb69e87 : 0xff7c6e60);
        input.setPadding(dp(12), dp(10), dp(12), dp(10));
        input.setBackground(taxCalcBox(false));
        input.setMinHeight(dp(44));
        input.setInputType(android.text.InputType.TYPE_CLASS_NUMBER
                | (allowDecimal ? android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL : 0));
        parent.addView(input, new LinearLayout.LayoutParams(-1, -2));
        return input;
    }

    private Spinner taxCalcSpinner(LinearLayout parent) {
        Spinner spinner = new Spinner(this);
        spinner.setBackground(taxCalcBox(false));
        spinner.setPadding(dp(8), dp(4), dp(8), dp(4));
        spinner.setMinimumHeight(dp(46));
        parent.addView(spinner, new LinearLayout.LayoutParams(-1, -2));
        return spinner;
    }

    private ArrayAdapter<HouseTaxCalc.Option> taxCalcAdapter(String prompt, List<HouseTaxCalc.Option> items) {
        List<HouseTaxCalc.Option> all = new ArrayList<>();
        all.add(new HouseTaxCalc.Option("", prompt));
        all.addAll(items);
        ArrayAdapter<HouseTaxCalc.Option> adapter = new ArrayAdapter<HouseTaxCalc.Option>(
                this, android.R.layout.simple_spinner_item, all) {
            @Override
            public View getView(int position, View convertView, android.view.ViewGroup parent) {
                TextView tv = (TextView) super.getView(position, convertView, parent);
                tv.setTextColor(darkTheme ? 0xfffff4e8 : 0xff1e1915);
                tv.setTextSize(15);
                tv.setSingleLine(false);
                tv.setPadding(dp(6), dp(8), dp(24), dp(8));
                return tv;
            }

            @Override
            public View getDropDownView(int position, View convertView, android.view.ViewGroup parent) {
                TextView tv = (TextView) super.getDropDownView(position, convertView, parent);
                tv.setTextColor(darkTheme ? 0xfffff4e8 : 0xff1e1915);
                tv.setBackgroundColor(darkTheme ? 0xff38291f : 0xfffff5df);
                tv.setTextSize(15);
                tv.setSingleLine(false);
                tv.setPadding(dp(14), dp(12), dp(14), dp(12));
                return tv;
            }
        };
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        return adapter;
    }

    private HouseTaxCalc.Option selectedCalcOption(Spinner spinner) {
        Object item = spinner.getSelectedItem();
        return item instanceof HouseTaxCalc.Option ? (HouseTaxCalc.Option) item : null;
    }

    private void openHouseTaxCalc() {
        LinearLayout panel = openReportPage(HOUSE_TAX_CALC_TITLE, () -> showMenu(MenuSection.EPANCHAYAT_REPORTS));
        panel.setPadding(dp(12), dp(8), dp(12), dp(24));
        String profile = tlrProfile();
        String[] place = profile.split(Pattern.quote("|"), -1);
        if (!layoutStateMatches() || place[0].isEmpty() || place[1].isEmpty() || place[2].isEmpty()) {
            panel.addView(label("తెలంగాణ జిల్లా, మండలం, GP వివరాలను ప్రొఫైల్‌లో నమోదు చేయండి.",
                    16, panchayatHeadingColor(), true));
            return;
        }
        addMenuItem(panel, "రిఫ్రెష్ / Refresh", this::openHouseTaxCalc);
        TextView status = label("పోర్టల్ నుండి వివరాలు తెస్తున్నాం…", 14, panchayatHeadingColor(), true);
        LinearLayout.LayoutParams statusParams = new LinearLayout.LayoutParams(-1, -2);
        statusParams.topMargin = dp(6);
        statusParams.bottomMargin = dp(6);
        panel.addView(status, statusParams);

        LinearLayout formCard = new LinearLayout(this);
        formCard.setOrientation(LinearLayout.VERTICAL);
        formCard.setPadding(dp(12), dp(6), dp(12), dp(14));
        new ReportMenuDesign(this, darkTheme).cardSurface(formCard);
        panel.addView(formCard, new LinearLayout.LayoutParams(-1, -2));

        // 1. Nature of Usage (Residential default)
        taxCalcLabel(formCard, "వినియోగ స్వభావం / Nature of Usage *");
        RadioGroup natureGroup = new RadioGroup(this);
        natureGroup.setOrientation(RadioGroup.HORIZONTAL);
        RadioButton rbRes = new RadioButton(this);
        rbRes.setId(View.generateViewId());
        rbRes.setText("Residential");
        rbRes.setTextSize(15);
        rbRes.setTextColor(darkTheme ? 0xfffff4e8 : 0xff1e1915);
        RadioButton rbCom = new RadioButton(this);
        rbCom.setId(View.generateViewId());
        rbCom.setText("Commercial");
        rbCom.setTextSize(15);
        rbCom.setTextColor(darkTheme ? 0xfffff4e8 : 0xff1e1915);
        LinearLayout.LayoutParams rbParams = new LinearLayout.LayoutParams(-2, -2);
        rbParams.rightMargin = dp(20);
        natureGroup.addView(rbRes, rbParams);
        natureGroup.addView(rbCom);
        rbRes.setChecked(true);
        formCard.addView(natureGroup);

        // 2-4. District, Mandal, Gram Panchayat (auto-matched from profile)
        taxCalcLabel(formCard, "జిల్లా / District");
        TextView districtField = taxCalcReadOnlyField(formCard, place[0]);
        taxCalcLabel(formCard, "మండలం / Mandal");
        TextView mandalField = taxCalcReadOnlyField(formCard, place[1]);
        taxCalcLabel(formCard, "గ్రామ పంచాయతీ / Gram Panchayat");
        TextView gpField = taxCalcReadOnlyField(formCard, place[2]);

        // 5. Village (auto-selected if unique, dropdown if multiple)
        taxCalcLabel(formCard, "గ్రామం / Village *");
        Spinner villageSpinner = taxCalcSpinner(formCard);

        // 6. Village Locality
        taxCalcLabel(formCard, "విలేజ్ లోకాలిటీ / Village Locality *");
        Spinner localitySpinner = taxCalcSpinner(formCard);

        // 7-9. Usage, Building Classification, Exemption (loaded from portal, no default prefill)
        taxCalcLabel(formCard, "యూసేజ్ / Usage *");
        Spinner usageSpinner = taxCalcSpinner(formCard);
        taxCalcLabel(formCard, "బిల్డింగ్ క్లాసిఫికేషన్ / Building Classification *");
        Spinner bldgSpinner = taxCalcSpinner(formCard);
        taxCalcLabel(formCard, "ఎగ్జంప్షన్ / Exemption *");
        Spinner exemptionSpinner = taxCalcSpinner(formCard);

        // 10-11. Length & Breadth
        taxCalcLabel(formCard, "పొడవు / Length (Feet)");
        EditText lengthInput = taxCalcInput(formCard, "ఉదా: 30", true);
        taxCalcLabel(formCard, "వెడల్పు / Breadth (Feet)");
        EditText breadthInput = taxCalcInput(formCard, "ఉదా: 20", true);

        // 12-13. Plinth Area & Plot Area (auto-computed from Length & Breadth, editable)
        taxCalcLabel(formCard, "ప్లింత్ ఏరియా / Plinth Area (Sq.Feet) *");
        EditText plinthAreaInput = taxCalcInput(formCard, "ఆటోగా లెక్కించబడుతుంది", true);
        taxCalcLabel(formCard, "ప్లాట్ ఏరియా / Plot Area (Sq.Yard) *");
        EditText plotAreaInput = taxCalcInput(formCard, "ఆటోగా లెక్కించబడుతుంది", true);

        // 14-17. Land Value, Total Plot Value, Unit Cost, Total Unit Cost
        taxCalcLabel(formCard, "అంచనా భూమి విలువ / Estimated Land Value (₹/Sq.Yard) *");
        TextView landValueField = taxCalcReadOnlyField(formCard, "—");
        taxCalcLabel(formCard, "మొత్తం అంచనా ప్లాట్ విలువ / Total Estimated Plot Value (₹) *");
        TextView totalPlotValueField = taxCalcReadOnlyField(formCard, "—");
        taxCalcLabel(formCard, "అంచనా యూనిట్ కాస్ట్ / Estimated Unit Cost (₹/Sq.Feet) *");
        TextView unitCostField = taxCalcReadOnlyField(formCard, "—");
        taxCalcLabel(formCard, "మొత్తం యూనిట్ కాస్ట్ / Total Unit Cost (₹)");
        TextView totalUnitCostField = taxCalcReadOnlyField(formCard, "—");

        // Calculate button
        Button calcButton = new Button(this);
        calcButton.setText("లెక్కించు / Calculate");
        calcButton.setAllCaps(false);
        calcButton.setTextSize(16);
        calcButton.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        calcButton.setTextColor(Color.WHITE);
        GradientDrawable btnBg = new GradientDrawable();
        btnBg.setColor(0xff174887);
        btnBg.setCornerRadius(dp(11));
        calcButton.setBackground(btnBg);
        calcButton.setEnabled(false);
        LinearLayout.LayoutParams btnParams = new LinearLayout.LayoutParams(-1, dp(50));
        btnParams.topMargin = dp(16);
        formCard.addView(calcButton, btnParams);

        LinearLayout resultContainer = new LinearLayout(this);
        resultContainer.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams resParams = new LinearLayout.LayoutParams(-1, -2);
        resParams.topMargin = dp(12);
        panel.addView(resultContainer, resParams);

        final View screen = currentScreenView;
        final HouseTaxCalc client = new HouseTaxCalc();
        final HouseTaxCalc.LoadedProfile[] loadedRef = new HouseTaxCalc.LoadedProfile[1];
        final String[] landValueRef = {"", ""};
        final String[] unitCostRef = {""};
        final int[] locSeq = {0};
        final int[] landSeq = {0};
        final int[] unitSeq = {0};
        final boolean[] updatingAreas = {false};
        final android.os.Handler debounce = new android.os.Handler(android.os.Looper.getMainLooper());
        final Runnable[] pendingLandFetch = new Runnable[1];

        Runnable updateTotalUnitCost = () -> {
            double area = HouseTaxCalc.parsePositive(plinthAreaInput.getText().toString());
            double unit = HouseTaxCalc.parsePositive(unitCostRef[0]);
            if (area > 0 && unit > 0) {
                totalUnitCostField.setText(String.valueOf(Math.round(area * unit)));
            } else {
                totalUnitCostField.setText("—");
            }
        };

        Runnable fetchLandValue = () -> {
            if (loadedRef[0] == null || screen != currentScreenView || isDestroyed()) return;
            HouseTaxCalc.Option v = selectedCalcOption(villageSpinner);
            HouseTaxCalc.Option loc = selectedCalcOption(localitySpinner);
            String areaText = plotAreaInput.getText().toString().trim();
            double area = HouseTaxCalc.parsePositive(areaText);
            if (v == null || v.value.isEmpty() || loc == null || loc.value.isEmpty() || area <= 0) {
                landValueRef[0] = "";
                landValueRef[1] = "";
                landValueField.setText("—");
                totalPlotValueField.setText("—");
                return;
            }
            int seq = ++landSeq[0];
            String natureUse = rbRes.isChecked() ? "01" : "02";
            String gpCode = loadedRef[0].gpCode;
            landValueField.setText("తెస్తున్నాం…");
            totalPlotValueField.setText("—");
            new Thread(() -> {
                try {
                    String[] values = client.loadLandValue(gpCode, areaText, loc.value, natureUse, v.value);
                    runOnUiThread(() -> {
                        if (screen != currentScreenView || isDestroyed() || seq != landSeq[0]) return;
                        landValueRef[0] = values[0];
                        landValueRef[1] = values[1];
                        if (values[0].isEmpty()) {
                            landValueField.setText("అందుబాటులో లేదు");
                            totalPlotValueField.setText("—");
                        } else {
                            landValueField.setText(values[0]);
                            totalPlotValueField.setText(values[1]);
                        }
                    });
                } catch (Exception e) {
                    runOnUiThread(() -> {
                        if (screen != currentScreenView || isDestroyed() || seq != landSeq[0]) return;
                        landValueRef[0] = "";
                        landValueRef[1] = "";
                        landValueField.setText("లోపం — మళ్లీ ప్రయత్నించండి");
                        totalPlotValueField.setText("—");
                    });
                }
            }, "htax-land-value").start();
        };

        Runnable scheduleLandFetch = () -> {
            if (pendingLandFetch[0] != null) debounce.removeCallbacks(pendingLandFetch[0]);
            pendingLandFetch[0] = fetchLandValue;
            debounce.postDelayed(pendingLandFetch[0], 450);
        };

        Runnable reloadLocalities = () -> {
            if (loadedRef[0] == null || screen != currentScreenView || isDestroyed()) return;
            HouseTaxCalc.Option v = selectedCalcOption(villageSpinner);
            landValueRef[0] = "";
            landValueRef[1] = "";
            landValueField.setText("—");
            totalPlotValueField.setText("—");
            localitySpinner.setAdapter(taxCalcAdapter("లోకాలిటీలు తెస్తున్నాం…", Collections.emptyList()));
            if (v == null || v.value.isEmpty()) {
                localitySpinner.setAdapter(taxCalcAdapter("-- విలేజ్ లోకాలిటీ ఎంచుకోండి --", Collections.emptyList()));
                return;
            }
            int seq = ++locSeq[0];
            String natureUse = rbRes.isChecked() ? "01" : "02";
            String gpCode = loadedRef[0].gpCode;
            new Thread(() -> {
                try {
                    List<HouseTaxCalc.Option> locs = client.loadLocalities(v.value, gpCode, natureUse);
                    runOnUiThread(() -> {
                        if (screen != currentScreenView || isDestroyed() || seq != locSeq[0]) return;
                        if (locs.isEmpty()) {
                            localitySpinner.setAdapter(taxCalcAdapter("లోకాలిటీలు అందుబాటులో లేవు", Collections.emptyList()));
                            status.setText("ఎంచుకున్న గ్రామానికి లోకాలిటీలు అందుబాటులో లేవు.");
                        } else {
                            localitySpinner.setAdapter(taxCalcAdapter("-- విలేజ్ లోకాలిటీ ఎంచుకోండి --", locs));
                            status.setText("వివరాలు సరిపోలాయి. లోకాలిటీ మరియు మిగిలిన ఫీల్డ్‌లు ఎంచుకోండి.");
                        }
                    });
                } catch (Exception e) {
                    runOnUiThread(() -> {
                        if (screen != currentScreenView || isDestroyed() || seq != locSeq[0]) return;
                        localitySpinner.setAdapter(taxCalcAdapter("లోకాలిటీలు తెచ్చేటప్పుడు లోపం", Collections.emptyList()));
                        status.setText("లోకాలిటీలు పొందలేకపోయాం: " + e.getMessage());
                    });
                }
            }, "htax-localities").start();
        };

        natureGroup.setOnCheckedChangeListener((group, checkedId) -> reloadLocalities.run());

        villageSpinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(AdapterView<?> parent, View view, int pos, long id) {
                if (loadedRef[0] != null) reloadLocalities.run();
            }
            @Override public void onNothingSelected(AdapterView<?> parent) {}
        });

        localitySpinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(AdapterView<?> parent, View view, int pos, long id) {
                scheduleLandFetch.run();
            }
            @Override public void onNothingSelected(AdapterView<?> parent) {}
        });

        bldgSpinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(AdapterView<?> parent, View view, int pos, long id) {
                if (loadedRef[0] == null) return;
                HouseTaxCalc.Option opt = selectedCalcOption(bldgSpinner);
                unitCostRef[0] = "";
                totalUnitCostField.setText("—");
                if (opt == null || opt.value.isEmpty()) {
                    unitCostField.setText("—");
                    return;
                }
                int seq = ++unitSeq[0];
                String gpCode = loadedRef[0].gpCode;
                unitCostField.setText("తెస్తున్నాం…");
                new Thread(() -> {
                    try {
                        String cost = client.loadUnitCost(opt.value, gpCode);
                        runOnUiThread(() -> {
                            if (screen != currentScreenView || isDestroyed() || seq != unitSeq[0]) return;
                            unitCostRef[0] = cost;
                            unitCostField.setText(cost);
                            updateTotalUnitCost.run();
                        });
                    } catch (Exception e) {
                        runOnUiThread(() -> {
                            if (screen != currentScreenView || isDestroyed() || seq != unitSeq[0]) return;
                            unitCostRef[0] = "";
                            unitCostField.setText("అందుబాటులో లేదు");
                            updateTotalUnitCost.run();
                        });
                    }
                }, "htax-unit-cost").start();
            }
            @Override public void onNothingSelected(AdapterView<?> parent) {}
        });

        android.text.TextWatcher dimWatcher = new android.text.TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override public void afterTextChanged(android.text.Editable s) {
                if (updatingAreas[0]) return;
                double l = HouseTaxCalc.parsePositive(lengthInput.getText().toString());
                double b = HouseTaxCalc.parsePositive(breadthInput.getText().toString());
                updatingAreas[0] = true;
                if (l > 0 && b > 0) {
                    double sqFt = l * b;
                    plinthAreaInput.setText(String.valueOf(Math.round(sqFt)));
                    plotAreaInput.setText(String.format(Locale.US, "%.2f", sqFt / 9.0));
                } else {
                    plinthAreaInput.setText("");
                    plotAreaInput.setText("");
                }
                updatingAreas[0] = false;
                updateTotalUnitCost.run();
                scheduleLandFetch.run();
            }
        };
        lengthInput.addTextChangedListener(dimWatcher);
        breadthInput.addTextChangedListener(dimWatcher);

        plinthAreaInput.addTextChangedListener(new android.text.TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override public void afterTextChanged(android.text.Editable s) {
                if (!updatingAreas[0]) updateTotalUnitCost.run();
            }
        });

        plotAreaInput.addTextChangedListener(new android.text.TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override public void afterTextChanged(android.text.Editable s) {
                if (!updatingAreas[0]) scheduleLandFetch.run();
            }
        });

        calcButton.setOnClickListener(v -> {
            HouseTaxCalc.LoadedProfile lp = loadedRef[0];
            if (lp == null) return;
            HouseTaxCalc.Option village = selectedCalcOption(villageSpinner);
            HouseTaxCalc.Option locality = selectedCalcOption(localitySpinner);
            HouseTaxCalc.Option usage = selectedCalcOption(usageSpinner);
            HouseTaxCalc.Option bldg = selectedCalcOption(bldgSpinner);
            HouseTaxCalc.Option exmp = selectedCalcOption(exemptionSpinner);
            String plotAreaStr = plotAreaInput.getText().toString().trim();
            String plinthAreaStr = plinthAreaInput.getText().toString().trim();
            if (village == null || village.value.isEmpty()) {
                status.setText("దయచేసి గ్రామాన్ని ఎంచుకోండి."); return;
            }
            if (locality == null || locality.value.isEmpty()) {
                status.setText("దయచేసి విలేజ్ లోకాలిటీని ఎంచుకోండి."); return;
            }
            if (usage == null || usage.value.isEmpty()) {
                status.setText("దయచేసి యూసేజ్ ఎంచుకోండి."); return;
            }
            if (bldg == null || bldg.value.isEmpty()) {
                status.setText("దయచేసి బిల్డింగ్ క్లాసిఫికేషన్ ఎంచుకోండి."); return;
            }
            if (exmp == null || exmp.value.isEmpty()) {
                status.setText("దయచేసి ఎగ్జంప్షన్ ఎంచుకోండి."); return;
            }
            if (HouseTaxCalc.parsePositive(plotAreaStr) <= 0 || HouseTaxCalc.parsePositive(plinthAreaStr) <= 0) {
                status.setText("దయచేసి పొడవు, వెడల్పు లేదా ఏరియా విలువలను నమోదు చేయండి."); return;
            }
            if (landValueRef[0].isEmpty() || landValueRef[1].isEmpty()) {
                status.setText("భూమి విలువ పోర్టల్ నుండి ఇంకా రాలేదు. కొంచెం ఆగి ప్రయత్నించండి."); return;
            }
            if (unitCostRef[0].isEmpty()) {
                status.setText("యూనిట్ కాస్ట్ పోర్టల్ నుండి ఇంకా రాలేదు. కొంచెం ఆగి ప్రయత్నించండి."); return;
            }
            double pArea = HouseTaxCalc.parsePositive(plinthAreaStr);
            double uCost = HouseTaxCalc.parsePositive(unitCostRef[0]);
            String totCost = String.valueOf(Math.round(pArea * uCost));
            String lenText = lengthInput.getText().toString().trim();
            String brdText = breadthInput.getText().toString().trim();
            HouseTaxCalc.CalculationInput input = new HouseTaxCalc.CalculationInput(
                    rbRes.isChecked() ? "01" : "02",
                    lp.districtCode, lp.mandalCode, lp.gpCode,
                    village.value, locality.value,
                    lenText, brdText, plotAreaStr,
                    landValueRef[0], landValueRef[1],
                    usage.value, bldg.value, exmp.value,
                    lenText, brdText, plinthAreaStr,
                    unitCostRef[0], totCost
            );
            calcButton.setEnabled(false);
            status.setText("ఇంటి పన్ను లెక్కిస్తున్నాం…");
            resultContainer.removeAllViews();
            new Thread(() -> {
                try {
                    HouseTaxCalc.TaxResult result = client.calculate(input);
                    runOnUiThread(() -> {
                        if (screen != currentScreenView || isDestroyed()) return;
                        calcButton.setEnabled(true);
                        status.setText("లెక్కింపు పూర్తయింది.");
                        renderHouseTaxResult(resultContainer, result);
                    });
                } catch (Exception e) {
                    runOnUiThread(() -> {
                        if (screen != currentScreenView || isDestroyed()) return;
                        calcButton.setEnabled(true);
                        status.setText("లెక్కింపులో లోపం: " + e.getMessage());
                    });
                }
            }, "htax-calculate").start();
        });

        // Initial load from portal matching GP profile
        new Thread(() -> {
            try {
                HouseTaxCalc.LoadedProfile loaded = client.loadProfile(place, savedGp("epanchayat", profile));
                runOnUiThread(() -> {
                    if (screen != currentScreenView || isDestroyed()) return;
                    loadedRef[0] = loaded;
                    districtField.setText(loaded.districtName);
                    mandalField.setText(loaded.mandalName);
                    gpField.setText(loaded.gpName);
                    usageSpinner.setAdapter(taxCalcAdapter("-- యూసేజ్ ఎంచుకోండి --", loaded.usages));
                    bldgSpinner.setAdapter(taxCalcAdapter("-- బిల్డింగ్ క్లాసిఫికేషన్ ఎంచుకోండి --", loaded.classifications));
                    exemptionSpinner.setAdapter(taxCalcAdapter("-- ఎగ్జంప్షన్ ఎంచుకోండి --", loaded.exemptions));
                    villageSpinner.setAdapter(taxCalcAdapter("-- గ్రామం ఎంచుకోండి --", loaded.villages));
                    Map<String,String> villages = new LinkedHashMap<>();
                    for (HouseTaxCalc.Option v : loaded.villages) villages.put(v.value, v.label);
                    String revenueScope = "revenue:" + loaded.gpCode;
                    try {
                        String selected = VillageMatch.resolve(villages, place[2], savedGp(revenueScope, profile));
                        villageSpinner.setSelection(new ArrayList<>(villages.keySet()).indexOf(selected) + 1);
                    } catch (VillageMatch.Ambiguous ambiguous) {
                        chooseGp(ambiguous.options, revenueScope, profile, this::openHouseTaxCalc);
                    } catch (java.io.IOException missing) {
                        status.setText("ఈ GPకి చెందిన రెవెన్యూ గ్రామాన్ని ఎంచుకోండి.");
                    }
                    calcButton.setEnabled(true);
                });
            } catch (VillageMatch.Ambiguous e) {
                runOnUiThread(() -> {
                    if (screen != currentScreenView || isDestroyed() || !profile.equals(tlrProfile())) return;
                    status.setText(e.getMessage());
                    chooseGp(e.options, "epanchayat", profile, this::openHouseTaxCalc);
                });
            } catch (Exception e) {
                runOnUiThread(() -> {
                    if (screen != currentScreenView || isDestroyed()) return;
                    status.setText("పోర్టల్ నుండి ప్రొఫైల్ లోడ్ కాలేదు: " + e.getMessage());
                });
            }
        }, "htax-calc-init").start();
    }

    private void renderHouseTaxResult(LinearLayout container, HouseTaxCalc.TaxResult result) {
        container.removeAllViews();
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable cardBg = new GradientDrawable();
        cardBg.setColor(darkTheme ? 0xff2b231d : 0xffffffff);
        cardBg.setStroke(dp(1), 0xff174887);
        cardBg.setCornerRadius(dp(12));
        card.setBackground(cardBg);
        card.setClipToOutline(true);

        TextView header = label("ఇంటి పన్ను వివరాలు / Property Tax Value (₹)", 16, Color.WHITE, true);
        header.setBackgroundColor(0xff174887);
        header.setPadding(dp(14), dp(12), dp(14), dp(12));
        header.setGravity(Gravity.CENTER);
        card.addView(header, new LinearLayout.LayoutParams(-1, -2));

        for (int i = 0; i < result.rows.size(); i++) {
            String[] row = result.rows.get(i);
            boolean isTotal = row[0].toLowerCase(Locale.ROOT).contains("total tax");
            LinearLayout line = new LinearLayout(this);
            line.setOrientation(LinearLayout.HORIZONTAL);
            line.setPadding(dp(14), dp(isTotal ? 12 : 9), dp(14), dp(isTotal ? 12 : 9));
            if (isTotal) {
                line.setBackgroundColor(darkTheme ? 0xff1e3a2b : 0xffe4f3e8);
            } else if (i % 2 == 1) {
                line.setBackgroundColor(darkTheme ? 0xff352b24 : 0xfff8f4ee);
            }
            TextView keyView = label(houseTaxRowLabel(row[0], isTotal),
                    isTotal ? 16 : 14,
                    isTotal ? (darkTheme ? 0xffb7f5cc : 0xff165432) : (darkTheme ? 0xfffff4e8 : 0xff221c17),
                    isTotal);
            TextView valView = label("₹ " + row[1],
                    isTotal ? 17 : 15,
                    isTotal ? (darkTheme ? 0xffb7f5cc : 0xff165432) : 0xff174887,
                    true);
            valView.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
            line.addView(keyView, new LinearLayout.LayoutParams(0, -2, 1f));
            line.addView(valView, new LinearLayout.LayoutParams(-2, -2));
            card.addView(line, new LinearLayout.LayoutParams(-1, -2));
        }

        container.addView(card, new LinearLayout.LayoutParams(-1, -2));
    }

    private String houseTaxRowLabel(String raw, boolean isTotal) {
        if (isTotal) return "మొత్తం పన్ను / Total Tax";
        String lower = raw.toLowerCase(Locale.ROOT);
        if (lower.startsWith("house tax")) return "ఇంటి పన్ను / " + raw;
        if (lower.startsWith("library cess")) return "గ్రంథాలయ సెస్ / " + raw;
        if (lower.startsWith("drainage")) return "డ్రైనేజీ పన్ను / " + raw;
        if (lower.startsWith("lighting")) return "లైటింగ్ పన్ను / " + raw;
        if (lower.startsWith("water tax")) return "నీటి పన్ను / " + raw;
        return raw;
    }

    private static final String GP_TAX_TITLE = "ఇంటి పన్ను ప్రామాణిక రేట్లు / House Value Standards";

    private String gpChoiceKey(String source, String profile) {
        return "selected_gp:" + source + "|" + profile;
    }

    String savedGp(String source, String profile) {
        return prefs.getString(gpChoiceKey(source, profile), "");
    }

    void chooseGp(Map<String,String> options, String source, String profile, Runnable reload) {
        List<String> ids = new ArrayList<>(options.keySet());
        String[] labels = new String[ids.size()];
        for (int i = 0; i < ids.size(); i++) {
            String id = ids.get(i);
            List<String> path = Uri.parse(id).getPathSegments();
            String detail = id.startsWith("https://") && path.size() > 2 ? path.get(2) : id;
            labels[i] = options.get(id) + " · " + detail;
        }
        new AlertDialog.Builder(this).setTitle("సరైన గ్రామాన్ని ఎంచుకోండి / Select GP")
                .setItems(labels, (dialog, index) -> {
                    if (!profile.equals(tlrProfile())) return;
                    String id = ids.get(index);
                    prefs.edit().putString(gpChoiceKey(source, profile), VillageMatch.token(id, options.get(id))).apply();
                    reload.run();
                }).setNegativeButton("రద్దు / Cancel", null).show();
    }

    private boolean chooseReportGp(JSONObject report, String source, String profile, Runnable reload) {
        JSONObject choices = report == null ? null : report.optJSONObject("gpChoices");
        if (choices == null) return false;
        Map<String,String> options = new LinkedHashMap<>();
        Iterator<String> keys = choices.keys();
        while (keys.hasNext()) {
            String id = keys.next();
            options.put(id, choices.optString(id));
        }
        chooseGp(options, source, profile, reload);
        return true;
    }

    private void loadGpTax(boolean refresh, OfficialReportPreload.Result listener) {
        String profile = tlrProfile();
        String[] place = profile.split(Pattern.quote("|"), -1);
        if (!layoutStateMatches() || place[0].isEmpty() || place[1].isEmpty() || place[2].isEmpty()) {
            listener.ready(null, "తెలంగాణ జిల్లా, మండలం, GP వివరాలను ప్రొఫైల్‌లో నమోదు చేయండి.");
            return;
        }
        prepareReportProfile(profile);
        String saved = savedGp("epanchayat", profile);
        reportPreload.load("GP_TAX_STANDARDS:" + saved, refresh, callback -> {
            Thread worker = new Thread(() -> {
                try {
                    JSONObject report = new GpTaxStandards().load(place, saved);
                    runOnUiThread(() -> callback.ready(report, ""));
                } catch (VillageMatch.Ambiguous e) {
                    JSONObject pending = VillageChoice.report(e);
                    runOnUiThread(() -> callback.ready(pending, e.getMessage()));
                } catch (Exception error) {
                    runOnUiThread(() -> callback.ready(null, "రేట్లు పొందలేకపోయాం. " + error.getLocalizedMessage()));
                }
            }, "gp-tax-standards");
            worker.start();
            return worker::interrupt;
        }, listener);
    }

    private void openGpTax(boolean refresh) {
        LinearLayout panel = openReportPage(GP_TAX_TITLE, () -> showMenu(MenuSection.EPANCHAYAT_REPORTS), false, true);
        panel.setPadding(dp(10), dp(6), dp(10), dp(10));
        addMenuItem(panel, "రిఫ్రెష్ / Refresh", () -> openGpTax(true));
        TextView status = label("GP రేట్లు తెస్తున్నాం… / Loading GP standards…", 15, panchayatHeadingColor(), true);
        status.setPadding(dp(4), dp(6), dp(4), dp(6));
        panel.addView(status);
        View screen = currentScreenView;
        loadGpTax(refresh, (report, message) -> {
            if (screen != currentScreenView || isDestroyed()) return;
            if (report == null) { status.setText(message); return; }
            if (chooseReportGp(report, "epanchayat", tlrProfile(), () -> openGpTax(true))) { status.setText(message); return; }
            status.setText(reportPlace() + "\n" + report.optString("gp") + " · GP " + report.optString("id"));
            org.json.JSONArray rows = report.optJSONArray("rates");
            List<String> headers = Arrays.asList(
                    "క్ర.సం. / Sl.No",
                    "వివరం / Standard Parameter",
                    "విలువ / Rate"
            );
            List<List<String>> tableRows = new ArrayList<>();
            int serial = 1;
            for (int i = 0; i < rows.length(); i++) {
                JSONObject row = rows.optJSONObject(i);
                if (row == null) continue;
                for (String[] field : GpTaxStandards.FIELDS) {
                    tableRows.add(Arrays.asList(
                            String.valueOf(serial++),
                            field[1],
                            GpTaxStandards.display(row, field)
                    ));
                }
            }
            android.webkit.WebView tableView = createTlrReader();
            panel.addView(tableView, new LinearLayout.LayoutParams(-1, 0, 1));
            String html = TlrTableHtml.renderBlue(headers, tableRows);
            tableView.loadDataWithBaseURL(null, html, "text/html", "UTF-8", null);
        });
    }

    private static final String LAND_TITLE = "భూమి యూనిట్ రేట్లు / Land Value Rates";
    private String landScope = "";
    private long landStarted;
    private java.util.concurrent.CompletableFuture<LandUnitRates> landSource;
    private java.util.concurrent.CompletableFuture<List<String[]>> landRows;
    private String landVillage = "";
    private long landFetched;

    private void prepareLandRates(boolean refresh) {
        String scope = tlrProfile();
        long now = android.os.SystemClock.elapsedRealtime();
        if (!refresh && scope.equals(landScope) && landSource != null && !landSource.isCompletedExceptionally() && now - landStarted < 3600000) return;
        landScope = scope;
        landStarted = now;
        landRows = null;
        landVillage = "";
        landFetched = 0;
        String[] place = scope.split(Pattern.quote("|"), -1);
        landSource = java.util.concurrent.CompletableFuture.supplyAsync(() -> {
            try { return new LandUnitRates(place[0], place[1]); }
            catch (java.io.IOException e) { throw new java.util.concurrent.CompletionException(e); }
        });
        java.util.concurrent.CompletableFuture<LandUnitRates> request = landSource;
        request.thenAccept(source -> runOnUiThread(() -> {
            if (landSource != request || isDestroyed() || !scope.equals(tlrProfile())) return;
            String id = mappedVillage(source, scope, place[2]);
            if (id != null) fetchLandRows(source, id);
        }));
    }

    private String mappedVillage(LandUnitRates source, String scope, String gp) {
        String saved = savedGp("registration", scope);
        if (saved.isEmpty()) {
            String oldId = prefs.getString("land_village:" + scope, "");
            String oldName = prefs.getString("land_name:" + scope, "");
            saved = VillageMatch.token(oldId, oldName);
        }
        return VillageMatch.registrationVillage(source.villages, gp, saved);
    }

    private java.util.concurrent.CompletableFuture<List<String[]>> fetchLandRows(LandUnitRates source, String id) {
        if (id.equals(landVillage) && landRows != null && !landRows.isCompletedExceptionally()) return landRows;
        landVillage = id;
        landFetched = 0;
        landRows = java.util.concurrent.CompletableFuture.supplyAsync(() -> {
            try { return source.fetch(id); }
            catch (java.io.IOException e) { throw new java.util.concurrent.CompletionException(e); }
        });
        java.util.concurrent.CompletableFuture<List<String[]>> request = landRows;
        request.thenRun(() -> runOnUiThread(() -> {
            if (request == landRows && landFetched == 0) landFetched = System.currentTimeMillis();
        }));
        return request;
    }

    private void openLandRates(boolean refresh) {
        LinearLayout panel = openReportPage(LAND_TITLE, () -> showMenu(MenuSection.EPANCHAYAT_REPORTS), false, true);
        panel.setPadding(dp(10), dp(6), dp(10), dp(10));
        String scope = tlrProfile();
        String gp = prefs.getString(PROFILE_VILLAGE, "").trim();
        if (!layoutStateMatches() || gp.isEmpty()) {
            panel.addView(label("తెలంగాణ జిల్లా, మండలం, GP వివరాలను ప్రొఫైల్‌లో నమోదు చేయండి.", 16, panchayatHeadingColor(), true));
            return;
        }
        addMenuItem(panel, "రిఫ్రెష్ / Refresh", () -> openLandRates(true));
        addMenuItem(panel, "అధికారిక వెబ్‌సైట్ / Official portal", () -> openReleaseLink(LandUnitRates.HOME + "getDistrictList.htm"));
        LinearLayout actionSlot = new LinearLayout(this);
        actionSlot.setOrientation(LinearLayout.VERTICAL);
        panel.addView(actionSlot);
        TextView status = label("రిజిస్ట్రేషన్ శాఖ నుంచి రేట్లు తెస్తున్నాం… / Loading land rates…", 15, panchayatHeadingColor(), true);
        status.setPadding(dp(4), dp(6), dp(4), dp(6));
        panel.addView(status);
        View screen = currentScreenView;
        prepareLandRates(refresh);
        landSource.whenComplete((source, error) -> runOnUiThread(() -> {
            if (isDestroyed() || screen != currentScreenView || !scope.equals(tlrProfile())) return;
            if (error != null) { landError(status, error); return; }
            String id = mappedVillage(source, scope, gp);
            Map<String,String> matches = VillageMatch.candidates(source.villages, gp);
            if (matches.isEmpty() || matches.size() > 1 || !matches.containsKey(id)) {
                Map<String,String> choices = matches.isEmpty() || (id != null && !matches.containsKey(id))
                        ? source.villages : matches;
                Runnable choose = () -> chooseGp(choices, "registration", scope, () -> openLandRates(false));
                addMenuItem(actionSlot, "రెవెన్యూ గ్రామాన్ని ఎంచుకోండి / Select revenue village", choose);
                if (id == null) {
                    status.setText(matches.isEmpty()
                            ? "జీపీ పేరు సరిపోలలేదు. ఈ మండలంలోని రెవెన్యూ గ్రామాన్ని ఎంచుకోండి."
                            : "సరైన రెవెన్యూ గ్రామాన్ని ఎంచుకోండి.");
                    choose.run();
                    return;
                }
            }
            fetchLandRows(source, id).whenComplete((rows, failure) -> runOnUiThread(() -> {
                if (isDestroyed() || screen != currentScreenView || !scope.equals(tlrProfile())) return;
                if (failure != null) { landError(status, failure); return; }
                if (landFetched == 0) landFetched = System.currentTimeMillis();
                status.setText(source.district + " · " + source.mandal + " · " + source.villages.get(id)
                        + "\nరిజిస్ట్రేషన్ శాఖ · వ్యవసాయేతర భూమి / Non-Agri Land · ₹/Sq.Yd"
                        + "\nచివరిసారి పొందిన సమయం / Updated: "
                        + java.text.DateFormat.getDateTimeInstance().format(new Date(landFetched)));
                List<String> headers = Arrays.asList(
                        "క్ర.సం. / Sl.No",
                        "వార్డు–బ్లాక్ / Ward-Block",
                        "లొకాలిటీ / Locality",
                        "భూమి విలువ / Land Value (₹/Sq.Yd)",
                        "అమలు తేదీ / Effective Date"
                );
                List<List<String>> tableRows = new ArrayList<>();
                for (String[] row : rows) {
                    tableRows.add(Arrays.asList(row[0], row[1], row[2], "₹" + row[3], row[4]));
                }
                android.webkit.WebView tableView = createTlrReader();
                panel.addView(tableView, new LinearLayout.LayoutParams(-1, 0, 1));
                String html = TlrTableHtml.renderBlue(headers, tableRows);
                tableView.loadDataWithBaseURL(null, html, "text/html", "UTF-8", null);
            }));
        }));
    }

    private void landError(TextView status, Throwable failure) {
        Throwable cause = failure.getCause() == null ? failure : failure.getCause();
        status.setText("రేట్లు చూపించలేకపోయాం. రిఫ్రెష్ చేసి మళ్లీ ప్రయత్నించండి.\n" + cause.getMessage());
    }

    private void openHubEntry(boolean authenticated) {
        openHubEntry(authenticated, null, "");
    }

    private void openCitizenServices(boolean authenticated, android.webkit.WebView handedOffWeb, String initialHubJson) {
        destroyTlrViews();
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        applySafeWindowInsets(page, 0, 0, 0);
        Runnable exit = () -> showMenu(MenuSection.EPANCHAYAT_REPORTS);
        View content;
        java.util.function.BooleanSupplier back;
        if (authenticated) {
            EpanchayatHub hub = new EpanchayatHub(this, darkTheme, exit,
                    () -> showMenu(MenuSection.JALASIRI), () -> openCitizenServices(false, null, ""),
                    handedOffWeb, initialHubJson, true);
            content = hub;
            back = hub::handleSystemBack;
        } else {
            JalasiriPortal login = new JalasiriPortal(this, darkTheme, exit,
                    (liveWeb, hubJson) -> openCitizenServices(true, liveWeb, hubJson),
                    "Citizen Services");
            content = login;
            back = login::handleSystemBack;
        }
        page.addView(content, new LinearLayout.LayoutParams(-1, 0, 1));
        showFullScreenPage(page, null);
        final Runnable[] handleBack = new Runnable[1];
        handleBack[0] = () -> {
            if (back.getAsBoolean()) {
                reportBack = handleBack[0];
                return;
            }
            exit.run();
        };
        reportBack = handleBack[0];
    }

    private void openHubEntry(boolean authenticated, android.webkit.WebView handedOffWeb, String initialHubJson) {
        destroyTlrViews();
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        applySafeWindowInsets(page, 0, 0, 0);
        Runnable exitHub = () -> showMenu(MenuSection.EPANCHAYAT_REPORTS);
        View content;
        java.util.function.BooleanSupplier back;
        if (authenticated) {
            EpanchayatHub hub = new EpanchayatHub(this, darkTheme, exitHub,
                    () -> showMenu(MenuSection.JALASIRI), () -> openHubEntry(false),
                    handedOffWeb, initialHubJson);
            content = hub;
            back = hub::handleSystemBack;
        } else {
            JalasiriPortal login = new JalasiriPortal(this, darkTheme, exitHub,
                    (liveWeb, hubJson) -> openHubEntry(true, liveWeb, hubJson));
            content = login;
            back = login::handleSystemBack;
        }
        page.addView(content, new LinearLayout.LayoutParams(-1, 0, 1));
        showFullScreenPage(page, null);
        final Runnable[] handleBack = new Runnable[1];
        handleBack[0] = () -> {
            if (back.getAsBoolean()) {
                reportBack = handleBack[0];
                return;
            }
            exitHub.run();
        };
        reportBack = handleBack[0];
    }

    private void openLabourAttendance() {
        LinearLayout panel = openReportPage("Labour Attendance", this::showMenu, true, true);
        String profile = tlrProfile();
        String[] location = profile.split(Pattern.quote("|"), -1);
        if (location.length != 4 || location[0].isEmpty() || location[1].isEmpty() || location[2].isEmpty()) {
            panel.addView(label("Set District, Mandal and Gram Panchayat in your GP profile.",
                    15, panchayatHeadingColor(), false));
            return;
        }
        try {
            AttendanceReports reports = new AttendanceReports(this, prefs.getString(PROFILE_STATE, "Telangana"), profile, darkTheme);
            reportBack = new Runnable() {
                @Override public void run() {
                    if (reports.returnToLevels()) reportBack = this;
                    else showMenu();
                }
            };
            panel.addView(reports);
        } catch (IOException error) {
            panel.addView(label("Could not open Labour Daily Attendance.",
                    15, panchayatHeadingColor(), false));
        }
    }

    private enum EpmisLevel {
        DISTRICT("district", "District Report"),
        MANDAL("mandal", "Sub District Report"),
        PANCHAYAT("panchayat", "Gram Panchayat Report");

        final String key;
        final String title;

        EpmisLevel(String key, String title) {
            this.key = key;
            this.title = title;
        }
    }

    private void openEpmisReport(EpmisLevel level) {
        destroyTlrViews();
        boolean isPanchayat = level == EpmisLevel.PANCHAYAT;
        Runnable back = isPanchayat
                ? () -> showMenu(MenuSection.EPANCHAYAT_REPORTS)
                : () -> openEpmisReport(EpmisLevel.PANCHAYAT);
        LinearLayout panel = openPanchayatReportPage("EPMS – " + level.title, back);
        if (isPanchayat) {
            addMenuItem(panel, EpmisLevel.DISTRICT.title, () -> openEpmisReport(EpmisLevel.DISTRICT));
            addMenuItem(panel, EpmisLevel.MANDAL.title, () -> openEpmisReport(EpmisLevel.MANDAL));
        }

        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        addMenuItem(panel, "Sync Now", () -> syncEpmis(content, level, true));
        ScrollView scroll = new ScrollView(this);
        scroll.addView(content);
        panel.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        syncEpmis(content, level, false);
    }

    private void syncEpmis(LinearLayout content, EpmisLevel level, boolean refresh) {
        content.removeAllViews();
        String profile = tlrProfile();
        String[] parts = profile.split(Pattern.quote("|"), -1);
        TextView status = label("Loading official EPMIS report.", 15, 0xff34483b, true);
        content.addView(status);
        if (parts.length != 4) {
            status.setText("Check District, Mandal and Gram Panchayat in your GP profile.");
            return;
        }
        String district = parts[0];
        String mandal = level == EpmisLevel.DISTRICT ? "" : parts[1];
        String village = level == EpmisLevel.PANCHAYAT ? parts[2] : "";
        String lgd = parts[3];
        if (district.isEmpty() || (level != EpmisLevel.DISTRICT && mandal.isEmpty())
                || (level == EpmisLevel.PANCHAYAT && (village.isEmpty() || !lgd.matches("[0-9]+")))) {
            status.setText("Complete the GP profile details required for this report.");
            return;
        }
        String area = level == EpmisLevel.DISTRICT ? district : level == EpmisLevel.MANDAL ? mandal : village;
        View page = currentScreenView;
        loadOfficialEpmis(profile, parts, level, refresh, (report, message) -> {
            if (isFinishing() || isDestroyed() || page != currentScreenView || !profile.equals(tlrProfile()) || status.getParent() != content) return;
            if (chooseReportGp(report, "epmis", profile, () -> syncEpmis(content, level, true))) {
                status.setText(message);
                return;
            }
            JSONObject selected = report == null ? null : report.optJSONObject(level.key);
            if (selected == null) {
                status.setText(message.isEmpty() ? "The official report was unavailable for " + area + "." : message);
                return;
            }
            String year = report.optString("year");
            status.setText(year.isEmpty() ? "" : "Financial year " + year);
            if (year.isEmpty()) status.setVisibility(View.GONE);
            ReportData export = new ReportData("EPMIS " + level.title + " " + area + " " + year,
                    "Area", "Report Field", "Value");
            export.styledExcel = true;
            Button excel = new Button(this);
            excel.setText("Export Excel");
            excel.setOnClickListener(v -> chooseReportFile(export, false));
            content.addView(excel);
            addEpmisSection(content, export, area, selected);
        });

    }

    private void addEpmisSection(LinearLayout content, ReportData export, String heading, JSONObject report) {
        if (report == null) return;
        TextView title = label(heading, 17, panchayatHeadingColor(), true);
        title.setTextColor(panchayatHeadingColor());
        title.setPadding(0, dp(16), 0, dp(6));
        content.addView(title);
        addEpmisRow(content, "Report Field", "Value", true, false);
        JSONArray headers = report.optJSONArray("headers");
        JSONArray values = report.optJSONArray("values");
        for (int i = 0; i < headers.length(); i++) {
            String field = headers.optString(i);
            String value = values.optString(i);
            export.add(heading, field, value);
            addEpmisRow(content, field, value, false, i % 2 != 0);
        }
    }

    private void addEpmisRow(LinearLayout content, String key, String value, boolean title, boolean alternate) {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        int band = title ? PanchayatReportStyle.BLUE : darkTheme
                ? (alternate ? 0xff1b3048 : 0xff17263a)
                : (alternate ? 0xffedf5ff : 0xfff8fbff);
        GradientDrawable card = new GradientDrawable();
        card.setColor(band);
        card.setCornerRadius(dp(8));
        card.setStroke(dp(1), darkTheme ? 0xff365a7d : 0xffc4d9f1);
        row.setBackground(card);
        int fieldColor = title ? Color.WHITE : darkTheme ? 0xffb8d9ff : 0xff164a86;
        int valueColor = title ? Color.WHITE : darkTheme ? 0xffe3eefb : 0xff233a54;
        TextView field = label(key, 14, fieldColor, true);
        TextView result = label(value, 14, valueColor, title);
        field.setTextColor(fieldColor);
        result.setTextColor(valueColor);
        field.setPadding(dp(11), dp(10), dp(8), dp(10));
        result.setPadding(dp(8), dp(10), dp(11), dp(10));
        row.addView(field, new LinearLayout.LayoutParams(0, -2, 3));
        row.addView(result, new LinearLayout.LayoutParams(0, -2, 2));
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.topMargin = dp(4);
        content.addView(row, params);
    }

    private void syncApplicationReport(LinearLayout panel, MenuSection section, boolean refresh) {
        boolean mutation = section == MenuSection.MUTATION;
        destroyTlrViews();
        LinearLayout content = (LinearLayout) panel.getChildAt(panel.getChildCount() - 1);
        content.setOrientation(LinearLayout.VERTICAL);
        content.removeAllViews();
        String profile = tlrProfile();
        String[] fields = profile.split(Pattern.quote("|"), -1);
        TextView status = label("Loading the official " + section.title + ".", 15, 0xff34483b, true);
        content.addView(status);
        if (fields.length != 4 || fields[0].isEmpty() || fields[1].isEmpty() || fields[2].isEmpty()) {
            status.setText("Enter District, Mandal, and Gram Panchayat in your GP profile.");
            return;
        }
        View page = currentScreenView;
        loadOfficialReport(profile, fields, section, refresh, (table, message) -> {
            if (isFinishing() || isDestroyed() || page != currentScreenView || !profile.equals(tlrProfile()) || status.getParent() != content) return;
            if (chooseReportGp(table, section.service, profile, () -> syncApplicationReport(panel, section, true))) return;
            if (table == null) {
                status.setText(message);
                return;
            }
            try {
                ReportData report = applicationReport(table, section);
                report.spreadsheetPdf = true;
                status.setText(fields[0] + " · " + fields[1] + " · " + fields[2]
                        + (mutation ? "\nApproved applications: " : "\nApplications: ") + report.rows.size());
                content.addView(exportButtons(report));
                tlrTableView = createTlrReader();
                content.addView(tlrTableView, new LinearLayout.LayoutParams(-1, 0, 1));
                String html = TlrTableHtml.renderBlue(report.headers, report.rows);
                tlrTableView.loadDataWithBaseURL(null, html, "text/html", "UTF-8", null);
            } catch (org.json.JSONException invalid) {
                status.setText("The official report did not contain the expected columns.");
            }
        });

    }

    private ReportData applicationReport(JSONObject table, MenuSection section) throws org.json.JSONException {
        boolean mutation = section == MenuSection.MUTATION;
        boolean includesFees = section != MenuSection.ASSESSMENT;
        JSONArray headers = table.getJSONArray("headers");
        String[][] fields = {
                {"slno", "serialnumber", "sno"},
                {"applicationnumber", "applicationno"},
                {"applicantname", "nameoftheapplicant"},
                {"dateofsubmissionofapplication", "dateofsubmission", "applicationdate"},
                {"feedetailsamountcollectedinrs"},
                {"approvaldate"}
        };
        int[] columns = new int[includesFees ? 6 : 4];
        Arrays.fill(columns, -1);
        for (int index = 0; index < headers.length(); index++) {
            String key = TlrRoute.key(headers.getString(index));
            for (int field = 0; field < columns.length; field++) {
                if (Arrays.asList(fields[field]).contains(key) || (field == 4 && key.startsWith(fields[4][0]))) {
                    columns[field] = index;
                }
            }
        }
        for (int column : columns) if (column < 0) throw new org.json.JSONException("Missing report column");
        String submitted = section == MenuSection.BUILDING_PERMISSION
                ? "Date of Submission of Application" : "Date of Submission";
        String fee = section == MenuSection.BUILDING_PERMISSION ? "Amount Collected" : "Fee Amount Collected";
        ReportData report = includesFees
                ? new ReportData(section.title, "Serial Number", "Application Number",
                        "Applicant Name", submitted, fee, "Approval Date")
                : new ReportData(section.title, "Serial Number", "Application Number", "Applicant Name", submitted);
        JSONArray rows = table.getJSONArray("rows");
        for (int index = 0; index < rows.length(); index++) {
            JSONArray row = rows.getJSONArray(index);
            if (mutation && !row.optString(columns[5]).trim().matches("[0-9]{1,4}[-/][0-9]{1,2}[-/][0-9]{1,4}")) {
                continue;
            }
            String[] cells = new String[columns.length];
            for (int field = 0; field < columns.length; field++) cells[field] = row.getString(columns[field]);
            report.add(cells);
        }
        return report;
    }

    private void addDashboardReport(LinearLayout panel, MenuSection section) {
        addMenuItem(panel, "Sync Now", () -> syncDashboard(panel, section, true));
        addMenuItem(panel, "Open Official Dashboard", () -> openOfficialDashboard(section));
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        panel.addView(content, new LinearLayout.LayoutParams(-1, 0, 1));
    }

    private boolean layoutStateMatches() {
        String state = TlrRoute.key(prefs.getString(PROFILE_STATE, "Telangana"));
        return "telangana".equals(state) || "telanganastate".equals(state) || "తెలంగాణ".equals(state)
                || "ts".equals(state) || "tg".equals(state);
    }

    private String savedDashboardUrl(MenuSection section, String profile) {
        if (!section.cachedDashboard() || (section == MenuSection.LAYOUT && !layoutStateMatches())) return "";
        String prefix = section.cachePrefix();
        return profile.equals(prefs.getString(prefix + "profile", "")) ? prefs.getString(prefix + "url", "") : "";
    }

    private void openOfficialDashboard(MenuSection section) {
        String profile = tlrProfile();
        String[] fields = profile.split(Pattern.quote("|"), -1);
        String reportUrl = savedDashboardUrl(section, profile);
        String officialGp = prefs.getString(section.cachePrefix() + "verifiedGp", fields[2]);
        LinearLayout panel = openPanchayatReportPage("Official " + section.dashboardLabel() + " Dashboard",
                () -> showMenu(section));
        if (fields.length != 4 || !TlrRoute.matchesStage(reportUrl, 4, fields[0], fields[1], officialGp, section.service)) {
            panel.addView(label("Sync the " + section.dashboardLabel() + " report for your profile first.", 15, 0xff34483b, false));
            return;
        }
        android.webkit.WebView dashboard = createTlrReader();
        tlrDashboardView = dashboard;
        dashboard.getSettings().setJavaScriptEnabled(true);
        dashboard.getSettings().setDomStorageEnabled(true);
        dashboard.setVisibility(View.INVISIBLE);
        panel.addView(dashboard, new LinearLayout.LayoutParams(-1, 0, 1));
        dashboard.setWebViewClient(new android.webkit.WebViewClient() {
            private boolean openingReport;

            @Override public boolean shouldOverrideUrlLoading(android.webkit.WebView view,
                    android.webkit.WebResourceRequest request) {
                return request.isForMainFrame();
            }

            @Override public void onPageFinished(android.webkit.WebView view, String url) {
                if (view != tlrDashboardView) return;
                if (!openingReport && TlrSource.HOME.equals(url)) {
                    openingReport = true;
                    view.loadUrl(reportUrl, Collections.singletonMap("Referer", TlrSource.HOME));
                } else if (TlrRoute.matchesStage(url, 4, fields[0], fields[1], officialGp, section.service)) {
                    PanchayatReportStyle.applyPortalHeadings(view);
                    view.evaluateJavascript("(function(){var style=document.createElement('style');"
                            + "style.textContent='body *{pointer-events:none!important;user-select:none!important}';"
                            + "document.head.appendChild(style);"
                            + "document.addEventListener('click',e=>{e.preventDefault();e.stopImmediatePropagation()},true);"
                            + "document.querySelectorAll('a,button,input,select,textarea,[tabindex]').forEach(e=>{"
                            + "e.tabIndex=-1;if('disabled' in e)e.disabled=true;if(e.tagName==='A')e.removeAttribute('href');});})()",
                            ignored -> {
                                if (view == tlrDashboardView) view.setVisibility(View.VISIBLE);
                            });
                } else {
                    dashboardUnavailable(view, panel);
                }
            }

            @Override public void onReceivedError(android.webkit.WebView view,
                    android.webkit.WebResourceRequest request, android.webkit.WebResourceError error) {
                if (request.isForMainFrame()) dashboardUnavailable(view, panel);
            }
        });
        dashboard.loadUrl(TlrSource.HOME);
    }

    private void dashboardUnavailable(android.webkit.WebView view, LinearLayout panel) {
        if (view != tlrDashboardView) return;
        tlrDashboardView = null;
        panel.removeView(view);
        view.destroy();
        panel.addView(label("The official dashboard could not be opened.", 15, 0xff34483b, false));
    }

    private android.webkit.WebView createTlrReader() {
        android.webkit.WebView reader = new android.webkit.WebView(this);
        reader.getSettings().setAllowFileAccess(false);
        reader.getSettings().setAllowContentAccess(false);
        reader.getSettings().setSupportZoom(true);
        reader.getSettings().setBuiltInZoomControls(true);
        reader.getSettings().setDisplayZoomControls(false);
        reader.getSettings().setUseWideViewPort(true);
        reader.getSettings().setLoadWithOverviewMode(true);
        reader.setOnLongClickListener(v -> true);
        return reader;
    }

    private void destroyTlrViews() {
        if (tlrTableView != null) {
            destroyTlrView(tlrTableView);
            tlrTableView = null;
        }
        if (tlrDashboardView != null) {
            destroyTlrView(tlrDashboardView);
            tlrDashboardView = null;
        }
    }

    private void destroyTlrView(android.webkit.WebView view) {
        if (view.getParent() instanceof android.view.ViewGroup) {
            ((android.view.ViewGroup) view.getParent()).removeView(view);
        }
        view.destroy();
    }

    String tlrProfile() {
        return prefs.getString(PROFILE_DISTRICT,"").trim() + "|"
                + prefs.getString(PROFILE_MANDAL,"").trim() + "|"
                + prefs.getString(PROFILE_VILLAGE,"").trim() + "|"
                + prefs.getString(PROFILE_LGD,"").trim();
    }

    private void prepareReportProfile(String profile) {
        String scope = prefs.getString(PROFILE_STATE, "Telangana") + "|" + profile;
        if (!scope.equals(preloadProfile)) {
            reportPreload.clear();
            preloadProfile = scope;
        }
    }

    private void preloadOfficialReports(boolean refresh) {
        String profile = tlrProfile();
        String[] fields = profile.split(Pattern.quote("|"), -1);
        if (fields.length != 4 || fields[0].isEmpty() || fields[1].isEmpty() || fields[2].isEmpty()) return;
        OfficialReportPreload.Result ignored = (report, message) -> {};
        if (fields[3].matches("[0-9]+")) {
            loadOfficialReport(profile, fields, MenuSection.TLR, refresh, ignored);
            loadOfficialEpmis(profile, fields, EpmisLevel.PANCHAYAT, refresh, ignored);
        } else {
            loadOfficialEpmis(profile, fields, EpmisLevel.MANDAL, refresh, ignored);
        }
        if (layoutStateMatches()) loadOfficialReport(profile, fields, MenuSection.LAYOUT, refresh, ignored);
        for (MenuSection section : new MenuSection[]{MenuSection.MUTATION, MenuSection.ASSESSMENT, MenuSection.BUILDING_PERMISSION}) {
            loadOfficialReport(profile, fields, section, refresh, ignored);
        }
    }

    private void loadOfficialReport(String profile, String[] fields, MenuSection section, boolean refresh,
                                    OfficialReportPreload.Result result) {
        prepareReportProfile(profile);
        reportPreload.load(section.service, refresh, callback -> {
            TlrSource source = new TlrSource(this, fields[0], fields[1], fields[2], fields[3], section.service, (table, message) -> {
                if (table != null && !table.has("gpChoices") && section.cachedDashboard()) {
                    try {
                        table.put("date", new java.text.SimpleDateFormat("yyyy-MM-dd", Locale.ROOT).format(new Date()));
                    } catch (org.json.JSONException error) {
                        callback.ready(null, "Could not date the official " + section.dashboardLabel() + " report.");
                        return;
                    }
                }
                callback.ready(table, message);
            });
            source.savedVillage = savedGp(section.service, profile);
            source.start();
            return source::cancel;
        }, result);
    }

    private void loadOfficialEpmis(String profile, String[] fields, EpmisLevel level, boolean refresh,
                                   OfficialReportPreload.Result result) {
        prepareReportProfile(profile);
        EpmisLevel scope = fields[3].matches("[0-9]+") ? EpmisLevel.PANCHAYAT : EpmisLevel.MANDAL;
        if (refresh || level == scope) {
            fetchEpmis(fields, refresh ? level : scope, refresh, result);
            return;
        }
        fetchEpmis(fields, scope, false, (report, message) -> {
            if (!profile.equals(tlrProfile()) || isDestroyed()) return;
            if (report != null && report.optJSONObject(level.key) != null) result.ready(report, message);
            else fetchEpmis(fields, level, false, result);
        });
    }

    private void fetchEpmis(String[] fields, EpmisLevel scope, boolean refresh, OfficialReportPreload.Result result) {
        reportPreload.load("EPMIS:" + scope.key, refresh, callback -> {
            EpmisSource source = new EpmisSource(this, fields[0],
                    scope == EpmisLevel.DISTRICT ? "" : fields[1],
                    scope == EpmisLevel.PANCHAYAT ? fields[2] : "", fields[3], callback::ready);
            source.savedVillage = savedGp("epmis", tlrProfile());
            source.start();
            return source::cancel;
        }, result);
    }

    private void syncDashboard(LinearLayout panel, MenuSection section, boolean refresh) {
        LinearLayout content = (LinearLayout) panel.getChildAt(panel.getChildCount() - 1);
        String profile = tlrProfile();
        String[] fields = profile.split(Pattern.quote("|"), -1);
        String title = section.dashboardLabel();
        if (section == MenuSection.LAYOUT && !layoutStateMatches()) {
            content.removeAllViews();
            content.addView(label("Layout Report is available for Telangana GP profiles.", 15, 0xff34483b, true));
            return;
        }
        if (fields.length != 4 || fields[0].isEmpty() || fields[1].isEmpty() || fields[2].isEmpty()
                || (section == MenuSection.TLR && !fields[3].matches("[0-9]+"))) {
            content.removeAllViews();
            content.addView(label(section == MenuSection.TLR
                    ? "Enter District, Mandal, Gram Panchayat, and LGD Code in your profile."
                    : "Enter District, Mandal, and Gram Panchayat in your GP profile.", 15, 0xff34483b, true));
            return;
        }
        prepareReportProfile(profile);
        // A completed preload calls us back immediately. Avoid creating two WebViews for the same table.
        if (refresh || !reportPreload.isReady(section.service)) {
            showCachedDashboard(content, section, profile, "Verifying the official " + title + " report…");
        }
        View page = currentScreenView;
        loadOfficialReport(profile, fields, section, refresh, (table, message) -> {
            if (isFinishing() || isDestroyed() || page != currentScreenView || !profile.equals(tlrProfile())
                    || (section == MenuSection.LAYOUT && !layoutStateMatches())) return;
            if (chooseReportGp(table, section.service, profile, () -> syncDashboard(panel, section, true))) return;
            if (table == null) {
                String prefix = section.cachePrefix();
                boolean hasSaved = profile.equals(prefs.getString(prefix + "profile", ""));
                showCachedDashboard(content, section, profile, hasSaved ? message + " Showing the last saved report." : message);
                return;
            }
            try {
                String prefix = section.cachePrefix();
                String serialized = table.toString();
                if (!profile.equals(prefs.getString(prefix + "profile", ""))
                        || !serialized.equals(prefs.getString(prefix + "report", ""))) {
                    ReportData report = dashboardData(section, table);
                    prefs.edit().putString(prefix + "profile", profile).putString(prefix + "url", table.getString("url"))
                            .putString(prefix + "verifiedGp", table.optString("verifiedGp", fields[2]))
                            .putString(prefix + "report", serialized).apply();
                    saveDashboardLocally(section, report);
                }
                showCachedDashboard(content, section, profile, section == MenuSection.LAYOUT
                        ? "Verified GP report" : "Verified and synced");
            } catch (org.json.JSONException malformed) {
                showCachedDashboard(content, section, profile, "Could not save the verified report.");
            }
        });
    }

    private void showCachedDashboard(LinearLayout content, MenuSection section, String profile, String message) {
        if (tlrTableView != null) {
            destroyTlrView(tlrTableView);
            tlrTableView = null;
        }
        content.removeAllViews();
        if (!message.isEmpty()) content.addView(label(message, 15, 0xff34483b, true));
        String prefix = section.cachePrefix();
        if (!profile.equals(prefs.getString(prefix + "profile", ""))) return;
        try {
            ReportData report = dashboardData(section, new JSONObject(prefs.getString(prefix + "report", "")));
            String count = report.rows.size() + " records";
            if (section == MenuSection.LAYOUT) {
                String[] fields = profile.split(Pattern.quote("|"), -1);
                count = fields[0] + " · " + fields[1] + " · " + fields[2] + "\n"
                        + (report.rows.isEmpty() ? "No applications" : "Applications: " + report.rows.size());
            }
            TextView heading = label(report.title + " · " + count, 16, panchayatHeadingColor(), true);
            heading.setTextColor(panchayatHeadingColor());
            content.addView(heading);
            content.addView(exportButtons(report));
            tlrTableView = createTlrReader();
            content.addView(tlrTableView, new LinearLayout.LayoutParams(-1, 0, 1));
            String html = report.showTotals ? TlrTableHtml.renderBlueWithTotals(report.headers, report.rows)
                    : TlrTableHtml.renderBlue(report.headers, report.rows);
            tlrTableView.loadDataWithBaseURL(null, html, "text/html", "UTF-8", null);
        } catch (org.json.JSONException malformed) {
            content.addView(label("The saved " + section.dashboardLabel() + " report could not be read.", 15, 0xff34483b, false));
        }
    }

    private ReportData dashboardData(MenuSection section, JSONObject json) throws org.json.JSONException {
        JSONArray headers = json.getJSONArray("headers");
        String[] names = new String[headers.length()];
        for (int i = 0; i < names.length; i++) names[i] = headers.getString(i);
        ReportData report = new ReportData(section.dashboardLabel() + " " + json.getString("date"), names);
        report.showTotals = section == MenuSection.TLR;
        report.spreadsheetPdf = true;
        JSONArray rows = json.getJSONArray("rows");
        for (int i = 0; i < rows.length(); i++) {
            JSONArray row = rows.getJSONArray(i);
            String[] cells = new String[names.length];
            for (int j = 0; j < cells.length; j++) cells[j] = row.optString(j);
            report.add(cells);
        }
        return report;
    }

    private void saveDashboardLocally(MenuSection section, ReportData report) {
        String folder = section.service.toLowerCase(Locale.ROOT);
        new Thread(() -> {
            File directory = new File(getFilesDir(), folder);
            if (!directory.isDirectory() && !directory.mkdirs()) return;
            File target = new File(directory, report.title.replace(' ', '_') + ".xlsx");
            android.util.AtomicFile file = new android.util.AtomicFile(target);
            FileOutputStream output = null;
            try {
                output = file.startWrite();
                final FileOutputStream opened = output;
                OutputStream stream = new java.io.FilterOutputStream(opened) {
                    @Override public void close() throws IOException { flush(); }
                };
                ReportExport.excel(stream, report.title, report.headers, report.rows);
                file.finishWrite(output);
            } catch (IOException failure) {
                if (output != null) file.failWrite(output);
                runOnUiThread(() -> Toast.makeText(this, section.dashboardLabel() + " synced, but the Excel copy could not be saved.",
                        Toast.LENGTH_LONG).show());
            }
        }, folder + "-excel-save").start();
    }

    private static final String ERROR_EXCEL = "Excel";
    private static final String ERROR_FIRESTORE = "Firebase Cloud";

    private static final int FIREBASE_REPORT_PAGE_SIZE = 200;
    private static final java.util.concurrent.Executor FIREBASE_REPORT_WORKER =
            java.util.concurrent.Executors.newSingleThreadExecutor(task -> new Thread(() -> {
                android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND);
                task.run();
            }, "firebase-report-worker"));

    // Accessed only by FIREBASE_REPORT_WORKER. Keep the latest snapshot when reopening the screen.
    private static volatile java.io.File reportSnapshotFile;
    private static volatile Book reportSnapshot;
    private final Object usageLock = new Object();

    private PreparedErrorReport preparedErrorReport;

    private static final class PreparedErrorReport {
        final List<Object> key;
        final String summary;
        final int count;
        final DemandErrorReport<SearchHit> analysis;
        final Map<String, Map<String, ReportData>> links;

        PreparedErrorReport(List<Object> key, String summary, int count, DemandErrorReport<SearchHit> analysis,
                Map<String, Map<String, ReportData>> links) {
            this.key = key;
            this.summary = summary;
            this.count = count;
            this.analysis = analysis;
            this.links = links;
        }
    }

    private void addErrorReportMenu(LinearLayout panel, View dashboard) {
        addMenuItem(panel, "Crash Report", this::showCrashReport);
        TextView heading = label("Report Source", 15, 0xff194b34, true);
        panel.addView(heading);
        CheckBox excel = new CheckBox(this);
        excel.setText(ERROR_EXCEL);
        excel.setChecked(prefs.getBoolean("error_report_excel", selectedSource != SOURCE_FIRESTORE));
        new ReportMenuDesign(this, darkTheme).cardSurface(excel);
        new ReportMenuDesign(this, darkTheme).addTile(panel, excel);
        CheckBox firestore = new CheckBox(this);
        firestore.setText(ERROR_FIRESTORE);
        firestore.setChecked(prefs.getBoolean("error_report_firestore", selectedSource != SOURCE_EXCEL));
        new ReportMenuDesign(this, darkTheme).cardSurface(firestore);
        new ReportMenuDesign(this, darkTheme).addTile(panel, firestore);
        if (!books.isEmpty()) addMenuItem(panel, "Set Excel Demand Types",
                () -> configureExcelDemandTypes(() -> showMenu(MenuSection.ERROR_REPORT)));

        TextView progress = label("", 15, 0xff34483b, false);
        panel.addView(progress);
        LinearLayout reports = new LinearLayout(this);
        reports.setOrientation(LinearLayout.VERTICAL);
        panel.addView(reports);

        TextView sync = addMenuItem(panel, "Sync Firebase", () -> {});
        class ReportSession {
            int generation;
            boolean busy;
            List<Object> reportKey;

            void refresh(boolean forceSync) {
                if (busy) return;
                sync.setEnabled(firestore.isChecked());
                prefs.edit().putBoolean("error_report_excel", excel.isChecked())
                        .putBoolean("error_report_firestore", firestore.isChecked()).apply();
                if (reports.getChildCount() == 0) {
                    for (String title : Arrays.asList("Double House Number", "Same Name · Different House Numbers")) {
                        LinearLayout category = addErrorReportCategory(reports, title);
                        addPendingErrorReport(category, "Online Demand");
                        addPendingErrorReport(category, "Offline Demand");
                    }
                    addPendingErrorReport(reports, "Online Demand High");
                    addPendingErrorReport(reports, "Offline Demand High");
                }
                List<Book> local = new ArrayList<>();
                if (excel.isChecked()) for (Book book : books) if (!book.firestore) local.add(book);
                String source = excel.isChecked()
                        ? (firestore.isChecked() ? ERROR_EXCEL + " + " + ERROR_FIRESTORE : ERROR_EXCEL)
                        : ERROR_FIRESTORE;
                if (!excel.isChecked() && !firestore.isChecked()) {
                    reports.removeAllViews();
                    progress.setText("Select at least one report source.");
                    return;
                }
                if (!firestore.isChecked()) {
                    analyze(local, null, source, "");
                    return;
                }
                if (!firebaseConfigured || cloudDb == null || firebaseAuth == null
                        || firebaseAuth.getCurrentUser() == null) {
                    analyze(local, null, source, "Sign in to load Firebase Cloud records.");
                    return;
                }
                String path = firestoreRecordsPath();
                android.util.AtomicFile file = firebaseReportCache(path, "error-report-");
                reportKey = new ArrayList<>();
                reportKey.add(file.getBaseFile());
                reportKey.add(source);
                for (Book book : local) {
                    reportKey.add(book);
                    reportKey.add(book.rows);
                    reportKey.add(prefs.getString("excel_demand_type:" + book.file, "Automatic"));
                }
                PreparedErrorReport ready = preparedErrorReport;
                if (ready != null && reportKey.equals(ready.key)) {
                    display(ready, "");
                    if (!forceSync) return;
                }
                setBusy(true);
                if (forceSync) download(path, file, local, source);
                else {
                    progress.setText("Opening saved data from this phone.");
                    FIREBASE_REPORT_WORKER.execute(() -> showSavedReport(path, file, local, source, ""));
                }
            }

            void showSavedReport(String path, android.util.AtomicFile file, List<Book> local, String source,
                    String failureMessage) {
                Book cached = readSavedFirebaseReport(path, file);
                String notice = failureMessage;
                if (cached == null) {
                    if (notice.isEmpty()) notice = "Tap Sync Firebase to download records.";
                } else if (!notice.isEmpty()) {
                    notice += "\nShowing the last saved report.";
                }
                String message = notice;
                runOnUiThread(() -> {
                    if (isActive()) analyze(local, cached, source, message);
                });
            }

            void setBusy(boolean value) {
                busy = value;
                if (!value) CrashReports.operation("");
                excel.setEnabled(!value);
                firestore.setEnabled(!value);
                sync.setEnabled(!value && firestore.isChecked());
            }

            boolean isActive() {
                return !isDestroyed() && !isFinishing() && menuScreenView == dashboard;
            }

            void download(String path, android.util.AtomicFile file, List<Book> local, String source) {
                CrashReports.operation("Error Reports: syncing Firebase");
                progress.setText("Syncing Firebase records…");
                com.google.firebase.firestore.CollectionReference collection = cloudDb.collection(path);
                FIREBASE_REPORT_WORKER.execute(() -> {
                    Book downloaded;
                    try {
                        downloaded = downloadFirebaseReport(collection, count -> runOnUiThread(() -> {
                            if (isActive()) progress.setText("Downloading from Firebase cloud: " + count + " records");
                        }));
                    } catch (Exception failure) {
                        if (failure instanceof InterruptedException) Thread.currentThread().interrupt();
                        android.util.Log.e("DemandRegister", "Could not sync Firebase error reports", failure);
                        Throwable cause = failure.getCause() == null ? failure : failure.getCause();
                        String detail = failure instanceof java.util.concurrent.TimeoutException
                                ? "The request timed out. Try Sync Firebase again." : cause.getLocalizedMessage();
                        String reason = "Could not sync Firebase" + (detail == null ? "." : ": " + detail);
                        showSavedReport(path, file, local, source, reason);
                        return;
                    }

                    String result = saveFirebaseReport(file, downloaded);
                    runOnUiThread(() -> {
                        preparedErrorReport = null;
                        if (isActive()) analyze(local, downloaded, source, result, !result.isEmpty());
                    });
                });
            }

            void display(PreparedErrorReport ready, String message) {
                String origin = ready.key == null ? "" : "Showing saved data from this phone.\n";
                progress.setText(origin + ready.summary + (message.isEmpty() ? "" : "\n" + message));
                reports.removeAllViews();
                renderErrorReports(reports, ready.count, ready.analysis, ready.links,
                        () -> showFullScreenPage(dashboard, null));
                setBusy(false);
            }

            void analyze(List<Book> local, Book cloud, String source, String message) {
                analyze(local, cloud, source, message, false);
            }

            void analyze(List<Book> local, Book cloud, String source, String message, boolean downloadOnly) {
                CrashReports.operation("Error Reports: analyzing records");
                int request = ++generation;
                setBusy(true);
                List<Object> key = cloud == null || downloadOnly ? null : reportKey;
                progress.setText(downloadOnly ? "Preparing reports from downloaded data."
                        : "Preparing reports from data on this phone.");
                FIREBASE_REPORT_WORKER.execute(() -> {
                    try {
                        ArrayList<SearchHit> records = new ArrayList<>();
                        for (Book book : local) collectErrorRecords(book, records);
                        LinkedHashSet<String> cloudFiles = new LinkedHashSet<>();
                        if (cloud != null) {
                            LinkedHashSet<String> localRows = new LinkedHashSet<>();
                            for (SearchHit hit : records) localRows.add(errorReportSourceRow(hit));
                            ArrayList<SearchHit> cloudRows = new ArrayList<>();
                            collectErrorRecords(cloud, cloudRows);
                            for (SearchHit hit : cloudRows) {
                                cloudFiles.add(hit.record.optString("_sourceWorkbook", "Firestore record"));
                                String row = errorReportSourceRow(hit);
                                if (row.isEmpty() || !localRows.contains(row)) records.add(hit);
                            }
                        }
                        DemandErrorReport<SearchHit> analysis = new DemandErrorReport<>();
                        for (SearchHit hit : records) {
                            analysis.add(demandType(hit.book, hit.record), new DemandErrorReport.Row<>(
                                    hit, houseNumber(hit.record), ownerName(hit.record), houseTax(hit.record)));
                        }
                        analysis.compare();
                        Map<String, Map<String, ReportData>> reportLinks = prepareErrorReports(source, analysis);
                        String summary = "Excel files: " + local.size() + " · Firebase files: "
                                + cloudFiles.size() + " · Firebase records: "
                                + (cloud == null ? 0 : cloud.rows.length());
                        PreparedErrorReport ready = new PreparedErrorReport(key, summary, records.size(),
                                analysis, reportLinks);
                        runOnUiThread(() -> {
                            if (request != generation || !isActive()) return;
                            if (key != null) preparedErrorReport = ready;
                            display(ready, message);
                        });
                    } catch (RuntimeException error) {
                        android.util.Log.e("DemandRegister", "Error report analysis failed", error);
                        runOnUiThread(() -> {
                            if (request == generation && isActive()) {
                                setBusy(false);
                                progress.setText("Could not analyze these records. Try one report source at a time.");
                            }
                        });
                    }
                });
            }
        }
        ReportSession session = new ReportSession();
        excel.setOnCheckedChangeListener((view, checked) -> session.refresh(false));
        firestore.setOnCheckedChangeListener((view, checked) -> session.refresh(false));
        sync.setOnClickListener(view -> session.refresh(true));
        panel.post(() -> session.refresh(false));
    }
    private android.util.AtomicFile firebaseReportCache(String path, String prefix) {
        String scope = cloudDb.getApp().getOptions().getProjectId()
                + "|" + firebaseAuth.getCurrentUser().getUid() + "|" + path;
        return new android.util.AtomicFile(new java.io.File(getFilesDir(),
                prefix + sha256Hex(scope) + ".jsonl"));
    }

    private Book downloadFirebaseReport(com.google.firebase.firestore.CollectionReference collection,
            java.util.function.IntConsumer progress) throws java.util.concurrent.ExecutionException,
            InterruptedException, java.util.concurrent.TimeoutException {
        Book book = new Book("Firestore Cloud", null, new JSONArray(), new ArrayList<>());
        book.firestore = true;
        book.collectionPath = collection.getPath();
        com.google.firebase.firestore.Query query = collection
                .orderBy(com.google.firebase.firestore.FieldPath.documentId())
                .limit(FIREBASE_REPORT_PAGE_SIZE);
        DocumentSnapshot cursor = null;
        while (true) {
            com.google.firebase.firestore.Query page = cursor == null ? query : query.startAfter(cursor);
            List<DocumentSnapshot> documents = Tasks.await(page.get(com.google.firebase.firestore.Source.SERVER),
                    45, java.util.concurrent.TimeUnit.SECONDS).getDocuments();
            recordFirestoreUsage(Math.max(1L, documents.size()), 0L, 0L, "report_sync");
            for (DocumentSnapshot document : documents) book.rows.put(firestoreDocumentToRow(document));
            progress.accept(book.rows.length());
            if (documents.size() < FIREBASE_REPORT_PAGE_SIZE) return book;
            cursor = documents.get(documents.size() - 1);
        }
    }

    private static String saveFirebaseReport(android.util.AtomicFile file, Book book) {
        String message = "";
        java.io.FileOutputStream output = null;
        try {
            output = file.startWrite();
            java.io.BufferedWriter writer = new java.io.BufferedWriter(new java.io.OutputStreamWriter(
                    output, java.nio.charset.StandardCharsets.UTF_8));
            for (int index = 0; index < book.rows.length(); index++) {
                JSONObject row = book.rows.optJSONObject(index);
                if (row == null) continue;
                writer.write(row.toString());
                writer.newLine();
            }
            writer.flush();
            file.finishWrite(output);
            output = null;
        } catch (java.io.IOException | RuntimeException failure) {
            android.util.Log.e("DemandRegister", "Could not save the Firebase report", failure);
            message = "Records loaded, but could not be saved on this device.";
        } finally {
            if (output != null) file.failWrite(output);
        }
        reportSnapshotFile = file.getBaseFile();
        reportSnapshot = book;
        return message;
    }

    private void recordLocalCacheSaved(java.io.File cacheFile, Book book, boolean updateTimestamp) {
        if (prefs == null || book == null || book.rows == null) return;
        DemandPaymentLogic.SnapshotStats stats = DemandPaymentLogic.summarizeSnapshot(book.rows);
        long bytes = cacheFile != null && cacheFile.exists() ? cacheFile.length() : 0L;
        SharedPreferences.Editor editor = prefs.edit()
                .putLong("fs_cache_total", stats.totalRecords)
                .putLong("fs_cache_online", stats.onlineRecords)
                .putLong("fs_cache_offline", stats.offlineRecords)
                .putLong("fs_cache_bytes", bytes);
        if (updateTimestamp) editor.putLong("fs_cache_last_sync", System.currentTimeMillis());
        editor.apply();
    }

    private void recordFirestoreUsage(long reads, long writes, long deletes, String category) {
        if (prefs == null) return;
        if (reads <= 0 && writes <= 0 && deletes <= 0) return;
        synchronized (usageLock) {
            String today = FirestoreUsageTracker.quotaDayKey(System.currentTimeMillis());
            String savedDay = prefs.getString("fs_usage_day", "");
            boolean reset = !today.equals(savedDay);
            long curReads = reset ? 0L : prefs.getLong("fs_usage_reads", 0L);
            long curWrites = reset ? 0L : prefs.getLong("fs_usage_writes", 0L);
            long curDeletes = reset ? 0L : prefs.getLong("fs_usage_deletes", 0L);
            long searchReads = reset ? 0L : prefs.getLong("fs_usage_search_reads", 0L);
            long reportReads = reset ? 0L : prefs.getLong("fs_usage_report_reads", 0L);
            long payReads = reset ? 0L : prefs.getLong("fs_usage_pay_reads", 0L);
            long payWrites = reset ? 0L : prefs.getLong("fs_usage_pay_writes", 0L);
            long uploadWrites = reset ? 0L : prefs.getLong("fs_usage_upload_writes", 0L);

            curReads += Math.max(0L, reads);
            curWrites += Math.max(0L, writes);
            curDeletes += Math.max(0L, deletes);
            if ("search".equals(category)) searchReads += Math.max(0L, reads);
            else if ("report_sync".equals(category)) reportReads += Math.max(0L, reads);
            else if ("payment_sync".equals(category)) {
                payReads += Math.max(0L, reads);
                payWrites += Math.max(0L, writes);
            } else if ("upload".equals(category)) {
                uploadWrites += Math.max(0L, writes);
            }

            prefs.edit()
                    .putString("fs_usage_day", today)
                    .putLong("fs_usage_reads", curReads)
                    .putLong("fs_usage_writes", curWrites)
                    .putLong("fs_usage_deletes", curDeletes)
                    .putLong("fs_usage_search_reads", searchReads)
                    .putLong("fs_usage_report_reads", reportReads)
                    .putLong("fs_usage_pay_reads", payReads)
                    .putLong("fs_usage_pay_writes", payWrites)
                    .putLong("fs_usage_upload_writes", uploadWrites)
                    .apply();
        }
    }

    private FirestoreUsageTracker.DailyUsage readFirestoreUsage() {
        synchronized (usageLock) {
            String today = FirestoreUsageTracker.quotaDayKey(System.currentTimeMillis());
            String savedDay = prefs.getString("fs_usage_day", "");
            boolean sameDay = today.equals(savedDay);
            long fileBytes = prefs.getLong("fs_cache_bytes", 0L);
            if (cloudDb != null && firebaseAuth != null && firebaseAuth.getCurrentUser() != null) {
                try {
                    java.io.File cacheFile = firebaseReportCache(firestoreRecordsPath(), "demand-report-").getBaseFile();
                    if (cacheFile.exists()) fileBytes = cacheFile.length();
                } catch (Exception ignored) {}
            }
            return new FirestoreUsageTracker.DailyUsage(
                    today,
                    sameDay ? prefs.getLong("fs_usage_reads", 0L) : 0L,
                    sameDay ? prefs.getLong("fs_usage_writes", 0L) : 0L,
                    sameDay ? prefs.getLong("fs_usage_deletes", 0L) : 0L,
                    sameDay ? prefs.getLong("fs_usage_search_reads", 0L) : 0L,
                    sameDay ? prefs.getLong("fs_usage_report_reads", 0L) : 0L,
                    sameDay ? prefs.getLong("fs_usage_pay_reads", 0L) : 0L,
                    sameDay ? prefs.getLong("fs_usage_pay_writes", 0L) : 0L,
                    sameDay ? prefs.getLong("fs_usage_upload_writes", 0L) : 0L,
                    prefs.getLong("fs_cache_total", 0L),
                    prefs.getLong("fs_cache_online", 0L),
                    prefs.getLong("fs_cache_offline", 0L),
                    fileBytes,
                    prefs.getLong("fs_cache_last_sync", 0L)
            );
        }
    }

    private String formatSyncTimestamp(long epochMs) {
        if (epochMs <= 0) return "ఇంకా Sync చేయలేదు";
        return new java.text.SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault())
                .format(new Date(epochMs));
    }

    private static Book readSavedFirebaseReport(String path, android.util.AtomicFile file) {
        if (file.getBaseFile().equals(reportSnapshotFile)) return reportSnapshot;
        try (java.io.BufferedReader input = new java.io.BufferedReader(new java.io.InputStreamReader(
                file.openRead(), java.nio.charset.StandardCharsets.UTF_8))) {
            JSONArray rows = new JSONArray();
            for (String line; (line = input.readLine()) != null;) rows.put(new JSONObject(line));
            Book cached = new Book("Firestore Cloud", null, rows, new ArrayList<>());
            cached.firestore = true;
            cached.collectionPath = path;
            reportSnapshotFile = file.getBaseFile();
            reportSnapshot = cached;
            return cached;
        } catch (java.io.FileNotFoundException missing) {
            return null;
        } catch (java.io.IOException | org.json.JSONException failure) {
            android.util.Log.e("DemandRegister", "Could not read the saved Firebase report", failure);
            return null;
        }
    }

    private void configureExcelDemandTypes(Runnable onChange) {
        List<Book> local = new ArrayList<>();
        for (Book book : books) if (!book.firestore) local.add(book);
        String[] names = new String[local.size()];
        for (int i = 0; i < local.size(); i++) {
            Book book = local.get(i);
            String type = prefs.getString("excel_demand_type:" + book.file, "Automatic");
            names[i] = book.name + " · " + type;
        }
        new AlertDialog.Builder(this).setTitle("Excel Demand Types").setItems(names, (dialog, which) -> {
            Book book = local.get(which);
            String[] types = {"Automatic", "Online", "Offline"};
            new AlertDialog.Builder(this).setTitle(book.name).setItems(types, (selection, index) -> {
                prefs.edit().putString("excel_demand_type:" + book.file, types[index]).apply();
                onChange.run();
            }).show();
        }).setNegativeButton("Close", null).show();
    }

    private void collectErrorRecords(Book book, ArrayList<SearchHit> records) {
        for (int i = 0; i < book.rows.length(); i++) {
            JSONObject record = book.rows.optJSONObject(i);
            if (record != null) records.add(new SearchHit(record, book));
        }
    }

    private String errorReportSourceRow(SearchHit hit) {
        JSONObject record = hit.record;
        String row = record.optString("_row", "").trim();
        if (row.isEmpty()) return "";
        return new JSONArray(Arrays.asList(
                record.optString("_sourceWorkbook", hit.book.name).trim().toLowerCase(Locale.ROOT),
                record.optString("_sheet", "0"), row, demandType(hit.book, record),
                houseNumber(record), ownerName(record), houseTax(record))).toString();
    }

    private Map<String, Map<String, ReportData>> prepareErrorReports(String source, DemandErrorReport<SearchHit> analysis) {
        Map<String, Map<String, ReportData>> links = new LinkedHashMap<>();
        for (boolean byHouse : new boolean[]{true, false}) {
            String title = byHouse ? "Double House Number" : "Same Name · Different House Numbers";
            Map<String, ReportData> category = new LinkedHashMap<>();
            links.put(title, category);
            for (String type : Arrays.asList("Online", "Offline")) {
                DemandErrorReport.Side<SearchHit> side = "Online".equals(type) ? analysis.online : analysis.offline;
                List<List<DemandErrorReport.Row<SearchHit>>> groups = side.groups(byHouse);
                ReportData report = new ReportData(title + " · " + type + " Demand · " + source,
                        "Group", "Serial No.", "House No.", "Owner Name", "House Tax", "Source");
                for (List<DemandErrorReport.Row<SearchHit>> group : groups) {
                    JSONObject first = group.get(0).record.record;
                    String groupLabel = byHouse ? houseNumber(first) : ownerName(first);
                    for (DemandErrorReport.Row<SearchHit> row : group) {
                        SearchHit hit = row.record;
                        JSONObject record = hit.record;
                        report.add(groupLabel, serialNumber(record), houseNumber(record), ownerName(record),
                                houseTax(record), recordSourceText(hit.book, record));
                    }
                }
                category.put(type + " Demand · " + groups.size() + " groups · " + report.rows.size() + " records",
                        report);
            }
        }
        ReportData onlineHigh = comparisonReport("Online Demand High", source);
        ReportData offlineHigh = comparisonReport("Offline Demand High", source);
        addDemandComparisons(onlineHigh, analysis.onlineHigh);
        addDemandComparisons(offlineHigh, analysis.offlineHigh);
        Map<String, ReportData> comparisons = new LinkedHashMap<>();
        links.put("", comparisons);
        comparisons.put("Online Demand High · " + onlineHigh.rows.size(), onlineHigh);
        comparisons.put("Offline Demand High · " + offlineHigh.rows.size(), offlineHigh);
        return links;
    }

    private void renderErrorReports(LinearLayout panel, int recordCount, DemandErrorReport<SearchHit> analysis,
            Map<String, Map<String, ReportData>> reportLinks, Runnable back) {
        TextView overview = label("Records checked: " + recordCount + " · Online: " + analysis.online.count
                + " · Offline: " + analysis.offline.count, 15, 0xff194b34, true);
        panel.addView(overview);
        overview.setPadding(0, 0, 0, dp(8));
        if (analysis.missingHouse + analysis.missingOwner + analysis.missingTax + analysis.unknownType > 0) {
            panel.addView(label("Missing or unreadable fields · House No.: " + analysis.missingHouse
                    + " · Owner Name: " + analysis.missingOwner + " · House Tax: " + analysis.missingTax
                    + " · Demand Type: " + analysis.unknownType, 13, 0xff34483b, false));
        }
        for (Map.Entry<String, Map<String, ReportData>> section : reportLinks.entrySet()) {
            LinearLayout category = section.getKey().isEmpty() ? panel : addErrorReportCategory(panel, section.getKey());
            for (Map.Entry<String, ReportData> link : section.getValue().entrySet()) {
                addReportLink(category, link.getKey(), link.getValue(), back);
            }
        }
        String comparisonStatus = "Matched house number and owner: " + analysis.matched
                + " · Equal tax: " + analysis.equal + " · Duplicate matches: " + analysis.ambiguous
                + " · Unreadable tax: " + analysis.unreadablePairs;
        panel.addView(label(comparisonStatus, 14, 0xff444b47, false));
        if (analysis.online.count == 0 || analysis.offline.count == 0) {
            panel.addView(label("Load both Online and Offline Demand to compare house tax.", 14, 0xff444b47, false));
        }
    }

    private LinearLayout addErrorReportCategory(LinearLayout panel, String title) {
        LinearLayout category = new LinearLayout(this);
        category.setOrientation(LinearLayout.VERTICAL);
        category.setPadding(dp(10), dp(10), dp(10), dp(10));
        new ReportMenuDesign(this, darkTheme).cardSurface(category);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.bottomMargin = dp(8);
        panel.addView(category, params);
        category.addView(label(title, 17, 0xff194b34, true));
        return category;
    }

    private void addPendingErrorReport(LinearLayout panel, String title) {
        TextView tile = addMenuItem(panel, title, () -> {});
        tile.setEnabled(false);
    }

    private void addDemandComparisons(ReportData report, List<DemandErrorReport.Pair<SearchHit>> pairs) {
        for (DemandErrorReport.Pair<SearchHit> pair : pairs) {
            JSONObject online = pair.online.record.record;
            JSONObject offline = pair.offline.record.record;
            report.add(houseNumber(online), ownerName(online), serialNumber(online), serialNumber(offline),
                    pair.online.tax.toPlainString(), pair.offline.tax.toPlainString(),
                    pair.online.tax.subtract(pair.offline.tax).abs().toPlainString());
        }
    }

    private ReportData comparisonReport(String title, String source) {
        return new ReportData(title + " · " + source, "House No.", "Owner Name", "Online Serial No.",
                "Offline Serial No.", "Online House Tax", "Offline House Tax", "Difference");
    }

    private String serialNumber(JSONObject record) {
        String value = recordField(record, "Serial Number", "Serial No", "S.No", "Sl No", "Sr No");
        return value.isEmpty() ? record.optString("_row", "") : value;
    }

    private String houseTax(JSONObject record) {
        return recordField(record, "House Tax", "House Tax Amount", "Property Tax", "Property Tax Amount", "ఇంటి పన్ను");
    }

    private void addReportLink(LinearLayout panel, String caption, ReportData report, Runnable back) {
        addMenuItem(panel, caption, () -> showReportData(report, back));
    }

    private LinearLayout openReportPage(String title, Runnable back) {
        return openReportPage(title, back, true);
    }

    private int panchayatHeadingColor() {
        return darkTheme ? 0xffa9d1ff : PanchayatReportStyle.BLUE;
    }

    private LinearLayout openPanchayatReportPage(String title, Runnable back) {
        return openReportPage(title, back, false, true);
    }

    private LinearLayout openReportPage(String title, Runnable back, boolean scrollContent) {
        return openReportPage(title, back, scrollContent, false);
    }

    private LinearLayout openReportPage(String title, Runnable back, boolean scrollContent, boolean panchayatReport) {
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setBackgroundColor(uiFill(0xfff8f9fa));
        applySafeWindowInsets(page, 0, 4, 8);
        boolean labour = panchayatReport && "Labour Attendance".equals(title);
        ReportMenuDesign design = new ReportMenuDesign(this, darkTheme);
        page.setBackgroundColor(design.pageColor(false));
        page.addView(design.header(title, reportPlace(), labour, this::onBackPressed));
        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(dp(14), dp(8), dp(14), dp(14));
        if (scrollContent) {
            ScrollView scroll = new ScrollView(this);
            scroll.addView(panel);
            page.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        } else {
            page.addView(panel, new LinearLayout.LayoutParams(-1, 0, 1));
        }
        showFullScreenPage(page, null);
        reportBack = back;
        return panel;
    }

    private void showReportData(ReportData report, Runnable back) {
        showReportData(report, back, 0);
    }

    private void showReportData(ReportData report, Runnable back, int start) {
        final int pageSize = 50;
        int end = Math.min(start + pageSize, report.rows.size());
        LinearLayout panel = openReportPage(report.title, back);
        panel.addView(exportButtons(report));
        if (report.rows.isEmpty()) panel.addView(label("No matching records", 15, 0xff34483b, false));
        if (report.rows.size() > pageSize) {
            panel.addView(label("Records " + (start + 1) + "–" + end + " of " + report.rows.size(),
                    15, 0xff194b34, true));
            if (start > 0) addMenuItem(panel, "Previous 50", () -> showReportData(report, back, start - pageSize));
            if (end < report.rows.size()) addMenuItem(panel, "Next 50", () -> showReportData(report, back, end));
        }
        String group = null;
        for (int index = start; index < end; index++) {
            List<String> row = report.rows.get(index);
            if ("Group".equals(report.headers.get(0)) && !row.get(0).equals(group)) {
                group = row.get(0);
                panel.addView(label(group, 17, 0xff194b34, true));
            }
            LinearLayout card = new LinearLayout(this);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setPadding(dp(12), dp(10), dp(12), dp(10));
            card.setBackground(shape(Color.WHITE, dp(12), 0xffdce9df));
            for (int i = 0; i < row.size(); i++) {
                card.addView(label(report.headers.get(i) + ": " + row.get(i), 14, 0xff23362a, i == 0));
            }
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
            params.bottomMargin = dp(7);
            panel.addView(card, params);
        }
    }

    private ReportData makeDemandExport(String title, List<JSONObject> records, boolean paidReport) {
        ReportData report = new ReportData(title, "Serial No.", "House No.", "Assessment No.",
                "Owner Name", "Demand Type", "Arrears", "Current Demand",
                paidReport ? "Paid Amount (Total)" : "Unpaid Amount (Total)");
        for (JSONObject record : records) {
            String asmt = assessmentNumber(record);
            report.add(DemandPaymentLogic.cleanWholeNumber(serialNumber(record)), houseNumber(record),
                    asmt.isEmpty() ? "—" : asmt,
                    ownerName(record), DemandPaymentLogic.rowDemandType(record),
                    formatMoney(DemandPaymentLogic.arrearsAmount(record)),
                    formatMoney(DemandPaymentLogic.currentDemandAmount(record)),
                    formatMoney(unpaidAmount(record)));
        }
        return report;
    }

    private ReportData makeDemandSliceExport(String title, DemandPaymentLogic.ReportSlice slice, boolean paidReport) {
        ReportData report = new ReportData(title, "Serial No.", "House No.", "Assessment No.",
                "Owner Name", "Demand Type", "Arrears", "Current Demand",
                "Online Amount", "Offline Amount",
                paidReport ? "Paid Amount (Total)" : "Unpaid Amount (Total)");
        report.spreadsheetPdf = true;
        if (slice != null) {
            for (DemandPaymentLogic.ReportItem item : slice.items) {
                double combinedRow = (item.hasOnlineAmount || item.hasOfflineAmount)
                        ? ((item.hasOnlineAmount ? item.onlineAmount : 0) + (item.hasOfflineAmount ? item.offlineAmount : 0))
                        : item.totalAmount;
                report.add(
                        item.serialNo.isEmpty() ? "—" : item.serialNo,
                        item.houseNo.isEmpty() ? "—" : item.houseNo,
                        item.assessmentNo.isEmpty() ? "—" : item.assessmentNo,
                        item.ownerName.isEmpty() ? "—" : item.ownerName,
                        item.demandBadge,
                        formatMoney(item.arrears),
                        formatMoney(item.currentDemand),
                        item.hasOnlineAmount ? formatMoney(item.onlineAmount) : "—",
                        item.hasOfflineAmount ? formatMoney(item.offlineAmount) : "—",
                        formatMoney(combinedRow));
            }
            if (!slice.items.isEmpty()) {
                report.add(
                        "",
                        "TOTAL",
                        "Online: " + slice.onlineRecordCount,
                        "Offline: " + slice.offlineRecordCount,
                        "Total: " + slice.combinedRecordCount,
                        "",
                        "",
                        formatMoney(slice.onlineTotalAmount),
                        formatMoney(slice.offlineTotalAmount),
                        formatMoney(slice.combinedTotalAmount));
            }
        }
        return report;
    }

    private LinearLayout duplicateReportContent(ListView list, String demandType, boolean paidReport,
            List<ArrayList<JSONObject>> groups) {
        ArrayList<JSONObject> records = new ArrayList<>();
        for (List<JSONObject> group : groups) records.addAll(group);
        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.addView(exportButtons(makeDemandExport(
                demandType + (paidReport ? " Paid" : " Unpaid") + " Duplicate Records", records, paidReport)));
        panel.addView(list, new LinearLayout.LayoutParams(-1, 0, 1));
        return panel;
    }

    private LinearLayout exportButtons(ReportData report) {
        return exportButtons(() -> report);
    }

    private LinearLayout exportButtons(java.util.function.Supplier<ReportData> report) {
        LinearLayout actions = new LinearLayout(this);
        actions.setPadding(dp(8), 0, dp(8), dp(8));
        for (boolean pdf : new boolean[]{false, true}) {
            Button button = new Button(this);
            button.setText(pdf ? "↓ PDF" : "↓ Excel");
            button.setOnClickListener(v -> chooseReportFile(report.get(), pdf));
            actions.addView(button, new LinearLayout.LayoutParams(0, -2, 1));
        }
        return actions;
    }

    private void chooseReportFile(ReportData report, boolean pdf) {
        Intent save = new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE);
        save.setType(pdf ? "application/pdf" : XLSX_MIME);
        save.putExtra(Intent.EXTRA_TITLE, report.title.replaceAll("[^a-zA-Z0-9-]+", "_")
                + (pdf ? ".pdf" : ".xlsx"));
        pendingReportExport = report;
        exportAsPdf = pdf;
        try {
            startActivityForResult(save, SAVE_REPORT);
        } catch (android.content.ActivityNotFoundException error) {
            pendingReportExport = null;
            Toast.makeText(this, "No file picker is available.", Toast.LENGTH_LONG).show();
        }
    }

    private void saveReport(Uri destination, ReportData report, boolean pdf) {
        new Thread(() -> {
            boolean saved;
            try (OutputStream output = getContentResolver().openOutputStream(destination, "wt")) {
                if (output == null) throw new IOException("No writable destination");
                if (pdf && report.spreadsheetPdf) ReportExport.tablePdf(output, report.title, report.headers, report.rows, report.showTotals);
                else if (pdf) ReportExport.pdf(output, report.title, report.headers, report.rows);
                else ReportExport.excel(output, report.title, report.headers, report.rows, report.styledExcel);
                saved = true;
            } catch (Exception failure) {
                saved = false;
            }
            String status = saved ? "Report saved" : "Could not save report";
            runOnUiThread(() -> Toast.makeText(this, status, Toast.LENGTH_LONG).show());
        }, "report-export").start();
    }

    private void addSettingsMenu(LinearLayout panel) {
        addMenuItem(panel, "GP Server URL (Reports)", this::showGpServerSettingsDialog);
        addMenuItem(panel, "Crash Report", this::showCrashReport);
        addMenuItem(panel, "About", this::showAbout);
        addMenuItem(panel, "Check for Update", this::checkForUpdate);
        Switch theme = new Switch(this);
        theme.setText("Dark Theme");
        theme.setTextOn("Yes");
        theme.setTextOff("No");
        theme.setShowText(true);
        theme.setChecked(darkTheme);
        theme.setPadding(dp(10), dp(12), dp(10), dp(12));
        new ReportMenuDesign(this, darkTheme).cardSurface(theme);
        panel.addView(theme);
        theme.setOnCheckedChangeListener((button, enabled) -> {
            getSharedPreferences(APPEARANCE, MODE_PRIVATE).edit().putBoolean("dark", enabled).apply();
            recreate();
        });
        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)
                        != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            addMenuItem(panel, "Enable Update Notifications", () ->
                    requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS}, 4201));
        }
    }

    private GradientDrawable menuBoxBackground() {
        GradientDrawable background = new GradientDrawable();
        background.setColor(mixColor(darkTheme ? 0xff181a1b : Color.WHITE, DEFAULT_APP_COLOR, darkTheme ? .22f : .12f));
        background.setStroke(dp(1), DEFAULT_APP_COLOR);
        background.setCornerRadius(dp(14));
        return background;
    }

    private void showAbout() {
        android.webkit.WebView readme = new android.webkit.WebView(this);
        readme.setWebViewClient(new android.webkit.WebViewClient() {
            @Override public boolean shouldOverrideUrlLoading(android.webkit.WebView view,
                    android.webkit.WebResourceRequest request) {
                Uri uri = request.getUrl();
                if ("https".equals(uri.getScheme())) openReleaseLink(uri.toString());
                return true;
            }
        });
        readme.loadUrl("file:///android_asset/about/index.html");
        new AlertDialog.Builder(this).setTitle("About").setView(readme)
                .setPositiveButton("Close", null)
                .setOnDismissListener(dialog -> readme.destroy()).show();
    }

    private void checkForUpdate() {
        updatePrompt.check(true);
    }

    @Override protected void onResume() {
        super.onResume();
        PortalSession.onAppResume(this);
        boolean fromNotification = ReleaseUpdates.OPEN_UPDATE.equals(getIntent().getAction());
        if (fromNotification) getIntent().setAction(null);
        updatePrompt.resume(fromNotification);
    }

    @Override protected void onPause() {
        PortalSession.flushCookies();
        updatePrompt.pause();
        super.onPause();
    }

    @Override protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
    }

    private void openReleaseLink(String page) {
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(page)));
        } catch (android.content.ActivityNotFoundException e) {
            Toast.makeText(this, "No browser is available.", Toast.LENGTH_SHORT).show();
        }
    }

    private void addMenuTile(LinearLayout panel, MenuSection section) {
        int icon;
        switch (section) {
            case DCB_REPORT: icon = R.drawable.report_epmis; break;
            case DATA_SOURCE: icon = android.R.drawable.ic_menu_agenda; break;
            case FIRESTORE_DEMAND: icon = android.R.drawable.ic_menu_upload; break;
            case REPORTS: icon = R.drawable.report_epmis; break;
            case EXCEL_FILES: icon = R.drawable.report_layout; break;
            case FIREBASE: icon = android.R.drawable.ic_popup_sync; break;
            case ERROR_REPORT: icon = android.R.drawable.ic_dialog_alert; break;
            case EPANCHAYAT_REPORTS: icon = R.drawable.report_building; break;
            case LABOUR_ATTENDANCE: icon = R.drawable.report_person; break;
            default: icon = android.R.drawable.ic_menu_preferences;
        }
        addActionTile(panel, section.title, icon, () -> showMenu(section));
    }

    private void addDcbReportMenu(LinearLayout panel) {
        addMenuTile(panel, MenuSection.DATA_SOURCE);
        addMenuTile(panel, MenuSection.FIRESTORE_DEMAND);
        addMenuTile(panel, MenuSection.EXCEL_FILES);
        addMenuTile(panel, MenuSection.FIREBASE);
        addMenuTile(panel, MenuSection.ERROR_REPORT);
    }

    private void addDataSourceMenu(LinearLayout panel) {
        addMenuItem(panel, (selectedSource == SOURCE_EXCEL ? "✓  " : "   ") + "Excel files", () -> { returnToMainScreen(); selectSource(SOURCE_EXCEL, false); });
        addMenuItem(panel, (selectedSource == SOURCE_FIRESTORE ? "✓  " : "   ") + "Firebase / Firestore", () -> { returnToMainScreen(); selectSource(SOURCE_FIRESTORE, true); });
        addMenuItem(panel, (selectedSource == SOURCE_ALL ? "✓  " : "   ") + "All sources", () -> { returnToMainScreen(); selectSource(SOURCE_ALL, false); });
    }

    private void addFirestoreDemandMenu(LinearLayout panel) {
        addMenuItem(panel, ("Online".equals(firestoreDemandFilter) ? "✓  " : "   ")+"Online Demand", () -> selectFirestoreDemandFilter("Online"));
        addMenuItem(panel, ("Offline".equals(firestoreDemandFilter) ? "✓  " : "   ")+"Offline Demand", () -> selectFirestoreDemandFilter("Offline"));
        addMenuItem(panel, ("All".equals(firestoreDemandFilter) ? "✓  " : "   ")+"All (Online + Offline)", () -> selectFirestoreDemandFilter("All"));
    }

    private void addReportsMenu(LinearLayout panel) {
        addMenuItem(panel, "Paid List", () -> showDemandReport(true));
        addMenuItem(panel, "Unpaid List", () -> showDemandReport(false));
    }

    private void addExcelFilesMenu(LinearLayout panel) {
        addMenuItem(panel, "＋  Add Excel file", this::openPicker);
        LinearLayout uploadStatusCard = new LinearLayout(this);
        menuExcelStatusCard = uploadStatusCard;
        uploadStatusCard.setOrientation(LinearLayout.HORIZONTAL);
        uploadStatusCard.setGravity(Gravity.CENTER_VERTICAL);
        uploadStatusCard.setPadding(dp(12),dp(8),dp(12),dp(8));
        uploadStatusCard.setBackground(shape(Color.rgb(242,248,244),dp(12),Color.rgb(215,230,219)));
        LinearLayout.LayoutParams uploadStatusParams = new LinearLayout.LayoutParams(-1,-2);
        uploadStatusParams.topMargin=dp(7); panel.addView(uploadStatusCard,uploadStatusParams);
        menuExcelProgress = new ProgressBar(this);
        menuExcelProgress.setIndeterminate(true);
        LinearLayout.LayoutParams progressParams = new LinearLayout.LayoutParams(dp(22),dp(22));
        progressParams.rightMargin=dp(10); uploadStatusCard.addView(menuExcelProgress,progressParams);
        menuExcelStatus = label(excelUploadStatusText,13,Color.rgb(45,75,55),false);
        uploadStatusCard.addView(menuExcelStatus,new LinearLayout.LayoutParams(0,-2,1));
        uploadStatusCard.setVisibility(excelUploadStatusText.isEmpty() && !excelUploadInProgress ? View.GONE : View.VISIBLE);
        updateMenuExcelStatus();
        if (books.isEmpty()) {
            TextView none = label("ఇంకా Excel ఫైళ్లు జోడించలేదు", 13, Color.GRAY, false);
            none.setPadding(dp(8), dp(8), dp(8), dp(4)); panel.addView(none);
        } else {
            LinearLayout filesGroup = new LinearLayout(this);
            filesGroup.setOrientation(LinearLayout.VERTICAL);
            ArrayList<RadioButton> fileRadios=new ArrayList<>();
            RadioButton allFiles = new RadioButton(this);
            allFiles.setText("All uploaded Excel files"); allFiles.setTextSize(14);
            allFiles.setChecked(selectedBook == -1); fileRadios.add(allFiles); filesGroup.addView(allFiles);
            allFiles.setOnClickListener(v -> {
                for(RadioButton radio:fileRadios) radio.setChecked(radio==allFiles);
                selectSource(SOURCE_EXCEL, false); selectedBook = -1;
                status.setVisibility(View.VISIBLE); status.setText("Excel: అన్ని ఫైళ్లలో వెతుకుతున్నాం");
                if (search != null && !search.getText().toString().trim().isEmpty()) runSearch();
                returnToMainScreen();
            });
            for (int i = 0; i < books.size(); i++) {
                final int index = i; Book book = books.get(i);
                LinearLayout fileRow=new LinearLayout(this);
                fileRow.setOrientation(LinearLayout.HORIZONTAL);
                fileRow.setGravity(Gravity.CENTER_VERTICAL);
                LinearLayout.LayoutParams fileRowParams=new LinearLayout.LayoutParams(-1,-2);
                fileRowParams.topMargin=dp(2); filesGroup.addView(fileRow,fileRowParams);
                RadioButton choice = new RadioButton(this);
                choice.setText(book.name); choice.setTextSize(13); choice.setChecked(selectedBook == i);
                fileRadios.add(choice);
                fileRow.addView(choice,new LinearLayout.LayoutParams(0,-2,1));
                choice.setOnClickListener(v -> {
                    for(RadioButton radio:fileRadios) radio.setChecked(radio==choice);
                    selectSource(SOURCE_EXCEL, false); selectedBook = index;
                    status.setVisibility(View.VISIBLE); status.setText("Excel: " + book.name);
                    if (search != null && !search.getText().toString().trim().isEmpty()) runSearch();
                    returnToMainScreen();
                });
                ImageView delete=createExcelDeleteIcon(book.name);
                LinearLayout.LayoutParams deleteParams=new LinearLayout.LayoutParams(dp(42),dp(42));
                deleteParams.leftMargin=dp(4); fileRow.addView(delete,deleteParams);
                delete.setOnClickListener(v->confirmDeleteBook(index));
            }
            panel.addView(filesGroup);
        }
    }

    private void addFirebaseMenu(LinearLayout panel) {
        TextView cloudAccount = label(firebaseAuth != null && firebaseAuth.getCurrentUser() != null
                ? "Firebase ఖాతా: " + firebaseAuth.getCurrentUser().getEmail() + " · Sign out"
                : "Firebase ఖాతా తెరవండి / Sign in", 14, Color.rgb(48, 81, 65), true);
        ReportMenuDesign design = new ReportMenuDesign(this, darkTheme);
        cloudAccount.setGravity(Gravity.CENTER);
        cloudAccount.setMinimumHeight(dp(96));
        cloudAccount.setPadding(dp(8), dp(10), dp(8), dp(8));
        design.cardSurface(cloudAccount);
        design.addTile(panel, cloudAccount);
        cloudAccount.setOnClickListener(v -> {
            returnToMainScreen();
            if (firebaseAuth != null && firebaseAuth.getCurrentUser() != null) {
                if (cloudDeleteInProgress || firestoreImportInProgress) {
                    Toast.makeText(this,"ప్రస్తుత ఫైర్‌స్టోర్ పని పూర్తయ్యాక సైన్ అవుట్ చేయండి.",Toast.LENGTH_LONG).show();
                    return;
                }
                firebaseAuth.signOut();
                stopFirestoreListener();
                cloudBook = null;
                firestoreSearchHits.clear();
                results.removeAllViews();
                status.setVisibility(View.GONE);
                Toast.makeText(this, "Firebase నుంచి సైన్ అవుట్ అయ్యారు", Toast.LENGTH_SHORT).show();
            } else showAccountEntry(true);
        });
        addMenuItem(panel, "☁  Excel ఫైల్‌ను Firestore‌కు upload చేయండి", this::showFirestoreImportPicker);
        addMenuItem(panel, "📊  Firestore Usage (వినియోగం)", this::showFirestoreUsageScreen);
        addMenuItem(panel, "🗑  Firestore Cloud Sync Delete", this::openFirestoreDeleteAuthentication);
        addMenuItem(panel, "⟳  Firestore records refresh చేయండి", () -> {
            returnToMainScreen();
            selectSource(SOURCE_FIRESTORE, false); stopFirestoreListener(); activateFirestoreMode(true);
        });
        addMenuItem(panel, "⬇  Firestore records CSVగా export చేయండి", () -> { returnToMainScreen(); exportFirestoreReport(); });
    }

    private void addUsageQuotaCard(LinearLayout parent, String title, long used, long limit, int pct, String unit) {
        long remaining = Math.max(0L, limit - used);
        int barColor = pct >= 85 ? Color.rgb(185, 48, 48)
                : pct >= 60 ? Color.rgb(205, 130, 18) : Color.rgb(24, 105, 76);

        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(14), dp(12), dp(14), dp(12));
        card.setBackground(shape(Color.WHITE, dp(12), Color.rgb(220, 232, 224)));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.bottomMargin = dp(10);

        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.addView(label(title, 15, Color.rgb(25, 75, 52), true), new LinearLayout.LayoutParams(0, -2, 1));
        head.addView(label(pct + "%", 15, barColor, true));
        card.addView(head);

        java.text.NumberFormat nf = java.text.NumberFormat.getIntegerInstance(new Locale("en", "IN"));
        TextView counts = label("వాడినవి (Used): " + nf.format(used) + " " + unit
                + "   ·   మిగిలినవి (Unused): " + nf.format(remaining) + " " + unit
                + "\nరోజువారీ పరిమితి (Free Daily Limit): " + nf.format(limit) + " " + unit,
                13, Color.rgb(55, 70, 61), false);
        counts.setPadding(0, dp(5), 0, dp(8));
        card.addView(counts);

        ProgressBar bar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        bar.setMax(100);
        bar.setProgress(pct);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            bar.setProgressTintList(android.content.res.ColorStateList.valueOf(barColor));
        }
        card.addView(bar, new LinearLayout.LayoutParams(-1, dp(10)));
        parent.addView(card, lp);
    }

    private void showFirestoreUsageScreen() {
        LinearLayout panel = openReportPage("Firestore Usage", () -> showMenu(MenuSection.FIREBASE));
        FirestoreUsageTracker.DailyUsage usage = readFirestoreUsage();
        java.text.NumberFormat nf = java.text.NumberFormat.getIntegerInstance(new Locale("en", "IN"));

        String accountText = (firebaseAuth != null && firebaseAuth.getCurrentUser() != null)
                ? "ఖాతా: " + firebaseAuth.getCurrentUser().getEmail()
                : "ఖాతా: Sign in చేయలేదు";
        TextView headerInfo = label(accountText + "\nకోటా తేదీ (Firestore Daily Reset — PT): " + usage.dayKey
                + "\nSpark ఉచిత ప్లాన్ రోజువారీ పరిమితులు ఆధారంగా ఈ యాప్ వినియోగం:", 13, Color.rgb(55, 75, 63), false);
        headerInfo.setPadding(dp(2), dp(2), dp(2), dp(10));
        panel.addView(headerInfo);

        addUsageQuotaCard(panel, "Document Reads (చదివినవి)", usage.reads,
                FirestoreUsageTracker.DAILY_READ_LIMIT, usage.readPercent(), "reads");
        addUsageQuotaCard(panel, "Document Writes (రాసినవి)", usage.writes,
                FirestoreUsageTracker.DAILY_WRITE_LIMIT, usage.writePercent(), "writes");
        addUsageQuotaCard(panel, "Document Deletes (తొలగించినవి)", usage.deletes,
                FirestoreUsageTracker.DAILY_DELETE_LIMIT, usage.deletePercent(), "deletes");

        // Phone local cache verification & cloud storage estimate card
        LinearLayout cacheCard = new LinearLayout(this);
        cacheCard.setOrientation(LinearLayout.VERTICAL);
        cacheCard.setPadding(dp(14), dp(12), dp(14), dp(12));
        cacheCard.setBackground(shape(Color.WHITE, dp(12), Color.rgb(200, 224, 210)));
        LinearLayout.LayoutParams cacheLp = new LinearLayout.LayoutParams(-1, -2);
        cacheLp.bottomMargin = dp(10);

        boolean hasCache = usage.cachedFileBytes > 0 || usage.cachedRecords > 0;
        cacheCard.addView(label("ఫోన్ లోకల్ స్టోరేజ్ & క్లౌడ్ స్టోరేజ్", 15, Color.rgb(25, 75, 52), true));
        TextView cacheStatus = label(hasCache
                        ? "✓ డేటా ఫోన్‌లో సురక్షితంగా స్టోర్ అయి ఉంది (Paid/Unpaid ఫిల్టర్లు 0 Reads తో పనిచేస్తాయి)"
                        : "ఇంకా ఫోన్‌లో రిపోర్ట్ డేటా సేవ్ కాలేదు — Paid లేదా Unpaid List ఓపెన్ చేసి ఒక్కసారి Sync చేయండి.",
                13, hasCache ? Color.rgb(20, 105, 72) : Color.rgb(165, 85, 20), true);
        cacheStatus.setPadding(0, dp(6), 0, dp(6));
        cacheCard.addView(cacheStatus);

        String storageLines = "ఫోన్‌లో సేవ్ అయిన రికార్డులు: " + nf.format(usage.cachedRecords)
                + " (Online: " + nf.format(usage.cachedOnline) + " · Offline: " + nf.format(usage.cachedOffline) + ")"
                + "\nఫోన్ క్యాష్ ఫైల్ పరిమాణం: " + FirestoreUsageTracker.formatBytes(usage.cachedFileBytes)
                + "\nచివరి Sync సమయం: " + formatSyncTimestamp(usage.lastSyncEpochMs)
                + "\nఅంచనా క్లౌడ్ స్టోరేజ్: ~" + FirestoreUsageTracker.formatBytes(usage.estimatedCloudStorageBytes())
                + " / 1.00 GB (" + usage.storagePercent() + "%)";
        TextView storageText = label(storageLines, 13, Color.rgb(45, 62, 52), false);
        storageText.setPadding(0, dp(2), 0, dp(8));
        cacheCard.addView(storageText);

        ProgressBar storageBar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        storageBar.setMax(100);
        storageBar.setProgress(usage.storagePercent());
        cacheCard.addView(storageBar, new LinearLayout.LayoutParams(-1, dp(10)));
        panel.addView(cacheCard, cacheLp);

        // Today's feature-by-feature breakdown
        LinearLayout breakdownCard = new LinearLayout(this);
        breakdownCard.setOrientation(LinearLayout.VERTICAL);
        breakdownCard.setPadding(dp(14), dp(12), dp(14), dp(12));
        breakdownCard.setBackground(shape(Color.WHITE, dp(12), Color.rgb(220, 232, 224)));
        LinearLayout.LayoutParams bdLp = new LinearLayout.LayoutParams(-1, -2);
        bdLp.bottomMargin = dp(12);
        breakdownCard.addView(label("నేటి వినియోగ వివరాలు (విభాగాల వారీగా)", 15, Color.rgb(25, 75, 52), true));
        TextView bdText = label("• సెర్చ్ Reads: " + nf.format(usage.searchReads)
                + "\n• రిపోర్ట్ Sync Reads: " + nf.format(usage.reportSyncReads) + " (ఫిల్టర్ మార్పులు: 0 Reads)"
                + "\n• Paid Sync: " + nf.format(usage.paymentSyncReads) + " Reads · " + nf.format(usage.paymentSyncWrites) + " Writes"
                + "\n• Excel Upload Writes: " + nf.format(usage.uploadWrites),
                13, Color.rgb(50, 65, 56), false);
        bdText.setPadding(0, dp(6), 0, 0);
        breakdownCard.addView(bdText);
        panel.addView(breakdownCard, bdLp);

        TextView resetBtn = label("నేటి వినియోగ కౌంటర్ రీసెట్ చేయండి", 14, Color.rgb(160, 45, 45), true);
        resetBtn.setGravity(Gravity.CENTER);
        resetBtn.setPadding(dp(12), dp(12), dp(12), dp(12));
        resetBtn.setBackground(shape(Color.WHITE, dp(12), Color.rgb(225, 190, 190)));
        LinearLayout.LayoutParams resetLp = new LinearLayout.LayoutParams(-1, -2);
        resetLp.bottomMargin = dp(10);
        panel.addView(resetBtn, resetLp);
        resetBtn.setOnClickListener(v -> new AlertDialog.Builder(this)
                .setTitle("కౌంటర్ రీసెట్ చేయాలా?")
                .setMessage("ఇది ఈ ఫోన్‌లో చూపించే నేటి వినియోగ కౌంటర్‌ను మాత్రమే 0 చేస్తుంది (Firebase డేటా మారదు).")
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Reset", (d, w) -> {
                    synchronized (usageLock) {
                        prefs.edit()
                                .putLong("fs_usage_reads", 0L)
                                .putLong("fs_usage_writes", 0L)
                                .putLong("fs_usage_deletes", 0L)
                                .putLong("fs_usage_search_reads", 0L)
                                .putLong("fs_usage_report_reads", 0L)
                                .putLong("fs_usage_pay_reads", 0L)
                                .putLong("fs_usage_pay_writes", 0L)
                                .putLong("fs_usage_upload_writes", 0L)
                                .apply();
                    }
                    showFirestoreUsageScreen();
                }).show());
    }

    private AlertDialog activeBooksDialog;

    private void selectExcelSource() {
        if (selectedSource != SOURCE_EXCEL) {
            selectedSource = SOURCE_EXCEL;
            prefs.edit().putInt(PREF_SEARCH_SOURCE, SOURCE_EXCEL).apply();
            stopFirestoreListener();
        }
    }

    private void selectFirestoreDemandFilter(String filter){
        firestoreDemandFilter=filter;
        prefs.edit().putString(PREF_FIRESTORE_DEMAND_FILTER,filter).apply();
        returnToMainScreen();
        if(results!=null) results.removeAllViews();
        selectSource(SOURCE_FIRESTORE,true);
    }

    private void activateFirestoreMode(boolean promptForLogin) {
        if (!firebaseConfigured || firebaseAuth == null || cloudDb == null) {
            initializeFirebaseIfAvailable();
        }
        if (!firebaseConfigured || firebaseAuth == null || cloudDb == null) {
            showFirebaseSetupMessage();
            return;
        }
        FirebaseUser user = firebaseAuth.getCurrentUser();
        if (user == null) {
            if (promptForLogin) showCloudLoginDialog();
            else status.setText("Firestore ఎంచుకున్నారు · క్లౌడ్ ఖాతాతో సైన్ ఇన్ చేయండి");
            return;
        }
        startFirestoreListener();
    }

    private void showFirebaseSetupMessage() {
        new AlertDialog.Builder(this)
                .setTitle("Firebase సెటప్ అవసరం")
                .setMessage("ఈ ప్రాజెక్ట్‌కు చెందిన google-services.json ఫైల్‌ను app ఫోల్డర్‌లో జోడించిన తర్వాత Firestore ఉపయోగించవచ్చు. Firebase Authentication, Firestore Database, మరియు సురక్షిత Firestore Rules కూడా సెటప్ చేయాలి.")
                .setPositiveButton("సరే", null)
                .show();
    }

    private void showCloudLoginDialog() {
        showCloudLoginDialog(null);
    }

    private void showCloudLoginDialog(Runnable onSignedIn) {
        if (!firebaseConfigured || firebaseAuth == null) { showFirebaseSetupMessage(); return; }
        LinearLayout form = new LinearLayout(this);
        form.setOrientation(LinearLayout.VERTICAL);
        form.setPadding(dp(20), dp(10), dp(20), dp(4));
        EditText email = addEditNameField(form, "అనుమతించిన Email ID", "");
        email.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS);
        EditText password = addEditNameField(form, "Password", "");
        password.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD);
        TextView note = label("Firebase Authentication‌లో ముందుగా సృష్టించిన యూజర్ వివరాలు వాడండి.", 12, Color.rgb(95, 105, 100), false);
        note.setPadding(0, dp(8), 0, dp(2)); form.addView(note);
        final boolean[] signInSucceeded = {false};
        AlertDialog dialog = new AlertDialog.Builder(this).setTitle("Firestore Sign in")
                .setView(form).setNegativeButton("రద్దు", null).setPositiveButton("Sign in", null).create();
        dialog.setOnShowListener(d -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String address = email.getText().toString().trim();
            String secret = password.getText().toString();
            if (address.isEmpty() || secret.isEmpty()) {
                Toast.makeText(this, "Email మరియు Password నమోదు చేయండి", Toast.LENGTH_SHORT).show(); return;
            }
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(false);
            firebaseAuth.signInWithEmailAndPassword(address, secret).addOnCompleteListener(this, task -> {
                dialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(true);
                if (task.isSuccessful()) {
                    signInSucceeded[0] = true;
                    dialog.dismiss();
                    status.setVisibility(View.VISIBLE);
                    status.setText("Firestore‌కు కనెక్ట్ అవుతోంది...");
                    startFirestoreListener();
                    if (pendingDemandReport != null && !pendingDemandReportType.isEmpty()) {
                        boolean requestedPaidReport = pendingDemandReport;
                        String requestedType = pendingDemandReportType;
                        pendingDemandReport = null;
                        pendingDemandReportType = "";
                        loadFirestoreDemandReport(requestedPaidReport, requestedType);
                    } else if (onSignedIn != null) {
                        onSignedIn.run();
                    }
                } else {
                    Toast.makeText(this, "Sign in కాలేదు: " + (task.getException() == null ? "ఖాతా లేదా పాస్‌వర్డ్‌ను తనిఖీ చేయండి" : task.getException().getLocalizedMessage()), Toast.LENGTH_LONG).show();
                }
            });
        }));
        dialog.setOnDismissListener(d -> {
            if (!signInSucceeded[0] && pendingDemandReport != null) {
                pendingDemandReport = null;
                pendingDemandReportType = "";
            }
        });
        dialog.show();
    }

    private String panchayatKey() {
        String district = prefs.getString(PROFILE_DISTRICT, "").trim().toLowerCase(Locale.ROOT);
        String mandal = prefs.getString(PROFILE_MANDAL, "").trim().toLowerCase(Locale.ROOT);
        String village = prefs.getString(PROFILE_VILLAGE, "").trim().toLowerCase(Locale.ROOT);
        return sha256Hex(district + "|" + mandal + "|" + village).substring(0, 40);
    }

    private String firestoreRecordsPath() {
        String path = "panchayats/" + panchayatKey() + "/records";
        FirebaseUser user = firebaseAuth == null ? null : firebaseAuth.getCurrentUser();
        if (user == null) throw new IllegalStateException("Firestore sign-in required");
        return LEGACY_FIRESTORE_ACCOUNT_EMAIL.equals(user.getEmail()) ? path : "accounts/" + user.getUid() + "/" + path;
    }

    private String sha256Hex(String value) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
            StringBuilder out = new StringBuilder();
            for (byte b : digest) out.append(String.format(Locale.ROOT, "%02x", b));
            return out.toString();
        } catch (NoSuchAlgorithmException impossible) { throw new IllegalStateException(impossible); }
    }

    private void startFirestoreListener() {
        if (cloudDb == null || firebaseAuth == null || firebaseAuth.getCurrentUser() == null) return;
        firestoreSearchGeneration++;
        String path = firestoreRecordsPath();
        boolean pathChanged = cloudBook == null || !path.equals(cloudBook.collectionPath);
        boolean filterChanged = !firestoreDemandFilter.equals(cloudListenerDemandFilter);
        if (cloudListener != null) { cloudListener.remove(); cloudListener = null; }
        if (pathChanged) {
            cloudBook = new Book("Firestore Cloud", null, new JSONArray(), new ArrayList<>());
            cloudBook.firestore = true;
            cloudBook.collectionPath = path;
            firestoreSearchHits.clear();
            activeFirestoreSearch = "";
        }
        if (filterChanged) {
            firestoreSearchGeneration++;
            firestoreSearchHits.clear();
            activeFirestoreSearch = "";
            if (cloudBook != null) cloudBook.rows = new JSONArray();
        }
        cloudListenerDemandFilter=firestoreDemandFilter;
        cloudLoading = false;
        status.setVisibility(View.VISIBLE);
        status.setText("Firestore సిద్ధంగా ఉంది · వెతికినప్పుడే సరిపడే రికార్డులు తెస్తుంది");
    }

    private void stopFirestoreListener() {
        if (cloudListener != null) { cloudListener.remove(); cloudListener = null; }
        cloudListenerDemandFilter="";
        cloudLoading = false;
        firestoreSearchGeneration++;
        firestoreSearchHits.clear();
        activeFirestoreSearch = "";
    }

    private JSONObject firestoreDocumentToRow(DocumentSnapshot document) {
        Object rawFields = document.get("fields");
        Map<String, Object> fields = rawFields instanceof Map ? (Map<String, Object>) rawFields : null;
        Object rawHeaders = document.get("headers");
        ArrayList<String> recordHeaders = new ArrayList<>();
        if (rawHeaders instanceof List) for (Object header : (List<?>) rawHeaders) {
            String name = String.valueOf(header);
            if (!recordHeaders.contains(name)) recordHeaders.add(name);
        }
        JSONObject row = new JSONObject();
        if (fields != null) for (Map.Entry<String, Object> entry : fields.entrySet()) {
            try { row.put(entry.getKey(), entry.getValue() == null ? "" : String.valueOf(entry.getValue())); } catch (Exception ignored) {}
            if (!recordHeaders.contains(entry.getKey())) recordHeaders.add(entry.getKey());
        }
        try {
            row.put("_headers", new JSONArray(recordHeaders));
            row.put("_firestoreId", document.getId());
            Object sourceRow = document.get("sourceRow");
            Object sourceSheet = document.get("sourceSheet");
            row.put("_row", sourceRow == null ? "" : String.valueOf(sourceRow));
            row.put("_sheet", sourceSheet == null ? 0 : sourceSheet);
            row.put("_sourceWorkbook", document.getString("sourceWorkbook") == null ? "Firestore record" : document.getString("sourceWorkbook"));
            row.put("_demandType", firestoreDocumentDemandType(document));
        } catch (Exception ignored) {}
        return row;
    }

    private void rebuildCloudBookFromSearchHits() {
        if (cloudBook == null) {
            cloudBook = new Book("Firestore Cloud", null, new JSONArray(), new ArrayList<>());
            cloudBook.firestore = true;
            cloudBook.collectionPath = firestoreRecordsPath();
        }
        JSONArray rows = new JSONArray();
        LinkedHashSet<String> allHeaders = new LinkedHashSet<>();
        for (SearchHit hit : firestoreSearchHits) {
            rows.put(hit.record);
            for (String header : headersForRecord(hit.book, hit.record)) allHeaders.add(header);
        }
        cloudBook.rows = rows;
        cloudBook.headers = new ArrayList<>(allHeaders);
    }

    private LinearLayout createFirestoreDeletePage(String title, Runnable backAction) {
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setBackgroundColor(uiFill(Color.rgb(247,250,248)));
        applySafeWindowInsets(page,0,4,8);
        LinearLayout toolbar = new LinearLayout(this);
        toolbar.setOrientation(LinearLayout.HORIZONTAL);
        toolbar.setGravity(Gravity.CENTER_VERTICAL);
        toolbar.setPadding(dp(14), dp(BACK_TOOLBAR_TOP_PADDING_DP), dp(14), dp(12));
        TextView back = label("‹",34,Color.rgb(35,45,42),true);
        back.setGravity(Gravity.CENTER);
        back.setBackground(shape(Color.WHITE,dp(12),Color.rgb(230,233,232)));
        toolbar.addView(back,new LinearLayout.LayoutParams(dp(46),dp(46)));
        TextView heading = label(title,19,Color.rgb(25,75,52),true);
        LinearLayout.LayoutParams headingParams = new LinearLayout.LayoutParams(0,-2,1);
        headingParams.leftMargin = dp(12);
        toolbar.addView(heading,headingParams);
        page.addView(toolbar);
        back.setOnClickListener(v -> backAction.run());
        return page;
    }

    private TextView createFirestoreDeleteButton(String text, boolean primary) {
        TextView button = label(text,15,primary ? Color.WHITE : Color.rgb(34,75,53),true);
        button.setGravity(Gravity.CENTER);
        button.setPadding(dp(12),dp(12),dp(12),dp(12));
        button.setBackground(shape(primary ? Color.rgb(24,105,76) : Color.WHITE,dp(13),Color.rgb(205,220,210)));
        return button;
    }

    private void openFirestoreDeleteAuthentication() {
        if (cloudDeleteInProgress || firestoreImportInProgress) {
            Toast.makeText(this, "ప్రస్తుత ఫైర్‌స్టోర్ పని పూర్తయ్యాక మళ్లీ ప్రయత్నించండి", Toast.LENGTH_LONG).show();
            return;
        }
        if (!firebaseConfigured || firebaseAuth == null || cloudDb == null) {
            showFirebaseSetupMessage();
            return;
        }
        FirebaseUser activeUser = firebaseAuth.getCurrentUser();
        if (activeUser == null) {
            showCloudLoginDialog(this::openFirestoreDeleteAuthentication);
            return;
        }
        LinearLayout page = createFirestoreDeletePage("Firestore Cloud Delete", this::returnToMainScreen);
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(20),dp(12),dp(20),dp(16));
        TextView message = label("డిలీట్ నిర్వహణకు అధీకృత Firebase ఖాతాతో మళ్లీ లాగిన్ చేయండి. పాస్‌వర్డ్ ఈ యాప్‌లో భద్రపరచబడదు.",14,Color.rgb(70,82,74),false);
        message.setPadding(0,0,0,dp(12));
        content.addView(message);
        String activeEmail = activeUser.getEmail() == null ? "" : activeUser.getEmail();
        EditText email = addEditNameField(content,"Firebase Email ID",activeEmail);
        email.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS);
        EditText password = addEditNameField(content,"Firebase Password","");
        password.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD);
        TextView authStatus = label("ప్రస్తుత ఫైర్‌స్టోర్ ఖాతా: " + activeEmail,12,Color.rgb(93,105,98),false);
        authStatus.setPadding(0,dp(9),0,dp(8));
        content.addView(authStatus);
        TextView submit = createFirestoreDeleteButton("ధృవీకరించి కొనసాగించండి",true);
        content.addView(submit,new LinearLayout.LayoutParams(-1,-2));
        page.addView(content);
        showFullScreenPage(page,null);
        submit.setOnClickListener(v -> {
            String address = email.getText().toString().trim();
            String secret = password.getText().toString();
            if (address.isEmpty() || secret.isEmpty()) {
                authStatus.setText("Email, Password రెండూ నమోదు చేయండి");
                return;
            }
            FirebaseUser user = firebaseAuth.getCurrentUser();
            if (!activeEmail.equalsIgnoreCase(address) || user == null || !activeUser.getUid().equals(user.getUid())) {
                authStatus.setText("ప్రస్తుతం ప్రవేశించిన ఖాతా వివరాలనే ఇవ్వండి.");
                return;
            }
            submit.setEnabled(false);
            authStatus.setText("Firebase ఖాతాను ధృవీకరిస్తోంది…");
            user.reauthenticate(EmailAuthProvider.getCredential(address,secret))
                    .addOnCompleteListener(this, task -> {
                        FirebaseUser current = firebaseAuth.getCurrentUser();
                        if (currentScreenView != page || current == null || !activeUser.getUid().equals(current.getUid())) return;
                        finishFirestoreDeleteAuthentication(task.isSuccessful(), task.getException(), authStatus, submit, password);
                    });
        });
    }

    private void finishFirestoreDeleteAuthentication(boolean success, Exception error, TextView authStatus, TextView submit, EditText password) {
        password.setText("");
        if (!success) {
            submit.setEnabled(true);
            authStatus.setText("లాగిన్ కాలేదు: " + (error == null ? "ఖాతా వివరాలు తనిఖీ చేయండి" : error.getLocalizedMessage()));
            return;
        }
        selectedCloudWorkbooks.clear();
        selectedCloudRecordIds.clear();
        firestoreDeleteType = "Online";
        openFirestoreDeleteManagerScreen();
    }

    private void openFirestoreDeleteManagerScreen() {
        if (firebaseAuth == null || firebaseAuth.getCurrentUser() == null) {
            openFirestoreDeleteAuthentication();
            return;
        }
        LinearLayout page = createFirestoreDeletePage("Firestore Delete", this::returnToMainScreen);
        RadioGroup typeGroup = new RadioGroup(this);
        typeGroup.setOrientation(RadioGroup.HORIZONTAL);
        typeGroup.setPadding(dp(16),0,dp(16),dp(3));
        RadioButton online = new RadioButton(this);
        online.setText("Online");
        RadioButton offline = new RadioButton(this);
        offline.setText("Offline");
        typeGroup.addView(online,new RadioGroup.LayoutParams(0,-2,1));
        typeGroup.addView(offline,new RadioGroup.LayoutParams(0,-2,1));
        ("Offline".equals(firestoreDeleteType) ? offline : online).setChecked(true);
        page.addView(typeGroup);

        firestoreDeleteSelectAll = new CheckBox(this);
        firestoreDeleteSelectAll.setText("ఈ రకం Excel ఫైళ్లన్నింటినీ ఎంచుకోండి");
        firestoreDeleteSelectAll.setTextColor(uiText(Color.rgb(35,70,51)));
        firestoreDeleteSelectAll.setPadding(dp(16),dp(3),dp(16),dp(3));
        page.addView(firestoreDeleteSelectAll);
        ScrollView scroll = new ScrollView(this);
        firestoreDeleteWorkbookList = new LinearLayout(this);
        firestoreDeleteWorkbookList.setOrientation(LinearLayout.VERTICAL);
        firestoreDeleteWorkbookList.setPadding(dp(16),dp(4),dp(16),dp(12));
        scroll.addView(firestoreDeleteWorkbookList);
        page.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));

        LinearLayout footer = new LinearLayout(this);
        footer.setOrientation(LinearLayout.VERTICAL);
        footer.setPadding(dp(16),dp(8),dp(16),dp(12));
        firestoreDeleteStatus = label("Firestore-లోని ఫైళ్లను లోడ్ చేస్తోంది…",13,Color.rgb(72,83,75),false);
        footer.addView(firestoreDeleteStatus);
        firestoreDeleteProgress = new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);
        firestoreDeleteProgress.setIndeterminate(true);
        footer.addView(firestoreDeleteProgress,new LinearLayout.LayoutParams(-1,dp(5)));
        firestoreDeleteWorkbookButton = createFirestoreDeleteButton("ఎంచుకున్న Excel ఫైళ్లను పూర్తిగా తొలగించు",true);
        LinearLayout.LayoutParams deleteWorkbookParams = new LinearLayout.LayoutParams(-1,-2);
        deleteWorkbookParams.topMargin = dp(8);
        footer.addView(firestoreDeleteWorkbookButton,deleteWorkbookParams);
        firestoreDeleteRecordButton = createFirestoreDeleteButton("ఎంచుకున్న ఫైల్(ల)లో రికార్డులు ఎంచుకోండి",false);
        LinearLayout.LayoutParams deleteRecordsParams = new LinearLayout.LayoutParams(-1,-2);
        deleteRecordsParams.topMargin = dp(7);
        footer.addView(firestoreDeleteRecordButton,deleteRecordsParams);
        page.addView(footer);
        showFullScreenPage(page,null);

        firestoreDeleteSelectAll.setOnCheckedChangeListener((button,checked) -> {
            if (workbookSelectionSync) return;
            workbookSelectionSync = true;
            for (int i=0;i<firestoreDeleteWorkbookList.getChildCount();i++) {
                View child=firestoreDeleteWorkbookList.getChildAt(i);
                Object tag=child.getTag();
                if (tag instanceof CheckBox) ((CheckBox)tag).setChecked(checked);
            }
            workbookSelectionSync = false;
            updateFirestoreDeleteActions();
        });
        typeGroup.setOnCheckedChangeListener((group,checkedId) -> {
            firestoreDeleteType = checkedId == offline.getId() ? "Offline" : "Online";
            selectedCloudWorkbooks.clear();
            loadFirestoreDeleteRecords();
        });
        firestoreDeleteWorkbookButton.setOnClickListener(v -> requestDeleteSelectedWorkbooks());
        firestoreDeleteRecordButton.setOnClickListener(v -> openFirestoreDeleteRecordPicker());
        firestoreDeleteWorkbookButton.setEnabled(false);
        firestoreDeleteRecordButton.setEnabled(false);
        loadFirestoreDeleteRecords();
    }

    private void loadFirestoreDeleteRecords() {
        if (firestoreDeleteStatus == null || cloudDb == null) return;
        final String requestedType=firestoreDeleteType;
        firestoreDeleteStatus.setText(requestedType + " Firestore రికార్డులను లోడ్ చేస్తోంది…");
        firestoreDeleteProgress.setVisibility(View.VISIBLE);
        firestoreDeleteProgress.setIndeterminate(true);
        firestoreDeleteWorkbookList.removeAllViews();
        cloudDb.collection(firestoreRecordsPath()).get(com.google.firebase.firestore.Source.SERVER)
                .addOnSuccessListener(snapshot -> {
                    if (!requestedType.equals(firestoreDeleteType)) return;
                    firestoreDeleteRecords.clear();
                    for (DocumentSnapshot doc : snapshot.getDocuments()) {
                        if (!requestedType.equals(firestoreDocumentDemandType(doc))) continue;
                        Object rawFields=doc.get("fields");
                        Map<String,Object> fields=rawFields instanceof Map ? (Map<String,Object>)rawFields : new HashMap<>();
                        String workbook=doc.getString("sourceWorkbook");
                        if (workbook==null || workbook.trim().isEmpty()) continue;
                        String type=doc.getString("demandType");
                        if (type==null || type.trim().isEmpty()) type=firestoreDeleteType;
                        Long sourceRow=doc.getLong("sourceRow");
                        firestoreDeleteRecords.add(new CloudDeleteRecord(doc.getId(),workbook,type,sourceRow==null?"":String.valueOf(sourceRow),fields));
                    }
                    firestoreDeleteProgress.setVisibility(View.GONE);
                    renderFirestoreDeleteWorkbookChoices();
                })
                .addOnFailureListener(error -> {
                    if (!requestedType.equals(firestoreDeleteType)) return;
                    firestoreDeleteProgress.setVisibility(View.GONE);
                    firestoreDeleteStatus.setText("Firestore డేటా చదవలేకపోయాం. Rules/అధికారాన్ని తనిఖీ చేయండి: " + error.getLocalizedMessage());
                    Toast.makeText(this,"Firestore రికార్డులు లోడ్ కాలేదు",Toast.LENGTH_LONG).show();
                });
    }

    private void renderFirestoreDeleteWorkbookChoices() {
        firestoreDeleteWorkbookList.removeAllViews();
        workbookSelectionSync=true;
        firestoreDeleteSelectAll.setChecked(false);
        workbookSelectionSync=false;
        LinkedHashMap<String,Integer> counts=new LinkedHashMap<>();
        for (CloudDeleteRecord record : firestoreDeleteRecords) counts.put(record.workbook,counts.containsKey(record.workbook)?counts.get(record.workbook)+1:1);
        if (counts.isEmpty()) {
            firestoreDeleteStatus.setText(firestoreDeleteType + " Firestore‌లో రికార్డులు లేవు");
            TextView empty=label("No records found",15,Color.GRAY,false);
            empty.setGravity(Gravity.CENTER);
            empty.setPadding(0,dp(32),0,dp(32));
            firestoreDeleteWorkbookList.addView(empty);
            updateFirestoreDeleteActions();
            return;
        }
        firestoreDeleteStatus.setText(counts.size()+" Excel ఫైళ్లు · "+firestoreDeleteRecords.size()+" రికార్డులు");
        for (Map.Entry<String,Integer> entry : counts.entrySet()) {
            CheckBox checkbox=new CheckBox(this);
            checkbox.setText(entry.getKey()+"  ·  "+entry.getValue()+" రికార్డులు");
            checkbox.setTextColor(uiText(Color.rgb(35,48,41)));
            checkbox.setPadding(dp(10),dp(8),dp(10),dp(8));
            checkbox.setBackground(shape(Color.WHITE,dp(12),Color.rgb(225,232,226)));
            LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2); p.bottomMargin=dp(7);
            checkbox.setChecked(selectedCloudWorkbooks.contains(entry.getKey()));
            checkbox.setTag(checkbox);
            firestoreDeleteWorkbookList.addView(checkbox,p);
            checkbox.setOnCheckedChangeListener((button,checked)->{
                if (checked) selectedCloudWorkbooks.add(entry.getKey()); else selectedCloudWorkbooks.remove(entry.getKey());
                if (!workbookSelectionSync && firestoreDeleteSelectAll!=null) {
                    workbookSelectionSync=true;
                    firestoreDeleteSelectAll.setChecked(!counts.isEmpty() && selectedCloudWorkbooks.size()==counts.size());
                    workbookSelectionSync=false;
                }
                updateFirestoreDeleteActions();
            });
        }
        updateFirestoreDeleteActions();
    }

    private void updateFirestoreDeleteActions() {
        boolean hasSelection=!cloudDeleteInProgress && !selectedCloudWorkbooks.isEmpty();
        if (firestoreDeleteWorkbookButton!=null) firestoreDeleteWorkbookButton.setEnabled(hasSelection);
        if (firestoreDeleteRecordButton!=null) firestoreDeleteRecordButton.setEnabled(hasSelection);
        if (firestoreDeleteWorkbookButton!=null) firestoreDeleteWorkbookButton.setAlpha(hasSelection?1f:0.55f);
        if (firestoreDeleteRecordButton!=null) firestoreDeleteRecordButton.setAlpha(hasSelection?1f:0.55f);
    }

    private void requestDeleteSelectedWorkbooks() {
        if (selectedCloudWorkbooks.isEmpty() || cloudDeleteInProgress || firestoreImportInProgress) return;
        ArrayList<String> workbookNames = new ArrayList<>(selectedCloudWorkbooks);
        String selectedNames = android.text.TextUtils.join(", ", workbookNames);
        new AlertDialog.Builder(this).setTitle("ఎక్సెల్ ఫైళ్లను తొలగించాలా?")
                .setMessage(selectedNames + "\n\nఎంచుకున్న ఫైళ్లకు చెందిన ఆన్‌లైన్, ఆఫ్‌లైన్ రికార్డులు మరియు వాటి మార్పుల చరిత్ర ఫైర్‌స్టోర్ నుంచి శాశ్వతంగా తొలగుతాయి.")
                .setNegativeButton("వద్దు", null)
                .setPositiveButton("అవును, తొలగించు", (dialog, which) -> {
                    if (cloudDeleteInProgress || firestoreImportInProgress) return;
                    cloudDeleteInProgress = true;
                    updateFirestoreDeleteActions();
                    TextView statusView = firestoreDeleteStatus;
                    ProgressBar progressView = firestoreDeleteProgress;
                    View actionButton = firestoreDeleteWorkbookButton;
                    statusView.setText("ఫైర్‌స్టోర్‌లో ఫైళ్ల రికార్డులను వెతుకుతోంది…");
                    progressView.setIndeterminate(true);
                    progressView.setVisibility(View.VISIBLE);
                    ArrayList<Task<QuerySnapshot>> lookups = new ArrayList<>();
                    for (String workbook : workbookNames) {
                        lookups.add(cloudDb.collection(firestoreRecordsPath()).whereEqualTo("sourceWorkbook", workbook)
                                .get(com.google.firebase.firestore.Source.SERVER));
                    }
                    Tasks.<QuerySnapshot>whenAllSuccess(lookups).addOnSuccessListener(snapshots -> {
                        ArrayList<DocumentReference> records = new ArrayList<>();
                        for (QuerySnapshot snapshot : snapshots) {
                            for (DocumentSnapshot document : snapshot.getDocuments()) {
                                records.add(document.getReference());
                            }
                        }
                        runCloudDeletion(records, "ఫైల్ రికార్డులు", statusView, progressView, actionButton, () -> {
                                    selectedCloudWorkbooks.clear();
                                    loadFirestoreDeleteRecords();
                                });
                    }).addOnFailureListener(error -> finishCloudDeleteFailure(error, statusView, progressView, actionButton));
                }).show();
    }

    private String cloudDeleteField(CloudDeleteRecord record,String...names) {
        JSONObject json=new JSONObject(record.fields);
        return recordField(json,names);
    }

    private void openFirestoreDeleteRecordPicker() {
        ArrayList<CloudDeleteRecord> scoped=new ArrayList<>();
        for (CloudDeleteRecord record : firestoreDeleteRecords) if (selectedCloudWorkbooks.contains(record.workbook)) scoped.add(record);
        if (scoped.isEmpty()) return;
        LinearLayout page=createFirestoreDeletePage("Firestore రికార్డులు",this::openFirestoreDeleteManagerScreen);
        LinearLayout top=new LinearLayout(this);
        top.setOrientation(LinearLayout.VERTICAL);
        top.setPadding(dp(16),0,dp(16),dp(5));
        EditText searchField=new EditText(this);
        searchField.setSingleLine(true);
        searchField.setHint("పేరు / ఇంటి నంబర్ / SR No వెతకండి");
        searchField.setTextSize(15);
        searchField.setPadding(dp(14),dp(10),dp(14),dp(10));
        searchField.setBackground(shape(Color.WHITE,dp(14),Color.rgb(215,225,218)));
        top.addView(searchField,new LinearLayout.LayoutParams(-1,dp(52)));
        CheckBox selectVisible=new CheckBox(this);
        selectVisible.setText("కనిపిస్తున్న రికార్డులన్నీ ఎంచుకోండి");
        selectVisible.setTextColor(uiText(Color.rgb(35,70,51)));
        top.addView(selectVisible);
        page.addView(top);
        ScrollView scroll=new ScrollView(this);
        LinearLayout list=new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setPadding(dp(16),dp(2),dp(16),dp(12));
        scroll.addView(list);
        page.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        LinearLayout footer=new LinearLayout(this);
        footer.setOrientation(LinearLayout.VERTICAL);
        footer.setPadding(dp(16),dp(8),dp(16),dp(12));
        TextView recordStatus=label("రికార్డులు ఎంచుకోండి",13,Color.rgb(72,83,75),false);
        footer.addView(recordStatus);
        ProgressBar progress=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);
        progress.setVisibility(View.GONE);
        footer.addView(progress,new LinearLayout.LayoutParams(-1,dp(5)));
        TextView deleteButton=createFirestoreDeleteButton("ఎంచుకున్న రికార్డులను తొలగించు",true);
        LinearLayout.LayoutParams deleteParams=new LinearLayout.LayoutParams(-1,-2); deleteParams.topMargin=dp(8);
        footer.addView(deleteButton,deleteParams);
        page.addView(footer);
        showFullScreenPage(page,null);

        final ArrayList<CloudDeleteRecord> visibleRecords=new ArrayList<>();
        final boolean[] selectionSync={false};
        Runnable render=()->{
            String query=searchField.getText().toString().trim().toLowerCase(Locale.ROOT);
            list.removeAllViews(); visibleRecords.clear();
            for (CloudDeleteRecord record : scoped) {
                String sr=cloudDeleteField(record,"S.NO","SR No","Serial Number","S No");
                String house=cloudDeleteField(record,"House Number","House No","H.No","Door No");
                String owner=cloudDeleteField(record,"Owner Name","Name");
                String father=cloudDeleteField(record,"Father/Husband name","Father Name","Husband Name");
                String searchText=(sr+" "+house+" "+owner+" "+father+" "+record.row+" "+record.workbook).toLowerCase(Locale.ROOT);
                if (!query.isEmpty() && !searchText.contains(query)) continue;
                visibleRecords.add(record);
                CheckBox checkbox=new CheckBox(this);
                String labelText=(sr.isEmpty()?"SR —":("SR "+sr))+"  ·  "+(house.isEmpty()?"H.No —":house)+"  ·  "+(owner.isEmpty()?"పేరు లేదు":owner)+"\n"+record.workbook+"  ·  Row "+record.row;
                checkbox.setText(labelText);
                checkbox.setTextSize(13);
                checkbox.setTextColor(uiText(Color.rgb(36,49,41)));
                checkbox.setPadding(dp(10),dp(8),dp(10),dp(8));
                checkbox.setBackground(shape(Color.WHITE,dp(12),Color.rgb(225,232,226)));
                LinearLayout.LayoutParams rowParams=new LinearLayout.LayoutParams(-1,-2); rowParams.bottomMargin=dp(7);
                checkbox.setChecked(selectedCloudRecordIds.contains(record.id));
                list.addView(checkbox,rowParams);
                checkbox.setOnCheckedChangeListener((button,checked)->{
                    if (checked) selectedCloudRecordIds.add(record.id); else selectedCloudRecordIds.remove(record.id);
                    deleteButton.setEnabled(!selectedCloudRecordIds.isEmpty());
                    deleteButton.setAlpha(deleteButton.isEnabled()?1f:0.55f);
                    recordStatus.setText(selectedCloudRecordIds.size()+" రికార్డు(లు) ఎంపికయ్యాయి");
                    if (!selectionSync[0]) {
                        selectionSync[0]=true;
                        boolean all=!visibleRecords.isEmpty();
                        for (CloudDeleteRecord visible : visibleRecords) if (!selectedCloudRecordIds.contains(visible.id)) { all=false; break; }
                        selectVisible.setChecked(all);
                        selectionSync[0]=false;
                    }
                });
            }
            if (visibleRecords.isEmpty()) {
                TextView empty=label("No records found",14,Color.GRAY,false); empty.setGravity(Gravity.CENTER); empty.setPadding(0,dp(28),0,dp(28)); list.addView(empty);
            }
            selectionSync[0]=true;
            boolean all=!visibleRecords.isEmpty();
            for (CloudDeleteRecord visible : visibleRecords) if (!selectedCloudRecordIds.contains(visible.id)) { all=false; break; }
            selectVisible.setChecked(all);
            selectionSync[0]=false;
            deleteButton.setEnabled(!selectedCloudRecordIds.isEmpty());
            deleteButton.setAlpha(deleteButton.isEnabled()?1f:0.55f);
            recordStatus.setText(selectedCloudRecordIds.size()+" రికార్డు(లు) ఎంపికయ్యాయి");
        };
        selectVisible.setOnCheckedChangeListener((button,checked)->{
            if (selectionSync[0]) return;
            selectionSync[0]=true;
            for (CloudDeleteRecord record : visibleRecords) {
                if (checked) selectedCloudRecordIds.add(record.id); else selectedCloudRecordIds.remove(record.id);
            }
            selectionSync[0]=false;
            render.run();
        });
        searchField.addTextChangedListener(new android.text.TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s,int start,int count,int after) {}
            @Override public void onTextChanged(CharSequence s,int start,int before,int count) { render.run(); }
            @Override public void afterTextChanged(android.text.Editable s) {}
        });
        deleteButton.setOnClickListener(v->{
            ArrayList<CloudDeleteRecord> doomed=new ArrayList<>();
            for (CloudDeleteRecord record : scoped) if (selectedCloudRecordIds.contains(record.id)) doomed.add(record);
            if (doomed.isEmpty()) return;
            new AlertDialog.Builder(this).setTitle("ఎంచుకున్న రికార్డులు తొలగించాలా?")
                    .setMessage(doomed.size()+" రికార్డులు Firestore Cloud నుంచి శాశ్వతంగా తొలగుతాయి.")
                    .setNegativeButton("వద్దు",null)
                    .setPositiveButton("అవును, తొలగించు",(dialog,which)->deleteCloudRecords(doomed,"రికార్డులు",recordStatus,progress,deleteButton,()->{
                        selectedCloudRecordIds.clear();
                        openFirestoreDeleteManagerScreen();
                    })).show();
        });
        render.run();
    }

    private void deleteCloudRecords(ArrayList<CloudDeleteRecord> records,String description,TextView statusView,ProgressBar progressView,View actionButton,Runnable onSuccess) {
        if (cloudDeleteInProgress || firestoreImportInProgress) return;
        cloudDeleteInProgress = true;
        ArrayList<DocumentReference> references = new ArrayList<>();
        for (CloudDeleteRecord record : records) {
            references.add(cloudDb.collection(firestoreRecordsPath()).document(record.id));
        }
        runCloudDeletion(references, description, statusView, progressView, actionButton, onSuccess);
    }

    private void runCloudDeletion(ArrayList<DocumentReference> records, String description, TextView statusView,
                                  ProgressBar progressView, View actionButton, Runnable onSuccess) {
        FirebaseUser user = firebaseAuth == null ? null : firebaseAuth.getCurrentUser();
        if (user == null) {
            finishCloudDeleteFailure(new IllegalStateException("మళ్లీ అధీకృత ఖాతాతో ప్రవేశించండి"),
                    statusView, progressView, actionButton);
            return;
        }
        actionButton.setEnabled(false);
        progressView.setVisibility(View.VISIBLE);
        progressView.setIndeterminate(false);
        progressView.setMax(records.size());
        progressView.setProgress(0);
        statusView.setText("తొలగిస్తోంది… 0 / " + records.size());
        deleteCloudRecordsBatch(records, 0, description, statusView, progressView, actionButton, onSuccess);
    }

    private void deleteCloudRecordsBatch(ArrayList<DocumentReference> records, int start, String description,
                                         TextView statusView, ProgressBar progressView, View actionButton, Runnable onSuccess) {
        if (start >= records.size()) {
            cloudDeleteInProgress = false;
            progressView.setVisibility(View.GONE);
            Toast.makeText(this, "ఫైర్‌స్టోర్ నుంచి " + records.size() + " " + description + " తొలగించబడ్డాయి", Toast.LENGTH_LONG).show();
            onSuccess.run();
            return;
        }
        int end = Math.min(records.size(), start + CLOUD_DELETE_BATCH_SIZE);
        ArrayList<Task<Void>> deletions = new ArrayList<>();
        for (int i = start; i < end; i++) {
            DocumentReference record = records.get(i);
            deletions.add(record.update("deletionPending", true)
                    .onSuccessTask(ignored -> deleteCloudRecordAndHistory(record)));
        }
        Tasks.whenAll(deletions).addOnSuccessListener(ignored -> {
            progressView.setProgress(end);
            statusView.setText("ఫైర్‌స్టోర్ నుంచి తొలగిస్తోంది… " + end + " / " + records.size());
            deleteCloudRecordsBatch(records, end, description, statusView, progressView, actionButton, onSuccess);
        }).addOnFailureListener(error -> finishCloudDeleteFailure(error, statusView, progressView, actionButton));
    }

    private Task<Void> deleteCloudRecordAndHistory(DocumentReference record) {
        return record.collection("history").limit(CLOUD_HISTORY_DELETE_BATCH_SIZE)
                .get(com.google.firebase.firestore.Source.SERVER).onSuccessTask(history -> {
                    recordFirestoreUsage(Math.max(1L, history.size()), 0L, 0L, "delete");
                    WriteBatch batch = cloudDb.batch();
                    for (DocumentSnapshot change : history.getDocuments()) batch.delete(change.getReference());
                    long deleteCount = history.size() + (history.size() < CLOUD_HISTORY_DELETE_BATCH_SIZE ? 1L : 0L);
                    if (history.size() < CLOUD_HISTORY_DELETE_BATCH_SIZE) {
                        batch.delete(record);
                        return batch.commit().addOnSuccessListener(ignored -> recordFirestoreUsage(0L, 0L, deleteCount, "delete"));
                    }
                    return batch.commit().addOnSuccessListener(ignored -> recordFirestoreUsage(0L, 0L, deleteCount, "delete"))
                            .onSuccessTask(ignored -> deleteCloudRecordAndHistory(record));
                });
    }

    private void finishCloudDeleteFailure(Exception error, TextView statusView, ProgressBar progressView, View actionButton) {
        cloudDeleteInProgress = false;
        progressView.setVisibility(View.GONE);
        statusView.setText("తొలగింపు పూర్తికాలేదు. మళ్లీ ప్రయత్నించండి. " + error.getLocalizedMessage());
        actionButton.setEnabled(true);
        updateFirestoreDeleteActions();
    }

    private void showFirestoreImportPicker() {
        showFirestoreImportPicker(null);
    }

    private void showFirestoreImportPicker(Book addedBook) {
        if (cloudDeleteInProgress) {
            Toast.makeText(this, "ఫైర్‌స్టోర్ తొలగింపు పూర్తయ్యాక దిగుమతి చేయండి", Toast.LENGTH_LONG).show();
            return;
        }
        if (!firebaseConfigured || firebaseAuth == null) { showFirebaseSetupMessage(); return; }
        if (firebaseAuth.getCurrentUser() == null) { showCloudLoginDialog(() -> showFirestoreImportPicker(addedBook)); return; }
        if (firestoreImportInProgress) {
            Toast.makeText(this, "Firestore upload ఇంకా జరుగుతోంది. పూర్తయ్యాక మళ్లీ తెరవండి.", Toast.LENGTH_LONG).show();
            return;
        }
        firestoreImportChoices.clear();

        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setBackgroundColor(uiFill(Color.rgb(247, 250, 248)));
        applySafeWindowInsets(page,0,4,8);

        LinearLayout toolbar = new LinearLayout(this);
        toolbar.setOrientation(LinearLayout.HORIZONTAL);
        toolbar.setGravity(Gravity.CENTER_VERTICAL);
        toolbar.setPadding(dp(14), dp(BACK_TOOLBAR_TOP_PADDING_DP), dp(14), dp(12));
        TextView back = label("‹", 34, Color.rgb(35,45,42), true);
        back.setGravity(Gravity.CENTER);
        back.setBackground(shape(Color.WHITE, dp(12), Color.rgb(230,233,232)));
        toolbar.addView(back, new LinearLayout.LayoutParams(dp(46), dp(46)));
        TextView title = label("Firestore‌కు Excel Upload", 19, Color.rgb(25,75,52), true);
        LinearLayout.LayoutParams titleParams = new LinearLayout.LayoutParams(0, -2, 1);
        titleParams.leftMargin = dp(12);
        toolbar.addView(title, titleParams);
        page.addView(toolbar);
        back.setOnClickListener(v -> returnToMainScreen());

        ScrollView scroll = new ScrollView(this);
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(16), dp(8), dp(16), dp(14));
        TextView description = label("Firestore Cloud‌లోకి పంపాల్సిన Excel ఫైళ్లను ఎంచుకోండి. ఒకటి లేదా అనేక ఫైళ్లను ఒకేసారి upload చేయవచ్చు.", 14, Color.rgb(73,86,78), false);
        description.setPadding(0, 0, 0, dp(12));
        content.addView(description);
        TextView addWorkbook = createFirestoreDeleteButton("ఫోన్ నుంచి ఎక్సెల్ ఫైల్ ఎంచుకోండి", false);
        addWorkbook.setOnClickListener(v -> openPicker(PICK_FIRESTORE_XLSX));
        content.addView(addWorkbook);

        firestoreImportSelectAll = new CheckBox(this);
        firestoreImportSelectAll.setText("అన్ని Excel ఫైళ్లను ఎంచుకోండి");
        firestoreImportSelectAll.setEnabled(!books.isEmpty());
        firestoreImportSelectAll.setTextSize(15);
        firestoreImportSelectAll.setTextColor(uiText(Color.rgb(30,75,53)));
        firestoreImportSelectAll.setTypeface(null, Typeface.BOLD);
        content.addView(firestoreImportSelectAll);

        for (Book book : books) {
            LinearLayout card = new LinearLayout(this);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setPadding(dp(12), dp(9), dp(12), dp(11));
            card.setBackground(shape(Color.WHITE, dp(14), Color.rgb(224,232,226)));
            LinearLayout.LayoutParams cardParams = new LinearLayout.LayoutParams(-1, -2);
            cardParams.topMargin = dp(8);
            content.addView(card, cardParams);

            CheckBox choose = new CheckBox(this);
            choose.setButtonDrawable(android.R.drawable.btn_radio);
            choose.setText(book.name + "  ·  " + book.rows.length() + " రికార్డులు");
            choose.setTextSize(14);
            choose.setTextColor(uiText(Color.rgb(35,48,41)));
            card.addView(choose);

            TextView typeLabel = label("Firestore‌లో ఈ ఫైల్‌ను ఏ జాబితాగా గుర్తించాలి?", 12, Color.rgb(90,100,94), false);
            typeLabel.setPadding(dp(4), dp(4), 0, dp(3));
            card.addView(typeLabel);
            Spinner type = new Spinner(this);
            ArrayAdapter<String> adapter = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item,
                    new String[]{"Online Demand", "Offline Demand"});
            adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
            type.setAdapter(adapter);
            type.setSelection(book.name.toLowerCase(Locale.ROOT).contains("offline") ? 1 : 0);
            card.addView(type, new LinearLayout.LayoutParams(-1, dp(48)));
            firestoreImportChoices.add(new FirestoreImportChoice(book, choose, type));
            choose.setOnCheckedChangeListener((button, checked) -> updateFirestoreImportSelection());
        }
        firestoreImportSelectAll.setOnCheckedChangeListener((button, checked) -> {
            if (firestoreSelectionSync) return;
            firestoreSelectionSync = true;
            for (FirestoreImportChoice choice : firestoreImportChoices) choice.checkbox.setChecked(checked);
            firestoreSelectionSync = false;
            updateFirestoreImportSelection();
        });
        scroll.addView(content);
        page.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));

        LinearLayout footer = new LinearLayout(this);
        footer.setOrientation(LinearLayout.VERTICAL);
        footer.setPadding(dp(16), dp(9), dp(16), dp(14));
        firestoreImportStatus = label("ఫైళ్లను ఎంచుకోండి", 13, Color.rgb(65,82,71), false);
        firestoreImportStatus.setPadding(0, 0, 0, dp(6));
        footer.addView(firestoreImportStatus);
        firestoreImportProgress = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        firestoreImportProgress.setMax(100);
        firestoreImportProgress.setProgress(0);
        firestoreImportProgress.setVisibility(View.GONE);
        footer.addView(firestoreImportProgress, new LinearLayout.LayoutParams(-1, dp(5)));
        firestoreImportUploadButton = label("ఎంచుకున్న ఫైళ్లను Firestore‌కు upload చేయండి", 15, Color.WHITE, true);
        firestoreImportUploadButton.setGravity(Gravity.CENTER);
        firestoreImportUploadButton.setPadding(dp(12), dp(13), dp(12), dp(13));
        firestoreImportUploadButton.setBackground(shape(Color.rgb(24,105,76), dp(14), 0));
        LinearLayout.LayoutParams uploadParams = new LinearLayout.LayoutParams(-1, -2);
        uploadParams.topMargin = dp(9);
        footer.addView(firestoreImportUploadButton, uploadParams);
        firestoreImportUploadButton.setOnClickListener(v -> startSelectedFirestoreImport());
        page.addView(footer);

        firestoreImportScreen = page;
        if (addedBook != null) {
            for (FirestoreImportChoice choice : firestoreImportChoices) {
                if (choice.book == addedBook) choice.checkbox.setChecked(true);
            }
        }
        updateFirestoreImportSelection();
        showFullScreenPage(page, null);
    }

    private void updateFirestoreImportSelection() {
        if (firestoreImportUploadButton == null) return;
        int selected = 0;
        for (FirestoreImportChoice choice : firestoreImportChoices) if (choice.checkbox.isChecked()) selected++;
        if (firestoreImportSelectAll != null && !firestoreSelectionSync) {
            boolean allSelected = !firestoreImportChoices.isEmpty() && selected == firestoreImportChoices.size();
            firestoreSelectionSync = true;
            firestoreImportSelectAll.setChecked(allSelected);
            firestoreSelectionSync = false;
        }
        if (!firestoreImportInProgress) {
            firestoreImportStatus.setText(selected == 0 ? "Firestore‌కు పంపడానికి Excel ఫైళ్లను ఎంచుకోండి" : selected + " Excel ఫైల్(లు) ఎంపికయ్యాయి · ఇప్పటికే ఉన్న రికార్డులు మారవు");
        }
        firestoreImportUploadButton.setEnabled(selected > 0 && !firestoreImportInProgress);
        firestoreImportUploadButton.setAlpha(firestoreImportUploadButton.isEnabled() ? 1f : 0.55f);
    }

    private void startSelectedFirestoreImport() {
        if (firestoreImportInProgress || cloudDeleteInProgress) return;
        ArrayList<Book> selectedBooks = new ArrayList<>();
        ArrayList<String> demandTypes = new ArrayList<>();
        for (FirestoreImportChoice choice : firestoreImportChoices) {
            if (!choice.checkbox.isChecked()) continue;
            selectedBooks.add(choice.book);
            demandTypes.add(choice.demandType.getSelectedItemPosition() == 1 ? "Offline" : "Online");
        }
        if (selectedBooks.isEmpty()) {
            Toast.makeText(this, "కనీసం ఒక Excel ఫైల్‌ను ఎంచుకోండి", Toast.LENGTH_SHORT).show();
            return;
        }
        importBooksToFirestore(selectedBooks, demandTypes);
    }

    private static class CloudImportRow {
        final String id;
        final Map<String, Object> data;
        final boolean updateExisting;
        CloudImportRow(String i, Map<String, Object> d, boolean update) { id=i; data=d; updateExisting=update; }
    }

    private interface PaymentSyncCompletion {
        void onComplete(int updated, String error);
    }

    private String stableFirestoreRecordId(Book book, JSONObject row, String demandType) {
        String source = firestoreSourceRowKey(book.name, demandType,
                row.optInt("_sheet", 0), row.optInt("_row", 0));
        return sha256Hex(panchayatKey() + "|" + source).substring(0, 40);
    }

    private void importBooksToFirestore(ArrayList<Book> selectedBooks, ArrayList<String> demandTypes) {
        String path = firestoreRecordsPath();
        firestoreImportInProgress = true;
        firestoreImportProgress.setVisibility(View.VISIBLE);
        firestoreImportProgress.setIndeterminate(false);
        firestoreImportProgress.setProgress(0);
        firestoreImportStatus.setText("ఎంచుకున్న Excel ఫైళ్లలోని పాత రికార్డులను సరిపోలుస్తున్నాం…");
        firestoreImportUploadButton.setEnabled(false);
        firestoreImportUploadButton.setAlpha(0.55f);
        status.setVisibility(View.VISIBLE); status.setText("Firestore రికార్డులను Excel row ఆధారంగా సరిపోలుస్తున్నాం...");

        ArrayList<Task<QuerySnapshot>> lookups=new ArrayList<>();
        com.google.firebase.firestore.CollectionReference collection=cloudDb.collection(path);
        for(Book book:selectedBooks) lookups.add(collection.whereEqualTo("sourceWorkbook",book.name).get());
        Tasks.whenAllSuccess(lookups).addOnSuccessListener(foundSnapshots->{
            ArrayList<HashMap<String,DocumentSnapshot>> matchesByBook=new ArrayList<>();
            for(int i=0;i<selectedBooks.size();i++){
                HashMap<String,DocumentSnapshot> matches=new HashMap<>();
                QuerySnapshot snapshot=(QuerySnapshot)foundSnapshots.get(i);
                for(DocumentSnapshot document:snapshot.getDocuments()){
                    String type=document.getString("demandType");
                    Long sourceRow=document.getLong("sourceRow"), sourceSheet=document.getLong("sourceSheet");
                    if(sourceRow==null) continue;
                    matches.put(firestoreSourceRowKey(selectedBooks.get(i).name,type,
                            sourceSheet==null?0:sourceSheet.intValue(),sourceRow.intValue()),document);
                }
                matchesByBook.add(matches);
            }
            ArrayList<CloudImportRow> rows=new ArrayList<>();
            for(int bookIndex=0;bookIndex<selectedBooks.size();bookIndex++){
                Book book=selectedBooks.get(bookIndex);
                String demandType=demandTypes.get(bookIndex);
                HashMap<String,DocumentSnapshot> existing=matchesByBook.get(bookIndex);
                for(int i=0;i<book.rows.length();i++){
                    JSONObject row=book.rows.optJSONObject(i); if(row==null) continue;
                    int sourceRow=row.optInt("_row",i+1), sourceSheet=row.optInt("_sheet",0);
                    String recordKey=stableFirestoreRecordId(book,row,demandType);
                    DocumentSnapshot previous=existing.get(firestoreSourceRowKey(book.name,demandType,sourceSheet,sourceRow));
                    List<String> sourceHeaders=headersForRecord(book,row);
                    LinkedHashMap<String,Object> fields=new LinkedHashMap<>();
                    for(String header:sourceHeaders) fields.put(header,row.optString(header,""));
                    ArrayList<String> storedHeaders=new ArrayList<>(sourceHeaders);
                    if(previous!=null){
                        Object previousFieldsObject=previous.get("fields");
                        if(previousFieldsObject instanceof Map){
                            Map<?,?> previousFields=(Map<?,?>)previousFieldsObject;
                            for(Map.Entry<?,?> entry:previousFields.entrySet()){
                                String header=String.valueOf(entry.getKey());
                                Object value=entry.getValue();
                                if(isCloudManagedField(header) && value!=null && !String.valueOf(value).trim().isEmpty()){
                                    fields.put(header,value);
                                    if(!storedHeaders.contains(header)) storedHeaders.add(header);
                                }
                            }
                        }
                    }
                    HashMap<String,Object> data=new HashMap<>();
                    data.put("recordKey",recordKey);
                    data.put("fields",fields);
                    data.put("headers",storedHeaders);
                    data.put("sourceWorkbook",book.name);
                    data.put("demandType",demandType);
                    data.put("searchSubstrings",buildFirestoreSearchSubstrings(fields));
                    data.put("houseNumberNormalized",normalizeHouseNumber(houseNumber(row)));
                    data.put("ownerNameNormalized",normalizeIdentityPart(ownerName(row)));
                    data.put("sourceRow",sourceRow);
                    data.put("sourceSheet",sourceSheet);
                    data.put("createdBy",previous==null?firebaseAuth.getCurrentUser().getEmail():previous.getString("createdBy"));
                    Object createdAt=previous==null?null:previous.get("createdAt");
                    data.put("createdAt",createdAt==null?FieldValue.serverTimestamp():createdAt);
                    data.put("updatedBy",firebaseAuth.getCurrentUser().getEmail());
                    data.put("updatedAt",FieldValue.serverTimestamp());
                    rows.add(new CloudImportRow(previous==null?recordKey:previous.getId(),data,previous!=null));
                }
            }
            if(rows.isEmpty()){
                firestoreImportInProgress=false; updateFirestoreImportSelection();
                firestoreImportStatus.setText("ఎంచుకున్న Excel ఫైళ్లలో upload చేయడానికి రికార్డులు లేవు");
                return;
            }
            firestoreImportStatus.setText(selectedBooks.size()+" ఫైళ్లలోని "+rows.size()+" రికార్డులు upload అవుతున్నాయి…");
            status.setText("Firestore‌కు "+rows.size()+" రికార్డులు దిగుమతి చేస్తున్నాం...");
            uploadFirestoreChunk(path,rows,0,0,0,0);
        }).addOnFailureListener(error->{
            firestoreImportInProgress=false; updateFirestoreImportSelection();
            firestoreImportStatus.setText("Firestore‌లో పాత రికార్డులను చదవలేకపోయాం: "+error.getLocalizedMessage());
            status.setText("Firestore Import ఆగిపోయింది");
            Toast.makeText(this,"Import‌కు ముందు Firestore రికార్డులను చదవలేకపోయాం: "+error.getLocalizedMessage(),Toast.LENGTH_LONG).show();
        });
    }

    private String firestoreSourceRowKey(String workbook,String type,int sheet,int row){
        return (workbook==null?"":workbook.trim().toLowerCase(Locale.ROOT))+"|"
                +(type==null?"online":type.trim().toLowerCase(Locale.ROOT))+"|"+sheet+"|"+row;
    }

    private boolean isCloudManagedField(String header){
        String value=header==null?"":header.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]","");
        return value.equals("paid") || value.equals("paidstatus") || value.equals("receiptbookno")
                || value.equals("receiptno") || value.equals("paidamount") || value.equals("mobilenumber")
                || value.equals("mobileno") || value.equals("paidsrno") || value.equals("srno");
    }

    private void uploadFirestoreChunk(String path, ArrayList<CloudImportRow> rows, int start, int added, int updated, int skipped) {
        if (start >= rows.size()) {
            firestoreImportInProgress = false;
            if (firestoreImportProgress != null) firestoreImportProgress.setProgress(100);
            updateFirestoreImportSelection();
            if (firestoreImportStatus != null) firestoreImportStatus.setText("Upload పూర్తయింది · కొత్తవి " + added + " · నవీకరించినవి " + updated + " · దాటవేసినవి " + skipped);
            Toast.makeText(this, "Firestore Import పూర్తయింది · కొత్తవి " + added + " · నవీకరించినవి " + updated + " · దాటవేసినవి " + skipped, Toast.LENGTH_LONG).show();
            status.setText("Firestore: "+rows.size()+" Excel rows processed · కొత్తవి "+added+" · నవీకరించినవి "+updated);
            return;
        }
        int end = Math.min(rows.size(), start + CLOUD_IMPORT_BATCH_SIZE);
        if (firestoreImportStatus != null) firestoreImportStatus.setText("Firestore‌కు upload అవుతోంది… " + start + " / " + rows.size() + " రికార్డులు");
        if (firestoreImportProgress != null) firestoreImportProgress.setProgress((int) (100f * start / rows.size()));
        ArrayList<String> ids = new ArrayList<>();
        for (int i = start; i < end; i++) ids.add(rows.get(i).id);
        com.google.firebase.firestore.CollectionReference collection = cloudDb.collection(path);
        collection.whereIn(FieldPath.documentId(), ids).get().addOnSuccessListener(snapshot -> {
            recordFirestoreUsage(Math.max(1L, snapshot.size()), 0L, 0L, "upload");
            HashSet<String> alreadyThere = new HashSet<>();
            for (DocumentSnapshot doc : snapshot.getDocuments()) alreadyThere.add(doc.getId());
            WriteBatch batch = cloudDb.batch(); int newlyAdded = 0, newlyUpdated = 0, newlySkipped = 0;
            for (int i = start; i < end; i++) {
                CloudImportRow item = rows.get(i);
                if(item.updateExisting){ batch.set(collection.document(item.id),item.data); newlyUpdated++; }
                else if(alreadyThere.contains(item.id)) newlySkipped++;
                else { batch.set(collection.document(item.id), item.data); newlyAdded++; }
            }
            final int batchAdded = newlyAdded;
            final int batchUpdated=newlyUpdated, batchSkipped=newlySkipped;
            Task<Void> commit = newlyAdded + newlyUpdated == 0 ? Tasks.forResult(null) : batch.commit();
            commit.addOnSuccessListener(ignored -> {
                if (batchAdded + batchUpdated > 0) recordFirestoreUsage(0L, batchAdded + batchUpdated, 0L, "upload");
                uploadFirestoreChunk(path, rows, end, added+batchAdded, updated+batchUpdated, skipped+batchSkipped);
            })
                    .addOnFailureListener(error -> {
                        firestoreImportInProgress = false;
                        updateFirestoreImportSelection();
                        if (firestoreImportStatus != null) firestoreImportStatus.setText("Upload ఆగిపోయింది: " + error.getLocalizedMessage());
                        status.setText("Firestore Import ఆగిపోయింది");
                        Toast.makeText(this, "Import కాలేదు: " + error.getLocalizedMessage(), Toast.LENGTH_LONG).show();
                    });
        }).addOnFailureListener(error -> {
            firestoreImportInProgress = false;
            updateFirestoreImportSelection();
            if (firestoreImportStatus != null) firestoreImportStatus.setText("Firestore చదవలేకపోయాం: " + error.getLocalizedMessage());
            status.setText("Firestore చదవలేకపోయాం");
            Toast.makeText(this, "Firestore Import అనుమతి/కనెక్షన్ సమస్య: " + error.getLocalizedMessage(), Toast.LENGTH_LONG).show();
        });
    }

    private void dialogSafeRunSearch() {
        if (activeBooksDialog != null && activeBooksDialog.isShowing()) activeBooksDialog.dismiss();
        runSearch();
    }

    private void confirmDeleteBook(int index) {
        if (index < 0 || index >= books.size()) return;
        Book book = books.get(index);
        new AlertDialog.Builder(this)
                .setTitle("Delete Excel file?")
                .setMessage("\"" + book.name + "\" will be removed from this app. This cannot be undone.")
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Delete", (d, which) -> {
                    File file = new File(getFilesDir(), book.file);
                    if (file.exists() && !file.delete()) {
                        Toast.makeText(this, "ఫైల్ తొలగించలేకపోయాము. మళ్లీ ప్రయత్నించండి.", Toast.LENGTH_LONG).show();
                        return;
                    }
                    books.remove(index);
                    // Reset selection safely so an old index cannot point to another workbook.
                    selectedBook = -1;
                    saveBookList();
                    results.removeAllViews();
                    if (search != null) search.setText("");
                    status.setVisibility(View.VISIBLE);
                    status.setText("Deleted: " + book.name + " · " + books.size() + " file(s) remaining");
                    if (activeBooksDialog != null && activeBooksDialog.isShowing()) activeBooksDialog.dismiss();
                    Toast.makeText(this, "Excel file deleted", Toast.LENGTH_SHORT).show();
                    showMenu(MenuSection.EXCEL_FILES);
                }).show();
    }

    private void openPicker() {
        openPicker(PICK_XLSX);
    }

    private void openPicker(int requestCode) {
        if (excelUploadInProgress) {
            Toast.makeText(this,"Excel ఫైల్ జోడింపు పూర్తయ్యే వరకు వేచి ఉండండి",Toast.LENGTH_SHORT).show();
            return;
        }
        if (isMenuScreenOpen()) {
            excelUploadStatusText = "జోడించాల్సిన Excel ఫైల్‌ను ఎంచుకోండి…";
            updateMenuExcelStatus();
        }
        Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT); i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType(XLSX_MIME);
        i.putExtra(Intent.EXTRA_MIME_TYPES,new String[]{XLSX_MIME,"application/vnd.ms-excel","application/octet-stream"});
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        startActivityForResult(i,requestCode);
    }

    private void exportFirestoreReport() {
        if (selectedSource != SOURCE_FIRESTORE || cloudBook == null || cloudBook.rows.length() == 0) {
            Toast.makeText(this, "ముందుగా Firestore రికార్డులను లోడ్ చేయండి", Toast.LENGTH_LONG).show(); return;
        }
        StringBuilder csv = new StringBuilder();
        ArrayList<String> columns = new ArrayList<>(cloudBook.headers);
        columns.add("Source Workbook"); columns.add("Excel Row");
        appendCsvRow(csv, columns);
        for (int i = 0; i < cloudBook.rows.length(); i++) {
            JSONObject row = cloudBook.rows.optJSONObject(i); if (row == null) continue;
            ArrayList<String> values = new ArrayList<>();
            for (String header : cloudBook.headers) values.add(row.optString(header, ""));
            values.add(row.optString("_sourceWorkbook", "")); values.add(row.optString("_row", ""));
            appendCsvRow(csv, values);
        }
        pendingCloudReport = csv.toString();
        Intent create = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        create.addCategory(Intent.CATEGORY_OPENABLE);
        create.setType("text/csv");
        create.putExtra(Intent.EXTRA_TITLE, "Firestore_Demand_Report_" + System.currentTimeMillis() + ".csv");
        startActivityForResult(create, CREATE_FIRESTORE_REPORT);
    }

    private void appendCsvRow(StringBuilder csv, List<String> values) {
        for (int i = 0; i < values.size(); i++) {
            if (i > 0) csv.append(',');
            String value = values.get(i) == null ? "" : values.get(i);
            csv.append('"').append(value.replace("\"", "\"\"")).append('"');
        }
        csv.append("\r\n");
    }

    boolean openWebFileChooser(android.webkit.ValueCallback<Uri[]> callback,
                               android.webkit.WebChromeClient.FileChooserParams params) {
        if (pendingWebFileCallback != null) {
            pendingWebFileCallback.onReceiveValue(null);
            pendingWebFileCallback = null;
        }
        pendingWebFileCallback = callback;
        try {
            Intent intent = params != null ? params.createIntent() : null;
            if (intent == null) {
                intent = new Intent(Intent.ACTION_OPEN_DOCUMENT)
                        .addCategory(Intent.CATEGORY_OPENABLE)
                        .setType("*/*");
            }
            if (params != null && params.getMode() == android.webkit.WebChromeClient.FileChooserParams.MODE_OPEN_MULTIPLE) {
                intent.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
            }
            startActivityForResult(intent, WEB_FILE_CHOOSER);
            return true;
        } catch (RuntimeException error) {
            pendingWebFileCallback = null;
            callback.onReceiveValue(null);
            Toast.makeText(this, "ఫైల్ సెలెక్టర్ ఓపెన్ కాలేదు.", Toast.LENGTH_LONG).show();
            return false;
        }
    }

    @Override protected void onActivityResult(int requestCode,int resultCode,Intent data) {
        super.onActivityResult(requestCode,resultCode,data);
        if (requestCode == WEB_FILE_CHOOSER) {
            android.webkit.ValueCallback<Uri[]> callback = pendingWebFileCallback;
            pendingWebFileCallback = null;
            if (callback != null) {
                Uri[] uris = null;
                if (resultCode == RESULT_OK && data != null) {
                    if (data.getClipData() != null && data.getClipData().getItemCount() > 0) {
                        int count = data.getClipData().getItemCount();
                        uris = new Uri[count];
                        for (int i = 0; i < count; i++) {
                            uris[i] = data.getClipData().getItemAt(i).getUri();
                        }
                    } else if (data.getData() != null) {
                        uris = new Uri[]{data.getData()};
                    }
                }
                callback.onReceiveValue(uris);
            }
            return;
        }
        if (requestCode == SAVE_REPORT) {
            ReportData report = pendingReportExport;
            pendingReportExport = null;
            if (resultCode == RESULT_OK && data != null && data.getData() != null && report != null) {
                saveReport(data.getData(), report, exportAsPdf);
            }
            return;
        }
        if (requestCode == CREATE_FIRESTORE_REPORT && resultCode == RESULT_OK && data != null && data.getData() != null) {
            try (OutputStream out = getContentResolver().openOutputStream(data.getData(), "wt")) {
                if (out == null) throw new IOException("Cannot write report file");
                out.write(pendingCloudReport.getBytes(StandardCharsets.UTF_8));
                Toast.makeText(this, "Firestore Report CSV సేవ్ అయింది.", Toast.LENGTH_LONG).show();
            } catch (Exception e) {
                Toast.makeText(this, "Report సేవ్ కాలేదు: " + e.getLocalizedMessage(), Toast.LENGTH_LONG).show();
            }
            pendingCloudReport = "";
            return;
        }
        if(requestCode==PICK_XLSX || requestCode==PICK_FIRESTORE_XLSX) {
            if(resultCode!=RESULT_OK || data==null || data.getData()==null) {
                if(isMenuScreenOpen()) {
                    excelUploadInProgress=false;
                    excelUploadStatusText="ఫైల్ ఎంపిక రద్దు చేయబడింది";
                    updateMenuExcelStatus();
                }
                return;
            }
            Uri uri=data.getData();
            int grantFlags=data.getFlags() & (Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
            try { if(grantFlags!=0) getContentResolver().takePersistableUriPermission(uri,grantFlags); } catch(RuntimeException ignored) {}
            startExcelImport(uri, requestCode == PICK_FIRESTORE_XLSX);
        }
    }

    private void startExcelImport(Uri uri, boolean forFirestore) {
        final boolean startedInMenu = isMenuScreenOpen();
        excelUploadInProgress=true;
        excelUploadStatusText="Excel ఫైల్ చదివి రికార్డులు జోడిస్తోంది…";
        updateMenuExcelStatus();
        new Thread(() -> {
            File destination=null;
            try {
                String display=getDisplayName(uri);
                File dir=new File(getFilesDir(),"workbooks");
                if(!dir.exists() && !dir.mkdirs()) throw new IOException("Excel ఫోల్డర్ సృష్టించలేకపోయాం");
                destination = File.createTempFile("book_", ".xlsx", dir);
                try (InputStream in = openSelectedWorkbook(uri);
                     OutputStream out = new FileOutputStream(destination)) {
                    byte[] buffer = new byte[16384];
                    int count;
                    while ((count = readSelectedWorkbook(in, buffer)) != -1) {
                        out.write(buffer, 0, count);
                    }
                }
                Book imported=parseWorkbook(destination,display);
                imported.sourceUri=uri.toString();
                if(imported.rows.length()==0) throw new IOException("ఈ ఫైల్‌లో చదవగలిగే rows లేవు.");
                runOnUiThread(() -> finishExcelImport(imported,display,startedInMenu,forFirestore));
            } catch(Exception error) {
                if(destination!=null && destination.exists()) destination.delete();
                runOnUiThread(() -> failExcelImport(error, forFirestore));
            }
        },"excel-file-import").start();
    }

    private InputStream openSelectedWorkbook(Uri uri) throws IOException {
        try {
            InputStream stream = getContentResolver().openInputStream(uri);
            if (stream != null) return stream;
        } catch (FileNotFoundException | SecurityException unavailable) {
            // Some document providers only expose the requested spreadsheet format.
        }
        AssetFileDescriptor descriptor = null;
        try {
            descriptor = getContentResolver().openTypedAssetFileDescriptor(uri, XLSX_MIME, null);
            if (descriptor != null) return descriptor.createInputStream();
        } catch (IOException | SecurityException unavailable) {
            if (descriptor != null) {
                try { descriptor.close(); } catch (IOException ignored) {}
            }
            throw unavailableWorkbook(unavailable);
        }
        throw unavailableWorkbook(null);
    }

    private int readSelectedWorkbook(InputStream stream, byte[] buffer) throws IOException {
        try {
            return stream.read(buffer);
        } catch (IOException unavailable) {
            throw unavailableWorkbook(unavailable);
        }
    }

    private IOException unavailableWorkbook(Exception cause) {
        return new IOException("ఎంచుకున్న ఫైల్ అందుబాటులో లేదు. ఎక్సెల్ ఫైల్‌ను ఫోన్‌లోని డౌన్‌లోడ్స్‌కు సేవ్ చేసి, అక్కడి నుంచి మళ్లీ ఎంచుకోండి.", cause);
    }

    private void finishExcelImport(Book book,String display,boolean startedInMenu,boolean forFirestore) {
        books.add(book); saveBookList(); selectedBook=-1;
        if (forFirestore) {
            excelUploadInProgress = false;
            excelUploadStatusText = "ఎక్సెల్ ఫైల్ జోడించబడింది";
            showFirestoreImportPicker(book);
            return;
        }
        selectExcelSource();
        excelUploadInProgress=false;
        excelUploadStatusText="✓ జోడించబడింది: "+display+" · "+book.rows.length()+" రికార్డులు";
        if(excelSetupRequired && !startedInMenu) {
            excelSetupRequired=false;
            buildScreen();
            status.setVisibility(View.VISIBLE);
            status.setText(excelUploadStatusText);
        } else if(isMenuScreenOpen() && openMenuSection == MenuSection.EXCEL_FILES) {
            showMenu(MenuSection.EXCEL_FILES);
        } else {
            if(search!=null) search.setText("");
            if(results!=null) results.removeAllViews();
            if(status!=null){ status.setVisibility(View.VISIBLE); status.setText(excelUploadStatusText); }
        }
        Toast.makeText(this,"Excel file added successfully",Toast.LENGTH_LONG).show();
    }

    private void failExcelImport(Exception error, boolean forFirestore) {
        excelUploadInProgress=false;
        String message=error.getLocalizedMessage()==null?"ఫైల్ చదవలేకపోయాం":error.getLocalizedMessage();
        excelUploadStatusText="✕ Excel జోడించలేదు: "+message;
        if (forFirestore && currentScreenView == firestoreImportScreen && firestoreImportStatus != null) {
            firestoreImportStatus.setText(excelUploadStatusText);
        } else if(isMenuScreenOpen()) updateMenuExcelStatus();
        else if(status!=null){ status.setVisibility(View.VISIBLE); status.setText(excelUploadStatusText); }
        Toast.makeText(this,"Excel చదవడంలో సమస్య: "+message,Toast.LENGTH_LONG).show();
    }
    private String getDisplayName(Uri uri) {
        String name="Excel file";
        try(Cursor c=getContentResolver().query(uri,null,null,null,null)) { if(c!=null && c.moveToFirst()){int ix=c.getColumnIndex(OpenableColumns.DISPLAY_NAME); if(ix>=0) name=c.getString(ix);} } catch(Exception ignored){}
        return name;
    }

    private void saveBookList() {
        JSONArray a=new JSONArray(); for(Book b:books){JSONObject o=new JSONObject(); try{o.put("name",b.name);o.put("file",b.file);o.put("uri",b.sourceUri==null?"":b.sourceUri);a.put(o);}catch(Exception ignored){}}
        prefs.edit().putString("books",a.toString()).apply();
    }
    private void loadSavedBooks() {
        String saved=prefs.getString("books","[]");
        try {
            JSONArray a=new JSONArray(saved);
            books.clear();
            for(int i=0;i<a.length();i++) {
                JSONObject o=a.getJSONObject(i);
                File f=new File(getFilesDir(),o.getString("file"));
                if(f.exists()){
                    Book book=parseWorkbook(f,o.getString("name"));
                    book.sourceUri=o.optString("uri","");
                    books.add(book);
                }
            }
        }
        catch(Exception e){ prefs.edit().remove("books").apply(); }
    }

    // Lightweight XLSX reader: reads workbook worksheet XML, shared strings and inline strings.
    private Book parseWorkbook(File file,String displayName) throws Exception {
        HashMap<String,byte[]> entries=new HashMap<>();
        try(InputStream fis = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O ? Files.newInputStream(file.toPath()) : new FileInputStream(file);
            ZipInputStream zin=new ZipInputStream(fis)) {
            ZipEntry ze; byte[] buf=new byte[8192];
            while((ze=zin.getNextEntry())!=null){
                if(!ze.isDirectory()){
                    ByteArrayOutputStream out=new ByteArrayOutputStream();
                    int n;
                    while((n=zin.read(buf))>0) out.write(buf,0,n);
                    entries.put(ze.getName(),out.toByteArray());
                }
                zin.closeEntry();
            }
        }
        ArrayList<String> shared=new ArrayList<>();
        byte[] ss=null;
        for (Map.Entry<String, byte[]> entry : entries.entrySet()) {
            if (entry.getKey().toLowerCase(Locale.ROOT).endsWith("sharedstrings.xml")) {
                ss = entry.getValue();
                break;
            }
        }
        if(ss!=null) {
            XmlPullParser p=Xml.newPullParser();
            p.setInput(new ByteArrayInputStream(ss),"UTF-8");
            StringBuilder cur=null;
            int ev;
            while((ev=p.next())!=XmlPullParser.END_DOCUMENT){
                if(ev==XmlPullParser.START_TAG){
                    String tag=p.getName();
                    if("si".equalsIgnoreCase(tag)) cur=new StringBuilder();
                    else if("t".equalsIgnoreCase(tag)&&cur!=null){cur.append(p.nextText());}
                } else if(ev==XmlPullParser.END_TAG){
                    if("si".equalsIgnoreCase(p.getName())&&cur!=null){
                        shared.add(cur.toString());
                        cur=null;
                    }
                }
            }
        }
        ArrayList<String> sheetNames=new ArrayList<>();
        for(String k:entries.keySet()) {
            if(k.toLowerCase(Locale.ROOT).matches(".*xl/worksheets/sheet[0-9]+\\.xml")) {
                sheetNames.add(k);
            }
        }
        Collections.sort(sheetNames,(a,b)->Integer.compare(sheetNumber(a),sheetNumber(b)));
        JSONArray allRows=new JSONArray(); ArrayList<String> allHeaders=new ArrayList<>();
        for(int i=0;i<sheetNames.size();i++) parseSheet(entries.get(sheetNames.get(i)),shared,allRows,allHeaders,i);
        return new Book(displayName,file.getAbsolutePath().substring(getFilesDir().getAbsolutePath().length()+1),allRows,allHeaders);
    }
    private int sheetNumber(String s){try{return Integer.parseInt(s.replaceAll("[^0-9]",""));}catch(Exception e){return 0;}}
    private int colIndex(String ref) {int n=0;for(int i=0;i<ref.length();i++){char c=ref.charAt(i);if(c>='A'&&c<='Z')n=n*26+(c-'A'+1);else break;}return Math.max(0,n-1);}

    private void parseSheet(byte[] xml, ArrayList<String> shared, JSONArray out, ArrayList<String> headers, int worksheetIndex) throws Exception {
        XmlPullParser p = Xml.newPullParser();
        p.setInput(new ByteArrayInputStream(xml), "UTF-8");

        ArrayList<ArrayList<String>> sheetRows = new ArrayList<>();
        ArrayList<Integer> rowNumbers = new ArrayList<>();
        HashSet<String> horizontallyMergedHeaderCells = new HashSet<>();

        ArrayList<String> row = null;
        String cellType = "", cellValue = "", cellRef = "";
        boolean inCell = false, inInline = false;
        int ev;
        int rowNumberInSheet = 0;

        while ((ev = p.next()) != XmlPullParser.END_DOCUMENT) {
            if (ev == XmlPullParser.START_TAG) {
                String tag = p.getName();
                if ("row".equalsIgnoreCase(tag)) {
                    row = new ArrayList<>();
                    String rAttr = p.getAttributeValue(null, "r");
                    if (rAttr != null) {
                        try { rowNumberInSheet = Integer.parseInt(rAttr); } catch (Exception ignored) { rowNumberInSheet++; }
                    } else {
                        rowNumberInSheet++;
                    }
                } else if ("c".equalsIgnoreCase(tag) && row != null) {
                    inCell = true;
                    cellType = p.getAttributeValue(null, "t");
                    cellRef = p.getAttributeValue(null, "r");
                    cellValue = "";
                } else if ("v".equalsIgnoreCase(tag) && inCell) {
                    cellValue = p.nextText();
                } else if ("is".equalsIgnoreCase(tag) && inCell) {
                    inInline = true;
                } else if ("t".equalsIgnoreCase(tag) && inCell && inInline) {
                    cellValue += p.nextText();
                } else if ("mergeCell".equalsIgnoreCase(tag)) {
                    String mergeRef=p.getAttributeValue(null,"ref");
                    if(mergeRef!=null && mergeRef.contains(":")){
                        String[] range=mergeRef.split(":");
                        String firstRow=range[0].replaceAll("[^0-9]","");
                        String lastRow=range[1].replaceAll("[^0-9]","");
                        int firstCol=colIndex(range[0]), lastCol=colIndex(range[1]);
                        if(firstRow.equals(lastRow) && lastCol>firstCol){
                            for(int col=firstCol;col<=lastCol;col++) horizontallyMergedHeaderCells.add(firstRow+":"+col);
                        }
                    }
                }
            } else if (ev == XmlPullParser.END_TAG) {
                String tag = p.getName();
                if ("is".equalsIgnoreCase(tag)) {
                    inInline = false;
                } else if ("c".equalsIgnoreCase(tag) && inCell && row != null) {
                    String val = cellValue;
                    if ("s".equalsIgnoreCase(cellType)) {
                        try {
                            int idx = Integer.parseInt(cellValue.trim());
                            if (idx >= 0 && idx < shared.size()) {
                                val = shared.get(idx);
                            }
                        } catch (Exception ignored) {}
                    }
                    int ix = colIndex(cellRef);
                    while (row.size() <= ix) row.add("");
                    row.set(ix, val);
                    inCell = false;
                } else if ("row".equalsIgnoreCase(tag) && row != null) {
                    boolean nonempty = false;
                    for (String v : row) {
                        if (v != null && !v.trim().isEmpty()) {
                            nonempty = true;
                            break;
                        }
                    }
                    if (nonempty) {
                        sheetRows.add(row);
                        rowNumbers.add(rowNumberInSheet > 0 ? rowNumberInSheet : sheetRows.size() + 1);
                    }
                    row = null;
                }
            }
        }

        if (sheetRows.isEmpty()) return;

        // Find max columns across all rows
        int maxCols = 0;
        for (ArrayList<String> rData : sheetRows) {
            if (rData.size() > maxCols) maxCols = rData.size();
        }

        int headerIndex=-1;
        boolean standardHeaderFound=false;
        for(int i=0;i<sheetRows.size();i++) if(containsKnownHeader(sheetRows.get(i))){ headerIndex=i; standardHeaderFound=true; break; }
        // If the workbook uses entirely custom headings, still treat its first
        // plausible table-heading row as headings instead of assigning fixed fields.
        if(headerIndex<0) for(int i=0;i<sheetRows.size();i++) if(isGenericHeaderRow(sheetRows.get(i))){ headerIndex=i; break; }
        int headerEnd=headerIndex<0?0:headerIndex+1;
        if(headerIndex>=0){
            int scanEnd=Math.min(sheetRows.size(),headerIndex+6);
            for(int ri=headerIndex+1;ri<scanEnd;ri++){
                ArrayList<String> candidateRow=sheetRows.get(ri);
                boolean mergedGroupOnRow=hasMergedHeaderCellOnRow(rowNumbers.get(ri),horizontallyMergedHeaderCells);
                boolean mergedGroupAbove=hasMergedHeaderCellOnRow(rowNumbers.get(ri-1),horizontallyMergedHeaderCells);
                int nonemptyCells=0;
                for(String cell:candidateRow) if(cell!=null && !cell.trim().isEmpty()) nonemptyCells++;
                boolean mergedGroupRow=mergedGroupOnRow && (nonemptyCells<=1 || isGenericHeaderRow(candidateRow));
                boolean mergedGroupContinues=standardHeaderFound && mergedGroupAbove && isGenericHeaderRow(candidateRow);
                if(!containsKnownHeader(candidateRow) && !mergedGroupContinues && !mergedGroupRow) break;
                headerEnd=ri+1;
            }
        }

        ArrayList<String> resolvedHeaders=new ArrayList<>();
        int[] resolvedHeaderRows=new int[maxCols];
        Arrays.fill(resolvedHeaderRows,-1);
        for(int col=0;col<maxCols;col++) resolvedHeaders.add("");
        if(headerIndex>=0){
            for(int ri=headerIndex;ri<headerEnd;ri++){
                ArrayList<String> candidateRow=sheetRows.get(ri);
                int physicalRow=rowNumbers.get(ri);
                for(int col=0;col<candidateRow.size() && col<maxCols;col++){
                    String raw=candidateRow.get(col)==null?"":candidateRow.get(col).trim();
                    if(raw.isEmpty() || horizontallyMergedHeaderCells.contains(physicalRow+":"+col)) continue;
                    resolvedHeaders.set(col,raw);
                    resolvedHeaderRows[col]=ri;
                }
            }
        }

        int receiptCol=-1, paidCol=-1, paidAmountCol=-1, receiptHeaderRowIndex=-1, paidHeaderRowIndex=-1, paidAmountHeaderRowIndex=-1;
        int mobileCol=-1, parentNameCol=-1, arrearsCol=-1;
        int ownerNameCol=-1, fatherNameCol=-1;
        for(int col=0;col<resolvedHeaders.size();col++){
            String raw=resolvedHeaders.get(col)==null?"":resolvedHeaders.get(col).trim();
            String value=raw.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]","");
            if(value.equals("arrears")) arrearsCol=col;
            if(value.contains("ownername") || value.equals("nameofowner")) ownerNameCol=col;
            if(value.contains("fatherhusbandname") || value.equals("fathername") || value.equals("husbandname")
                    || value.equals("fatherhusband")){ fatherNameCol=col; parentNameCol=col; }
            if(value.equals("mobilenumber") || value.equals("mobileno")) mobileCol=col;
            if(receiptCol<0 && ((value.contains("receipt") || value.contains("reciept") || value.contains("ricipt") || value.contains("riciept"))
                    && (value.endsWith("no") || value.endsWith("number") || value.equals("receipt") || value.equals("reciept")))){
                receiptCol=col; receiptHeaderRowIndex=resolvedHeaderRows[col];
            }
            if(paidCol<0 && (value.equals("paid") || value.equals("paidstatus"))){ paidCol=col; paidHeaderRowIndex=resolvedHeaderRows[col]; }
            if(paidAmountCol<0 && (value.equals("paidamount") || value.equals("amountpaid")
                    || value.equals("amountcollected") || value.equals("paymentamount"))){
                paidAmountCol=col; paidAmountHeaderRowIndex=resolvedHeaderRows[col];
            }
        }
        if(headerIndex<0){
            if(fatherNameCol<0) fatherNameCol=4;
            if(ownerNameCol<0) ownerNameCol=3;
            if(arrearsCol<0) arrearsCol=mobileCol==5?6:5;
        }
        if(parentNameCol<0) parentNameCol=fatherNameCol;
        boolean receiptHeaderMissing=receiptCol<0;
        boolean paidHeaderMissing=paidCol<0;
        boolean paidAmountHeaderMissing=paidAmountCol<0;
        if(receiptHeaderMissing) receiptCol=maxCols;
        if(paidHeaderMissing) paidCol=maxCols+(receiptHeaderMissing?1:0);
        if(paidAmountHeaderMissing) paidAmountCol=maxCols+(receiptHeaderMissing?1:0)+(paidHeaderMissing?1:0);

        ArrayList<String> localHeaders = new ArrayList<>();
        Map<Integer, String> colToHeaderMap = new LinkedHashMap<>();
        String[] fixedNames=mobileCol==5?FIXED_COLUMN_NAMES_WITH_MOBILE:FIXED_COLUMN_NAMES;

        for (int col = 0; col < maxCols; col++) {
            String rawHeader=col<resolvedHeaders.size()?resolvedHeaders.get(col):"";
            String headerName;
            if(headerIndex>=0){
                if(rawHeader==null || rawHeader.trim().isEmpty()){
                    boolean columnHasData=false;
                    for(int dataRow=headerEnd;dataRow<sheetRows.size();dataRow++){
                        ArrayList<String> candidate=sheetRows.get(dataRow);
                        if(col<candidate.size() && candidate.get(col)!=null && !candidate.get(col).trim().isEmpty()){
                            columnHasData=true;
                            break;
                        }
                    }
                    if(!columnHasData) continue;
                    headerName=BLANK_HEADER_PREFIX+(col+1);
                } else {
                    headerName=canonicalSourceHeader(rawHeader);
                }
            } else if(col==receiptCol){
                headerName="Receipt Book No";
            } else if(col==paidCol){
                headerName="Paid";
            } else if(col==paidAmountCol){
                headerName="Paid Amount";
            } else if(col==mobileCol){
                headerName="Mobile Number";
            } else if(col<fixedNames.length){
                headerName=fixedNames[col];
            } else if(rawHeader!=null && !rawHeader.trim().isEmpty()){
                headerName=rawHeader.trim();
            } else {
                continue;
            }
            if(col==receiptCol) headerName="Receipt Book No";
            else if(col==paidCol) headerName="Paid";
            else if(col==paidAmountCol) headerName="Paid Amount";
            else if(col==mobileCol) headerName="Mobile Number";
            if(headerName==null || headerName.trim().isEmpty()) continue;
            if(localHeaders.contains(headerName)){
                int duplicate=2;
                while(localHeaders.contains(headerName+" ("+duplicate+")")) duplicate++;
                headerName=headerName+" ("+duplicate+")";
            }
            colToHeaderMap.put(col, headerName);
            localHeaders.add(headerName);
        }

        for (String h : localHeaders) {
            if (!headers.contains(h)) headers.add(h);
        }

        // Populate data rows into JSON
        for (int r = 0; r < sheetRows.size(); r++) {
            ArrayList<String> rData = sheetRows.get(r);

            // Ignore title rows before the table header and all header tiers.
            if (headerIndex>=0 && r<headerEnd) continue;

            JSONObject obj = new JSONObject();
            boolean hasAnyData = false;

            for (Map.Entry<Integer, String> entry : colToHeaderMap.entrySet()) {
                int col = entry.getKey();
                String hName = entry.getValue();
                String val = (col < rData.size() && rData.get(col) != null) ? rData.get(col).replace('\u00A0',' ').trim() : "";
                if("House Number".equals(hName)) val=val.replaceAll("\\s*-\\s*","-");
                if("Arrears".equals(hName) && val.isEmpty()) val="0";
                if(isMoneyField(hName) && !val.isEmpty()) val=normalizeMoneyValue(val);
                obj.put(hName, val);
                if (!val.isEmpty()) hasAnyData = true;
            }

            if (hasAnyData) {
                obj.put("_headers", new JSONArray(localHeaders));
                obj.put("_row", rowNumbers.get(r));
                obj.put("_sheet", worksheetIndex);
                obj.put("_receiptCol", receiptCol);
                obj.put("_paidCol", paidCol);
                obj.put("_paidAmountCol", paidAmountCol);
                obj.put("_headerRow", headerIndex>=0?rowNumbers.get(headerIndex):0);
                obj.put("_receiptHeaderRow", receiptHeaderRowIndex>=0?rowNumbers.get(receiptHeaderRowIndex):0);
                obj.put("_paidHeaderRow", paidHeaderRowIndex>=0?rowNumbers.get(paidHeaderRowIndex):0);
                obj.put("_paidAmountHeaderRow", paidAmountHeaderRowIndex>=0?rowNumbers.get(paidAmountHeaderRowIndex):0);
                obj.put("_arrearsCol", arrearsCol);
                obj.put("_ownerNameCol", ownerNameCol);
                obj.put("_fatherNameCol", fatherNameCol);
                obj.put("_mobileCol", mobileCol);
                obj.put("_mobileInsertCol", parentNameCol+1);
                obj.put("_receiptHeaderMissing", receiptHeaderMissing);
                obj.put("_paidHeaderMissing", paidHeaderMissing);
                obj.put("_paidAmountHeaderMissing", paidAmountHeaderMissing);
                out.put(obj);
            }
        }
    }

    private boolean containsKnownHeader(ArrayList<String> row){
        for(String val:row){
            if(val!=null){
                String v=val.trim().toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]","");
                if(v.equals("sno") || v.equals("slno") || v.equals("serialno") || v.equals("serialnumber")
                        || v.equals("asmtno") || v.equals("assessmentno") || v.equals("ownername") || v.equals("nameofowner")
                        || v.equals("housenumber") || v.equals("houseno") || v.equals("fatherhusbandname")
                        || v.equals("fathername") || v.equals("husbandname") || v.equals("arrears") || v.equals("total")
                        || v.equals("housetax") || v.equals("librarycess") || v.equals("lightingtax5")
                        || v.equals("5added") || v.equals("5percentadded") || v.equals("fiveadded")
                        || v.equals("fivepercentadded") || v.equals("lightingtax5percent")
                        || v.equals("totalamount") || v.equals("mobilenumber") || v.equals("mobileno")
                        || v.equals("paid") || v.equals("paidstatus") || v.equals("receiptno") || v.equals("receiptnumber")
                        || v.equals("recieptno") || v.equals("recieptnumber") || v.equals("riciptno")
                        || v.equals("ricieptno") || v.equals("ricieptnumber") || v.equals("date") || v.equals("amount")
                        || v.equals("paidamount")) return true;
            }
        }
        return false;
    }

    private boolean isGenericHeaderRow(ArrayList<String> row){
        int nonempty=0, textCells=0;
        for(String value:row){
            if(value==null || value.trim().isEmpty()) continue;
            nonempty++;
            String cleaned=value.trim().replace('\u00A0',' ');
            if(cleaned.matches(".*[A-Za-z].*") && !cleaned.matches("[A-Za-z]?\\d+[A-Za-z]?")) textCells++;
        }
        return nonempty>=2 && textCells>=2 && textCells*100/nonempty>=60;
    }

    private boolean hasMergedHeaderCellOnRow(int physicalRow,HashSet<String> mergedCells){
        String prefix=physicalRow+":";
        for(String cell:mergedCells) if(cell.startsWith(prefix)) return true;
        return false;
    }

    private String canonicalSourceHeader(String rawHeader){
        String raw=rawHeader==null?"":rawHeader.trim();
        String value=raw.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]","");
        if(value.equals("sno") || value.equals("slno") || value.equals("serialno") || value.equals("serialnumber")) return "S.NO";
        if(value.equals("asmtno") || value.equals("assessmentno") || value.equals("assessmentnumber")) return "ASMTNo";
        if(value.equals("housenumber") || value.equals("houseno") || value.equals("hno") || value.equals("doorno")) return "House Number";
        if(value.contains("ownername") || value.equals("nameofowner")) return "Owner Name";
        if(value.equals("fatherhusbandname") || value.equals("fathername") || value.equals("husbandname") || value.equals("fatherhusband")) return "Father/Husband name";
        if(value.equals("mobilenumber") || value.equals("mobileno")) return "Mobile Number";
        if(value.equals("arrears")) return "Arrears";
        if(value.equals("housetax")) return "House Tax";
        if(value.equals("librarycess")) return "Library Cess";
        if(value.equals("5added") || value.equals("5percentadded") || value.equals("fivepercentadded")
                || value.equals("lightingtax5") || value.equals("lightingtax5percent")) return "Lighting Tax (5 %)";
        if(value.equals("total") || value.equals("totalamount")) return "Total";
        if(value.contains("receipt") || value.contains("reciept") || value.contains("ricipt") || value.contains("riciept")) return "Receipt Book No";
        if(value.equals("paid") || value.equals("paidstatus")) return "Paid";
        if(value.equals("paidamount") || value.equals("amountpaid")
                || value.equals("amountcollected") || value.equals("paymentamount")) return "Paid Amount";
        return raw;
    }

    private boolean isMoneyField(String header){
        return "Arrears".equals(header) || "House Tax".equals(header) || "Library Cess".equals(header)
                || "Lighting Tax (5 %)".equals(header) || "Amount".equals(header)
                || "Paid Amount".equals(header) || "Total".equals(header);
    }

    private String normalizeMoneyValue(String value){
        try{
            java.math.BigDecimal number=new java.math.BigDecimal(value.trim());
            if(number.scale()>2) number=number.setScale(2,java.math.RoundingMode.HALF_UP);
            return number.stripTrailingZeros().toPlainString();
        }catch(Exception ignored){return value;}
    }

    private void clearSearchResults() {
        firestoreSearchGeneration++;
        activeFirestoreSearch = "";
        cloudLoading = false;
        results.removeAllViews();
        status.setVisibility(View.GONE);
    }

    private void runSearch() {
        String q=search.getText().toString().trim().toLowerCase(Locale.ROOT);
        ((InputMethodManager)getSystemService(Context.INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(search.getWindowToken(),0);
        if (q.isEmpty()) {
            clearSearchResults();
            return;
        }
        results.removeAllViews();
        status.setVisibility(View.VISIBLE);
        if (selectedSource == SOURCE_FIRESTORE) { runFirestoreSearch(q); return; }
        if (selectedSource == SOURCE_ALL) { runAllSourcesSearch(q); return; }
        ArrayList<SearchHit> found=new ArrayList<>();
        int from=selectedBook<0?0:selectedBook;
        int to=selectedBook<0?books.size():Math.min(books.size(),selectedBook+1);
        for(int bi=from;bi<to;bi++){
            Book b=books.get(bi);
            for(int ri=0;ri<b.rows.length();ri++){
                JSONObject r=b.rows.optJSONObject(ri); if(r==null)continue;
                boolean hit=false;
                for(String h:b.headers) if(r.optString(h,"").toLowerCase(Locale.ROOT).contains(q)){hit=true;break;}
                if(hit) found.add(new SearchHit(r,b));
            }
        }
        status.setText("Results: "+found.size()+(selectedBook<0?" · All files":" · "+(selectedBook < books.size() ? books.get(selectedBook).name : "")));
        renderSearchResults(found);
    }

    private boolean recordMatches(JSONObject record, List<String> headers, String query) {
        for (String header : headers) if (record.optString(header, "").toLowerCase(Locale.ROOT).contains(query)) return true;
        return false;
    }

    private String normalizedHeader(String value) {
        return value == null ? "" : value.toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}]", "");
    }

    private String normalizeIdentityPart(String value) {
        return value == null ? "" : value.trim().toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}]", "");
    }

    private ArrayList<String> buildFirestoreSearchSubstrings(Map<String, Object> fields) {
        LinkedHashSet<String> terms = new LinkedHashSet<>();
        if (fields == null) return new ArrayList<>();
        for (Object rawValue : fields.values()) {
            if (rawValue == null) continue;
            String normalized = normalizeFirestoreSearchKey(String.valueOf(rawValue));
            if (normalized.length() < 2) continue;
            int[] points = normalized.codePoints().toArray();
            for (int start = 0; start < points.length; start++) {
                int endLimit = Math.min(points.length, start + FIRESTORE_SEARCH_TERM_MAX_LENGTH);
                for (int end = start + 2; end <= endLimit; end++) {
                    terms.add(new String(points, start, end - start));
                    if (terms.size() >= FIRESTORE_SEARCH_SUBSTRING_LIMIT) return new ArrayList<>(terms);
                }
            }
        }
        return new ArrayList<>(terms);
    }

    private String mapFieldValue(Map<String, Object> fields, String... wantedHeaders) {
        if (fields == null) return "";
        for (String wanted : wantedHeaders) {
            String wantedKey = normalizedHeader(wanted);
            for (Map.Entry<String, Object> entry : fields.entrySet()) {
                if (normalizedHeader(entry.getKey()).equals(wantedKey) && entry.getValue() != null) {
                    String value = String.valueOf(entry.getValue()).trim();
                    if (!value.isEmpty()) return value;
                }
            }
        }
        return "";
    }

    private String normalizeHouseNumber(String value){
        return DemandPaymentLogic.normalizeHouseNumber(value);
    }

    private String recordField(JSONObject record, String... wantedHeaders) {
        return DemandPaymentLogic.recordField(record, wantedHeaders);
    }

    private String recordIdentity(Book book, JSONObject record) {
        String house = houseNumber(record);
        String owner = ownerName(record);
        if (!house.isEmpty() && !owner.isEmpty()) return "person|" + normalizeHouseNumber(house) + "|" + normalizeIdentityPart(owner);
        String assessment = assessmentNumber(record);
        if (!assessment.isEmpty()) return "assessment|" + normalizeIdentityPart(assessment) + "|" + normalizeIdentityPart(house);
        String source = record.optString("_sourceWorkbook", book.name).trim().toLowerCase(Locale.ROOT);
        String sheet = record.optString("_sheet", "0");
        String row = record.optString("_row", "");
        return "source|" + source + "|" + sheet + "|" + row;
    }

    private String demandType(Book book, JSONObject record) {
        if (!book.firestore && book.file != null) {
            String selected = prefs.getString("excel_demand_type:" + book.file, "Automatic");
            if (!"Automatic".equals(selected)) return selected;
        }
        String type = record.optString("_demandType", "").trim();
        if (type.isEmpty()) type = recordField(record, "Demand Type", "Demand Source");
        if (type.isEmpty()) {
            String name = book.name.toLowerCase(Locale.ROOT).replace(" ", "").replace("\u200c", "");
            type = name.contains("offline") || name.contains("ఆఫ్‌లైన్".replace("\u200c", ""))
                    || name.contains("ఆఫ్లైన్") ? "Offline" : "Online";
        }
        if (type.toLowerCase(Locale.ROOT).contains("offline")) return "Offline";
        if (type.toLowerCase(Locale.ROOT).contains("online")) return "Online";
        return type;
    }

    private String sourceLabel(Book book, JSONObject record) {
        String type = demandType(book, record);
        return (book.firestore ? "Firestore" : "Excel") + " (" + type + ")";
    }

    private String recordSourceText(Book book, JSONObject record) {
        String workbook = book.firestore ? record.optString("_sourceWorkbook", "Excel file") : book.name;
        String row = record.optString("_row", "").trim();
        String text = book.firestore
                ? "Firestore " + demandType(book, record) + ", " + workbook
                : "Excel, " + workbook;
        if (!row.isEmpty()) text += ", Row " + row;
        return text;
    }

    private void addMatchingBookHits(LinkedHashMap<String, SearchHit> combined, Book book, String query) {
        if (book == null || book.rows == null) return;
        for (int i = 0; i < book.rows.length(); i++) {
            JSONObject record = book.rows.optJSONObject(i);
            if (record == null) continue;
            if (book.firestore && !matchesFirestoreDemandFilter(book,record)) continue;
            if (!recordMatches(record, book.headers, query)) continue;
            String identity = demandType(book, record) + "|" + recordIdentity(book, record);
            String label = sourceLabel(book, record);
            SearchHit existing = combined.get(identity);
            if (existing == null) {
                SearchHit hit = new SearchHit(record, book);
                hit.sourceLabel = label;
                combined.put(identity, hit);
            } else if (!Arrays.asList(existing.sourceLabel.split(" · ")).contains(label)) {
                existing.sourceLabel = existing.sourceLabel + " · " + label;
            }
        }
    }

    private void runAllSourcesSearch(String query) {
        if (!firebaseConfigured || firebaseAuth == null || cloudDb == null || firebaseAuth.getCurrentUser() == null) {
            LinkedHashMap<String, SearchHit> combined = new LinkedHashMap<>();
            for (Book book : books) addMatchingBookHits(combined, book, query);
            status.setText("All sources · Firestore కోసం sign in చేయండి · Excel " + combined.size() + " matches");
            renderSearchResults(new ArrayList<>(combined.values()));
            return;
        }
        loadFirestoreSearchResults(query);
    }

    private void runFirestoreSearch(String query) {
        if (!firebaseConfigured || firebaseAuth == null || cloudDb == null) {
            status.setText("Firestore సెటప్ అవసరం · Firebase కాన్ఫిగరేషన్ జోడించండి");
            showEmptySearchMessage("Firebase సెటప్ పూర్తయ్యాక Firestore రికార్డులు కనిపిస్తాయి"); return;
        }
        if (firebaseAuth.getCurrentUser() == null) {
            status.setText("Firestore రికార్డుల కోసం సైన్ ఇన్ చేయండి");
            showCloudLoginDialog(); return;
        }
        loadFirestoreSearchResults(query);
    }

    private String normalizeFirestoreSearchKey(String value) {
        if (value == null) return "";
        return value.toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}]", "");
    }

    private com.google.firebase.firestore.Query firestoreSearchQuery(String searchKey) {
        com.google.firebase.firestore.Query query = cloudDb.collection(firestoreRecordsPath())
                .whereArrayContains("searchSubstrings", searchKey);
        if (!"All".equalsIgnoreCase(firestoreDemandFilter)) {
            query = query.whereEqualTo("demandType", firestoreDemandFilter);
        }
        return query;
    }

    private void loadFirestoreSearchResults(String rawQuery) {
        String searchKey = normalizeFirestoreSearchKey(rawQuery);
        if (searchKey.length() < 2) {
            cloudLoading = false;
            status.setText("కనీసం 2 అక్షరాలు లేదా అంకెలు నమోదు చేయండి");
            showEmptySearchMessage("Firestore‌లో వెతకడానికి కనీసం 2 అక్షరాలు నమోదు చేయండి");
            return;
        }
        if (searchKey.length() > FIRESTORE_SEARCH_TERM_MAX_LENGTH) {
            cloudLoading = false;
            status.setText("Firestore వెతుకుడు 32 అక్షరాల వరకు మాత్రమే");
            showEmptySearchMessage("వెతుకుడు పదాన్ని 32 అక్షరాల లోపు కుదించండి");
            return;
        }
        activeFirestoreSearch = searchKey;
        firestoreSearchHits.clear();

        int requestGeneration = ++firestoreSearchGeneration;
        cloudLoading = true;
        status.setText("Firestore‌లో సరిపడే రికార్డులు వెతుకుతున్నాం…");
        firestoreSearchQuery(searchKey).get(com.google.firebase.firestore.Source.SERVER)
                .addOnSuccessListener(snapshot -> {
                    recordFirestoreUsage(Math.max(1L, snapshot.size()), 0L, 0L, "search");
                    if (requestGeneration != firestoreSearchGeneration || !searchKey.equals(activeFirestoreSearch)) return;
                    cloudLoading = false;
                    if (cloudBook == null || !firestoreRecordsPath().equals(cloudBook.collectionPath)) {
                        cloudBook = new Book("Firestore Cloud", null, new JSONArray(), new ArrayList<>());
                        cloudBook.firestore = true;
                        cloudBook.collectionPath = firestoreRecordsPath();
                    }
                    for (DocumentSnapshot document : snapshot.getDocuments()) {
                        JSONObject row = firestoreDocumentToRow(document);
                        firestoreSearchHits.add(new SearchHit(row, cloudBook));
                    }
                    rebuildCloudBookFromSearchHits();
                    renderFirestoreSearchResults(rawQuery);
                })
                .addOnFailureListener(error -> {
                    if (requestGeneration != firestoreSearchGeneration) return;
                    cloudLoading = false;
                    status.setText("Firestore query విఫలమైంది");
                    results.removeAllViews();
                    String message = error.getLocalizedMessage() == null ? "తెలియని సమస్య" : error.getLocalizedMessage();
                    if (message.toLowerCase(Locale.ROOT).contains("index")) {
                        showEmptySearchMessage("Firestore search index సిద్ధమైన తర్వాత మళ్లీ ప్రయత్నించండి");
                    } else {
                        showEmptySearchMessage("Firestore నుంచి ఫలితాలు తెప్పించలేకపోయాం");
                    }
                    Toast.makeText(this, "Firestore query సమస్య: " + message, Toast.LENGTH_LONG).show();
                });
    }

    private void renderFirestoreSearchResults(String rawQuery) {
        results.removeAllViews();
        if (selectedSource == SOURCE_ALL) {
            LinkedHashMap<String, SearchHit> combined = new LinkedHashMap<>();
            for (SearchHit hit : firestoreSearchHits) {
                if (!matchesFirestoreDemandFilter(hit.book, hit.record)) continue;
                String identity = demandType(hit.book, hit.record) + "|" + recordIdentity(hit.book, hit.record);
                hit.sourceLabel = sourceLabel(hit.book, hit.record);
                combined.put(identity, hit);
            }
            for (Book book : books) addMatchingBookHits(combined, book, rawQuery);
            status.setText("All sources · " + combined.size() + " matches · Firestore query + Excel");
            renderSearchResults(new ArrayList<>(combined.values()));
        } else {
            status.setText("Firestore " + firestoreDemandFilter + " ఫలితాలు: " + firestoreSearchHits.size());
            renderSearchResults(new ArrayList<>(firestoreSearchHits));
        }
    }

    private boolean matchesFirestoreDemandFilter(Book book,JSONObject record){
        if("All".equalsIgnoreCase(firestoreDemandFilter)) return true;
        return firestoreDemandFilter.equalsIgnoreCase(demandType(book,record));
    }

    private void showDemandReport(boolean paidReport) {
        loadFirestoreDemandReport(paidReport, DemandPaymentLogic.FILTER_ALL, false);
    }

    private void loadFirestoreDemandReport(boolean paidReport, String filter) {
        loadFirestoreDemandReport(paidReport, filter, false);
    }

    private void showGpServerSettingsDialog() {
        String current = prefs.getString(GpServerClient.PREF_URL, "");
        EditText input = new EditText(this);
        input.setHint("https://demand-api.yourdomain.com");
        input.setSingleLine(true);
        input.setText(current);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(18), dp(12), dp(18), dp(6));
        box.addView(label("Paid / Unpaid Reports GP Server ను వాడతాయి (0 Firestore Reads). Daily Search Firestore లోనే ఉంటుంది.",
                13, Color.rgb(60, 80, 70), false));
        box.addView(input);
        new AlertDialog.Builder(this)
                .setTitle("GP Server URL (Reports)")
                .setView(box)
                .setPositiveButton("Save & Test", (d, w) -> {
                    String url = GpServerClient.normalizeBaseUrl(input.getText().toString());
                    if (url.isEmpty()) {
                        prefs.edit().remove(GpServerClient.PREF_URL).apply();
                        Toast.makeText(this, "GP Server URL తొలగించబడింది.", Toast.LENGTH_LONG).show();
                        return;
                    }
                    if (!GpServerClient.isValidBaseUrl(url)) {
                        Toast.makeText(this, "సరైన HTTPS URL నమోదు చేయండి.", Toast.LENGTH_LONG).show();
                        return;
                    }
                    prefs.edit().putString(GpServerClient.PREF_URL, url).apply();
                    FIREBASE_REPORT_WORKER.execute(() -> {
                        try {
                            String info = GpServerClient.checkHealth(url);
                            runOnUiThread(() -> Toast.makeText(this,
                                    "GP Server కనెక్ట్ అయింది: " + info, Toast.LENGTH_LONG).show());
                        } catch (Exception err) {
                            runOnUiThread(() -> Toast.makeText(this,
                                    "సేవ్ అయింది, కానీ కనెక్ట్ కాలేదు: " + err.getMessage(), Toast.LENGTH_LONG).show());
                        }
                    });
                })
                .setNeutralButton("Clear", (d, w) -> {
                    prefs.edit().remove(GpServerClient.PREF_URL).apply();
                    Toast.makeText(this, "GP Server URL క్లియర్ అయింది.", Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void syncPaymentToGpServerAsync(String recordId,
                                            String houseNumber,
                                            Map<String, String> changes,
                                            Map<String, String> sharedChanges) {
        syncPaymentToGpServerAsync(recordId, houseNumber, "", "", null, changes, sharedChanges);
    }

    private void syncPaymentToGpServerAsync(String recordId,
                                            String houseNumber,
                                            String demandType,
                                            String assessmentNumber,
                                            List<String> targetRecordIds,
                                            Map<String, String> changes,
                                            Map<String, String> sharedChanges) {
        String serverUrl = GpServerClient.normalizeBaseUrl(prefs.getString(GpServerClient.PREF_URL, ""));
        if (serverUrl.isEmpty() || !GpServerClient.isValidBaseUrl(serverUrl)) return;
        if (firebaseAuth == null || firebaseAuth.getCurrentUser() == null) return;
        String key = panchayatKey();
        List<String> idsCopy = targetRecordIds == null ? null : new ArrayList<>(targetRecordIds);
        firebaseAuth.getCurrentUser().getIdToken(false).addOnSuccessListener(result -> {
            String token = result.getToken();
            if (token == null || token.isEmpty()) return;
            FIREBASE_REPORT_WORKER.execute(() -> {
                try {
                    GpServerClient.syncHouseUpdate(serverUrl, token, key, recordId, houseNumber,
                            demandType, assessmentNumber, idsCopy, changes, sharedChanges);
                } catch (Exception err) {
                    android.util.Log.w("GpServerSync", "Could not mirror payment update to GP Server: " + err.getMessage());
                }
            });
        });
    }

    private void loadFirestoreDemandReport(boolean paidReport, String rawFilter, boolean forceSync) {
        String filter = DemandPaymentLogic.normalizeFilter(rawFilter);
        CrashReports.operation((paidReport ? "Paid" : "Unpaid") + " report open (" + filter + ")");
        if (!firebaseConfigured || firebaseAuth == null || cloudDb == null) {
            showFirebaseSetupMessage();
            return;
        }
        if (firebaseAuth.getCurrentUser() == null) {
            pendingDemandReport = paidReport;
            pendingDemandReportType = filter;
            showCloudLoginDialog();
            return;
        }

        String gpServerUrl = GpServerClient.normalizeBaseUrl(prefs.getString(GpServerClient.PREF_URL, ""));
        boolean useGpServer = !gpServerUrl.isEmpty() && GpServerClient.isValidBaseUrl(gpServerUrl);
        String path = firestoreRecordsPath();
        String pKey = panchayatKey();
        android.util.AtomicFile file = firebaseReportCache(path, "demand-report-");
        String title = paidReport ? "Paid List Report" : "Unpaid List Report";
        LinearLayout panel = openReportPage(title, () -> showMenu(MenuSection.REPORTS));
        View loadingPage = currentScreenView;
        TextView status = label(
                useGpServer
                        ? "GP Server నుండి రిపోర్ట్ లోడ్ అవుతోంది (0 Firestore Reads)..."
                        : (forceSync ? "Firebase నుండి డౌన్‌లోడ్ అవుతోంది..." : "ఫోన్‌లో సేవ్ అయిన డేటా తెరుస్తున్నాం..."),
                15, 0xff34483b, false);
        panel.addView(status);
        TextView sync = addMenuItem(panel, useGpServer ? "Refresh GP Server" : "Sync Firebase",
                () -> loadFirestoreDemandReport(paidReport, filter, true));
        sync.setEnabled(false);

        if (useGpServer) {
            firebaseAuth.getCurrentUser().getIdToken(false).addOnSuccessListener(tokenResult -> {
                String token = tokenResult.getToken();
                FIREBASE_REPORT_WORKER.execute(() -> {
                    Book snapshot = null;
                    String message = "";
                    boolean loadedFromGpServer = false;
                    try {
                        GpServerClient.ReportPayload payload = GpServerClient.fetchAllRecords(gpServerUrl, token, pKey);
                        snapshot = new Book("GP Server", "gpserver:" + pKey, payload.rows, payload.headers);
                        snapshot.firestore = true;
                        snapshot.collectionPath = path;
                        saveFirebaseReport(file, snapshot);
                        recordLocalCacheSaved(file.getBaseFile(), snapshot, true);
                        loadedFromGpServer = true;
                    } catch (Exception failure) {
                        android.util.Log.e("DemandReport", "GP Server report fetch failed", failure);
                        message = "GP Server కనెక్ట్ కాలేదు: " + (failure.getMessage() == null ? "Error" : failure.getMessage());
                        snapshot = readSavedFirebaseReport(path, file);
                        if (snapshot != null) message += "\nచివరిగా సేవ్ అయిన కాష్ చూపిస్తున్నాం.";
                    }
                    if (snapshot == null) {
                        final String err = message;
                        runOnUiThread(() -> {
                            if (currentScreenView != loadingPage || isDestroyed() || isFinishing()) return;
                            status.setText(err + "\nమళ్లీ ప్రయత్నించడానికి Refresh GP Server నొక్కండి.");
                            sync.setEnabled(true);
                        });
                        return;
                    }
                    try {
                        DemandPaymentLogic.SnapshotStats stats = DemandPaymentLogic.summarizeSnapshot(snapshot.rows);
                        DemandPaymentLogic.ReportSlice initialSlice = DemandPaymentLogic.filterDemandReport(
                                snapshot.rows, paidReport, filter);
                        String sourcePrefix = loadedFromGpServer
                                ? "✓ GP Server (0 Firestore Reads): "
                                : "✓ ఫోన్ క్యాష్ (0 Firestore Reads): ";
                        String info = sourcePrefix + stats.totalRecords + " రికార్డులు"
                                + " (Online: " + stats.onlineRecords + " · Offline: " + stats.offlineRecords + ")";
                        String finalNotice = message.isEmpty() ? info : (message + "\n" + info);
                        final Book loadedSnapshot = snapshot;
                        runOnUiThread(() -> {
                            if (currentScreenView != loadingPage || isDestroyed() || isFinishing()) return;
                            showDemandReportScreen(paidReport, initialSlice, loadedSnapshot, finalNotice);
                        });
                    } catch (Throwable failure) {
                        runOnUiThread(() -> {
                            if (currentScreenView != loadingPage || isDestroyed() || isFinishing()) return;
                            status.setText("రిపోర్ట్ తయారు చేయడంలో సమస్య వచ్చింది.");
                            sync.setEnabled(true);
                        });
                    }
                });
            }).addOnFailureListener(err -> {
                if (currentScreenView == loadingPage && !isDestroyed() && !isFinishing()) {
                    status.setText("లాగిన్ టోకెన్ పొందలేకపోయాం: " + err.getLocalizedMessage());
                    sync.setEnabled(true);
                }
            });
            return;
        }

        com.google.firebase.firestore.CollectionReference collection = cloudDb.collection(path);
        FIREBASE_REPORT_WORKER.execute(() -> {
            Book snapshot = forceSync ? null : readSavedFirebaseReport(path, file);
            String message = "";
            boolean downloadedNow = false;
            boolean shouldDownload = forceSync || snapshot == null;
            if (shouldDownload) {
                runOnUiThread(() -> {
                    if (currentScreenView == loadingPage && !isDestroyed() && !isFinishing()) {
                        status.setText("Firebase నుండి ఒక్కసారి డౌన్‌లోడ్ అవుతోంది...");
                    }
                });
                try {
                    snapshot = downloadFirebaseReport(collection, count -> runOnUiThread(() -> {
                        if (currentScreenView == loadingPage && !isDestroyed() && !isFinishing()) {
                            status.setText("Firebase నుండి డౌన్‌లోడ్ అవుతోంది: " + count + " రికార్డులు");
                        }
                    }));
                    message = saveFirebaseReport(file, snapshot);
                    if (message.isEmpty()) {
                        recordLocalCacheSaved(file.getBaseFile(), snapshot, true);
                        downloadedNow = true;
                    }
                } catch (Exception failure) {
                    if (failure instanceof InterruptedException) Thread.currentThread().interrupt();
                    android.util.Log.e("DemandReport", "Could not sync paid and unpaid reports", failure);
                    Throwable cause = failure.getCause() == null ? failure : failure.getCause();
                    String detail = cause.getLocalizedMessage();
                    message = "Firebase sync కాలేదు" + (detail == null ? "." : ": " + detail);
                }
            }
            if (snapshot == null) {
                snapshot = readSavedFirebaseReport(path, file);
                if (snapshot != null && !message.isEmpty()) message += "\nచివరిగా సేవ్ అయిన రిపోర్ట్ చూపిస్తున్నాం.";
            }
            if (snapshot == null) {
                final String errorNotice = message;
                runOnUiThread(() -> {
                    if (currentScreenView != loadingPage || isDestroyed() || isFinishing()) return;
                    status.setText(errorNotice.isEmpty() ? "రిపోర్ట్ డౌన్‌లోడ్ చేయడానికి Sync Firebase నొక్కండి."
                            : errorNotice + "\nమళ్లీ ప్రయత్నించడానికి Sync Firebase నొక్కండి.");
                    sync.setEnabled(true);
                });
                return;
            }
            if (!downloadedNow && prefs.getLong("fs_cache_total", 0L) == 0L) {
                recordLocalCacheSaved(file.getBaseFile(), snapshot, false);
            }
            runOnUiThread(() -> {
                if (currentScreenView == loadingPage && !isDestroyed() && !isFinishing()) {
                    status.setText("ఫోన్‌లో రిపోర్ట్ సిద్ధం చేస్తున్నాం...");
                }
            });
            try {
                DemandPaymentLogic.SnapshotStats stats = DemandPaymentLogic.summarizeSnapshot(snapshot.rows);
                DemandPaymentLogic.ReportSlice initialSlice = DemandPaymentLogic.filterDemandReport(
                        snapshot.rows, paidReport, filter);
                String cacheProof = "✓ ఫోన్‌లో సేవ్ ఉంది: " + stats.totalRecords + " రికార్డులు"
                        + " (Online: " + stats.onlineRecords + " · Offline: " + stats.offlineRecords + ")"
                        + " · ఫిల్టర్లు 0 సర్వర్ Reads తో పనిచేస్తాయి";
                String finalNotice = message.isEmpty() ? cacheProof : (message + "\n" + cacheProof);
                final Book loadedSnapshot = snapshot;
                runOnUiThread(() -> {
                    if (currentScreenView != loadingPage || isDestroyed() || isFinishing()) return;
                    showDemandReportScreen(paidReport, initialSlice, loadedSnapshot, finalNotice);
                });
            } catch (Throwable failure) {
                android.util.Log.e("DemandReport", "Unable to prepare demand report", failure);
                runOnUiThread(() -> {
                    if (currentScreenView != loadingPage || isDestroyed() || isFinishing()) return;
                    status.setText("రిపోర్ట్ తయారు చేయడంలో సమస్య వచ్చింది. మళ్లీ ప్రయత్నించండి.");
                    sync.setEnabled(true);
                });
            }
        });
    }

    private String firestoreDocumentDemandType(DocumentSnapshot document) {
        String type = document.getString("demandType");
        if (type != null && !type.trim().isEmpty()) return type.trim();
        String workbook = document.getString("sourceWorkbook");
        return workbook != null && workbook.toLowerCase(Locale.ROOT).contains("offline") ? "Offline" : "Online";
    }

    private double unpaidAmount(JSONObject record) {
        return DemandPaymentLogic.demandTotal(record);
    }

    private String reportExcelLocation(Book book, JSONObject record) {
        String workbook = record.optString("_sourceWorkbook", book.name);
        String row = record.optString("_row", "").trim();
        return workbook + " · షీట్ " + (record.optInt("_sheet", 0) + 1)
                + (row.isEmpty() ? " · వరుస సంఖ్య అందుబాటులో లేదు" : " · ఎక్సెల్ వరుస " + row);
    }

    private double duplicateReportAmount(JSONObject record, boolean paidReport) {
        return DemandPaymentLogic.demandTotal(record);
    }

    private void showDuplicateReport(Book book, ArrayList<ArrayList<JSONObject>> groups,
                                     boolean paidReport, String demandType) {
        AlertDialog.Builder dialog = new AlertDialog.Builder(this)
                .setTitle(demandType + " · " + (paidReport ? "చెల్లించినవి" : "చెల్లించనివి") + " · డబుల్ ఎంట్రీలు")
                .setPositiveButton("మూసివేయండి", null);
        if (groups.isEmpty()) {
            dialog.setMessage("డబుల్ ఎంట్రీలు లేవు").show();
            return;
        }

        ListView list = new ListView(this);
        list.setPadding(dp(14), dp(6), dp(14), dp(10));
        list.setDivider(null);
        list.setDividerHeight(dp(8));
        list.setClipToPadding(false);
        list.setBackgroundColor(uiFill(Color.rgb(248,249,250)));

        int entryCount = 0;
        double totalAmount = 0;
        for (ArrayList<JSONObject> group : groups) {
            entryCount += group.size();
            for (JSONObject record : group) totalAmount += duplicateReportAmount(record, paidReport);
        }
        String amountLabel = paidReport ? "చెల్లించిన మొత్తం " : "చెల్లించాల్సిన మొత్తం ";
        TextView summary = label(groups.size() + " సమూహాలు · " + entryCount + " నమోదులు\n"
                + amountLabel + formatMoney(totalAmount),16,Color.rgb(25,75,52),true);
        summary.setPadding(dp(10),dp(6),dp(10),dp(12));
        list.addHeaderView(summary,null,false);

        list.setAdapter(new BaseAdapter() {
            @Override public int getCount() { return groups.size(); }
            @Override public ArrayList<JSONObject> getItem(int position) { return groups.get(position); }
            @Override public long getItemId(int position) { return position; }
            @Override public boolean isEnabled(int position) { return false; }

            @Override public View getView(int position, View convertView, android.view.ViewGroup parent) {
                LinearLayout card = (LinearLayout) convertView;
                if (card == null) {
                    card = new LinearLayout(MainActivity.this);
                    card.setOrientation(LinearLayout.VERTICAL);
                    card.setPadding(dp(14),dp(12),dp(14),dp(12));
                    card.setBackground(shape(Color.WHITE,dp(12),Color.rgb(225,234,228)));
                } else {
                    card.removeAllViews();
                }
                ArrayList<JSONObject> group = getItem(position);
                JSONObject first = group.get(0);
                String asmt = assessmentNumber(first);
                card.addView(label(ownerName(first) + " · ఇంటి నంబరు " + houseNumber(first)
                        + (asmt.isEmpty() ? "" : " · ASMT: " + asmt),15,Color.rgb(35,80,56),true));
                double groupTotal = 0;
                for (JSONObject record : group) groupTotal += duplicateReportAmount(record, paidReport);
                card.addView(label(group.size() + " నమోదులు · " + amountLabel
                        + formatMoney(groupTotal),14,Color.rgb(25,75,52),true));
                for (JSONObject record : group) {
                    TextView entry = label(reportExcelLocation(book,record) + " · "
                            + formatMoney(duplicateReportAmount(record,paidReport)),13,Color.rgb(45,60,51),false);
                    entry.setPadding(0,dp(6),0,0);
                    card.addView(entry);
                }
                return card;
            }
        });
        dialog.setView(duplicateReportContent(list, demandType, paidReport, groups)).show();
    }

    private TextView createDemandTypePill(String demandBadge) {
        TextView badge = new TextView(this);
        badge.setText(demandBadge);
        badge.setTextSize(11);
        badge.setTypeface(null, Typeface.BOLD);
        badge.setPadding(dp(8), dp(3), dp(8), dp(3));
        GradientDrawable background = new GradientDrawable();
        background.setCornerRadius(dp(8));
        if (DemandPaymentLogic.FILTER_ONLINE.equalsIgnoreCase(demandBadge)) {
            background.setColor(0xff0566ca);
            badge.setTextColor(Color.WHITE);
        } else if (DemandPaymentLogic.FILTER_OFFLINE.equalsIgnoreCase(demandBadge)) {
            background.setColor(0xffffc329);
            badge.setTextColor(0xff2b2000);
        } else {
            background.setColor(0xff18694c);
            badge.setTextColor(Color.WHITE);
        }
        badge.setBackground(background);
        return badge;
    }

    private void showDemandReportScreen(boolean paidReport, DemandPaymentLogic.ReportSlice initialSlice,
            Book fullSnapshot, String syncNotice) {
        CrashReports.operation((paidReport ? "Paid" : "Unpaid") + " report render (" + initialSlice.filter + ")");
        final String[] activeFilter = { initialSlice.filter };
        final DemandPaymentLogic.ReportSlice[] currentSlice = { initialSlice };
        final ArrayList<DemandPaymentLogic.ReportItem> visibleItems = new ArrayList<>(initialSlice.items);
        final int[] filterGeneration = { 0 };

        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setBackgroundColor(uiFill(Color.rgb(248,249,250)));
        applySafeWindowInsets(page,0,4,8);

        LinearLayout toolbar = new LinearLayout(this);
        toolbar.setGravity(Gravity.CENTER_VERTICAL);
        toolbar.setPadding(dp(14), dp(BACK_TOOLBAR_TOP_PADDING_DP), dp(14), dp(8));
        TextView back = label("‹",34,Color.rgb(35,45,42),true);
        back.setGravity(Gravity.CENTER);
        back.setBackground(shape(Color.WHITE,dp(12),Color.rgb(230,233,232)));
        toolbar.addView(back,new LinearLayout.LayoutParams(dp(46),dp(46)));
        TextView title = label(paidReport ? "Paid List Report" : "Unpaid List Report",19,Color.rgb(25,75,52),true);
        LinearLayout.LayoutParams titleParams = new LinearLayout.LayoutParams(0,-2,1);
        titleParams.leftMargin=dp(12);
        toolbar.addView(title,titleParams);
        page.addView(toolbar);
        back.setOnClickListener(v -> showMenu(MenuSection.REPORTS));

        // Instant local filter bar: All (Total) | Online | Offline — filters phone snapshot without server calls.
        LinearLayout filterBar = new LinearLayout(this);
        filterBar.setOrientation(LinearLayout.HORIZONTAL);
        filterBar.setPadding(dp(14), dp(2), dp(14), dp(6));
        String[] filterValues = {
                DemandPaymentLogic.FILTER_ALL,
                DemandPaymentLogic.FILTER_ONLINE,
                DemandPaymentLogic.FILTER_OFFLINE
        };
        String[] filterLabels = { "All (Total)", "Online", "Offline" };
        TextView[] filterButtons = new TextView[filterValues.length];
        for (int i = 0; i < filterValues.length; i++) {
            TextView button = label(filterLabels[i], 14, Color.rgb(35, 80, 56), true);
            button.setGravity(Gravity.CENTER);
            button.setPadding(dp(8), dp(9), dp(8), dp(9));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1);
            if (i > 0) lp.leftMargin = dp(8);
            filterBar.addView(button, lp);
            filterButtons[i] = button;
        }
        page.addView(filterBar);

        // Compact action row: Sync Firebase + Duplicate Entries (preserves list height on small phones)
        LinearLayout toolsRow = new LinearLayout(this);
        toolsRow.setOrientation(LinearLayout.HORIZONTAL);
        toolsRow.setPadding(dp(14), dp(2), dp(14), dp(4));
        String configuredGpServer = GpServerClient.normalizeBaseUrl(prefs.getString(GpServerClient.PREF_URL, ""));
        boolean usingGpServer = !configuredGpServer.isEmpty() && GpServerClient.isValidBaseUrl(configuredGpServer);
        TextView syncBtn = label(usingGpServer ? "⟳ Refresh GP Server" : "⟳ Sync Firebase", 13, Color.rgb(25, 75, 52), true);
        syncBtn.setGravity(Gravity.CENTER);
        syncBtn.setPadding(dp(8), dp(8), dp(8), dp(8));
        syncBtn.setBackground(shape(Color.WHITE, dp(10), Color.rgb(208, 221, 213)));
        syncBtn.setOnClickListener(v -> loadFirestoreDemandReport(paidReport, activeFilter[0], true));
        LinearLayout.LayoutParams syncLp = new LinearLayout.LayoutParams(0, -2, 1);
        syncLp.rightMargin = dp(6);
        toolsRow.addView(syncBtn, syncLp);

        TextView duplicateButton = label("డబుల్ ఎంట్రీలు", 13, Color.rgb(25, 75, 52), true);
        duplicateButton.setGravity(Gravity.CENTER);
        duplicateButton.setPadding(dp(8), dp(8), dp(8), dp(8));
        duplicateButton.setBackground(shape(Color.WHITE, dp(10), Color.rgb(208, 221, 213)));
        duplicateButton.setOnClickListener(v -> {
            DemandPaymentLogic.ReportSlice slice = currentSlice[0];
            if (slice != null) showDuplicateReport(fullSnapshot, slice.duplicates, paidReport, activeFilter[0]);
        });
        LinearLayout.LayoutParams dupLp = new LinearLayout.LayoutParams(0, -2, 1);
        dupLp.leftMargin = dp(6);
        toolsRow.addView(duplicateButton, dupLp);
        page.addView(toolsRow);

        if (!syncNotice.isEmpty()) {
            TextView noticeView = label(syncNotice, 12, 0xff2f523e, false);
            noticeView.setPadding(dp(16), dp(2), dp(16), dp(2));
            page.addView(noticeView);
        }

        page.addView(exportButtons(() -> makeDemandSliceExport(
                activeFilter[0] + (paidReport ? " Paid List" : " Unpaid List"), currentSlice[0], paidReport)));

        LinearLayout summaryBox = new LinearLayout(this);
        summaryBox.setOrientation(LinearLayout.VERTICAL);
        summaryBox.setPadding(dp(16),dp(4),dp(16),dp(6));
        TextView totalView = label("",17,paidReport?Color.rgb(24,105,76):Color.rgb(160,45,45),true);
        totalView.setPadding(dp(2),dp(2),dp(2),dp(2));
        summaryBox.addView(totalView);
        TextView summaryView = label("", 13, Color.rgb(35, 80, 56), true);
        summaryView.setPadding(dp(2), dp(2), dp(2), dp(2));
        summaryBox.addView(summaryView);
        page.addView(summaryBox);

        TextView emptyView = label("No records found", 14, Color.GRAY, false);
        emptyView.setGravity(Gravity.CENTER);
        emptyView.setPadding(dp(8), dp(24), dp(8), dp(24));
        emptyView.setVisibility(View.GONE);
        page.addView(emptyView, new LinearLayout.LayoutParams(-1, 0, 1));

        ListView list = new ListView(this);
        list.setDivider(null);
        list.setDividerHeight(dp(8));
        list.setPadding(dp(14),dp(4),dp(14),dp(10));
        list.setClipToPadding(false);
        list.setBackgroundColor(Color.TRANSPARENT);
        final Runnable[] reloadActiveFilterHolder = new Runnable[1];
        BaseAdapter adapter = new BaseAdapter() {
            @Override public int getCount() { return visibleItems.size(); }
            @Override public Object getItem(int position) { return visibleItems.get(position); }
            @Override public long getItemId(int position) { return position; }
            @Override public View getView(int position, View convertView, android.view.ViewGroup parent) {
                LinearLayout card;
                if (convertView instanceof LinearLayout) {
                    card=(LinearLayout)convertView;
                    card.removeAllViews();
                } else {
                    card=new LinearLayout(MainActivity.this);
                    card.setOrientation(LinearLayout.VERTICAL);
                    card.setPadding(dp(14),dp(12),dp(14),dp(12));
                    card.setBackground(shape(Color.WHITE,dp(12),Color.rgb(225,234,228)));
                }
                card.setClickable(true);
                card.setFocusable(true);
                DemandPaymentLogic.ReportItem item = visibleItems.get(position);
                JSONObject record = item.record;
                String serial = item.serialNo.isEmpty() ? String.valueOf(position + 1) : item.serialNo;
                String house = item.houseNo;
                String assessment = item.assessmentNo;
                String owner = item.ownerName;

                LinearLayout topRow = new LinearLayout(MainActivity.this);
                topRow.setOrientation(LinearLayout.HORIZONTAL);
                topRow.setGravity(Gravity.CENTER_VERTICAL);
                TextView srLabel = label((position + 1) + ".  SR No: " + serial, 14, Color.rgb(35, 80, 56), true);
                topRow.addView(srLabel, new LinearLayout.LayoutParams(0, -2, 1));
                topRow.addView(createDemandTypePill(item.demandBadge));
                card.addView(topRow);

                card.addView(label("ఇంటి నంబరు: " + (house.isEmpty() ? "—" : house), 14, Color.rgb(35, 45, 40), true));
                card.addView(label("అసెస్‌మెంట్ నంబర్: " + (assessment.isEmpty() ? "—" : assessment), 14, Color.rgb(35, 45, 40), false));
                card.addView(label("పేరు: " + (owner.isEmpty() ? "—" : owner), 14, Color.rgb(35, 45, 40), false));
                card.addView(label("అరియర్స్: " + formatMoney(item.arrears) + "  +  ప్రస్తుత డిమాండ్: " + formatMoney(item.currentDemand),
                        13, Color.rgb(70, 85, 76), false));
                if (item.hasOnlineAmount || item.hasOfflineAmount) {
                    LinearLayout amtRow = new LinearLayout(MainActivity.this);
                    amtRow.setOrientation(LinearLayout.HORIZONTAL);
                    amtRow.setPadding(0, dp(3), 0, dp(2));
                    if (item.hasOnlineAmount) {
                        TextView onPill = label("Online: " + formatMoney(item.onlineAmount),
                                12, Color.rgb(30, 58, 138), true);
                        onPill.setBackground(shape(Color.rgb(219, 234, 254), dp(8), Color.rgb(147, 197, 253)));
                        onPill.setPadding(dp(8), dp(3), dp(8), dp(3));
                        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
                        lp.rightMargin = dp(6);
                        amtRow.addView(onPill, lp);
                    }
                    if (item.hasOfflineAmount) {
                        TextView offPill = label("Offline: " + formatMoney(item.offlineAmount),
                                12, Color.rgb(146, 64, 14), true);
                        offPill.setBackground(shape(Color.rgb(254, 243, 199), dp(8), Color.rgb(252, 211, 77)));
                        offPill.setPadding(dp(8), dp(3), dp(8), dp(3));
                        amtRow.addView(offPill);
                    }
                    card.addView(amtRow);
                }
                double cardTotal = (item.hasOnlineAmount || item.hasOfflineAmount)
                        ? ((item.hasOnlineAmount ? item.onlineAmount : 0) + (item.hasOfflineAmount ? item.offlineAmount : 0))
                        : item.totalAmount;
                if (paidReport) {
                    card.addView(label("చెల్లించిన అమౌంట్ (Total Paid): " + formatMoney(cardTotal),
                            13, Color.rgb(24, 105, 76), true));
                } else {
                    card.addView(label("అన్‌పెయిడ్ అమౌంట్ (Total Unpaid): " + formatMoney(cardTotal),
                            13, Color.rgb(160, 45, 45), true));
                }
                LinearLayout footerRow = new LinearLayout(MainActivity.this);
                footerRow.setOrientation(LinearLayout.HORIZONTAL);
                footerRow.setGravity(Gravity.CENTER_VERTICAL);
                footerRow.setPadding(0, dp(3), 0, 0);
                footerRow.addView(label(reportExcelLocation(fullSnapshot, record), 11, Color.GRAY, false),
                        new LinearLayout.LayoutParams(0, -2, 1));
                footerRow.addView(label("వివరాలు ›", 12, Color.rgb(24, 105, 76), true));
                card.addView(footerRow);

                card.setOnClickListener(v -> {
                    Runnable returnToReport = () -> {
                        showFullScreenPage(page, null);
                        reportBack = () -> showMenu(MenuSection.REPORTS);
                    };
                    showRecordDetails(fullSnapshot, record, position + 1, null, returnToReport,
                            (sharedCh, sourceOnlyCh, selectedOnlineKeys) -> {
                                String docId = record.optString("_firestoreId", "");
                                String srcType = demandType(fullSnapshot, record);
                                DemandPaymentLogic.applyPaymentSyncToSnapshot(
                                        fullSnapshot.rows, record, srcType, sharedCh, docId, sourceOnlyCh, selectedOnlineKeys);
                                returnToReport.run();
                                if (reloadActiveFilterHolder[0] != null) reloadActiveFilterHolder[0].run();
                            });
                });
                return card;
            }
        };
        list.setAdapter(adapter);
        page.addView(list, new LinearLayout.LayoutParams(-1, 0, 1));

        java.util.function.Consumer<DemandPaymentLogic.ReportSlice> renderSlice = slice -> {
            for (int i = 0; i < filterValues.length; i++) {
                boolean selected = filterValues[i].equals(activeFilter[0]);
                filterButtons[i].setBackground(shape(
                        selected ? Color.rgb(24, 105, 76) : Color.WHITE,
                        dp(10),
                        selected ? Color.rgb(24, 105, 76) : Color.rgb(208, 221, 213)));
                filterButtons[i].setTextColor(selected ? Color.WHITE : uiText(Color.rgb(35, 80, 56)));
            }
            currentSlice[0] = slice;
            visibleItems.clear();
            visibleItems.addAll(slice.items);
            adapter.notifyDataSetChanged();

            String modePrefix = DemandPaymentLogic.FILTER_ALL.equals(slice.filter) ? "Total (All)" : slice.filter;
            String amountHeading;
            if (DemandPaymentLogic.FILTER_ALL.equals(slice.filter)) {
                amountHeading = "Online (" + slice.onlineRecordCount + "): " + formatMoney(slice.onlineTotalAmount)
                        + "  ·  Offline (" + slice.offlineRecordCount + "): " + formatMoney(slice.offlineTotalAmount)
                        + "\nTotal (" + slice.combinedRecordCount + "): " + formatMoney(slice.combinedTotalAmount);
            } else {
                amountHeading = paidReport
                        ? modePrefix + " Paid Amount (Arrears + Current): " + formatMoney(slice.totalAmount)
                        : modePrefix + " Unpaid Amount (Arrears + Current): " + formatMoney(slice.totalAmount);
            }
            totalView.setText(amountHeading);
            String houseStandardNote = DemandPaymentLogic.FILTER_ALL.equals(slice.filter)
                    ? " · Online: ASMT · Offline: House No." : "";
            summaryView.setText(modePrefix + (paidReport ? " Paid List" : " Unpaid List")
                    + " · " + slice.items.size() + " రికార్డులు" + houseStandardNote);
            duplicateButton.setText("డబుల్ ఎంట్రీలు (" + slice.duplicates.size() + ")");

            boolean isEmpty = visibleItems.isEmpty();
            emptyView.setVisibility(isEmpty ? View.VISIBLE : View.GONE);
            list.setVisibility(isEmpty ? View.GONE : View.VISIBLE);
        };

        Runnable reloadActiveFilter = () -> {
            final String chosen = activeFilter[0];
            int gen = ++filterGeneration[0];
            for (int j = 0; j < filterValues.length; j++) {
                boolean selected = filterValues[j].equals(chosen);
                filterButtons[j].setBackground(shape(
                        selected ? Color.rgb(24, 105, 76) : Color.WHITE,
                        dp(10),
                        selected ? Color.rgb(24, 105, 76) : Color.rgb(208, 221, 213)));
                filterButtons[j].setTextColor(selected ? Color.WHITE : uiText(Color.rgb(35, 80, 56)));
            }
            summaryView.setText("అప్‌డేట్ అవుతోంది...");
            FIREBASE_REPORT_WORKER.execute(() -> {
                try {
                    DemandPaymentLogic.ReportSlice nextSlice = DemandPaymentLogic.filterDemandReport(
                            fullSnapshot.rows, paidReport, chosen);
                    runOnUiThread(() -> {
                        if (gen != filterGeneration[0] || currentScreenView != page || isDestroyed() || isFinishing()) return;
                        renderSlice.accept(nextSlice);
                    });
                } catch (Throwable failure) {
                    android.util.Log.e("DemandReport", "Filter failed", failure);
                    runOnUiThread(() -> {
                        if (currentScreenView != page || isDestroyed() || isFinishing()) return;
                        Toast.makeText(this, "ఫిల్టర్ చేయడంలో సమస్య వచ్చింది", Toast.LENGTH_SHORT).show();
                    });
                }
            });
        };
        reloadActiveFilterHolder[0] = reloadActiveFilter;

        renderSlice.accept(initialSlice);

        for (int i = 0; i < filterValues.length; i++) {
            final String chosen = filterValues[i];
            filterButtons[i].setOnClickListener(v -> {
                if (chosen.equals(activeFilter[0])) return;
                activeFilter[0] = chosen;
                reloadActiveFilter.run();
            });
        }

        TextView close = label("Close",16,Color.WHITE,true);
        close.setGravity(Gravity.CENTER); close.setBackground(shape(Color.rgb(24,105,76),dp(14),0));
        LinearLayout.LayoutParams closeParams = new LinearLayout.LayoutParams(-1,dp(48));
        closeParams.setMargins(dp(16),dp(4),dp(16),dp(10));
        page.addView(close,closeParams);
        close.setOnClickListener(v -> returnToMainScreen());
        showFullScreenPage(page,null);
    }

    private void showEmptySearchMessage(String message) {
        TextView empty=label(message,15,Color.GRAY,false);
        empty.setGravity(Gravity.CENTER); empty.setPadding(dp(10),dp(45),dp(10),dp(45)); results.addView(empty);
    }

    private void renderSearchResults(ArrayList<SearchHit> found) {
        if(found.isEmpty()){
            showEmptySearchMessage("No matching records found"); return;
        }
        LinkedHashMap<String, ArrayList<SearchHit>> grouped = new LinkedHashMap<>();
        for (int i = 0; i < found.size(); i++) {
            SearchHit hit = found.get(i);
            String house = normalizeHouseNumber(houseNumber(hit.record));
            String key = house.isEmpty() ? "missing:" + i : "house:" + house;
            grouped.computeIfAbsent(key, ignored -> new ArrayList<>()).add(hit);
        }
        int number = 0;
        for (ArrayList<SearchHit> group : grouped.values()) {
            LinearLayout section = results;
            if (group.size() > 1) {
                section = new LinearLayout(this);
                section.setOrientation(LinearLayout.VERTICAL);
                section.setPadding(dp(12), dp(12), dp(12), dp(4));
                section.setBackground(menuBoxBackground());
                LinearLayout.LayoutParams sectionParams = new LinearLayout.LayoutParams(-1, -2);
                sectionParams.bottomMargin = dp(12);
                results.addView(section, sectionParams);
                section.addView(label("House No. " + houseNumber(group.get(0).record)
                        + "  ·  " + group.size() + " Records", 19, 0xff194b34, true));
                LinkedHashSet<String> owners = new LinkedHashSet<>();
                for (SearchHit hit : group) owners.add(ownerKey(hit.record));
                String message = owners.contains("") ? "Same house number · Owner name unavailable"
                        : owners.size() == 1 ? "✓ House number and owner name match"
                        : "Same house number · Different owner names";
                TextView note = label(message, 14, 0xff194b34, true);
                note.setPadding(0, dp(6), 0, dp(9));
                section.addView(note);
            }
            for (SearchHit hit : group) renderSearchCard(section, hit, ++number);
        }
    }

    private String houseNumber(JSONObject record) {
        return DemandPaymentLogic.houseNumber(record);
    }

    private String assessmentNumber(JSONObject record) {
        return DemandPaymentLogic.assessmentNumber(record);
    }

    private String ownerName(JSONObject record) {
        return DemandPaymentLogic.ownerName(record);
    }

    private String ownerKey(JSONObject record) {
        return ownerName(record).trim().toLowerCase(Locale.ROOT).replaceAll("\\s+", " ");
    }

    private void renderSearchCard(LinearLayout section, SearchHit hit, int recordNumber) {
            final JSONObject r = hit.record;
            final Book book = hit.book;
            LinearLayout card=new LinearLayout(this);
            card.setOrientation(LinearLayout.VERTICAL); card.setPadding(dp(15),dp(13),dp(15),dp(13));
            card.setClickable(true); card.setFocusable(true);
            LinearLayout.LayoutParams cp=new LinearLayout.LayoutParams(-1,-2); cp.bottomMargin=dp(9); card.setLayoutParams(cp);
            LinearLayout cardHeading=new LinearLayout(this); cardHeading.setOrientation(LinearLayout.HORIZONTAL);
            cardHeading.setGravity(Gravity.CENTER_VERTICAL);
            TextView recordTitle=label("Record "+recordNumber,16,Color.rgb(20,95,67),true);
            cardHeading.addView(recordTitle,new LinearLayout.LayoutParams(0,-2,1));
            String demand = demandType(book, r);
            if ("Online".equalsIgnoreCase(demand) || "Offline".equalsIgnoreCase(demand)) {
                boolean online = "Online".equalsIgnoreCase(demand);
                TextView badge = new TextView(this);
                badge.setTag("demand_type_badge");
                badge.setText(online ? "Online Demand" : "Offline Demand");
                badge.setTextColor(online ? Color.WHITE : 0xff2b2000);
                badge.setPadding(dp(8), dp(4), dp(8), dp(4));
                GradientDrawable background = new GradientDrawable();
                background.setColor(online ? 0xff0566ca : 0xffffc329);
                background.setCornerRadius(dp(8));
                badge.setBackground(background);
                cardHeading.addView(badge);
            }
            ImageView tileEditIcon=createEditIcon();
            cardHeading.addView(tileEditIcon,new LinearLayout.LayoutParams(dp(38),dp(38)));
            card.addView(cardHeading);

            // Display all column header names and their values for each matching record
            LinearLayout fieldsContainer = new LinearLayout(this);
            fieldsContainer.setOrientation(LinearLayout.VERTICAL);
            fieldsContainer.setPadding(0, dp(6), 0, dp(6));

            for (String header : headersForRecord(book,r)) {
                String val = r.optString(header, "").trim();
                LinearLayout rowLine = new LinearLayout(this);
                rowLine.setOrientation(LinearLayout.HORIZONTAL);
                rowLine.setPadding(0, dp(2), 0, dp(2));

                String visibleHeader=displaySourceHeader(header);
                TextView headerLabel = label(visibleHeader.isEmpty()?"":visibleHeader+":  ", 14, Color.rgb(70, 80, 75), true);
                TextView valueLabel = label(val, 14, Color.rgb(30, 35, 32), false);

                rowLine.addView(headerLabel);
                rowLine.addView(valueLabel);
                fieldsContainer.addView(rowLine);
            }
            card.addView(fieldsContainer);

            TextView source=label(recordSourceText(book, r),11,Color.GRAY,false);
            source.setPadding(0,dp(4),0,0);card.addView(source);
            applyPaidTileColor(card,r);
            tileEditIcon.setOnClickListener(v->showNameEditDialog(book,r,recordNumber));
            card.setOnClickListener(v->showRecordDetails(book,r,recordNumber,card));
            section.addView(card);
    }

    private List<String> headersForRecord(Book book,JSONObject record){
        ArrayList<String> result=new ArrayList<>();
        JSONArray ordered=record.optJSONArray("_headers");
        if(ordered!=null){
            for(int i=0;i<ordered.length();i++){
                String header=ordered.optString(i,"");
                if(!header.isEmpty() && !result.contains(header)) result.add(header);
            }
        }
        if(book!=null && book.headers!=null){
            for(String header:book.headers) if(record.has(header) && !result.contains(header)) result.add(header);
        }
        if(result.isEmpty()){
            java.util.Iterator<String> keys=record.keys();
            while(keys.hasNext()){
                String key=keys.next();
                if(!key.startsWith("_") && !result.contains(key)) result.add(key);
            }
        }
        return result;
    }

    private String displaySourceHeader(String header){
        if(header==null || header.startsWith(BLANK_HEADER_PREFIX)) return "";
        return header;
    }

    private EditText addEditNameField(LinearLayout parent,String title,String value){
        TextView heading=label(title,14,Color.rgb(55,70,61),true);
        heading.setPadding(0,dp(9),0,dp(2)); parent.addView(heading);
        EditText input=new EditText(this); input.setSingleLine(true); input.setTextSize(16);
        input.setTextColor(uiText(Color.rgb(34,48,41))); input.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        input.setPadding(dp(14),dp(10),dp(14),dp(10)); input.setBackground(shape(Color.WHITE,dp(14),Color.rgb(218,229,221)));
        input.setText(value); parent.addView(input,new LinearLayout.LayoutParams(-1,dp(52)));
        return input;
    }

    private void showNameEditDialog(Book book,JSONObject record,int recordNumber){
        showNameEditDialog(book, record, recordNumber, null);
    }

    private void showNameEditDialog(Book book,JSONObject record,int recordNumber,Runnable onSavedOverride){
        LinearLayout content=new LinearLayout(this); content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(20),dp(12),dp(20),dp(8));
        EditText ownerInput=addEditNameField(content,"Owner Name",record.optString("Owner Name",""));
        EditText fatherInput=addEditNameField(content,"Father/Husband name",record.optString("Father/Husband name",""));
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle("Edit record names").setView(content)
                .setNegativeButton("Cancel",null).setPositiveButton("Submit",null).create();
        dialog.setOnShowListener(d->dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            String ownerValue=ownerInput.getText().toString().trim();
            String fatherValue=fatherInput.getText().toString().trim();
            String oldOwner=record.optString("Owner Name","").trim();
            String oldFather=record.optString("Father/Husband name","").trim();
            String ownerUpdate=ownerValue.equals(oldOwner)?null:ownerValue;
            String fatherUpdate=fatherValue.equals(oldFather)?null:fatherValue;
            if(ownerUpdate==null && fatherUpdate==null){
                Toast.makeText(this,"పేర్లలో మార్పు లేదు",Toast.LENGTH_SHORT).show();
                return;
            }
            if (book.firestore) {
                LinkedHashMap<String, String> changes = new LinkedHashMap<>();
                if (ownerUpdate != null) changes.put("Owner Name", ownerUpdate);
                if (fatherUpdate != null) changes.put("Father/Husband name", fatherUpdate);
                saveFirestoreChanges(book, record, changes, "పేర్లు Firestore‌లో సేవ్ అయ్యాయి", () -> {
                    dialog.dismiss();
                    if (onSavedOverride != null) onSavedOverride.run();
                    else runSearch();
                });
                return;
            }
            try{
                writeRecordUpdates(book,record,null,null,null,null,null,false,ownerUpdate,fatherUpdate);
                String saveMessage="యాప్‌లోని Excel కాపీలో పేర్లు సేవ్ అయ్యాయి";
                if(book.sourceUri!=null && !book.sourceUri.isEmpty()){
                    try{ writeBackToOriginal(book); saveMessage="పేర్లు Excel‌లో సేవ్ అయ్యాయి"; }
                    catch(Exception sourceError){ saveMessage="యాప్‌లో పేర్లు నవీకరించబడ్డాయి; అసలు Excel ఫైల్‌ను నవీకరించలేకపోయాం"; }
                }
                int bookIndex=books.indexOf(book);
                if(bookIndex>=0){
                    Book refreshed=parseWorkbook(new File(getFilesDir(),book.file),book.name);
                    refreshed.sourceUri=book.sourceUri; books.set(bookIndex,refreshed); saveBookList();
                }
                dialog.dismiss(); Toast.makeText(this,saveMessage,Toast.LENGTH_LONG).show();
                if (onSavedOverride != null) onSavedOverride.run();
                else runSearch();
            }catch(Exception e){ Toast.makeText(this,"పేర్లను Excel‌లో సేవ్ చేయలేకపోయాం: "+e.getMessage(),Toast.LENGTH_LONG).show(); }
        }));
        dialog.show();
    }

    private boolean isPaidNo(JSONObject record){
        String value=record.optString("Paid","").trim();
        return "No".equalsIgnoreCase(value) || "N".equalsIgnoreCase(value)
                || "Unpaid".equalsIgnoreCase(value) || "false".equalsIgnoreCase(value) || "0".equals(value);
    }
    private boolean isPaidYes(JSONObject record){
        String value=record.optString("Paid","").trim();
        return "Paid".equalsIgnoreCase(value) || "Yes".equalsIgnoreCase(value)
                || "S".equalsIgnoreCase(value) || "Y".equalsIgnoreCase(value)
                || "true".equalsIgnoreCase(value) || "1".equals(value);
    }
    private void setTileTextColor(View view,int color){
        if (view instanceof TextView) {
            if (!"demand_type_badge".equals(view.getTag())) ((TextView) view).setTextColor(uiText(color));
            return;
        }
        if(view instanceof android.view.ViewGroup){
            android.view.ViewGroup group=(android.view.ViewGroup)view;
            for(int i=0;i<group.getChildCount();i++) setTileTextColor(group.getChildAt(i),color);
        }
    }
    private void setPaidTileAppearance(View tile,boolean paid){
        if(tile==null) return;
        if(paid){
            tile.setBackground(shape(Color.rgb(20,105,72),dp(14),Color.rgb(12,78,52)));
            setTileTextColor(tile,Color.WHITE);
        }else{
            tile.setBackground(shape(Color.rgb(255,232,232),dp(14),Color.rgb(210,55,55)));
            setTileTextColor(tile,Color.rgb(55,45,45));
        }
    }
    private void applyPaidTileColor(View tile,JSONObject record){
        if(tile==null) return;
        if(isPaidNo(record)){
            tile.setBackground(shape(Color.rgb(255,232,232),dp(14),Color.rgb(210,55,55)));
            setTileTextColor(tile,Color.rgb(75,42,42));
        }
        else if(isPaidYes(record)){
            tile.setBackground(shape(Color.rgb(20,105,72),dp(14),Color.rgb(12,78,52)));
            setTileTextColor(tile,Color.WHITE);
        }
        else tile.setBackground(shape(Color.WHITE,dp(14),Color.rgb(232,235,233)));
    }

    private void saveFirestoreChanges(Book book, JSONObject record, Map<String, String> changes, String successMessage, Runnable onSaved) {
        if (cloudDb == null || firebaseAuth == null || firebaseAuth.getCurrentUser() == null) {
            Toast.makeText(this, "Firestore‌కు sign in చేయండి", Toast.LENGTH_LONG).show(); return;
        }
        String documentId = record.optString("_firestoreId", "");
        if (documentId.isEmpty() || book.collectionPath == null) {
            Toast.makeText(this, "Firestore రికార్డు ID దొరకలేదు", Toast.LENGTH_LONG).show(); return;
        }
        HashMap<String, Object> fields = new HashMap<>();
        for (String header : headersForRecord(book, record)) fields.put(header, record.optString(header, ""));
        for (Map.Entry<String, String> change : changes.entrySet()) {
            fields.put(change.getKey(), change.getValue());
            if (!book.headers.contains(change.getKey())) book.headers.add(change.getKey());
        }
        DocumentReference recordRef = cloudDb.collection(book.collectionPath).document(documentId);
        WriteBatch batch = cloudDb.batch();
        HashMap<String, Object> update = new HashMap<>();
        update.put("fields", fields);
        update.put("searchSubstrings", buildFirestoreSearchSubstrings(fields));
        update.put("houseNumberNormalized", normalizeHouseNumber(DemandPaymentLogic.houseNumber(fields)));
        update.put("ownerNameNormalized", normalizeIdentityPart(DemandPaymentLogic.ownerName(fields)));
        update.put("updatedAt", FieldValue.serverTimestamp());
        update.put("updatedBy", firebaseAuth.getCurrentUser().getEmail());
        batch.update(recordRef, update);
        JSONObject changedValues = new JSONObject();
        for (Map.Entry<String, String> change : changes.entrySet()) {
            try { changedValues.put(change.getKey(), change.getValue()); } catch (Exception ignored) {}
        }
        HashMap<String, Object> history = new HashMap<>();
        history.put("updatedBy", firebaseAuth.getCurrentUser().getEmail());
        history.put("changedValues", changedValues.toString());
        history.put("timestamp", FieldValue.serverTimestamp());
        batch.set(recordRef.collection("history").document(), history);
        batch.commit().addOnSuccessListener(ignored -> {
            recordFirestoreUsage(0L, 2L, 0L, "payment_sync");
            for (Map.Entry<String, String> change : changes.entrySet()) {
                try { record.put(change.getKey(), change.getValue()); } catch (Exception ignoredPut) {}
            }
            LinkedHashMap<String, String> sharedOnly = new LinkedHashMap<>();
            if (changes.containsKey("Paid")) sharedOnly.put("Paid", changes.get("Paid"));
            if (changes.containsKey("Mobile Number")) sharedOnly.put("Mobile Number", changes.get("Mobile Number"));
            syncPaymentToGpServerAsync(documentId, houseNumber(record), changes, sharedOnly);
            Toast.makeText(this, successMessage, Toast.LENGTH_LONG).show();
            if (onSaved != null) onSaved.run();
        }).addOnFailureListener(error -> Toast.makeText(this,
                "Firestore‌లో సేవ్ కాలేదు: " + error.getLocalizedMessage(), Toast.LENGTH_LONG).show());
    }

    private boolean sameHouseholdRecord(JSONObject left,JSONObject right){
        return DemandPaymentLogic.sameHouseNumber(left, right);
    }

    private JSONObject firestoreFieldsAsJson(DocumentSnapshot document){
        JSONObject row=new JSONObject();
        Object raw=document.get("fields");
        if(raw instanceof Map){
            for(Map.Entry<?,?> entry:((Map<?,?>)raw).entrySet()){
                try{row.put(String.valueOf(entry.getKey()),entry.getValue()==null?"":String.valueOf(entry.getValue()));}
                catch(Exception ignored){}
            }
        }
        try{
            row.put("_firestoreId",document.getId());
            row.put("_demandType",firestoreDocumentDemandType(document));
        }catch(Exception ignored){}
        return row;
    }

    private interface RecordSavedCallback {
        void onSaved(Map<String, String> sharedChanges, Map<String, String> sourceOnlyChanges,
                     Set<String> selectedOnlineAssessmentKeys);
    }

    private ArrayList<JSONObject> collectLocalSameHouseRows(JSONObject sourceRecord) {
        ArrayList<JSONObject> rows = new ArrayList<>();
        for (Book book : new ArrayList<>(books)) {
            for (int i = 0; i < book.rows.length(); i++) {
                JSONObject candidate = book.rows.optJSONObject(i);
                if (candidate == null || !sameHouseholdRecord(sourceRecord, candidate)) continue;
                try {
                    JSONObject copy = new JSONObject(candidate.toString());
                    copy.put("_demandType", demandType(book, candidate));
                    rows.add(copy);
                } catch (Exception ignored) {
                    rows.add(candidate);
                }
            }
        }
        return rows;
    }

    private void showOnlineAssessmentPickerDialog(String house,
                                                  String paidValue,
                                                  ArrayList<DemandPaymentLogic.OnlineAssessmentChoice> choices,
                                                  TextView submitButton,
                                                  java.util.function.Consumer<Set<String>> onConfirm) {
        boolean markingPaid = "Paid".equalsIgnoreCase(paidValue);
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(18), dp(10), dp(18), dp(6));

        TextView intro = label("ఈ ఇంటి నంబరు (" + house + ") పై " + choices.size()
                + " వేర్వేరు Online అసెస్‌మెంట్ నంబర్లు ఉన్నాయి.\nఏ అసెస్‌మెంట్‌ను "
                + (markingPaid ? "Paid" : "Unpaid") + " చేయాలో ఎంచుకోండి:",
                14, Color.rgb(35, 55, 45), false);
        intro.setPadding(0, 0, 0, dp(10));
        content.addView(intro);

        ArrayList<CheckBox> boxes = new ArrayList<>(choices.size());
        for (DemandPaymentLogic.OnlineAssessmentChoice choice : choices) {
            CheckBox cb = new CheckBox(this);
            String owner = choice.ownerName.isEmpty() ? "—" : choice.ownerName;
            String currentStatus = choice.alreadyPaid ? "Paid" : "Unpaid";
            cb.setText("ఇంటి నంబరు: " + (choice.houseNo.isEmpty() ? house : choice.houseNo)
                    + " · అసెస్‌మెంట్: " + choice.assessmentNo
                    + "\nపేరు: " + owner + " · మొత్తం: " + formatMoney(choice.totalAmount)
                    + " (" + currentStatus + ")");
            cb.setTextSize(14);
            cb.setTextColor(uiText(Color.rgb(25, 45, 36)));
            cb.setPadding(dp(8), dp(10), dp(8), dp(10));
            cb.setBackground(shape(Color.WHITE, dp(10), Color.rgb(212, 226, 217)));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
            lp.bottomMargin = dp(8);
            content.addView(cb, lp);
            boxes.add(cb);
        }

        ScrollView scroll = new ScrollView(this);
        scroll.addView(content);
        final boolean[] confirmed = { false };
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("Online అసెస్‌మెంట్ ఎంచుకోండి")
                .setView(scroll)
                .setNegativeButton("Cancel", null)
                .setPositiveButton("సరే, అప్‌డేట్ చేయండి", (d, which) -> {
                    confirmed[0] = true;
                    LinkedHashSet<String> selected = new LinkedHashSet<>();
                    for (int i = 0; i < boxes.size(); i++) {
                        if (boxes.get(i).isChecked()) {
                            selected.add(choices.get(i).assessmentKey);
                        }
                    }
                    onConfirm.accept(selected);
                })
                .create();
        dialog.setOnDismissListener(d -> {
            if (!confirmed[0]) submitButton.setEnabled(true);
        });
        dialog.show();
    }

    private void synchronizePaymentAcrossSources(Book sourceBook,JSONObject sourceRecord,
                                                 Map<String,String> sharedChanges,
                                                 Map<String,String> sourceOnlyChanges,
                                                 TextView submitButton){
        synchronizePaymentAcrossSources(sourceBook, sourceRecord, sharedChanges, sourceOnlyChanges, submitButton, null);
    }

    private void synchronizePaymentAcrossSources(Book sourceBook,JSONObject sourceRecord,
                                                 Map<String,String> sharedChanges,
                                                 Map<String,String> sourceOnlyChanges,
                                                 TextView submitButton,
                                                 java.util.function.Consumer<Set<String>> onComplete){
        String house=houseNumber(sourceRecord);
        String sourceDemandType=demandType(sourceBook,sourceRecord);
        if(house.isEmpty()){
            submitButton.setEnabled(true);
            Toast.makeText(this,"House Number లేకపోవడంతో ఇతర sources‌తో సరిపోల్చలేకపోయాం",Toast.LENGTH_LONG).show();
            return;
        }
        if(cloudDb==null || firebaseAuth==null || firebaseAuth.getCurrentUser()==null){
            if(!sourceBook.firestore){
                ArrayList<JSONObject> localSameHouse = collectLocalSameHouseRows(sourceRecord);
                ArrayList<DemandPaymentLogic.OnlineAssessmentChoice> choices =
                        DemandPaymentLogic.findOnlineAssessmentChoices(sourceRecord, sourceDemandType, localSameHouse);
                java.util.function.Consumer<Set<String>> runExcelOnlySync = selectedKeys -> {
                    StringBuilder localIssues=new StringBuilder();
                    int excelUpdated=updateMatchingExcelBooks(sourceBook,sourceRecord,sourceDemandType,
                            sharedChanges,sourceOnlyChanges,selectedKeys,localIssues);
                    String message="Paid వివరాలు Excel‌లో sync అయ్యాయి · Excel rows: "+excelUpdated;
                    if(localIssues.length()>0) message+=" · Excel issue: "+localIssues;
                    Toast.makeText(this,message,Toast.LENGTH_LONG).show();
                    if(onComplete!=null) onComplete.accept(selectedKeys);
                    else { returnToMainScreen(); runSearch(); }
                };
                if (choices.size() >= 2) {
                    showOnlineAssessmentPickerDialog(house, sharedChanges.get("Paid"), choices, submitButton, runExcelOnlySync);
                } else {
                    runExcelOnlySync.accept(null);
                }
                return;
            }
            submitButton.setEnabled(true);
            if(cloudDb==null || firebaseAuth==null){
                showFirebaseSetupMessage();
            } else {
                Toast.makeText(this,"అన్ని sources‌లో Paid status sync చేయడానికి Firebase sign in చేయండి",Toast.LENGTH_LONG).show();
                showCloudLoginDialog();
            }
            return;
        }
        status.setVisibility(View.VISIBLE);
        status.setText("House Number "+house+"కు సంబంధించిన రికార్డులు తనిఖీ అవుతున్నాయి...");
        String collectionPath=firestoreRecordsPath();
        String normalizedHouse=normalizeHouseNumber(house);
        String sourceDocumentId=sourceRecord.optString("_firestoreId","");
        com.google.firebase.firestore.CollectionReference collection=cloudDb.collection(collectionPath);

        collection.whereEqualTo("houseNumberNormalized",normalizedHouse)
                .get(com.google.firebase.firestore.Source.SERVER).addOnSuccessListener(snapshot->{
            recordFirestoreUsage(Math.max(1L, snapshot.size()), 0L, 0L, "payment_sync");
            LinkedHashMap<String,DocumentSnapshot> sameHouseById=new LinkedHashMap<>();
            for(DocumentSnapshot document:snapshot.getDocuments()){
                JSONObject candidate=firestoreFieldsAsJson(document);
                if(document.getId().equals(sourceDocumentId) || sameHouseholdRecord(sourceRecord,candidate)){
                    sameHouseById.put(document.getId(),document);
                }
            }
            // Fallback for older Firestore documents whose houseNumberNormalized field was blank or legacy:
            // check currently loaded search results and local phone snapshot for any sibling IDs with the same House Number.
            LinkedHashSet<String> extraDocIds=new LinkedHashSet<>();
            if(sourceBook.firestore && !sourceDocumentId.isEmpty() && !sameHouseById.containsKey(sourceDocumentId)){
                extraDocIds.add(sourceDocumentId);
            }
            for(SearchHit hit:firestoreSearchHits){
                String hitId=hit.record.optString("_firestoreId","");
                if(!hitId.isEmpty() && !sameHouseById.containsKey(hitId) && sameHouseholdRecord(sourceRecord,hit.record)){
                    extraDocIds.add(hitId);
                }
            }
            Book cachedReport=reportSnapshot;
            if(cachedReport!=null && cachedReport.rows!=null){
                for(int i=0;i<cachedReport.rows.length();i++){
                    JSONObject row=cachedReport.rows.optJSONObject(i);
                    if(row==null) continue;
                    String rowId=row.optString("_firestoreId","");
                    if(!rowId.isEmpty() && !sameHouseById.containsKey(rowId) && sameHouseholdRecord(sourceRecord,row)){
                        extraDocIds.add(rowId);
                    }
                }
            }
            if(extraDocIds.isEmpty()){
                resolveAndCommitPaymentSync(collectionPath,sourceBook,sourceRecord,sourceDemandType,sourceDocumentId,
                        new ArrayList<>(sameHouseById.values()),sharedChanges,sourceOnlyChanges,submitButton,onComplete);
                return;
            }
            ArrayList<Task<DocumentSnapshot>> extraLookups=new ArrayList<>();
            for(String extraId:extraDocIds){
                extraLookups.add(collection.document(extraId).get(com.google.firebase.firestore.Source.SERVER));
            }
            Tasks.whenAllComplete(extraLookups).addOnSuccessListener(tasks->{
                recordFirestoreUsage(extraLookups.size(), 0L, 0L, "payment_sync");
                for(Task<?> completed:tasks){
                    if(!completed.isSuccessful()) continue;
                    Object result=completed.getResult();
                    if(!(result instanceof DocumentSnapshot)) continue;
                    DocumentSnapshot doc=(DocumentSnapshot)result;
                    if(!doc.exists()) continue;
                    JSONObject candidate=firestoreFieldsAsJson(doc);
                    if(doc.getId().equals(sourceDocumentId) || sameHouseholdRecord(sourceRecord,candidate)){
                        sameHouseById.put(doc.getId(),doc);
                    }
                }
                resolveAndCommitPaymentSync(collectionPath,sourceBook,sourceRecord,sourceDemandType,sourceDocumentId,
                        new ArrayList<>(sameHouseById.values()),sharedChanges,sourceOnlyChanges,submitButton,onComplete);
            }).addOnFailureListener(error->{
                submitButton.setEnabled(true);
                Toast.makeText(this,"ఇతర Firestore records‌ను చదవలేకపోయాం; ఏ source‌నూ మార్చలేదు: "+error.getLocalizedMessage(),Toast.LENGTH_LONG).show();
            });
        }).addOnFailureListener(error->{
            submitButton.setEnabled(true);
            Toast.makeText(this,"ఇతర Firestore records‌ను చదవలేకపోయాం; ఏ source‌నూ మార్చలేదు: "+error.getLocalizedMessage(),Toast.LENGTH_LONG).show();
        });
    }

    private void resolveAndCommitPaymentSync(String collectionPath, Book sourceBook, JSONObject sourceRecord,
                                             String sourceDemandType, String sourceDocumentId,
                                             ArrayList<DocumentSnapshot> allSameHouseDocs,
                                             Map<String,String> sharedChanges, Map<String,String> sourceOnlyChanges,
                                             TextView submitButton, java.util.function.Consumer<Set<String>> onComplete){
        ArrayList<JSONObject> candidateJsons = new ArrayList<>(allSameHouseDocs.size());
        for (DocumentSnapshot doc : allSameHouseDocs) candidateJsons.add(firestoreFieldsAsJson(doc));
        candidateJsons.addAll(collectLocalSameHouseRows(sourceRecord));

        ArrayList<DemandPaymentLogic.OnlineAssessmentChoice> onlineChoices =
                DemandPaymentLogic.findOnlineAssessmentChoices(sourceRecord, sourceDemandType, candidateJsons);

        java.util.function.Consumer<Set<String>> commitWithSelection = selectedOnlineKeys -> {
            ArrayList<DocumentSnapshot> matchedDocs = new ArrayList<>();
            for (DocumentSnapshot doc : allSameHouseDocs) {
                JSONObject candJson = firestoreFieldsAsJson(doc);
                String candType = firestoreDocumentDemandType(doc);
                if (doc.getId().equals(sourceDocumentId)
                        || DemandPaymentLogic.shouldSyncPayment(
                                sourceRecord, sourceDemandType, candJson, candType, selectedOnlineKeys)) {
                    matchedDocs.add(doc);
                }
            }
            finishSynchronizePayment(collectionPath, sourceBook, sourceRecord, sourceDemandType, sourceDocumentId,
                    matchedDocs, sharedChanges, sourceOnlyChanges, selectedOnlineKeys, submitButton, onComplete);
        };

        if (onlineChoices.size() >= 2) {
            showOnlineAssessmentPickerDialog(houseNumber(sourceRecord), sharedChanges.get("Paid"),
                    onlineChoices, submitButton, commitWithSelection);
        } else {
            commitWithSelection.accept(null);
        }
    }

    private void finishSynchronizePayment(String collectionPath, Book sourceBook, JSONObject sourceRecord,
                                          String sourceDemandType, String sourceDocumentId,
                                          ArrayList<DocumentSnapshot> matches,
                                          Map<String,String> sharedChanges, Map<String,String> sourceOnlyChanges,
                                          Set<String> selectedOnlineAssessmentKeys,
                                          TextView submitButton, java.util.function.Consumer<Set<String>> onComplete){
        boolean currentCloudRecordFound=false;
        ArrayList<String> targetDocIds = new ArrayList<>(matches.size());
        for(DocumentSnapshot doc:matches){
            targetDocIds.add(doc.getId());
            if(doc.getId().equals(sourceDocumentId)) currentCloudRecordFound=true;
        }
        if(sourceBook.firestore && !currentCloudRecordFound){
            submitButton.setEnabled(true);
            Toast.makeText(this,"ఎంచుకున్న Firestore రికార్డు cloud‌లో దొరకలేదు. Refresh చేసి మళ్లీ ప్రయత్నించండి.",Toast.LENGTH_LONG).show();
            return;
        }
        commitFirestorePaymentChunk(collectionPath,matches,sourceDocumentId,sharedChanges,sourceOnlyChanges,0,0,(updated,error)->{
            if(error!=null){
                submitButton.setEnabled(true);
                Toast.makeText(this,"Firestore sync ఆగింది (నవీకరించిన cloud records: "+updated+"): "+error,Toast.LENGTH_LONG).show();
                return;
            }
            StringBuilder localIssues=new StringBuilder();
            int excelUpdated=updateMatchingExcelBooks(sourceBook,sourceRecord,sourceDemandType,
                    sharedChanges,sourceOnlyChanges,selectedOnlineAssessmentKeys,localIssues);
            patchLocalDemandReportCache(collectionPath,sourceRecord,sourceDemandType,sourceDocumentId,
                    sharedChanges,sourceOnlyChanges,selectedOnlineAssessmentKeys);
            LinkedHashMap<String, String> combinedChanges = new LinkedHashMap<>(sharedChanges);
            combinedChanges.putAll(sourceOnlyChanges);
            syncPaymentToGpServerAsync(sourceDocumentId, houseNumber(sourceRecord),
                    sourceDemandType, assessmentNumber(sourceRecord), targetDocIds, combinedChanges, sharedChanges);
            String message="Paid వివరాలు sync అయ్యాయి · Firestore records: "+updated+" · Excel rows: "+excelUpdated;
            if(localIssues.length()>0) message+=" · Excel issue: "+localIssues;
            Toast.makeText(this,message,Toast.LENGTH_LONG).show();
            if(onComplete!=null) onComplete.accept(selectedOnlineAssessmentKeys);
            else { returnToMainScreen(); runSearch(); }
        });
    }

    private void patchLocalDemandReportCache(String path, JSONObject sourceRecord, String sourceDocumentId,
                                             Map<String,String> sharedChanges, Map<String,String> sourceOnlyChanges){
        patchLocalDemandReportCache(path, sourceRecord, DemandPaymentLogic.rowDemandType(sourceRecord),
                sourceDocumentId, sharedChanges, sourceOnlyChanges, null);
    }

    private void patchLocalDemandReportCache(String path, JSONObject sourceRecord, String sourceDemandType,
                                             String sourceDocumentId,
                                             Map<String,String> sharedChanges, Map<String,String> sourceOnlyChanges,
                                             Set<String> selectedOnlineAssessmentKeys){
        if(cloudDb==null || firebaseAuth==null || firebaseAuth.getCurrentUser()==null) return;
        android.util.AtomicFile file=firebaseReportCache(path,"demand-report-");
        LinkedHashMap<String,String> sharedCopy=new LinkedHashMap<>(sharedChanges);
        LinkedHashMap<String,String> sourceOnlyCopy=sourceOnlyChanges==null?null:new LinkedHashMap<>(sourceOnlyChanges);
        Set<String> keysCopy=selectedOnlineAssessmentKeys==null?null:new LinkedHashSet<>(selectedOnlineAssessmentKeys);
        FIREBASE_REPORT_WORKER.execute(()->{
            Book cached=readSavedFirebaseReport(path,file);
            if(cached==null || cached.rows==null) return;
            int patched=DemandPaymentLogic.applyPaymentSyncToSnapshot(
                    cached.rows,sourceRecord,sourceDemandType,sharedCopy,sourceDocumentId,sourceOnlyCopy,keysCopy);
            if(patched>0){
                saveFirebaseReport(file,cached);
                recordLocalCacheSaved(file.getBaseFile(),cached,false);
            }
        });
    }

    private void commitFirestorePaymentChunk(String collectionPath,ArrayList<DocumentSnapshot> matches,
                                             String sourceDocumentId,
                                             Map<String,String> sharedChanges,
                                             Map<String,String> sourceOnlyChanges,
                                             int start,int updated,
                                             PaymentSyncCompletion completion){
        if(start>=matches.size()){
            completion.onComplete(updated,null);
            return;
        }
        int end=Math.min(matches.size(),start+CLOUD_PAYMENT_SYNC_BATCH_SIZE);
        WriteBatch batch=cloudDb.batch();
        String email=firebaseAuth.getCurrentUser().getEmail();
        for(int i=start;i<end;i++){
            DocumentSnapshot document=matches.get(i);
            LinkedHashMap<String,String> applied=new LinkedHashMap<>(sharedChanges);
            if(sourceOnlyChanges!=null && !sourceOnlyChanges.isEmpty() && document.getId().equals(sourceDocumentId)){
                applied.putAll(sourceOnlyChanges);
            }
            HashMap<String,Object> fields=new HashMap<>();
            Object rawFields=document.get("fields");
            if(rawFields instanceof Map){
                for(Map.Entry<?,?> entry:((Map<?,?>)rawFields).entrySet()) fields.put(String.valueOf(entry.getKey()),entry.getValue());
            }
            fields.putAll(applied);
            ArrayList<String> headers=new ArrayList<>();
            Object rawHeaders=document.get("headers");
            if(rawHeaders instanceof List) for(Object value:(List<?>)rawHeaders){
                String header=String.valueOf(value); if(!headers.contains(header)) headers.add(header);
            }
            for(String header:applied.keySet()) if(!headers.contains(header)) headers.add(header);
            HashMap<String,Object> update=new HashMap<>();
            update.put("fields",fields); update.put("headers",headers);
            update.put("searchSubstrings",buildFirestoreSearchSubstrings(fields));
            update.put("houseNumberNormalized",normalizeHouseNumber(DemandPaymentLogic.houseNumber(fields)));
            update.put("ownerNameNormalized",normalizeIdentityPart(DemandPaymentLogic.ownerName(fields)));
            update.put("updatedAt",FieldValue.serverTimestamp()); update.put("updatedBy",email);
            batch.update(document.getReference(),update);

            JSONObject changedValues=new JSONObject();
            for(Map.Entry<String,String> change:applied.entrySet()){
                try{changedValues.put(change.getKey(),change.getValue());}catch(Exception ignored){}
            }
            HashMap<String,Object> history=new HashMap<>();
            history.put("updatedBy",email); history.put("changedValues",changedValues.toString());
            history.put("timestamp",FieldValue.serverTimestamp());
            batch.set(cloudDb.collection(collectionPath).document(document.getId()).collection("history").document(),history);
        }
        batch.commit().addOnSuccessListener(ignored->{
            recordFirestoreUsage(0L, 2L * (end - start), 0L, "payment_sync");
            commitFirestorePaymentChunk(collectionPath,matches,sourceDocumentId,sharedChanges,sourceOnlyChanges,end,updated+(end-start),completion);
        })
                .addOnFailureListener(error->completion.onComplete(updated,error.getLocalizedMessage()));
    }

    private int updateMatchingExcelBooks(Book sourceBook, JSONObject sourceRecord,
                                         String sourceDemandType,
                                         Map<String,String> sharedChanges,
                                         Map<String,String> sourceOnlyChanges,
                                         Set<String> selectedOnlineAssessmentKeys,
                                         StringBuilder issues){
        int updated=0;
        String sourceArrears=sourceOnlyChanges==null?null:sourceOnlyChanges.get("Arrears");
        String paid=sharedChanges.get("Paid"), mobile=sharedChanges.get("Mobile Number");
        boolean clearMobile=sharedChanges.containsKey("Mobile Number") && (mobile==null || mobile.isEmpty());
        int sourceRow=sourceRecord.optInt("_row",-1), sourceSheet=sourceRecord.optInt("_sheet",-1);
        for(Book book:new ArrayList<>(books)){
            ArrayList<JSONObject> matchedRows=new ArrayList<>();
            for(int i=0;i<book.rows.length();i++){
                JSONObject candidate=book.rows.optJSONObject(i);
                if(candidate==null) continue;
                boolean isExactSource=!sourceBook.firestore && book==sourceBook
                        && candidate.optInt("_row",-2)==sourceRow
                        && candidate.optInt("_sheet",-2)==sourceSheet;
                String candType=demandType(book,candidate);
                if(isExactSource || DemandPaymentLogic.shouldSyncPayment(
                        sourceRecord, sourceDemandType, candidate, candType, selectedOnlineAssessmentKeys)){
                    matchedRows.add(candidate);
                }
            }
            if(matchedRows.isEmpty()) continue;
            boolean changedWorkbook=false;
            for(JSONObject candidate:matchedRows){
                boolean isExactSource=!sourceBook.firestore && book==sourceBook
                        && candidate.optInt("_row",-2)==sourceRow
                        && candidate.optInt("_sheet",-2)==sourceSheet;
                String rowArrears=isExactSource?sourceArrears:null;
                try{
                    writeRecordUpdates(book,candidate,rowArrears,null,paid,null,mobile,clearMobile,null,null);
                    changedWorkbook=true; updated++;
                }catch(Exception error){
                    if(issues.length()>0) issues.append(", ");
                    issues.append(book.name).append(": ").append(error.getLocalizedMessage());
                }
            }
            if(!changedWorkbook) continue;
            try{
                Book refreshed=parseWorkbook(new File(getFilesDir(),book.file),book.name);
                refreshed.sourceUri=book.sourceUri;
                int index=books.indexOf(book);
                if(index>=0) books.set(index,refreshed);
                if(book.sourceUri!=null && !book.sourceUri.isEmpty()) writeBackToOriginal(refreshed);
            }catch(Exception error){
                if(issues.length()>0) issues.append(", ");
                issues.append(book.name).append(" source file: ").append(error.getLocalizedMessage());
            }
        }
        saveBookList();
        return updated;
    }

    private void showRecordDetails(Book book, JSONObject record, int recordNumber, View resultCard) {
        showRecordDetails(book, record, recordNumber, resultCard, null, null);
    }

    private void showRecordDetails(Book book, JSONObject record, int recordNumber, View resultCard,
                                   Runnable onCloseOverride,
                                   RecordSavedCallback onSavedOverride) {
        Runnable dismissPage = onCloseOverride != null ? onCloseOverride : this::returnToMainScreen;
        LinearLayout page=new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setBackgroundColor(uiFill(Color.rgb(248,249,250)));
        applySafeWindowInsets(page,0,4,8);
        LinearLayout pageToolbar=new LinearLayout(this);
        pageToolbar.setGravity(Gravity.CENTER_VERTICAL);
        pageToolbar.setPadding(dp(14), dp(BACK_TOOLBAR_TOP_PADDING_DP), dp(14), dp(12));
        TextView pageBack=label("‹",34,Color.rgb(35,45,42),true);
        pageBack.setGravity(Gravity.CENTER);
        pageBack.setBackground(shape(Color.WHITE,dp(12),Color.rgb(230,233,232)));
        pageToolbar.addView(pageBack,new LinearLayout.LayoutParams(dp(46),dp(46)));
        TextView pageTitle=label("రికార్డు వివరాలు",19,Color.rgb(25,75,52),true);
        LinearLayout.LayoutParams pageTitleParams=new LinearLayout.LayoutParams(0,-2,1);
        pageTitleParams.leftMargin=dp(12); pageToolbar.addView(pageTitle,pageTitleParams);
        page.addView(pageToolbar);
        LinearLayout content=new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL); content.setPadding(dp(18),dp(12),dp(18),dp(12));
        LinearLayout popupHeading=new LinearLayout(this); popupHeading.setOrientation(LinearLayout.HORIZONTAL);
        popupHeading.setGravity(Gravity.CENTER_VERTICAL);
        TextView popupTitle=label("Record "+recordNumber,19,Color.rgb(20,95,67),true);
        popupHeading.addView(popupTitle,new LinearLayout.LayoutParams(0,-2,1));
        ImageView popupEditIcon=createEditIcon();
        popupHeading.addView(popupEditIcon,new LinearLayout.LayoutParams(dp(40),dp(40)));
        content.addView(popupHeading);
        String sourceText = recordSourceText(book, record);
        TextView source=label(sourceText,12,Color.GRAY,false);
        source.setPadding(0,dp(5),0,dp(12)); content.addView(source);
        LinearLayout rows=new LinearLayout(this); rows.setOrientation(LinearLayout.VERTICAL);
        for(String header:headersForRecord(book,record)){
            String value=record.optString(header,"").trim();
            LinearLayout line=new LinearLayout(this);
            line.setOrientation(LinearLayout.HORIZONTAL); line.setGravity(Gravity.CENTER_VERTICAL);
            line.setPadding(0,dp(10),0,dp(10));
            TextView heading=label(displaySourceHeader(header),13,Color.rgb(75,85,80),true);
            TextView data=label(value,14,Color.rgb(30,35,32),false);
            heading.setLayoutParams(new LinearLayout.LayoutParams(0,-2,1));
            data.setLayoutParams(new LinearLayout.LayoutParams(0,-2,1));
            line.addView(heading); line.addView(data); rows.addView(line);
            View divider=new View(this); divider.setBackgroundColor(uiFill(Color.rgb(232,235,233)));
            rows.addView(divider,new LinearLayout.LayoutParams(-1,dp(1)));
        }
        content.addView(rows,new LinearLayout.LayoutParams(-1,-2));

        TextView arrearsPrompt=label("Arrears ఉన్నాయా?",15,Color.rgb(35,45,42),true);
        arrearsPrompt.setPadding(0,dp(12),0,dp(4)); content.addView(arrearsPrompt);
        RadioGroup arrearsChoice=new RadioGroup(this);
        arrearsChoice.setOrientation(RadioGroup.HORIZONTAL);
        RadioButton yes=new RadioButton(this); yes.setId(View.generateViewId()); yes.setText("Yes");
        RadioButton no=new RadioButton(this); no.setId(View.generateViewId()); no.setText("No");
        arrearsChoice.addView(yes); arrearsChoice.addView(no); content.addView(arrearsChoice);

        LinearLayout amountRow=new LinearLayout(this); amountRow.setOrientation(LinearLayout.HORIZONTAL);
        amountRow.setGravity(Gravity.CENTER_VERTICAL); amountRow.setVisibility(View.GONE);
        TextView amountLabel=label("Arrears amount",14,Color.rgb(70,80,75),true);
        amountRow.addView(amountLabel,new LinearLayout.LayoutParams(dp(125),-2));
        EditText amountInput=new EditText(this); amountInput.setSingleLine(true);
        amountInput.setHint("Enter amount");
        amountInput.setInputType(android.text.InputType.TYPE_CLASS_NUMBER | android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL | android.text.InputType.TYPE_NUMBER_FLAG_SIGNED);
        amountRow.addView(amountInput,new LinearLayout.LayoutParams(0,dp(52),1));
        content.addView(amountRow);

        LinearLayout paidLine=new LinearLayout(this); paidLine.setOrientation(LinearLayout.HORIZONTAL);
        paidLine.setGravity(Gravity.CENTER_VERTICAL); paidLine.setPadding(0,dp(8),0,0);
        paidLine.addView(label("Paid",15,Color.rgb(35,45,42),true));
        RadioGroup paidChoice=new RadioGroup(this); paidChoice.setOrientation(RadioGroup.HORIZONTAL);
        RadioButton paidYes=new RadioButton(this); paidYes.setId(View.generateViewId()); paidYes.setText("Yes");
        RadioButton paidNo=new RadioButton(this); paidNo.setId(View.generateViewId()); paidNo.setText("No");
        paidChoice.addView(paidYes); paidChoice.addView(paidNo);
        LinearLayout.LayoutParams paidChoiceParams=new LinearLayout.LayoutParams(-2,-2); paidChoiceParams.leftMargin=dp(12);
        paidLine.addView(paidChoice,paidChoiceParams); content.addView(paidLine);
        if (isPaidYes(record)) paidYes.setChecked(true);
        else if (isPaidNo(record)) paidNo.setChecked(true);

        TextView mobilePrompt=label("Mobile Number ఉందా?",15,Color.rgb(35,45,42),true);
        mobilePrompt.setPadding(0,dp(12),0,dp(4)); content.addView(mobilePrompt);
        RadioGroup mobileChoice=new RadioGroup(this); mobileChoice.setOrientation(RadioGroup.HORIZONTAL);
        RadioButton mobileYes=new RadioButton(this); mobileYes.setId(View.generateViewId()); mobileYes.setText("Yes");
        RadioButton mobileNo=new RadioButton(this); mobileNo.setId(View.generateViewId()); mobileNo.setText("No");
        mobileChoice.addView(mobileYes); mobileChoice.addView(mobileNo); content.addView(mobileChoice);

        LinearLayout mobileRow=new LinearLayout(this); mobileRow.setOrientation(LinearLayout.HORIZONTAL);
        mobileRow.setGravity(Gravity.CENTER_VERTICAL); mobileRow.setVisibility(View.GONE);
        TextView mobileLabel=label("Mobile Number",14,Color.rgb(70,80,75),true);
        mobileRow.addView(mobileLabel,new LinearLayout.LayoutParams(dp(125),-2));
        EditText mobileInput=new EditText(this); mobileInput.setSingleLine(true);
        mobileInput.setHint("Enter mobile number");
        mobileInput.setInputType(android.text.InputType.TYPE_CLASS_PHONE);
        String savedMobile=record.optString("Mobile Number","").trim();
        if(!savedMobile.isEmpty()){ mobileInput.setText(savedMobile); mobileYes.setChecked(true); mobileRow.setVisibility(View.VISIBLE); }
        mobileRow.addView(mobileInput,new LinearLayout.LayoutParams(0,dp(52),1));
        content.addView(mobileRow);
        mobileYes.setOnClickListener(v->mobileRow.setVisibility(View.VISIBLE));
        mobileNo.setOnClickListener(v->mobileRow.setVisibility(View.GONE));

        View amountDivider=new View(this); amountDivider.setBackgroundColor(uiFill(Color.rgb(226,234,228)));
        LinearLayout.LayoutParams amountDividerParams=new LinearLayout.LayoutParams(-1,dp(1));
        amountDividerParams.topMargin=dp(10); amountDividerParams.bottomMargin=dp(8); content.addView(amountDivider,amountDividerParams);
        TextView amountBreakdown=label("",14,Color.rgb(70,80,75),false);
        amountBreakdown.setPadding(0,dp(3),0,dp(3)); content.addView(amountBreakdown);
        TextView totalAmount=label("",16,Color.rgb(24,92,65),true);
        totalAmount.setPadding(0,dp(2),0,dp(8)); content.addView(totalAmount);
        final double savedArrearsAmount=parseMoneyValue(record.optString("Arrears",""));
        final double recordTotalAmount=parseMoneyValue(record.optString("Total",""));
        Runnable updateTotalAmount=()->{
            double arrearsAmount=savedArrearsAmount;
            int arrearsSelected=arrearsChoice.getCheckedRadioButtonId();
            if(arrearsSelected==no.getId()) arrearsAmount=0;
            else if(arrearsSelected==yes.getId()) arrearsAmount=parseMoneyValue(amountInput.getText().toString());
            amountBreakdown.setText("Arrears: "+formatMoney(arrearsAmount)+"  +  Total: "+formatMoney(recordTotalAmount));
            totalAmount.setText("Total Amount (Arrears + Total) = "+formatMoney(arrearsAmount+recordTotalAmount));
        };
        updateTotalAmount.run();
        yes.setOnClickListener(v->{ amountRow.setVisibility(View.VISIBLE); updateTotalAmount.run(); });
        no.setOnClickListener(v->{ amountRow.setVisibility(View.GONE); updateTotalAmount.run(); });
        amountInput.addTextChangedListener(new android.text.TextWatcher(){
            @Override public void beforeTextChanged(CharSequence s,int start,int count,int after){}
            @Override public void onTextChanged(CharSequence s,int start,int before,int count){ updateTotalAmount.run(); }
            @Override public void afterTextChanged(android.text.Editable s){}
        });

        paidYes.setOnClickListener(v -> setPaidTileAppearance(resultCard, true));
        paidNo.setOnClickListener(v -> setPaidTileAppearance(resultCard, false));

        ScrollView dialogContentScroll=new ScrollView(this); dialogContentScroll.setFillViewport(false);
        dialogContentScroll.addView(content);
        pageBack.setOnClickListener(v -> dismissPage.run());
        popupEditIcon.setOnClickListener(v->{
            dismissPage.run();
            Runnable afterNameEdit = onSavedOverride == null ? null : () -> onSavedOverride.onSaved(Collections.emptyMap(), Collections.emptyMap(), null);
            showNameEditDialog(book, record, recordNumber, afterNameEdit);
        });
        LinearLayout actionRow=new LinearLayout(this);
        actionRow.setOrientation(LinearLayout.HORIZONTAL);
        actionRow.setPadding(dp(16),dp(6),dp(16),dp(12));
        TextView closeButton=label("Close",15,Color.rgb(45,65,54),true);
        closeButton.setGravity(Gravity.CENTER);
        closeButton.setBackground(shape(Color.WHITE,dp(14),Color.rgb(214,225,218)));
        TextView submitButton=label("Submit",15,Color.WHITE,true);
        submitButton.setGravity(Gravity.CENTER);
        submitButton.setBackground(shape(Color.rgb(24,105,76),dp(14),0));
        LinearLayout.LayoutParams closeParams=new LinearLayout.LayoutParams(0,dp(50),1);
        closeParams.rightMargin=dp(8); actionRow.addView(closeButton,closeParams);
        LinearLayout.LayoutParams submitParams=new LinearLayout.LayoutParams(0,dp(50),1);
        submitParams.leftMargin=dp(8); actionRow.addView(submitButton,submitParams);
        closeButton.setOnClickListener(v -> dismissPage.run());
        page.addView(dialogContentScroll,new LinearLayout.LayoutParams(-1,0,1));
        page.addView(actionRow,new LinearLayout.LayoutParams(-1,-2));
        submitButton.setOnClickListener(v -> {
            int selected=arrearsChoice.getCheckedRadioButtonId();
            int paidSelected=paidChoice.getCheckedRadioButtonId();
            int mobileSelected=mobileChoice.getCheckedRadioButtonId();
            if(selected==-1 && paidSelected==-1 && mobileSelected==-1){
                Toast.makeText(this,"Arrears, Paid లేదా Mobile Number వివరాల్లో మార్పు ఎంచుకోండి",Toast.LENGTH_SHORT).show();
                return;
            }
            String amount=null;
            if(selected==no.getId()) amount="0";
            if(selected==yes.getId()){
                amount=amountInput.getText().toString().trim();
                if(amount.isEmpty()){
                    amountInput.setError("మొత్తం నమోదు చేయండి");
                    return;
                }
                try { Double.parseDouble(amount); }
                catch(NumberFormatException e){ amountInput.setError("సరైన మొత్తాన్ని నమోదు చేయండి"); return; }
            }
            String paidValue=null;
            if(paidSelected==paidNo.getId()) paidValue="No";
            if(paidSelected==paidYes.getId()) paidValue="Paid";
            String mobileNumber=null;
            boolean clearMobile=mobileSelected==mobileNo.getId();
            if(mobileSelected==mobileYes.getId()){
                mobileNumber=mobileInput.getText().toString().trim();
                if(mobileNumber.isEmpty()){
                    mobileInput.setError("Mobile Number నమోదు చేయండి");
                    return;
                }
                String digits=mobileNumber.replaceAll("[^0-9]","");
                if(digits.length()<10 || digits.length()>15){
                    mobileInput.setError("సరైన Mobile Number నమోదు చేయండి");
                    return;
                }
            }
            LinkedHashMap<String, String> sharedChanges = new LinkedHashMap<>();
            LinkedHashMap<String, String> sourceOnlyChanges = new LinkedHashMap<>();
            if (amount != null) sourceOnlyChanges.put("Arrears", amount);
            if (paidValue != null) sharedChanges.put("Paid", paidValue);
            if (mobileNumber != null) sharedChanges.put("Mobile Number", mobileNumber);
            else if (clearMobile && !record.optString("Mobile Number", "").trim().isEmpty()) sharedChanges.put("Mobile Number", "");
            if(paidValue!=null){
                submitButton.setEnabled(false);
                java.util.function.Consumer<Set<String>> afterSync = onSavedOverride == null ? null
                        : selectedKeys -> onSavedOverride.onSaved(sharedChanges, sourceOnlyChanges, selectedKeys);
                synchronizePaymentAcrossSources(book,record,sharedChanges,sourceOnlyChanges,submitButton,afterSync);
                return;
            }
            LinkedHashMap<String, String> changes = new LinkedHashMap<>(sharedChanges);
            changes.putAll(sourceOnlyChanges);
            if (book.firestore) {
                if (changes.isEmpty()) {
                    Toast.makeText(this, "మార్పులు లేవు", Toast.LENGTH_SHORT).show(); return;
                }
                saveFirestoreChanges(book, record, changes, "వివరాలు Firestore‌లో సేవ్ అయ్యాయి", () -> {
                    if (onSavedOverride != null) {
                        patchLocalDemandReportCache(firestoreRecordsPath(), record, demandType(book, record),
                                record.optString("_firestoreId", ""), sharedChanges, sourceOnlyChanges, null);
                        onSavedOverride.onSaved(sharedChanges, sourceOnlyChanges, null);
                    } else {
                        returnToMainScreen(); runSearch();
                    }
                });
                return;
            }
            try {
                writeRecordUpdates(book,record,amount,null,paidValue,null,mobileNumber,clearMobile,null,null);
                String saveMessage="యాప్‌లోని Excel కాపీలో వివరాలు సేవ్ అయ్యాయి";
                if(book.sourceUri!=null && !book.sourceUri.isEmpty()){
                    try { writeBackToOriginal(book); saveMessage="వివరాలు Excel‌లో సేవ్ అయ్యాయి"; }
                    catch(Exception sourceError){ saveMessage="యాప్‌లో Excel నవీకరించబడింది; అసలు ఫైల్‌ను నవీకరించలేకపోయాం"; }
                }
                int bookIndex=books.indexOf(book);
                if(bookIndex>=0){
                    Book refreshed=parseWorkbook(new File(getFilesDir(),book.file),book.name);
                    refreshed.sourceUri=book.sourceUri;
                    books.set(bookIndex,refreshed);
                    saveBookList();
                }
                Toast.makeText(this,saveMessage,Toast.LENGTH_LONG).show();
                if (onSavedOverride != null) onSavedOverride.onSaved(sharedChanges, sourceOnlyChanges, null);
                else { returnToMainScreen(); runSearch(); }
            } catch(Exception e){
                Toast.makeText(this,"Excel‌లో సేవ్ చేయలేకపోయాం: "+e.getMessage(),Toast.LENGTH_LONG).show();
            }
        });
        showFullScreenPage(page,()->applyPaidTileColor(resultCard,record));
        if (onCloseOverride != null) reportBack = onCloseOverride;
    }

    private double parseMoneyValue(String value){
        if(value==null) return 0;
        String cleaned=value.replaceAll("[^0-9,.-]","").replace(",","").trim();
        if(cleaned.isEmpty() || cleaned.equals("-") || cleaned.equals(".")) return 0;
        try{ return Double.parseDouble(cleaned); }catch(NumberFormatException e){ return 0; }
    }

    private String formatMoney(double amount){
        java.text.NumberFormat formatter=java.text.NumberFormat.getNumberInstance(new Locale("en","IN"));
        formatter.setMaximumFractionDigits(2); formatter.setMinimumFractionDigits(0);
        return "₹ "+formatter.format(amount);
    }

    private void writeRecordUpdates(Book book, JSONObject record, String amount, String receiptNumber, String paidValue, String paidAmount,
                                    String mobileNumber, boolean clearMobile, String ownerName, String fatherHusbandName) throws Exception {
        File file=new File(getFilesDir(),book.file);
        // Re-read the workbook at submit time so a column added earlier (or edited externally)
        // is reused instead of creating another Mobile Number column from stale search metadata.
        Book latest=parseWorkbook(file,book.name);
        int expectedRow=record.optInt("_row",-1), expectedSheet=record.optInt("_sheet",-1);
        for(int i=0;i<latest.rows.length();i++){
            JSONObject candidate=latest.rows.optJSONObject(i);
            if(candidate!=null && candidate.optInt("_row",-2)==expectedRow
                    && candidate.optInt("_sheet",-2)==expectedSheet){ record=candidate; break; }
        }
        int row=record.optInt("_row",-1), worksheetIndex=record.optInt("_sheet",-1);
        if(row<1 || worksheetIndex<0) throw new IOException("Excel row information is missing");
        LinkedHashMap<String,String> updates=new LinkedHashMap<>();
        HashMap<String,Boolean> numericCells=new HashMap<>();
        if(amount!=null){ String ref=columnName(record.optInt("_arrearsCol",5))+row; updates.put(ref,amount); numericCells.put(ref,true); }
        if(ownerName!=null) updates.put(columnName(record.optInt("_ownerNameCol",3))+row,ownerName);
        if(fatherHusbandName!=null) updates.put(columnName(record.optInt("_fatherNameCol",4))+row,fatherHusbandName);
        if(paidValue!=null){
            int receiptCol=record.optInt("_receiptCol",-1), paidCol=record.optInt("_paidCol",-1);
            int headerRow=record.optInt("_headerRow",0);
            if(receiptCol<0 || paidCol<0 || headerRow<1) throw new IOException("Receipt/Paid column headers could not be found");
            int receiptHeaderRow=record.optInt("_receiptHeaderRow",headerRow);
            int paidHeaderRow=record.optInt("_paidHeaderRow",headerRow);
            if(record.optBoolean("_receiptHeaderMissing")) updates.put(columnName(receiptCol)+(headerRow),"Receipt Book No");
            else if(receiptHeaderRow>0) updates.put(columnName(receiptCol)+receiptHeaderRow,"Receipt Book No");
            if(record.optBoolean("_paidHeaderMissing")) updates.put(columnName(paidCol)+(headerRow),"Paid");
            else if(paidHeaderRow>0) updates.put(columnName(paidCol)+paidHeaderRow,"Paid");
            if(receiptNumber!=null) updates.put(columnName(receiptCol)+row,receiptNumber);
            updates.put(columnName(paidCol)+row,paidValue);
        }
        int paidAmountCol=record.optInt("_paidAmountCol",-1);
        int headerRowForPaidAmount=record.optInt("_headerRow",0);
        boolean insertPaidAmountColumn=paidAmount!=null && record.optBoolean("_paidAmountHeaderMissing");
        if(paidAmount!=null){
            if(paidAmountCol<0 || headerRowForPaidAmount<1) throw new IOException("Paid Amount column could not be prepared");
            if(insertPaidAmountColumn) updates.put(columnName(paidAmountCol)+headerRowForPaidAmount,"Paid Amount");
            updates.put(columnName(paidAmountCol)+row,paidAmount);
            numericCells.put(columnName(paidAmountCol)+row,true);
        }
        int mobileCol=record.optInt("_mobileCol",-1);
        int headerRow=record.optInt("_headerRow",0);
        boolean insertMobileColumn=mobileNumber!=null && mobileCol<0;
        int mobileInsertCol=record.optInt("_mobileInsertCol",5);
        if(insertMobileColumn){
            if(headerRow<1) throw new IOException("Excel header row could not be found for Mobile Number");
            LinkedHashMap<String,String> shiftedUpdates=new LinkedHashMap<>();
            for(Map.Entry<String,String> update:updates.entrySet())
                shiftedUpdates.put(shiftCellAddress(update.getKey(),mobileInsertCol),update.getValue());
            updates=shiftedUpdates;
            HashMap<String,Boolean> shiftedNumericCells=new HashMap<>();
            for(Map.Entry<String,Boolean> numeric:numericCells.entrySet())
                shiftedNumericCells.put(shiftCellAddress(numeric.getKey(),mobileInsertCol),numeric.getValue());
            numericCells=shiftedNumericCells;
            mobileCol=mobileInsertCol;
            updates.put(columnName(mobileCol)+headerRow,"Mobile Number");
            updates.put(columnName(mobileCol)+row,mobileNumber);
        }else if(mobileNumber!=null){
            updates.put(columnName(mobileCol)+row,mobileNumber);
        }else if(clearMobile && mobileCol>=0){
            updates.put(columnName(mobileCol)+row,"");
        }
        if(updates.isEmpty()) return;
        ArrayList<String> sheetNames=new ArrayList<>();
        try(ZipFile zip=new ZipFile(file)){
            Enumeration<? extends ZipEntry> items=zip.entries();
            while(items.hasMoreElements()){
                String name=items.nextElement().getName();
                if(name.toLowerCase(Locale.ROOT).matches(".*xl/worksheets/sheet[0-9]+\\.xml")) sheetNames.add(name);
            }
        }
        Collections.sort(sheetNames,(a,b)->Integer.compare(sheetNumber(a),sheetNumber(b)));
        if(worksheetIndex>=sheetNames.size()) throw new IOException("Excel worksheet was not found");
        String targetSheet=sheetNames.get(worksheetIndex);
        File temp=new File(file.getParentFile(),file.getName()+".tmp");
        if(temp.exists() && !temp.delete()) throw new IOException("Cannot prepare temporary workbook");
        boolean changed=false;
        try(ZipInputStream zin=new ZipInputStream(new BufferedInputStream(new FileInputStream(file)));
            ZipOutputStream zout=new ZipOutputStream(new BufferedOutputStream(new FileOutputStream(temp)))){
            ZipEntry entry;
            byte[] buffer=new byte[8192];
            while((entry=zin.getNextEntry())!=null){
                ZipEntry copy=new ZipEntry(entry.getName());
                if(entry.getTime()>=0) copy.setTime(entry.getTime());
                zout.putNextEntry(copy);
                ByteArrayOutputStream bytes=new ByteArrayOutputStream();
                int n; while((n=zin.read(buffer))!=-1) bytes.write(buffer,0,n);
                byte[] data=bytes.toByteArray();
                if(entry.getName().equals(targetSheet)){
                    String xml=new String(data,"UTF-8");
                    if(insertPaidAmountColumn) xml=insertWorksheetColumn(xml,paidAmountCol);
                    if(insertMobileColumn) xml=insertWorksheetColumn(xml,mobileInsertCol);
                    for(Map.Entry<String,String> update:updates.entrySet()){
                        Boolean isNumeric=numericCells.get(update.getKey());
                        data=replaceCell(xml,update.getKey(),update.getValue(),isNumeric!=null && isNumeric).getBytes("UTF-8");
                        xml=new String(data,"UTF-8");
                    }
                    changed=true;
                }
                zout.write(data);
                zout.closeEntry(); zin.closeEntry();
            }
        } catch(Exception e){ temp.delete(); throw e; }
        if(!changed){ temp.delete(); throw new IOException("Excel worksheet could not be updated"); }
        File backup=new File(file.getParentFile(),file.getName()+".bak");
        if(backup.exists() && !backup.delete()){temp.delete(); throw new IOException("Cannot replace workbook backup");}
        if(!file.renameTo(backup)){temp.delete(); throw new IOException("Cannot preserve original workbook");}
        if(!temp.renameTo(file)){
            backup.renameTo(file); temp.delete();
            throw new IOException("Cannot finish saving workbook");
        }
        backup.delete();
    }

    private String columnName(int index){
        StringBuilder name=new StringBuilder(); int value=index+1;
        while(value>0){ int rem=(value-1)%26; name.insert(0,(char)('A'+rem)); value=(value-1)/26; }
        return name.toString();
    }

    private String shiftCellAddress(String address,int insertAt){
        Matcher matcher=Pattern.compile("^([A-Z]+)([0-9]+)$").matcher(address);
        if(!matcher.matches()) return address;
        int col=colIndex(matcher.group(1));
        if(col>=insertAt) col++;
        return columnName(col)+matcher.group(2);
    }

    private String shiftFormulaReferences(String formula,int insertAt){
        Pattern refPattern=Pattern.compile("(?<![A-Z0-9_])(\\$?)([A-Z]{1,3})(\\$?)([0-9]+)");
        Matcher matcher=refPattern.matcher(formula); StringBuffer out=new StringBuffer();
        while(matcher.find()){
            int col=colIndex(matcher.group(2));
            String replacement=matcher.group();
            if(col>=insertAt) replacement=matcher.group(1)+columnName(col+1)+matcher.group(3)+matcher.group(4);
            matcher.appendReplacement(out,Matcher.quoteReplacement(replacement));
        }
        matcher.appendTail(out); return out.toString();
    }

    private String insertWorksheetColumn(String xml,int insertAt){
        Pattern cellRef=Pattern.compile("(<c\\b[^>]*?\\br=\")([A-Z]+)([0-9]+)(\")");
        Matcher cells=cellRef.matcher(xml); StringBuffer shiftedCells=new StringBuffer();
        while(cells.find()){
            int col=colIndex(cells.group(2));
            String replacement=cells.group();
            if(col>=insertAt) replacement=cells.group(1)+columnName(col+1)+cells.group(3)+cells.group(4);
            cells.appendReplacement(shiftedCells,Matcher.quoteReplacement(replacement));
        }
        cells.appendTail(shiftedCells); xml=shiftedCells.toString();

        Pattern refs=Pattern.compile("(\\bref=\")([A-Z]{1,3}[0-9]+)(?::([A-Z]{1,3}[0-9]+))?(\")");
        Matcher ranges=refs.matcher(xml); StringBuffer shiftedRanges=new StringBuffer();
        while(ranges.find()){
            String first=shiftCellAddress(ranges.group(2),insertAt);
            String last=ranges.group(3)==null?null:shiftCellAddress(ranges.group(3),insertAt);
            String replacement=ranges.group(1)+first+(last==null?"":":"+last)+ranges.group(4);
            ranges.appendReplacement(shiftedRanges,Matcher.quoteReplacement(replacement));
        }
        ranges.appendTail(shiftedRanges); xml=shiftedRanges.toString();

        Pattern formulas=Pattern.compile("(<f\\b[^>]*>)(.*?)(</f>)",Pattern.DOTALL);
        Matcher formulaMatcher=formulas.matcher(xml); StringBuffer shiftedFormulas=new StringBuffer();
        while(formulaMatcher.find()){
            String replacement=formulaMatcher.group(1)+shiftFormulaReferences(formulaMatcher.group(2),insertAt)+formulaMatcher.group(3);
            formulaMatcher.appendReplacement(shiftedFormulas,Matcher.quoteReplacement(replacement));
        }
        formulaMatcher.appendTail(shiftedFormulas); xml=shiftedFormulas.toString();

        Pattern colTag=Pattern.compile("<col\\b([^>]*)/>");
        Matcher colMatcher=colTag.matcher(xml); StringBuffer shiftedCols=new StringBuffer();
        int insertOneBased=insertAt+1;
        while(colMatcher.find()){
            String attrs=colMatcher.group(1);
            Matcher minMatcher=Pattern.compile("\\bmin=\"([0-9]+)\"").matcher(attrs);
            Matcher maxMatcher=Pattern.compile("\\bmax=\"([0-9]+)\"").matcher(attrs);
            if(minMatcher.find() && maxMatcher.find()){
                int min=Integer.parseInt(minMatcher.group(1)), max=Integer.parseInt(maxMatcher.group(1));
                if(min>=insertOneBased){ min++; max++; }
                else if(max>=insertOneBased) max++;
                attrs=attrs.replaceFirst("\\bmin=\"[0-9]+\"","min=\""+min+"\"");
                attrs=attrs.replaceFirst("\\bmax=\"[0-9]+\"","max=\""+max+"\"");
            }
            colMatcher.appendReplacement(shiftedCols,Matcher.quoteReplacement("<col"+attrs+"/>"));
        }
        colMatcher.appendTail(shiftedCols); return shiftedCols.toString();
    }

    private void writeBackToOriginal(Book book) throws Exception {
        if(book.sourceUri==null || book.sourceUri.isEmpty()) return;
        Uri uri=Uri.parse(book.sourceUri);
        try(InputStream in=new BufferedInputStream(new FileInputStream(new File(getFilesDir(),book.file)));
            OutputStream out=getContentResolver().openOutputStream(uri,"wt")){
            if(out==null) throw new IOException("Original workbook is read-only");
            byte[] buffer=new byte[16384]; int n;
            while((n=in.read(buffer))!=-1) out.write(buffer,0,n);
        }
    }

    private String replaceCell(String xml,String cellRef,String value,boolean numeric) throws IOException {
        String quoted=Pattern.quote(cellRef);
        Pattern rowPattern=Pattern.compile("(<row\\b(?=[^>]*\\br=\""+"([0-9]+)"+"\")[^>]*>)(.*?)(</row>)",Pattern.DOTALL);
        Matcher rowMatcher=rowPattern.matcher(xml);
        StringBuffer result=new StringBuffer(); boolean foundRow=false;
        String cell;
        if(numeric) cell="<c r=\""+cellRef+"\" t=\"n\"><v>"+value+"</v></c>";
        else cell="<c r=\""+cellRef+"\" t=\"inlineStr\"><is><t xml:space=\"preserve\">"+escapeXml(value)+"</t></is></c>";
        while(rowMatcher.find()){
            if(Integer.parseInt(rowMatcher.group(2))==Integer.parseInt(cellRef.replaceAll("[^0-9]",""))){
                foundRow=true;
                String body=rowMatcher.group(3);
                Pattern cellPattern=Pattern.compile("<c\\b(?=[^>]*\\br=\""+quoted+"\")[^>]*/>|<c\\b(?=[^>]*\\br=\""+quoted+"\")[^>]*>.*?</c>",Pattern.DOTALL);
                Matcher cellMatcher=cellPattern.matcher(body);
                String newBody=cellMatcher.replaceFirst(Matcher.quoteReplacement(cell));
                if(newBody.equals(body)){
                    Matcher nextCell=Pattern.compile("<c\\b[^>]*\\br=\"([A-Z]+)[0-9]+\"").matcher(body);
                    int targetColumn=colIndex(cellRef);
                    int insertAt=-1;
                    while(nextCell.find()){
                        if(colIndex(nextCell.group(1))>targetColumn){ insertAt=nextCell.start(); break; }
                    }
                    newBody=insertAt<0?body+cell:body.substring(0,insertAt)+cell+body.substring(insertAt);
                }
                rowMatcher.appendReplacement(result,Matcher.quoteReplacement(rowMatcher.group(1)+newBody+rowMatcher.group(4)));
            }else rowMatcher.appendReplacement(result,Matcher.quoteReplacement(rowMatcher.group()));
        }
        rowMatcher.appendTail(result);
        if(!foundRow) throw new IOException("Excel row "+cellRef.replaceAll("[^0-9]","")+" was not found");
        return result.toString();
    }

    private String escapeXml(String value){
        return value.replace("&","&amp;").replace("<","&lt;").replace(">","&gt;");
    }
    @Override protected void onDestroy() {
        reportPreload.clear();
        clearHouseTaxPreload();
        destroyTlrViews();
        stopFirestoreListener();
        super.onDestroy();
    }
}
