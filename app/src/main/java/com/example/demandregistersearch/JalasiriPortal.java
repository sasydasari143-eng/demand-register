package com.example.demandregistersearch;

import android.app.AlertDialog;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.os.Message;
import android.text.Editable;
import android.text.InputFilter;
import android.text.InputType;
import android.text.TextWatcher;
import android.text.method.PasswordTransformationMethod;
import android.util.Base64;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.JavascriptInterface;
import android.webkit.JsResult;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

final class JalasiriPortal extends FrameLayout {
    private static final String START_URL = "https://epanchayat.telangana.gov.in/cs";
    private static final int OFFICIAL_BLUE = 0xff174887;
    private static final int OFFICIAL_BLUE_DARK = 0xff11386b;
    private static final int SUCCESS_GREEN = 0xff1b7f55;
    private static final int ERROR_RED = 0xffb42318;
    private static final int WARN_BG = 0xfffff8e6;
    private static final int WARN_STROKE = 0xfff0c36d;
    private static final int WARN_TEXT = 0xff6e4a06;

    private final boolean dark;
    private final Runnable backAction;
    private final String navigationScript;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final WebView portal;
    private WebView popup;

    private final LinearLayout nativeRoot;
    private final TextView stepPill;
    private final TextView headerTitle;
    private final TextView modeToggle;
    private final TextView logoutBtn;
    private final LinearLayout stepDotsRow;
    private final FrameLayout bodyHost;
    private final ScrollView bodyScroll;
    private final LinearLayout bodyContent;

    private boolean webFallbackVisible;
    private boolean disposed;
    private String activeScreen = "";
    private String lastCaptchaDataUrl = "";
    private int lastCaptchaSeq = -1;
    private String screenTitle = "Jalasiri Works Entry";
    private String lastProgressSignature = "";
    private String lastStatusShown = "";
    private String lastPopupShown = "";
    private boolean suppressWorkTypeChange;
    private boolean awaitingProgressPostback;
    private boolean awaitingSubmitResult;

    // Step 1: Dept Login refs
    private EditText deptUserInput;
    private EditText deptPassInput;
    private EditText deptCaptchaInput;
    private ImageView deptCaptchaImage;
    private ProgressBar deptCaptchaLoading;
    private TextView deptCaptchaStatus;
    private TextView deptErrorBanner;
    private TextView deptSubmitBtn;

    // Step 1: OTP refs
    private EditText otpInput;
    private TextView otpMessageText;
    private TextView otpErrorBanner;
    private TextView otpSubmitBtn;
    private TextView otpResendBtn;

    // Step 2: Connecting refs
    private TextView connectingTitle;
    private TextView connectingStep1Icon;
    private TextView connectingStep2Icon;
    private TextView connectingStep3Icon;
    private TextView connectingStep2Label;
    private TextView connectingStep3Label;

    // Step 2: GPM Login refs
    private TextView gpmUserText;
    private EditText gpmPassInput;
    private TextView gpmErrorBanner;
    private TextView gpmSubmitBtn;

    // Step 3: Progress Entry refs
    private Spinner workTypeSpinner;
    private final List<String> workTypeValues = new ArrayList<>();
    private final Map<String, EditText> editableFieldInputs = new LinkedHashMap<>();
    private final Map<String, TextView> backendFieldValues = new LinkedHashMap<>();
    private final Map<String, Spinner> extraSelects = new LinkedHashMap<>();
    private final Map<String, List<String>> extraSelectValues = new LinkedHashMap<>();
    private final Map<String, CheckBox> extraCheckBoxViews = new LinkedHashMap<>();
    private final Map<String, String> extraRadioSelections = new LinkedHashMap<>();
    private TextView progressStatusBanner;
    private TextView progressLastSubmitted;
    private CheckBox declarationCheckBox;
    private TextView progressSubmitBtn;
    private TextView progressSubmitHint;
    private boolean suppressCheckEvent;

    // Pending transient alert message from WebChromeClient.onJsAlert
    private String pendingAlertMessage = "";

    private final Runnable unknownTimeoutRunnable = () -> {
        if (disposed || webFallbackVisible) return;
        if ("connecting".equals(activeScreen) || activeScreen.isEmpty()) {
            renderErrorState("Taking longer than expected to load the official portal. You can retry or switch to the web view.");
        }
    };

    interface HubHandoffListener {
        void onHubReady(WebView authenticatedWeb, String hubJson);
    }

    private final Runnable openHub;
    private final HubHandoffListener hubHandoff;
    private boolean handingOff;
    private boolean handedOffWeb;

    JalasiriPortal(Context context, boolean dark, Runnable backAction) {
        this(context, dark, backAction, null, null, "Jalasiri Works Entry");
    }

    JalasiriPortal(Context context, boolean dark, Runnable backAction, Runnable openHub) {
        this(context, dark, backAction, openHub, null, "Jalasiri Works Entry");
    }

    JalasiriPortal(Context context, boolean dark, Runnable backAction, HubHandoffListener hubHandoff) {
        this(context, dark, backAction, hubHandoff == null ? null : () -> hubHandoff.onHubReady(null, ""), hubHandoff, "Jalasiri Works Entry");
    }

    JalasiriPortal(Context context, boolean dark, Runnable backAction, HubHandoffListener hubHandoff, String customTitle) {
        this(context, dark, backAction, hubHandoff == null ? null : () -> hubHandoff.onHubReady(null, ""), hubHandoff, customTitle);
    }

    private JalasiriPortal(Context context, boolean dark, Runnable backAction, Runnable openHub, HubHandoffListener hubHandoff) {
        this(context, dark, backAction, openHub, hubHandoff, "Jalasiri Works Entry");
    }

    private JalasiriPortal(Context context, boolean dark, Runnable backAction, Runnable openHub, HubHandoffListener hubHandoff, String customTitle) {
        super(context);
        this.openHub = openHub;
        this.hubHandoff = hubHandoff;
        this.dark = dark;
        this.backAction = backAction;
        if (customTitle != null && !customTitle.trim().isEmpty()) {
            this.screenTitle = customTitle.trim();
        }
        this.navigationScript = readScript(context);
        PortalSession.init(context);

        portal = createWebView();
        // Keep WebView full-size underneath native UI so DOM layout and canvas CAPTCHA rendering work reliably.
        addView(portal, new LayoutParams(-1, -1));

        nativeRoot = new LinearLayout(context);
        nativeRoot.setOrientation(LinearLayout.VERTICAL);
        nativeRoot.setBackgroundColor(pageBg());
        nativeRoot.setClickable(true);
        nativeRoot.setFocusable(true);

        // Deep blue header matching approved mockups
        LinearLayout header = new LinearLayout(context);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setBackgroundColor(dark ? 0xff102c52 : OFFICIAL_BLUE);
        header.setPadding(dp(8), dp(12), dp(14), dp(12));

        TextView backBtn = text("‹", 30, Color.WHITE, true);
        backBtn.setGravity(Gravity.CENTER);
        backBtn.setContentDescription("Back");
        backBtn.setOnClickListener(v -> handleBack());
        header.addView(backBtn, new LinearLayout.LayoutParams(dp(40), dp(42)));

        LinearLayout titleCol = new LinearLayout(context);
        titleCol.setOrientation(LinearLayout.VERTICAL);
        titleCol.setPadding(dp(4), 0, dp(8), 0);
        TextView appSub = text("Demand Register", 12, 0xffd7e5fb, false);
        titleCol.addView(appSub);
        headerTitle = text(screenTitle, 19, Color.WHITE, true);
        titleCol.addView(headerTitle);
        header.addView(titleCol, new LinearLayout.LayoutParams(0, -2, 1));

        stepPill = text("Step 1 of 3", 12, Color.WHITE, true);
        stepPill.setPadding(dp(10), dp(4), dp(10), dp(4));
        stepPill.setBackground(rounded(0x33ffffff, 0, 14));
        header.addView(stepPill, new LinearLayout.LayoutParams(-2, -2));

        nativeRoot.addView(header, new LinearLayout.LayoutParams(-1, -2));

        // Subtle secondary utility strip with step progress dots + backup "Open Web Page" switch
        LinearLayout topStrip = new LinearLayout(context);
        topStrip.setOrientation(LinearLayout.HORIZONTAL);
        topStrip.setGravity(Gravity.CENTER_VERTICAL);
        topStrip.setPadding(dp(16), dp(10), dp(14), dp(6));

        stepDotsRow = new LinearLayout(context);
        stepDotsRow.setOrientation(LinearLayout.HORIZONTAL);
        stepDotsRow.setGravity(Gravity.CENTER_VERTICAL);
        topStrip.addView(stepDotsRow, new LinearLayout.LayoutParams(0, -2, 1));

        modeToggle = text("Open Web Page", 12, dark ? 0xff9ec5ff : OFFICIAL_BLUE, true);
        modeToggle.setPadding(dp(10), dp(5), dp(10), dp(5));
        modeToggle.setBackground(rounded(dark ? 0xff22334d : 0xffe4eefc, dark ? 0xff3b5b8a : 0xffbfd4f2, 12));
        modeToggle.setOnClickListener(v -> toggleWebFallback(!webFallbackVisible));
        topStrip.addView(modeToggle, new LinearLayout.LayoutParams(-2, -2));

        logoutBtn = text("Logout", 12, ERROR_RED, true);
        logoutBtn.setPadding(dp(10), dp(5), dp(10), dp(5));
        logoutBtn.setBackground(rounded(dark ? 0xff421c19 : 0xfffdecea, dark ? 0xff7b2f28 : 0xfff5c2bd, 12));
        logoutBtn.setVisibility(View.VISIBLE);
        logoutBtn.setOnClickListener(v -> confirmLogout());
        LinearLayout.LayoutParams lbp = new LinearLayout.LayoutParams(-2, -2);
        lbp.leftMargin = dp(8);
        topStrip.addView(logoutBtn, lbp);

        nativeRoot.addView(topStrip, new LinearLayout.LayoutParams(-1, -2));

        bodyHost = new FrameLayout(context);
        bodyScroll = new ScrollView(context);
        bodyScroll.setFillViewport(true);
        bodyContent = new LinearLayout(context);
        bodyContent.setOrientation(LinearLayout.VERTICAL);
        bodyContent.setPadding(dp(16), dp(6), dp(16), dp(22));
        bodyScroll.addView(bodyContent, new FrameLayout.LayoutParams(-1, -2));
        bodyHost.addView(bodyScroll, new LayoutParams(-1, -1));
        nativeRoot.addView(bodyHost, new LinearLayout.LayoutParams(-1, 0, 1));

        addView(nativeRoot, new LayoutParams(-1, -1));

        String initialUrl = openHub == null ? PortalSession.initialJalasiriUrl() : PortalSession.initialHubUrl();
        renderConnectingScreen(
                PortalSession.isGpmLoggedIn() ? "opening_progress"
                        : (PortalSession.isPrimaryLoggedIn() ? "opening_gpm" : "opening_login"),
                PortalSession.isPrimaryLoggedIn() ? "Resuming your ePanchayat session..." : "Connecting to Telangana ePanchayat...");
        scheduleUnknownTimeout(25000);
        portal.loadUrl(initialUrl);
    }

    private void confirmLogout() {
        new AlertDialog.Builder(getContext())
                .setTitle("Logout")
                .setMessage("Log out from the official ePanchayat session? This also logs out ePanchayat Site.")
                .setPositiveButton("Logout", (d, w) -> performLogout())
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void performLogout() {
        if (webVisibleSafe()) toggleWebFallback(false);
        activeScreen = "";
        lastProgressSignature = "";
        lastStatusShown = "";
        lastPopupShown = "";
        awaitingSubmitResult = false;
        pendingAlertMessage = "";
        logoutBtn.setVisibility(View.VISIBLE);
        renderConnectingScreen("opening_login", "Logging out safely...");
        portal.loadUrl(PortalSession.LOGOUT_URL);
        mainHandler.postDelayed(() -> PortalSession.clear(getContext(), () -> mainHandler.post(() -> {
            if (disposed) return;
            portal.loadUrl(PortalSession.START_URL);
            scheduleUnknownTimeout(25000);
        })), 700);
    }

    private boolean webVisibleSafe() {
        return webFallbackVisible;
    }

    private void handleBack() {
        if (webFallbackVisible) {
            toggleWebFallback(false);
            return;
        }
        if (backAction != null) backAction.run();
    }

    boolean handleSystemBack() {
        if (webFallbackVisible) {
            toggleWebFallback(false);
            return true;
        }
        return false;
    }

    private void toggleWebFallback(boolean showWeb) {
        webFallbackVisible = showWeb;
        if (showWeb) {
            bodyHost.setVisibility(View.GONE);
            nativeRoot.setBackgroundColor(Color.TRANSPARENT);
            nativeRoot.getLayoutParams().height = ViewGroup.LayoutParams.WRAP_CONTENT;
            nativeRoot.requestLayout();
            nativeRoot.post(() -> {
                if (!webFallbackVisible || disposed) return;
                LayoutParams webParams = (LayoutParams) portal.getLayoutParams();
                webParams.topMargin = nativeRoot.getHeight();
                portal.setLayoutParams(webParams);
                if (popup != null) {
                    LayoutParams popParams = (LayoutParams) popup.getLayoutParams();
                    popParams.topMargin = nativeRoot.getHeight();
                    popup.setLayoutParams(popParams);
                }
            });
            portal.setVisibility(View.VISIBLE);
            modeToggle.setText("Native View");
            stepDotsRow.setVisibility(View.INVISIBLE);
        } else {
            LayoutParams webParams = (LayoutParams) portal.getLayoutParams();
            webParams.topMargin = 0;
            portal.setLayoutParams(webParams);
            if (popup != null) {
                LayoutParams popParams = (LayoutParams) popup.getLayoutParams();
                popParams.topMargin = 0;
                popup.setLayoutParams(popParams);
            }
            nativeRoot.getLayoutParams().height = ViewGroup.LayoutParams.MATCH_PARENT;
            nativeRoot.setBackgroundColor(pageBg());
            nativeRoot.requestLayout();
            bodyHost.setVisibility(View.VISIBLE);
            stepDotsRow.setVisibility(View.VISIBLE);
            modeToggle.setText("Open Web Page");
            requestBridgeEmit();
        }
    }

    private WebView createWebView() {
        WebView web = new WebView(getContext());
        PortalSession.configureCookies(web);
        web.getSettings().setJavaScriptEnabled(true);
        web.getSettings().setDomStorageEnabled(true);
        web.getSettings().setAllowFileAccess(false);
        web.getSettings().setAllowContentAccess(false);
        web.getSettings().setUseWideViewPort(true);
        web.getSettings().setLoadWithOverviewMode(false);
        web.getSettings().setBuiltInZoomControls(true);
        web.getSettings().setDisplayZoomControls(false);
        web.getSettings().setSupportMultipleWindows(true);
        web.getSettings().setJavaScriptCanOpenWindowsAutomatically(true);
        web.addJavascriptInterface(new Bridge(), "JalasiriBridge");
        web.setWebViewClient(new WebViewClient() {
            @Override public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                return !JalasiriRoute.allowed(request.getUrl().toString());
            }

            @Override public void onPageStarted(WebView view, String url, Bitmap icon) {
                if (!JalasiriRoute.allowed(url) && !"about:blank".equals(url)) {
                    view.stopLoading();
                    view.loadUrl("about:blank");
                }
            }

            @Override public void onPageFinished(WebView view, String url) {
                if (disposed || !JalasiriRoute.allowed(url)) return;
                PanchayatReportStyle.applyPortalHeadings(view);
                injectBridge(view);
            }

            @Override public void onReceivedError(WebView view, WebResourceRequest request, WebResourceError error) {
                if (disposed || !request.isForMainFrame()) return;
                mainHandler.post(() -> {
                    if (disposed || webFallbackVisible) return;
                    renderErrorState("Unable to load the official portal. Please check your internet connection and retry.");
                });
            }
        });
        web.setWebChromeClient(new WebChromeClient() {
            @Override public boolean onCreateWindow(WebView view, boolean dialog, boolean userGesture, Message result) {
                if (!JalasiriRoute.allowed(view.getUrl()) || popup != null) return false;
                popup = createWebView();
                addView(popup, 1, new LayoutParams(-1, -1));
                ((WebView.WebViewTransport) result.obj).setWebView(popup);
                result.sendToTarget();
                return true;
            }

            @Override public void onCloseWindow(WebView view) {
                if (view != popup) return;
                popup = null;
                disposeWebView(view);
            }

            @Override public boolean onJsAlert(WebView view, String url, String message, JsResult result) {
                result.confirm();
                if (disposed) return true;
                String msg = message == null ? "" : message.trim();
                mainHandler.post(() -> {
                    if (disposed) return;
                    pendingAlertMessage = msg;
                    showAlertMessageInCurrentScreen(msg);
                    if (!msg.isEmpty() && !msg.equals(lastPopupShown)) {
                        lastPopupShown = msg;
                        new AlertDialog.Builder(getContext())
                                .setTitle("Official Portal Message")
                                .setMessage(msg)
                                .setPositiveButton("OK", (d, w) -> {
                                    lastPopupShown = "";
                                    requestBridgeEmit();
                                })
                                .setOnCancelListener(d -> {
                                    lastPopupShown = "";
                                    requestBridgeEmit();
                                })
                                .show();
                    }
                    // Re-check DOM shortly after alert dismisses (e.g. OTP field or updated status appears right after alert).
                    mainHandler.postDelayed(JalasiriPortal.this::requestBridgeEmit, 300);
                    mainHandler.postDelayed(JalasiriPortal.this::requestBridgeEmit, 850);
                });
                return true;
            }

            @Override public boolean onShowFileChooser(WebView view, android.webkit.ValueCallback<android.net.Uri[]> callback,
                                                     WebChromeClient.FileChooserParams params) {
                if (disposed || !(getContext() instanceof MainActivity)) {
                    callback.onReceiveValue(null);
                    return false;
                }
                return ((MainActivity) getContext()).openWebFileChooser(callback, params);
            }

            @Override public boolean onJsConfirm(WebView view, String url, String message, JsResult result) {
                if (disposed) {
                    result.cancel();
                    return true;
                }
                new AlertDialog.Builder(getContext())
                        .setTitle("Confirm")
                        .setMessage(message == null ? "" : message)
                        .setPositiveButton("OK", (d, w) -> result.confirm())
                        .setNegativeButton("Cancel", (d, w) -> result.cancel())
                        .setOnCancelListener(d -> result.cancel())
                        .show();
                return true;
            }
        });
        return web;
    }

    private void showAlertMessageInCurrentScreen(String msg) {
        if (msg.isEmpty()) return;
        if ("dept_login".equals(activeScreen) && deptErrorBanner != null) {
            showBanner(deptErrorBanner, msg, true);
            setBusyButton(deptSubmitBtn, true, "Generate OTP to Login");
        } else if ("otp".equals(activeScreen) && otpErrorBanner != null) {
            showBanner(otpErrorBanner, msg, true);
            setBusyButton(otpSubmitBtn, true, "Verify & Continue");
        } else if ("gpm_login".equals(activeScreen) && gpmErrorBanner != null) {
            showBanner(gpmErrorBanner, msg, true);
            setBusyButton(gpmSubmitBtn, true, "Continue to Progress Entry");
        } else if ("progress_entry".equals(activeScreen) && progressStatusBanner != null) {
            boolean success = msg.toLowerCase().contains("success") || msg.toLowerCase().contains("saved")
                    || msg.toLowerCase().contains("submitted");
            showBanner(progressStatusBanner, msg, !success);
            awaitingSubmitResult = false;
        }
    }

    private void injectBridge(WebView view) {
        if (disposed || navigationScript.isEmpty()) return;
        view.evaluateJavascript((openHub == null ? "" : "window.epanchayatLoginOnly=true;") + navigationScript, null);
    }

    private void requestBridgeEmit() {
        if (disposed) return;
        WebView target = activeWebView();
        target.evaluateJavascript("if(window.jalasiriEmitNow){window.jalasiriEmitNow();}", null);
    }

    private WebView activeWebView() {
        return popup != null ? popup : portal;
    }

    private void scheduleUnknownTimeout(long delayMs) {
        mainHandler.removeCallbacks(unknownTimeoutRunnable);
        mainHandler.postDelayed(unknownTimeoutRunnable, delayMs);
    }

    private final class Bridge {
        @JavascriptInterface
        public void onState(String json) {
            mainHandler.post(() -> {
                if (disposed) return;
                handleStateJson(json);
            });
        }
    }

    private void handleStateJson(String raw) {
        if (raw == null || raw.isEmpty()) return;
        try {
            JSONObject state = new JSONObject(raw);
            String screen = state.optString("screen", "");
            if (screen.isEmpty()) return;
            if (!"connecting".equals(screen)) {
                mainHandler.removeCallbacks(unknownTimeoutRunnable);
            }
            switch (screen) {
                case "hub_ready":
                    if (openHub != null && !handingOff && TlrRoute.official(activeWebView().getUrl())) {
                        handingOff = true;
                        PortalSession.markPrimaryLoggedIn(getContext(), "epanchayat");
                        if (hubHandoff != null) {
                            WebView liveWeb = detachActiveWebForHandoff();
                            hubHandoff.onHubReady(liveWeb, state.optString("hubPayload", ""));
                        } else {
                            openHub.run();
                        }
                    }
                    break;
                case "dept_login":
                    PortalSession.resetFlags(getContext());
                    logoutBtn.setVisibility(View.VISIBLE);
                    onDeptLoginState(state);
                    break;
                case "otp":
                    PortalSession.resetFlags(getContext());
                    logoutBtn.setVisibility(View.VISIBLE);
                    onOtpState(state);
                    break;
                case "connecting":
                    String step = state.optString("step", "");
                    if ("opening_gpm".equals(step) || "opening_menu".equals(step) || "opening_progress".equals(step)) {
                        PortalSession.markPrimaryLoggedIn(getContext(), openHub == null ? "jalasiri" : "epanchayat");
                        logoutBtn.setVisibility(View.VISIBLE);
                    }
                    onConnectingState(state);
                    break;
                case "gpm_login":
                    PortalSession.markPrimaryLoggedIn(getContext(), openHub == null ? "jalasiri" : "epanchayat");
                    logoutBtn.setVisibility(View.VISIBLE);
                    onGpmLoginState(state);
                    break;
                case "progress_entry":
                    PortalSession.markGpmLoggedIn(getContext(), openHub == null ? "jalasiri" : "epanchayat");
                    logoutBtn.setVisibility(View.VISIBLE);
                    onProgressEntryState(state);
                    maybeShowWebsitePopup(state.optJSONObject("popup"));
                    break;
                default:
                    break;
            }
        } catch (Exception ignored) {}
    }

    private void maybeShowWebsitePopup(JSONObject pop) {
        if (pop == null) return;
        String title = pop.optString("title", "Official Portal Message");
        String msg = pop.optString("message", "").trim();
        if (msg.isEmpty() || msg.equals(lastPopupShown)) return;
        lastPopupShown = msg;
        awaitingSubmitResult = false;
        new AlertDialog.Builder(getContext())
                .setTitle(title)
                .setMessage(msg)
                .setPositiveButton("OK", (d, w) -> {
                    lastPopupShown = "";
                    activeWebView().evaluateJavascript("window.jalasiriActions && window.jalasiriActions.dismissPopup()", null);
                })
                .setOnCancelListener(d -> {
                    lastPopupShown = "";
                    activeWebView().evaluateJavascript("window.jalasiriActions && window.jalasiriActions.dismissPopup()", null);
                })
                .show();
    }

    private void updateStepChrome(int stepNumber, String titleText) {
        int total = openHub == null ? 3 : 2;
        if (openHub != null) stepNumber = "otp".equals(activeScreen) ? 2 : 1;
        stepPill.setText("Step " + stepNumber + " of " + total);
        headerTitle.setText(openHub == null ? titleText : "ePanchayat Site");
        stepDotsRow.removeAllViews();
        for (int i = 1; i <= total; i++) {
            TextView dot = text(i < stepNumber ? "✓" : String.valueOf(i), 11, Color.WHITE, true);
            dot.setGravity(Gravity.CENTER);
            int bgColor = i < stepNumber ? SUCCESS_GREEN : (i == stepNumber ? OFFICIAL_BLUE : 0xffb8c6db);
            dot.setBackground(rounded(bgColor, 0, 12));
            LinearLayout.LayoutParams dpParams = new LinearLayout.LayoutParams(dp(22), dp(22));
            stepDotsRow.addView(dot, dpParams);
            if (i < total) {
                View line = new View(getContext());
                line.setBackgroundColor(i < stepNumber ? SUCCESS_GREEN : 0xffcbd7e8);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(26), dp(2));
                lp.setMargins(dp(4), 0, dp(4), 0);
                stepDotsRow.addView(line, lp);
            }
        }
    }

    // ------------------------------------------------------------------
    // Step 1A: Department Login (Username + Password + Live CAPTCHA)
    // ------------------------------------------------------------------
    private void onDeptLoginState(JSONObject state) {
        String captchaDataUrl = state.optString("captchaDataUrl", "");
        boolean captchaLoading = state.optBoolean("captchaLoading", false);
        boolean captchaSynced = state.optBoolean("captchaSynced", false);
        int captchaSeq = state.optInt("captchaSeq", 0);
        String error = state.optString("error", "");
        if (error.isEmpty() && !pendingAlertMessage.isEmpty() && "dept_login".equals(activeScreen)) {
            error = pendingAlertMessage;
        }
        String username = state.optString("username", "");

        if (!"dept_login".equals(activeScreen)) {
            pendingAlertMessage = "";
            activeScreen = "dept_login";
            lastCaptchaDataUrl = "";
            lastCaptchaSeq = -1;
            updateStepChrome(1, screenTitle);
            bodyContent.removeAllViews();

            addOfficialBadge(bodyContent);

            LinearLayout card = createCard(bodyContent);
            card.addView(sectionHeading("Department Login"));
            TextView sub = text("Sign in to Telangana ePanchayat", 13, mutedText(), false);
            sub.setPadding(0, dp(2), 0, dp(14));
            card.addView(sub);

            deptErrorBanner = createBanner();
            card.addView(deptErrorBanner);

            card.addView(fieldLabel("User Name"));
            deptUserInput = createTextInput("Enter user name", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS, false);
            if (!username.isEmpty()) deptUserInput.setText(username);
            card.addView(deptUserInput, spacedParams(dp(4), dp(12)));

            card.addView(fieldLabel("Password"));
            FrameLayout passWrap = createPasswordInput("Enter password");
            deptPassInput = (EditText) passWrap.getTag();
            card.addView(passWrap, spacedParams(dp(4), dp(12)));

            LinearLayout capHeader = new LinearLayout(getContext());
            capHeader.setOrientation(LinearLayout.HORIZONTAL);
            capHeader.setGravity(Gravity.CENTER_VERTICAL);
            capHeader.addView(fieldLabel("Security Code (CAPTCHA)"), new LinearLayout.LayoutParams(0, -2, 1));
            deptCaptchaStatus = text("Syncing...", 10, mutedText(), true);
            deptCaptchaStatus.setPadding(dp(7), dp(2), dp(7), dp(2));
            deptCaptchaStatus.setBackground(rounded(dark ? 0xff22334d : 0xffeef4fd, 0, 8));
            capHeader.addView(deptCaptchaStatus);
            card.addView(capHeader);

            LinearLayout capRow = new LinearLayout(getContext());
            capRow.setOrientation(LinearLayout.HORIZONTAL);
            capRow.setGravity(Gravity.CENTER_VERTICAL);

            FrameLayout capBox = new FrameLayout(getContext());
            capBox.setBackground(rounded(Color.WHITE, 0xffc7d4e6, 10));
            capBox.setPadding(dp(8), dp(6), dp(8), dp(6));
            deptCaptchaImage = new ImageView(getContext());
            deptCaptchaImage.setScaleType(ImageView.ScaleType.FIT_CENTER);
            capBox.addView(deptCaptchaImage, new FrameLayout.LayoutParams(-1, dp(48)));
            deptCaptchaLoading = new ProgressBar(getContext());
            capBox.addView(deptCaptchaLoading, new FrameLayout.LayoutParams(dp(26), dp(26), Gravity.CENTER));
            capRow.addView(capBox, new LinearLayout.LayoutParams(0, dp(60), 1));

            TextView refreshBtn = text("↻", 24, OFFICIAL_BLUE, true);
            refreshBtn.setGravity(Gravity.CENTER);
            refreshBtn.setContentDescription("Refresh Captcha");
            refreshBtn.setBackground(rounded(dark ? 0xff22334d : 0xffe4eefc, dark ? 0xff3b5b8a : 0xffbfd4f2, 30));
            refreshBtn.setOnClickListener(v -> {
                lastCaptchaDataUrl = "";
                lastCaptchaSeq = -1;
                deptCaptchaLoading.setVisibility(View.VISIBLE);
                deptCaptchaImage.setVisibility(View.INVISIBLE);
                if (deptCaptchaStatus != null) {
                    deptCaptchaStatus.setText("Refreshing...");
                    deptCaptchaStatus.setTextColor(mutedText());
                    deptCaptchaStatus.setBackground(rounded(dark ? 0xff22334d : 0xffeef4fd, 0, 8));
                }
                deptCaptchaInput.setText("");
                activeWebView().evaluateJavascript("window.jalasiriActions && window.jalasiriActions.refreshCaptcha()", null);
            });
            LinearLayout.LayoutParams rParams = new LinearLayout.LayoutParams(dp(50), dp(50));
            rParams.leftMargin = dp(10);
            capRow.addView(refreshBtn, rParams);
            card.addView(capRow, spacedParams(dp(6), dp(12)));

            card.addView(fieldLabel("Enter Captcha"));
            deptCaptchaInput = createTextInput("Type characters above", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS, false);
            card.addView(deptCaptchaInput, spacedParams(dp(4), dp(16)));

            deptSubmitBtn = createPrimaryButton("Generate OTP to Login");
            deptSubmitBtn.setOnClickListener(v -> submitDeptLogin());
            card.addView(deptSubmitBtn, new LinearLayout.LayoutParams(-1, dp(50)));

            String nextHint = openHub == null
                    ? "After OTP verification, GP Monitoring New opens automatically."
                    : "After OTP verification, " + screenTitle + " opens automatically.";
            TextView hint = text(nextHint, 12, mutedText(), false);
            hint.setGravity(Gravity.CENTER);
            hint.setPadding(dp(8), dp(14), dp(8), 0);
            bodyContent.addView(hint);
            bodyScroll.scrollTo(0, 0);
        }

        if (captchaLoading) {
            deptCaptchaLoading.setVisibility(View.VISIBLE);
            deptCaptchaImage.setVisibility(View.INVISIBLE);
            if (deptCaptchaStatus != null) {
                deptCaptchaStatus.setText("Syncing...");
                deptCaptchaStatus.setTextColor(mutedText());
                deptCaptchaStatus.setBackground(rounded(dark ? 0xff22334d : 0xffeef4fd, 0, 8));
            }
        } else if (!captchaDataUrl.isEmpty() && (!captchaDataUrl.equals(lastCaptchaDataUrl) || captchaSeq != lastCaptchaSeq)) {
            Bitmap bmp = decodeDataUrl(captchaDataUrl);
            if (bmp != null) {
                lastCaptchaDataUrl = captchaDataUrl;
                lastCaptchaSeq = captchaSeq;
                deptCaptchaImage.setImageBitmap(bmp);
                deptCaptchaImage.setVisibility(View.VISIBLE);
                deptCaptchaLoading.setVisibility(View.GONE);
                if (deptCaptchaStatus != null) {
                    deptCaptchaStatus.setText(captchaSynced ? "● Synced" : "Ready");
                    deptCaptchaStatus.setTextColor(captchaSynced ? SUCCESS_GREEN : OFFICIAL_BLUE);
                    deptCaptchaStatus.setBackground(rounded(captchaSynced ? 0xffe4f5ec : 0xffeef4fd, 0, 8));
                }
            }
        } else if (!captchaLoading && captchaDataUrl.isEmpty()) {
            deptCaptchaLoading.setVisibility(View.GONE);
            if (deptCaptchaStatus != null) {
                deptCaptchaStatus.setText("Tap ↻ to retry");
                deptCaptchaStatus.setTextColor(ERROR_RED);
                deptCaptchaStatus.setBackground(rounded(0xfffdecea, 0, 8));
            }
        }
        if (!error.isEmpty()) {
            showBanner(deptErrorBanner, error, true);
            setBusyButton(deptSubmitBtn, true, "Generate OTP to Login");
            if (error.toLowerCase().contains("captcha") && deptCaptchaInput != null) {
                deptCaptchaInput.setText("");
            }
        } else if (state.optBoolean("hasExtraControls", false)) {
            showBanner(deptErrorBanner, "Additional login field detected on the portal. Tap 'Open Web Page' above to verify.", false);
        }
    }

    private void submitDeptLogin() {
        String user = deptUserInput.getText().toString().trim();
        String pass = deptPassInput.getText().toString();
        String captcha = deptCaptchaInput.getText().toString().trim();
        if (user.isEmpty() || pass.isEmpty() || captcha.isEmpty()) {
            showBanner(deptErrorBanner, "Please enter User Name, Password, and Captcha.", true);
            return;
        }
        pendingAlertMessage = "";
        deptErrorBanner.setVisibility(View.GONE);
        setBusyButton(deptSubmitBtn, false, "Generating OTP...");
        String js = "window.jalasiriActions && window.jalasiriActions.submitDeptLogin("
                + JSONObject.quote(user) + ","
                + JSONObject.quote(pass) + ","
                + JSONObject.quote(captcha) + ")";
        activeWebView().evaluateJavascript(js, null);
    }

    // ------------------------------------------------------------------
    // Step 1B: OTP Verification
    // ------------------------------------------------------------------
    private void onOtpState(JSONObject state) {
        String message = state.optString("message", "Enter the OTP sent to your registered mobile number.");
        String error = state.optString("error", "");
        if (error.isEmpty() && !pendingAlertMessage.isEmpty() && "otp".equals(activeScreen)) {
            error = pendingAlertMessage;
        }
        int maxLength = Math.max(4, Math.min(10, state.optInt("maxLength", 6)));
        boolean resendAvailable = state.optBoolean("resendAvailable", false);

        if (!"otp".equals(activeScreen)) {
            pendingAlertMessage = "";
            activeScreen = "otp";
            updateStepChrome(1, "Jalasiri Works Entry");
            bodyContent.removeAllViews();

            addOfficialBadge(bodyContent);

            LinearLayout card = createCard(bodyContent);
            card.addView(sectionHeading("Verify OTP"));
            otpMessageText = text(message, 13, mutedText(), false);
            otpMessageText.setPadding(0, dp(2), 0, dp(14));
            card.addView(otpMessageText);

            otpErrorBanner = createBanner();
            card.addView(otpErrorBanner);

            card.addView(fieldLabel("One-Time Password (OTP)"));
            otpInput = createTextInput("Enter OTP", InputType.TYPE_CLASS_NUMBER, false);
            otpInput.setGravity(Gravity.CENTER);
            otpInput.setTextSize(22);
            otpInput.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
            otpInput.setLetterSpacing(0.35f);
            otpInput.setFilters(new InputFilter[]{new InputFilter.LengthFilter(maxLength)});
            card.addView(otpInput, spacedParams(dp(6), dp(16)));

            otpSubmitBtn = createPrimaryButton("Verify & Continue");
            otpSubmitBtn.setOnClickListener(v -> submitOtp());
            card.addView(otpSubmitBtn, new LinearLayout.LayoutParams(-1, dp(50)));

            LinearLayout linksRow = new LinearLayout(getContext());
            linksRow.setOrientation(LinearLayout.HORIZONTAL);
            linksRow.setGravity(Gravity.CENTER);
            linksRow.setPadding(0, dp(14), 0, 0);

            otpResendBtn = text("Resend OTP", 13, dark ? 0xff9ec5ff : OFFICIAL_BLUE, true);
            otpResendBtn.setPadding(dp(12), dp(6), dp(12), dp(6));
            otpResendBtn.setVisibility(resendAvailable ? View.VISIBLE : View.GONE);
            otpResendBtn.setOnClickListener(v ->
                    activeWebView().evaluateJavascript("window.jalasiriActions && window.jalasiriActions.resendOtp()", null));
            linksRow.addView(otpResendBtn);

            TextView backLogin = text("Back to Login", 13, dark ? 0xff9ec5ff : OFFICIAL_BLUE, true);
            backLogin.setPadding(dp(12), dp(6), dp(12), dp(6));
            backLogin.setOnClickListener(v -> {
                activeScreen = "";
                renderConnectingScreen("opening_login", "Reloading Department Login...");
                portal.loadUrl(START_URL);
            });
            linksRow.addView(backLogin);
            card.addView(linksRow);

            TextView hint = text(openHub == null ? "After login, GP Monitoring New opens automatically." : "After OTP verification, ePanchayat Site opens automatically.", 12, mutedText(), false);
            hint.setGravity(Gravity.CENTER);
            hint.setPadding(dp(8), dp(14), dp(8), 0);
            bodyContent.addView(hint);
            bodyScroll.scrollTo(0, 0);
        } else {
            otpMessageText.setText(message);
            otpResendBtn.setVisibility(resendAvailable ? View.VISIBLE : View.GONE);
        }

        if (!error.isEmpty()) {
            showBanner(otpErrorBanner, error, true);
            setBusyButton(otpSubmitBtn, true, "Verify & Continue");
        }
    }

    private void submitOtp() {
        String code = otpInput.getText().toString().trim();
        if (code.length() < 4) {
            showBanner(otpErrorBanner, "Please enter the valid OTP.", true);
            return;
        }
        pendingAlertMessage = "";
        otpErrorBanner.setVisibility(View.GONE);
        setBusyButton(otpSubmitBtn, false, "Verifying OTP...");
        activeWebView().evaluateJavascript(
                "window.jalasiriActions && window.jalasiriActions.submitOtp(" + JSONObject.quote(code) + ")", null);
    }

    // ------------------------------------------------------------------
    // Step 2A: Connecting / Auto-navigation Checklist
    // ------------------------------------------------------------------
    private void onConnectingState(JSONObject state) {
        String step = state.optString("step", "opening_login");
        String label = state.optString("label", "Connecting...");
        if (!"connecting".equals(activeScreen)) {
            renderConnectingScreen(step, label);
        } else {
            updateConnectingChecklist(step, label);
        }
        scheduleUnknownTimeout(25000);
    }

    private void renderConnectingScreen(String step, String label) {
        activeScreen = "connecting";
        int stepNum = "opening_login".equals(step) ? 1 : 2;
        updateStepChrome(stepNum, "Jalasiri Works Entry");
        bodyContent.removeAllViews();

        LinearLayout card = createCard(bodyContent);
        card.setGravity(Gravity.CENTER_HORIZONTAL);
        card.setPadding(dp(20), dp(28), dp(20), dp(24));

        ProgressBar spinner = new ProgressBar(getContext());
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(dp(44), dp(44));
        sp.gravity = Gravity.CENTER_HORIZONTAL;
        sp.bottomMargin = dp(16);
        card.addView(spinner, sp);

        connectingTitle = sectionHeading(label);
        connectingTitle.setGravity(Gravity.CENTER);
        connectingTitle.setPadding(0, 0, 0, dp(18));
        card.addView(connectingTitle);

        if (openHub != null) return;

        LinearLayout list = new LinearLayout(getContext());
        list.setOrientation(LinearLayout.VERTICAL);
        connectingStep1Icon = addChecklistRow(list, "Department Login Verified");
        connectingStep2Icon = addChecklistRow(list, "Opening GP Monitoring New...");
        connectingStep2Label = (TextView) ((LinearLayout) list.getChildAt(1)).getChildAt(1);
        connectingStep3Icon = addChecklistRow(list, "Loading Progress Entry");
        connectingStep3Label = (TextView) ((LinearLayout) list.getChildAt(2)).getChildAt(1);
        card.addView(list, new LinearLayout.LayoutParams(-1, -2));

        TextView note = text("No browser switching needed — connecting securely in the background.", 12, mutedText(), false);
        note.setGravity(Gravity.CENTER);
        note.setPadding(dp(10), dp(16), dp(10), 0);
        bodyContent.addView(note);

        updateConnectingChecklist(step, label);
    }

    private TextView addChecklistRow(LinearLayout parent, String labelText) {
        LinearLayout row = new LinearLayout(getContext());
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(6), 0, dp(6));

        TextView icon = text("○", 15, 0xff9aa8bc, true);
        icon.setGravity(Gravity.CENTER);
        row.addView(icon, new LinearLayout.LayoutParams(dp(26), dp(26)));

        TextView label = text(labelText, 14, primaryText(), false);
        label.setPadding(dp(8), 0, 0, 0);
        row.addView(label, new LinearLayout.LayoutParams(0, -2, 1));
        parent.addView(row);
        return icon;
    }

    private void updateConnectingChecklist(String step, String label) {
        if (connectingTitle == null) return;
        connectingTitle.setText(label);
        if (openHub != null) return;
        if ("opening_login".equals(step)) {
            updateStepChrome(1, "Jalasiri Works Entry");
            setChecklistIcon(connectingStep1Icon, "active");
            setChecklistIcon(connectingStep2Icon, "pending");
            setChecklistIcon(connectingStep3Icon, "pending");
            connectingStep2Label.setText("Open GP Monitoring New");
            connectingStep3Label.setText("Loading Progress Entry");
        } else if ("opening_gpm".equals(step)) {
            updateStepChrome(2, "Jalasiri Works Entry");
            setChecklistIcon(connectingStep1Icon, "done");
            setChecklistIcon(connectingStep2Icon, "active");
            setChecklistIcon(connectingStep3Icon, "pending");
            connectingStep2Label.setText("Opening GP Monitoring New...");
            connectingStep3Label.setText("Loading Progress Entry");
        } else {
            updateStepChrome(2, "Jalasiri Works Entry");
            setChecklistIcon(connectingStep1Icon, "done");
            setChecklistIcon(connectingStep2Icon, "done");
            setChecklistIcon(connectingStep3Icon, "active");
            connectingStep2Label.setText("GP Monitoring New Connected");
            connectingStep3Label.setText(label);
        }
    }

    private void setChecklistIcon(TextView icon, String status) {
        if ("done".equals(status)) {
            icon.setText("✓");
            icon.setTextColor(Color.WHITE);
            icon.setBackground(rounded(SUCCESS_GREEN, 0, 14));
        } else if ("active".equals(status)) {
            icon.setText("●");
            icon.setTextColor(OFFICIAL_BLUE);
            icon.setBackground(rounded(0xffe1ecfc, OFFICIAL_BLUE, 14));
        } else {
            icon.setText("○");
            icon.setTextColor(0xff9aa8bc);
            icon.setBackground(null);
        }
    }

    // ------------------------------------------------------------------
    // Step 2B: Secondary GP Monitoring Login
    // ------------------------------------------------------------------
    private void onGpmLoginState(JSONObject state) {
        String username = state.optString("username", "");
        String error = state.optString("error", "");
        if (error.isEmpty() && !pendingAlertMessage.isEmpty() && "gpm_login".equals(activeScreen)) {
            error = pendingAlertMessage;
        }

        if (!"gpm_login".equals(activeScreen)) {
            pendingAlertMessage = "";
            activeScreen = "gpm_login";
            updateStepChrome(2, "Jalasiri Works Entry");
            bodyContent.removeAllViews();

            LinearLayout card = createCard(bodyContent);
            card.addView(sectionHeading("GP Monitoring Login"));
            TextView sub = text("Confirm password to enter portal", 13, mutedText(), false);
            sub.setPadding(0, dp(2), 0, dp(14));
            card.addView(sub);

            gpmErrorBanner = createBanner();
            card.addView(gpmErrorBanner);

            card.addView(fieldLabel("User Name"));
            LinearLayout userBox = new LinearLayout(getContext());
            userBox.setOrientation(LinearLayout.HORIZONTAL);
            userBox.setGravity(Gravity.CENTER_VERTICAL);
            userBox.setPadding(dp(12), dp(12), dp(12), dp(12));
            userBox.setBackground(rounded(readOnlyBg(), 0xffd2dce9, 10));
            TextView lock = text("🔒", 14, mutedText(), false);
            userBox.addView(lock);
            gpmUserText = text(username.isEmpty() ? "Pre-filled User ID" : username, 14, primaryText(), true);
            gpmUserText.setPadding(dp(8), 0, dp(8), 0);
            userBox.addView(gpmUserText, new LinearLayout.LayoutParams(0, -2, 1));
            TextView prefilled = text("Pre-filled", 11, mutedText(), true);
            prefilled.setPadding(dp(8), dp(3), dp(8), dp(3));
            prefilled.setBackground(rounded(dark ? 0xff364152 : 0xffe0e8f3, 0, 10));
            userBox.addView(prefilled);
            card.addView(userBox, spacedParams(dp(4), dp(14)));

            card.addView(fieldLabel("Password"));
            FrameLayout passWrap = createPasswordInput("Enter password");
            gpmPassInput = (EditText) passWrap.getTag();
            card.addView(passWrap, spacedParams(dp(4), dp(16)));

            gpmSubmitBtn = createPrimaryButton("Continue to Progress Entry");
            gpmSubmitBtn.setOnClickListener(v -> submitGpmLogin());
            card.addView(gpmSubmitBtn, new LinearLayout.LayoutParams(-1, dp(50)));

            LinearLayout info = new LinearLayout(getContext());
            info.setOrientation(LinearLayout.HORIZONTAL);
            info.setGravity(Gravity.CENTER_VERTICAL);
            info.setPadding(dp(12), dp(10), dp(12), dp(10));
            info.setBackground(rounded(dark ? 0xff1e2d44 : 0xffe3eefc, dark ? 0xff34507a : 0xffc0d6f4, 12));
            TextView infoText = text("Next: Automatically navigates to Water Conservation Works → Progress Entry",
                    12, dark ? 0xffbfd7fa : OFFICIAL_BLUE_DARK, false);
            info.addView(infoText);
            LinearLayout.LayoutParams ip = new LinearLayout.LayoutParams(-1, -2);
            ip.topMargin = dp(12);
            bodyContent.addView(info, ip);
            bodyScroll.scrollTo(0, 0);
        } else if (!username.isEmpty()) {
            gpmUserText.setText(username);
        }

        if (!error.isEmpty()) {
            showBanner(gpmErrorBanner, error, true);
            setBusyButton(gpmSubmitBtn, true, "Continue to Progress Entry");
        } else if (state.optBoolean("hasExtraControls", false)) {
            showBanner(gpmErrorBanner, "Additional login field detected on the portal. Tap 'Open Web Page' above to verify.", false);
        }
    }

    private void submitGpmLogin() {
        String pass = gpmPassInput.getText().toString();
        if (pass.isEmpty()) {
            showBanner(gpmErrorBanner, "Please enter your password.", true);
            return;
        }
        pendingAlertMessage = "";
        gpmErrorBanner.setVisibility(View.GONE);
        setBusyButton(gpmSubmitBtn, false, "Signing in...");
        activeWebView().evaluateJavascript(
                "window.jalasiriActions && window.jalasiriActions.submitGpmLogin(" + JSONObject.quote(pass) + ")", null);
    }

    // ------------------------------------------------------------------
    // Step 3: Native Jalasiri Progress Entry (Dynamic for all 5 Work Types)
    // ------------------------------------------------------------------
    private void onProgressEntryState(JSONObject state) {
        String selectedType = state.optString("selectedWorkType", "");
        JSONArray fieldsArr = state.optJSONArray("fields");
        JSONArray extraFieldsArr = state.optJSONArray("extraFields");
        JSONArray extraCheckArr = state.optJSONArray("extraCheckboxes");
        StringBuilder sig = new StringBuilder(selectedType).append("|")
                .append(state.optString("sectionTitle", "")).append("|")
                .append(state.optString("target", "")).append("|")
                .append(state.optString("submitLabel", "")).append("|");
        if (fieldsArr != null) {
            for (int i = 0; i < fieldsArr.length(); i++) {
                JSONObject f = fieldsArr.optJSONObject(i);
                if (f != null) {
                    sig.append(f.optString("key", f.optString("id")))
                            .append(":").append(f.optString("label"))
                            .append(":").append(f.optBoolean("readOnly"))
                            .append(":").append(f.optInt("maxLength", 6))
                            .append(",");
                }
            }
        }
        sig.append("|X|");
        if (extraFieldsArr != null) {
            for (int i = 0; i < extraFieldsArr.length(); i++) {
                JSONObject f = extraFieldsArr.optJSONObject(i);
                if (f != null) {
                    sig.append(f.optString("key", f.optString("id")))
                            .append(":").append(f.optString("kind"))
                            .append(":").append(f.optString("label"))
                            .append(":").append(f.optInt("maxLength", 0))
                            .append(",");
                }
            }
        }
        sig.append("|C|");
        if (extraCheckArr != null) {
            for (int i = 0; i < extraCheckArr.length(); i++) {
                JSONObject c = extraCheckArr.optJSONObject(i);
                if (c != null) {
                    sig.append(c.optString("key", c.optString("id")))
                            .append(":").append(c.optString("label"))
                            .append(",");
                }
            }
        }
        String signature = sig.toString();
        boolean needsFullRender = !"progress_entry".equals(activeScreen)
                || !signature.equals(lastProgressSignature)
                || awaitingProgressPostback;

        if (needsFullRender) {
            boolean wasAwaitingSubmit = awaitingSubmitResult;
            awaitingProgressPostback = false;
            awaitingSubmitResult = false;
            activeScreen = "progress_entry";
            lastProgressSignature = signature;
            renderProgressEntryScreen(state, wasAwaitingSubmit);
        } else {
            updateProgressLiveValues(state);
        }
    }

    private void renderProgressEntryScreen(JSONObject state, boolean wasAwaitingSubmit) {
        updateStepChrome(3, "Jalasiri Progress Entry");
        bodyContent.removeAllViews();
        editableFieldInputs.clear();
        backendFieldValues.clear();
        extraSelects.clear();
        extraSelectValues.clear();
        extraCheckBoxViews.clear();
        extraRadioSelections.clear();

        String meta = state.optString("meta", "");
        if (!meta.isEmpty()) {
            TextView metaCard = text(meta, 12, dark ? 0xffc7d9f5 : OFFICIAL_BLUE_DARK, true);
            metaCard.setPadding(dp(12), dp(9), dp(12), dp(9));
            metaCard.setBackground(rounded(dark ? 0xff1e2d44 : 0xffeaf2fd, dark ? 0xff34507a : 0xffc9daf2, 12));
            LinearLayout.LayoutParams mp = new LinearLayout.LayoutParams(-1, -2);
            mp.bottomMargin = dp(10);
            bodyContent.addView(metaCard, mp);
        }

        progressStatusBanner = createBanner();
        bodyContent.addView(progressStatusBanner);
        String status = state.optString("statusMessage", "");
        if (status.isEmpty() && !pendingAlertMessage.isEmpty()) {
            status = pendingAlertMessage;
        }
        if (!status.isEmpty()) {
            lastStatusShown = status;
            boolean ok = status.toLowerCase().contains("success") || status.toLowerCase().contains("saved")
                    || status.toLowerCase().contains("submitted");
            showBanner(progressStatusBanner, status, !ok);
            if (wasAwaitingSubmit && !status.equals(lastPopupShown)) {
                lastPopupShown = status;
                new AlertDialog.Builder(getContext())
                        .setTitle(ok ? "Submitted Successfully" : "Portal Response")
                        .setMessage(status)
                        .setPositiveButton("OK", (d, w) -> lastPopupShown = "")
                        .setOnCancelListener(d -> lastPopupShown = "")
                        .show();
            }
        }

        // Work Type selector card
        LinearLayout wtCard = createCard(bodyContent);
        wtCard.addView(fieldLabel("Work Type"));
        workTypeValues.clear();
        List<String> wtLabels = new ArrayList<>();
        JSONArray wtArr = state.optJSONArray("workTypes");
        String selectedType = state.optString("selectedWorkType", "");
        int selectedIndex = 0;
        if (wtArr != null) {
            for (int i = 0; i < wtArr.length(); i++) {
                JSONObject item = wtArr.optJSONObject(i);
                if (item == null) continue;
                String val = item.optString("value", "");
                String lbl = item.optString("label", val);
                if (val.equals(selectedType)) selectedIndex = workTypeValues.size();
                workTypeValues.add(val);
                wtLabels.add(lbl);
            }
        }
        workTypeSpinner = new Spinner(getContext());
        ArrayAdapter<String> adapter = new ArrayAdapter<String>(getContext(),
                android.R.layout.simple_spinner_item, wtLabels) {
            @Override public View getView(int position, View convertView, ViewGroup parent) {
                View v = super.getView(position, convertView, parent);
                if (v instanceof TextView) {
                    TextView tv = (TextView) v;
                    tv.setTextColor(primaryText());
                    tv.setTextSize(15);
                    tv.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
                    tv.setSingleLine(false);
                    tv.setPadding(dp(4), dp(4), dp(4), dp(4));
                }
                return v;
            }

            @Override public View getDropDownView(int position, View convertView, ViewGroup parent) {
                View v = super.getDropDownView(position, convertView, parent);
                if (v instanceof TextView) {
                    TextView tv = (TextView) v;
                    tv.setTextColor(primaryText());
                    tv.setBackgroundColor(cardBg());
                    tv.setTextSize(14);
                    tv.setPadding(dp(14), dp(12), dp(14), dp(12));
                }
                return v;
            }
        };
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        suppressWorkTypeChange = true;
        workTypeSpinner.setAdapter(adapter);
        if (!wtLabels.isEmpty()) workTypeSpinner.setSelection(selectedIndex);
        workTypeSpinner.setBackground(rounded(inputBg(), inputStroke(), 10));
        workTypeSpinner.setPadding(dp(10), dp(8), dp(10), dp(8));
        workTypeSpinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                if (suppressWorkTypeChange) {
                    suppressWorkTypeChange = false;
                    return;
                }
                if (position < 0 || position >= workTypeValues.size()) return;
                String chosen = workTypeValues.get(position);
                if (chosen.equals(selectedType)) return;
                pendingAlertMessage = "";
                awaitingProgressPostback = true;
                activeWebView().evaluateJavascript(
                        "window.jalasiriActions && window.jalasiriActions.selectWorkType(" + JSONObject.quote(chosen) + ")",
                        null);
            }

            @Override public void onNothingSelected(AdapterView<?> parent) {}
        });
        wtCard.addView(workTypeSpinner, spacedParams(dp(6), 0));

        // If no work type chosen yet, show simple guidance card
        JSONArray fieldsArr = state.optJSONArray("fields");
        JSONArray extraFieldsArr = state.optJSONArray("extraFields");
        JSONArray extraCheckArr = state.optJSONArray("extraCheckboxes");
        boolean hasAnyExtra = (extraFieldsArr != null && extraFieldsArr.length() > 0)
                || (extraCheckArr != null && extraCheckArr.length() > 0);
        if ((selectedType.isEmpty() || fieldsArr == null || fieldsArr.length() == 0) && !hasAnyExtra) {
            LinearLayout empty = createCard(bodyContent);
            TextView tip = text("Select a Work Type above to load its progress entry fields.", 14, mutedText(), false);
            tip.setGravity(Gravity.CENTER);
            tip.setPadding(dp(8), dp(14), dp(8), dp(14));
            empty.addView(tip);
            bodyScroll.scrollTo(0, 0);
            return;
        }

        // Target card
        String target = state.optString("target", "");
        if (!target.isEmpty()) {
            LinearLayout targetCard = new LinearLayout(getContext());
            targetCard.setOrientation(LinearLayout.HORIZONTAL);
            targetCard.setGravity(Gravity.CENTER_VERTICAL);
            targetCard.setPadding(dp(16), dp(13), dp(16), dp(13));
            targetCard.setBackground(rounded(dark ? 0xff1e2f48 : 0xffdfeafb, dark ? 0xff365682 : 0xffbed3f2, 14));
            TextView tLabel = text("Target", 15, dark ? 0xffd5e6ff : OFFICIAL_BLUE_DARK, true);
            targetCard.addView(tLabel, new LinearLayout.LayoutParams(0, -2, 1));
            TextView tVal = text(target, 24, dark ? Color.WHITE : OFFICIAL_BLUE, true);
            targetCard.addView(tVal);
            LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(-1, -2);
            tp.bottomMargin = dp(10);
            bodyContent.addView(targetCard, tp);
        }

        // Split fields into Editable vs Backend Read-Only (matches approved mockup!)
        List<JSONObject> editable = new ArrayList<>();
        List<JSONObject> backend = new ArrayList<>();
        if (fieldsArr != null) {
            for (int i = 0; i < fieldsArr.length(); i++) {
                JSONObject f = fieldsArr.optJSONObject(i);
                if (f == null) continue;
                if (f.optBoolean("readOnly", false)) backend.add(f);
                else editable.add(f);
            }
        }

        if (!editable.isEmpty()) {
            LinearLayout editCard = createCard(bodyContent);
            TextView heading = sectionHeading("Enter Progress (Editable)");
            heading.setTextSize(15);
            heading.setPadding(0, 0, 0, dp(6));
            editCard.addView(heading);
            for (int i = 0; i < editable.size(); i++) {
                JSONObject f = editable.get(i);
                addEditableFieldRow(editCard, f, i < editable.size() - 1);
            }
        }

        if (!backend.isEmpty()) {
            LinearLayout lockCard = new LinearLayout(getContext());
            lockCard.setOrientation(LinearLayout.VERTICAL);
            lockCard.setPadding(dp(16), dp(14), dp(16), dp(12));
            lockCard.setBackground(rounded(readOnlyBg(), dark ? 0xff33435a : 0xffcfdceb, 16));
            LinearLayout.LayoutParams lcp = new LinearLayout.LayoutParams(-1, -2);
            lcp.bottomMargin = dp(10);
            bodyContent.addView(lockCard, lcp);

            TextView lockHead = text("🔒  Updated from Backend (Read-Only)", 14, dark ? 0xffd5e4f8 : 0xff29384e, true);
            lockHead.setPadding(0, 0, 0, dp(6));
            lockCard.addView(lockHead);
            for (int i = 0; i < backend.size(); i++) {
                JSONObject f = backend.get(i);
                addReadOnlyFieldRow(lockCard, f, i < backend.size() - 1);
            }
        }

        // Dynamic Portal-Change Card: renders ANY new inputs, selects, textareas or radio groups added on the live site!
        if (extraFieldsArr != null && extraFieldsArr.length() > 0) {
            TextView changeNote = text("ℹ  Additional fields detected from the live portal — verify carefully before submitting.",
                    12, dark ? 0xfff8dfa4 : WARN_TEXT, false);
            changeNote.setPadding(dp(12), dp(9), dp(12), dp(9));
            changeNote.setBackground(rounded(dark ? 0xff3b3018 : WARN_BG, dark ? 0xff705926 : WARN_STROKE, 12));
            LinearLayout.LayoutParams cnp = new LinearLayout.LayoutParams(-1, -2);
            cnp.bottomMargin = dp(8);
            bodyContent.addView(changeNote, cnp);

            LinearLayout extraCard = createCard(bodyContent);
            TextView extraHead = sectionHeading("Additional Portal Fields");
            extraHead.setTextSize(15);
            extraHead.setPadding(0, 0, 0, dp(8));
            extraCard.addView(extraHead);
            for (int i = 0; i < extraFieldsArr.length(); i++) {
                JSONObject ef = extraFieldsArr.optJSONObject(i);
                if (ef == null) continue;
                addDynamicExtraField(extraCard, ef);
            }
        }

        // Helper note box
        String helperNote = state.optString("helperNote", "");
        if (!helperNote.isEmpty()) {
            TextView noteBox = text("ℹ  " + helperNote, 12, dark ? 0xfff8dfa4 : WARN_TEXT, false);
            noteBox.setPadding(dp(12), dp(10), dp(12), dp(10));
            noteBox.setBackground(rounded(dark ? 0xff3b3018 : WARN_BG, dark ? 0xff705926 : WARN_STROKE, 12));
            LinearLayout.LayoutParams np = new LinearLayout.LayoutParams(-1, -2);
            np.bottomMargin = dp(8);
            bodyContent.addView(noteBox, np);
        }

        // Last submitted date
        String lastSub = state.optString("lastSubmitted", "");
        progressLastSubmitted = text(lastSub, 12, mutedText(), false);
        progressLastSubmitted.setPadding(dp(4), dp(2), dp(4), dp(8));
        progressLastSubmitted.setVisibility(lastSub.isEmpty() ? View.GONE : View.VISIBLE);
        bodyContent.addView(progressLastSubmitted);

        // Any extra checkboxes detected dynamically on the live website
        if (extraCheckArr != null && extraCheckArr.length() > 0) {
            for (int i = 0; i < extraCheckArr.length(); i++) {
                JSONObject cb = extraCheckArr.optJSONObject(i);
                if (cb == null) continue;
                String cbKey = cb.optString("key", cb.optString("id", ""));
                if (cbKey.isEmpty()) continue;
                LinearLayout cbCard = createCard(bodyContent);
                cbCard.setPadding(dp(12), dp(10), dp(14), dp(10));
                CheckBox extraCb = new CheckBox(getContext());
                extraCb.setText(cb.optString("label", cbKey));
                extraCb.setTextSize(13);
                extraCb.setTextColor(primaryText());
                extraCb.setEnabled(!cb.optBoolean("disabled", false));
                suppressCheckEvent = true;
                extraCb.setChecked(cb.optBoolean("checked", false));
                suppressCheckEvent = false;
                extraCb.setOnCheckedChangeListener((bv, isChecked) -> {
                    if (suppressCheckEvent) return;
                    activeWebView().evaluateJavascript(
                            "window.jalasiriActions && window.jalasiriActions.setCheckboxValue("
                                    + JSONObject.quote(cbKey) + "," + isChecked + ")", null);
                });
                cbCard.addView(extraCb, new LinearLayout.LayoutParams(-1, -2));
                extraCheckBoxViews.put(cbKey, extraCb);
            }
        }

        // Declaration checkbox card
        boolean hasDecl = state.optBoolean("hasDeclaration", false);
        String declText = state.optString("declarationText", "");
        boolean declChecked = state.optBoolean("declarationChecked", false);
        if (hasDecl) {
            LinearLayout declCard = createCard(bodyContent);
            declCard.setPadding(dp(12), dp(12), dp(14), dp(12));
            declarationCheckBox = new CheckBox(getContext());
            declarationCheckBox.setText(declText);
            declarationCheckBox.setTextSize(13);
            declarationCheckBox.setTextColor(primaryText());
            suppressCheckEvent = true;
            declarationCheckBox.setChecked(declChecked);
            suppressCheckEvent = false;
            declarationCheckBox.setOnCheckedChangeListener((buttonView, isChecked) -> {
                if (suppressCheckEvent) return;
                updateSubmitButtonState(isChecked);
                activeWebView().evaluateJavascript(
                        "window.jalasiriActions && window.jalasiriActions.setDeclarationChecked(" + isChecked + ")",
                        null);
            });
            declCard.addView(declarationCheckBox, new LinearLayout.LayoutParams(-1, -2));
        } else {
            declarationCheckBox = null;
        }

        // Submit button
        String submitLabel = state.optString("submitLabel", "Submit");
        boolean submitEnabled = state.optBoolean("submitEnabled", false) && (!hasDecl || declChecked);
        progressSubmitBtn = createPrimaryButton(submitLabel);
        progressSubmitBtn.setOnClickListener(v -> submitProgress());
        bodyContent.addView(progressSubmitBtn, new LinearLayout.LayoutParams(-1, dp(50)));

        progressSubmitHint = text("Tick the declaration checkbox to enable Submit", 12, mutedText(), false);
        progressSubmitHint.setGravity(Gravity.CENTER);
        progressSubmitHint.setPadding(dp(6), dp(6), dp(6), dp(6));
        bodyContent.addView(progressSubmitHint);

        updateSubmitButtonState(submitEnabled);
        bodyScroll.scrollTo(0, 0);
    }

    private void addDynamicExtraField(LinearLayout parent, JSONObject field) {
        String key = field.optString("key", field.optString("id", ""));
        String kind = field.optString("kind", "input");
        String lbl = field.optString("label", key);
        if (key.isEmpty()) return;

        parent.addView(fieldLabel(lbl));
        if ("select".equals(kind)) {
            JSONArray opts = field.optJSONArray("options");
            List<String> values = new ArrayList<>();
            List<String> names = new ArrayList<>();
            String selected = field.optString("value", "");
            int selIdx = 0;
            if (opts != null) {
                for (int i = 0; i < opts.length(); i++) {
                    JSONObject o = opts.optJSONObject(i);
                    if (o == null) continue;
                    String v = o.optString("value", "");
                    if (v.equals(selected)) selIdx = values.size();
                    values.add(v);
                    names.add(o.optString("label", v));
                }
            }
            Spinner sp = new Spinner(getContext());
            ArrayAdapter<String> ad = new ArrayAdapter<>(getContext(), android.R.layout.simple_spinner_item, names);
            ad.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
            sp.setAdapter(ad);
            if (!names.isEmpty()) sp.setSelection(selIdx);
            sp.setEnabled(!field.optBoolean("readOnly", false));
            sp.setBackground(rounded(inputBg(), inputStroke(), 10));
            sp.setPadding(dp(10), dp(8), dp(10), dp(8));
            final boolean[] initial = {true};
            sp.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
                @Override public void onItemSelected(AdapterView<?> p, View v, int pos, long id) {
                    if (initial[0]) {
                        initial[0] = false;
                        return;
                    }
                    if (pos < 0 || pos >= values.size()) return;
                    if (field.optBoolean("hasPostBack", false)) awaitingProgressPostback = true;
                    activeWebView().evaluateJavascript(
                            "window.jalasiriActions && window.jalasiriActions.setSelectValue("
                                    + JSONObject.quote(key) + "," + JSONObject.quote(values.get(pos)) + ")", null);
                }

                @Override public void onNothingSelected(AdapterView<?> p) {}
            });
            parent.addView(sp, spacedParams(dp(4), dp(12)));
            extraSelects.put(key, sp);
            extraSelectValues.put(key, values);
        } else if ("radio".equals(kind)) {
            JSONArray opts = field.optJSONArray("options");
            RadioGroup rg = new RadioGroup(getContext());
            if (opts != null) {
                for (int i = 0; i < opts.length(); i++) {
                    JSONObject o = opts.optJSONObject(i);
                    if (o == null) continue;
                    String optVal = o.optString("value", o.optString("id", ""));
                    RadioButton rb = new RadioButton(getContext());
                    rb.setText(o.optString("label", optVal));
                    rb.setTextColor(primaryText());
                    rb.setTextSize(13);
                    rb.setEnabled(!o.optBoolean("disabled", false));
                    rb.setId(View.generateViewId());
                    rb.setTag(optVal);
                    rg.addView(rb);
                    if (o.optBoolean("checked", false)) {
                        rg.check(rb.getId());
                        extraRadioSelections.put(key, optVal);
                    }
                }
            }
            rg.setOnCheckedChangeListener((group, checkedId) -> {
                View checked = group.findViewById(checkedId);
                if (checked == null || checked.getTag() == null) return;
                String chosenVal = String.valueOf(checked.getTag());
                extraRadioSelections.put(key, chosenVal);
                activeWebView().evaluateJavascript(
                        "window.jalasiriActions && window.jalasiriActions.setRadioValue("
                                + JSONObject.quote(key) + "," + JSONObject.quote(chosenVal) + ")", null);
            });
            parent.addView(rg, spacedParams(dp(4), dp(12)));
        } else if ("textarea".equals(kind)) {
            int maxLen = Math.max(10, Math.min(2000, field.optInt("maxLength", 500)));
            EditText ta = createTextInput(field.optString("placeholder", ""),
                    InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE, false);
            ta.setSingleLine(false);
            ta.setMinLines(2);
            ta.setText(field.optString("value", ""));
            ta.setEnabled(!field.optBoolean("readOnly", false));
            ta.setFilters(new InputFilter[]{new InputFilter.LengthFilter(maxLen)});
            ta.addTextChangedListener(new TextWatcher() {
                @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
                @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
                @Override public void afterTextChanged(Editable s) {
                    activeWebView().evaluateJavascript(
                            "window.jalasiriActions && window.jalasiriActions.setFieldValue("
                                    + JSONObject.quote(key) + "," + JSONObject.quote(s.toString()) + ")", null);
                }
            });
            parent.addView(ta, spacedParams(dp(4), dp(12)));
            editableFieldInputs.put(key, ta);
        } else {
            String it = field.optString("inputType", "text");
            int androidType = "number".equals(it) ? InputType.TYPE_CLASS_NUMBER
                    : ("email".equals(it) ? InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS
                    : ("tel".equals(it) ? InputType.TYPE_CLASS_PHONE : InputType.TYPE_CLASS_TEXT));
            int maxLen = Math.max(1, Math.min(200, field.optInt("maxLength", 120)));
            EditText et = createTextInput(field.optString("placeholder", ""), androidType, false);
            et.setText(field.optString("value", ""));
            et.setEnabled(!field.optBoolean("readOnly", false));
            et.setFilters(new InputFilter[]{new InputFilter.LengthFilter(maxLen)});
            et.addTextChangedListener(new TextWatcher() {
                @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
                @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
                @Override public void afterTextChanged(Editable s) {
                    activeWebView().evaluateJavascript(
                            "window.jalasiriActions && window.jalasiriActions.setFieldValue("
                                    + JSONObject.quote(key) + "," + JSONObject.quote(s.toString()) + ")", null);
                }
            });
            parent.addView(et, spacedParams(dp(4), dp(12)));
            editableFieldInputs.put(key, et);
        }
    }

    private void addEditableFieldRow(LinearLayout parent, JSONObject field, boolean addDivider) {
        String id = field.optString("id", "");
        String labelText = field.optString("label", "");
        String value = field.optString("value", "");
        int maxLen = Math.max(1, Math.min(10, field.optInt("maxLength", 6)));

        LinearLayout row = new LinearLayout(getContext());
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(8), 0, dp(8));

        TextView lbl = text(labelText, 13, primaryText(), false);
        lbl.setPadding(0, 0, dp(10), 0);
        row.addView(lbl, new LinearLayout.LayoutParams(0, -2, 1));

        EditText input = createTextInput("", InputType.TYPE_CLASS_NUMBER, false);
        input.setText(value);
        input.setGravity(Gravity.CENTER);
        input.setTextSize(15);
        input.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        input.setFilters(new InputFilter[]{new InputFilter.LengthFilter(maxLen)});
        input.setPadding(dp(8), dp(8), dp(8), dp(8));
        input.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override public void afterTextChanged(Editable s) {
                if (id.isEmpty()) return;
                String js = "window.jalasiriActions && window.jalasiriActions.setFieldValue("
                        + JSONObject.quote(id) + "," + JSONObject.quote(s.toString()) + ")";
                activeWebView().evaluateJavascript(js, null);
            }
        });
        row.addView(input, new LinearLayout.LayoutParams(dp(78), dp(44)));
        parent.addView(row);
        if (!id.isEmpty()) editableFieldInputs.put(id, input);

        if (addDivider) {
            View div = new View(getContext());
            div.setBackgroundColor(dividerColor());
            parent.addView(div, new LinearLayout.LayoutParams(-1, dp(1)));
        }
    }

    private void addReadOnlyFieldRow(LinearLayout parent, JSONObject field, boolean addDivider) {
        String id = field.optString("id", "");
        String labelText = field.optString("label", "");
        String value = field.optString("value", "0");

        LinearLayout row = new LinearLayout(getContext());
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(7), 0, dp(7));

        TextView lbl = text(labelText, 13, dark ? 0xffc6d4e6 : 0xff344459, false);
        lbl.setPadding(0, 0, dp(10), 0);
        row.addView(lbl, new LinearLayout.LayoutParams(0, -2, 1));

        TextView valPill = text(value.isEmpty() ? "0" : value, 14, dark ? 0xffe4ecf7 : 0xff344459, true);
        valPill.setGravity(Gravity.CENTER);
        valPill.setMinWidth(dp(50));
        valPill.setPadding(dp(10), dp(5), dp(10), dp(5));
        valPill.setBackground(rounded(dark ? 0xff2c3a4f : 0xffe2eaf4, 0, 14));
        row.addView(valPill);
        parent.addView(row);
        if (!id.isEmpty()) backendFieldValues.put(id, valPill);

        if (addDivider) {
            View div = new View(getContext());
            div.setBackgroundColor(dark ? 0xff304056 : 0xffd7e2f0);
            parent.addView(div, new LinearLayout.LayoutParams(-1, dp(1)));
        }
    }

    private void updateProgressLiveValues(JSONObject state) {
        JSONArray fieldsArr = state.optJSONArray("fields");
        if (fieldsArr != null) {
            for (int i = 0; i < fieldsArr.length(); i++) {
                JSONObject f = fieldsArr.optJSONObject(i);
                if (f == null) continue;
                if (f.optBoolean("readOnly", false)) {
                    TextView pill = backendFieldValues.get(f.optString("id", ""));
                    if (pill != null) {
                        String val = f.optString("value", "0");
                        pill.setText(val.isEmpty() ? "0" : val);
                    }
                }
            }
        }
        String lastSub = state.optString("lastSubmitted", "");
        if (progressLastSubmitted != null && !lastSub.isEmpty()) {
            progressLastSubmitted.setText(lastSub);
            progressLastSubmitted.setVisibility(View.VISIBLE);
        }
        JSONArray extraCheckArr = state.optJSONArray("extraCheckboxes");
        if (extraCheckArr != null) {
            for (int i = 0; i < extraCheckArr.length(); i++) {
                JSONObject cb = extraCheckArr.optJSONObject(i);
                if (cb == null) continue;
                String cbKey = cb.optString("key", cb.optString("id", ""));
                CheckBox view = extraCheckBoxViews.get(cbKey);
                if (view != null) {
                    boolean checked = cb.optBoolean("checked", false);
                    if (view.isChecked() != checked) {
                        suppressCheckEvent = true;
                        view.setChecked(checked);
                        suppressCheckEvent = false;
                    }
                    view.setEnabled(!cb.optBoolean("disabled", false));
                }
            }
        }
        if (declarationCheckBox != null) {
            boolean checked = state.optBoolean("declarationChecked", false);
            if (declarationCheckBox.isChecked() != checked) {
                suppressCheckEvent = true;
                declarationCheckBox.setChecked(checked);
                suppressCheckEvent = false;
            }
            updateSubmitButtonState(checked && state.optBoolean("submitEnabled", checked));
        } else {
            updateSubmitButtonState(state.optBoolean("submitEnabled", false));
        }

        String status = state.optString("statusMessage", "");
        if (!status.isEmpty() && !status.equals(lastStatusShown)) {
            lastStatusShown = status;
            boolean ok = status.toLowerCase().contains("success") || status.toLowerCase().contains("saved")
                    || status.toLowerCase().contains("submitted");
            showBanner(progressStatusBanner, status, !ok);
            if (awaitingSubmitResult && !status.equals(lastPopupShown)) {
                lastPopupShown = status;
                new AlertDialog.Builder(getContext())
                        .setTitle(ok ? "Submitted Successfully" : "Portal Response")
                        .setMessage(status)
                        .setPositiveButton("OK", (d, w) -> lastPopupShown = "")
                        .setOnCancelListener(d -> lastPopupShown = "")
                        .show();
            }
            awaitingSubmitResult = false;
        }
    }

    private void updateSubmitButtonState(boolean enabled) {
        if (progressSubmitBtn == null) return;
        progressSubmitBtn.setEnabled(enabled);
        progressSubmitBtn.setBackground(rounded(enabled ? OFFICIAL_BLUE : (dark ? 0xff3b4656 : 0xffcfd8e3), 0, 25));
        progressSubmitBtn.setTextColor(enabled ? Color.WHITE : (dark ? 0xff8e9db2 : 0xff6e7f96));
        if (progressSubmitHint != null) {
            progressSubmitHint.setVisibility(enabled ? View.GONE : View.VISIBLE);
        }
    }

    private void submitProgress() {
        if (declarationCheckBox != null && !declarationCheckBox.isChecked()) {
            showBanner(progressStatusBanner, "Please tick the declaration checkbox before submitting.", true);
            return;
        }
        if (awaitingSubmitResult) return;
        try {
            JSONObject payload = new JSONObject();
            for (Map.Entry<String, EditText> entry : editableFieldInputs.entrySet()) {
                payload.put(entry.getKey(), entry.getValue().getText().toString().trim());
            }
            for (Map.Entry<String, Spinner> entry : extraSelects.entrySet()) {
                List<String> vals = extraSelectValues.get(entry.getKey());
                int pos = entry.getValue().getSelectedItemPosition();
                if (vals != null && pos >= 0 && pos < vals.size()) {
                    payload.put(entry.getKey(), vals.get(pos));
                }
            }
            for (Map.Entry<String, CheckBox> entry : extraCheckBoxViews.entrySet()) {
                payload.put(entry.getKey(), entry.getValue().isChecked());
            }
            for (Map.Entry<String, String> entry : extraRadioSelections.entrySet()) {
                payload.put(entry.getKey(), entry.getValue());
            }
            pendingAlertMessage = "";
            lastPopupShown = "";
            lastStatusShown = "";
            awaitingSubmitResult = true;
            setBusyButton(progressSubmitBtn, false, "Submitting...");
            String js = "window.jalasiriActions && window.jalasiriActions.submitProgress("
                    + JSONObject.quote(payload.toString()) + ")";
            activeWebView().evaluateJavascript(js, res -> {
                if (!"true".equals(res)) {
                    mainHandler.post(() -> {
                        if (disposed) return;
                        awaitingSubmitResult = false;
                        updateSubmitButtonState(declarationCheckBox == null || declarationCheckBox.isChecked());
                    });
                }
            });
        } catch (Exception ignored) {
            awaitingSubmitResult = false;
        }
    }

    // ------------------------------------------------------------------
    // Error / Recovery screen
    // ------------------------------------------------------------------
    private void renderErrorState(String message) {
        activeScreen = "error";
        bodyContent.removeAllViews();
        LinearLayout card = createCard(bodyContent);
        card.setGravity(Gravity.CENTER_HORIZONTAL);
        card.setPadding(dp(20), dp(24), dp(20), dp(20));

        card.addView(sectionHeading("Could Not Load Portal"));
        TextView msg = text(message, 13, mutedText(), false);
        msg.setGravity(Gravity.CENTER);
        msg.setPadding(0, dp(8), 0, dp(16));
        card.addView(msg);

        TextView retry = createPrimaryButton("Retry");
        retry.setOnClickListener(v -> {
            activeScreen = "";
            renderConnectingScreen("opening_login", "Connecting to Telangana ePanchayat...");
            scheduleUnknownTimeout(25000);
            portal.loadUrl(START_URL);
        });
        card.addView(retry, new LinearLayout.LayoutParams(-1, dp(48)));

        TextView webBtn = text("Open Web Page Instead", 13, dark ? 0xff9ec5ff : OFFICIAL_BLUE, true);
        webBtn.setGravity(Gravity.CENTER);
        webBtn.setPadding(dp(12), dp(12), dp(12), dp(4));
        webBtn.setOnClickListener(v -> toggleWebFallback(true));
        card.addView(webBtn);
    }

    // ------------------------------------------------------------------
    // Reusable Native UI Builders
    // ------------------------------------------------------------------
    private void addOfficialBadge(LinearLayout parent) {
        LinearLayout wrap = new LinearLayout(getContext());
        wrap.setGravity(Gravity.CENTER);
        wrap.setPadding(0, dp(2), 0, dp(12));
        TextView badge = text("🛡  Official ePanchayat Session", 12, dark ? 0xff93e0b8 : SUCCESS_GREEN, true);
        badge.setPadding(dp(12), dp(5), dp(12), dp(5));
        badge.setBackground(rounded(dark ? 0xff163326 : 0xffe4f5ec, 0, 14));
        wrap.addView(badge);
        parent.addView(wrap);
    }

    private LinearLayout createCard(LinearLayout parent) {
        LinearLayout card = new LinearLayout(getContext());
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(16), dp(16), dp(16), dp(16));
        card.setBackground(rounded(cardBg(), cardStroke(), 16));
        card.setElevation(dp(1));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.bottomMargin = dp(10);
        parent.addView(card, lp);
        return card;
    }

    private TextView createBanner() {
        TextView banner = text("", 13, ERROR_RED, false);
        banner.setPadding(dp(12), dp(9), dp(12), dp(9));
        banner.setVisibility(View.GONE);
        LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(-1, -2);
        bp.bottomMargin = dp(10);
        banner.setLayoutParams(bp);
        return banner;
    }

    private void showBanner(TextView banner, String message, boolean isError) {
        if (banner == null) return;
        banner.setText(message);
        if (isError) {
            banner.setTextColor(dark ? 0xffffb4ab : ERROR_RED);
            banner.setBackground(rounded(dark ? 0xff421c19 : 0xfffdecea, dark ? 0xff7b2f28 : 0xfff5c2bd, 10));
        } else {
            banner.setTextColor(dark ? 0xff93e0b8 : SUCCESS_GREEN);
            banner.setBackground(rounded(dark ? 0xff163326 : 0xffe4f5ec, dark ? 0xff275f44 : 0xffb3e3c9, 10));
        }
        banner.setVisibility(View.VISIBLE);
    }

    private TextView sectionHeading(String title) {
        return text(title, 18, primaryText(), true);
    }

    private TextView fieldLabel(String title) {
        TextView tv = text(title, 12, mutedText(), true);
        return tv;
    }

    private EditText createTextInput(String hint, int inputType, boolean password) {
        EditText input = new EditText(getContext());
        input.setHint(hint);
        input.setHintTextColor(dark ? 0xff7e8fa6 : 0xff8a99ad);
        input.setTextColor(primaryText());
        input.setTextSize(15);
        input.setInputType(inputType);
        if (password) input.setTransformationMethod(PasswordTransformationMethod.getInstance());
        input.setSingleLine(true);
        input.setPadding(dp(13), dp(12), dp(13), dp(12));
        input.setBackground(rounded(inputBg(), inputStroke(), 10));
        return input;
    }

    private FrameLayout createPasswordInput(String hint) {
        FrameLayout wrap = new FrameLayout(getContext());
        EditText input = createTextInput(hint, InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD, true);
        input.setPadding(dp(13), dp(12), dp(44), dp(12));
        wrap.addView(input, new FrameLayout.LayoutParams(-1, -2));

        final boolean[] shown = {false};
        TextView eye = text("👁", 16, mutedText(), false);
        eye.setGravity(Gravity.CENTER);
        eye.setContentDescription("Show or hide password");
        eye.setOnClickListener(v -> {
            shown[0] = !shown[0];
            int sel = input.getSelectionEnd();
            input.setTransformationMethod(shown[0] ? null : PasswordTransformationMethod.getInstance());
            if (sel >= 0) input.setSelection(Math.min(sel, input.getText().length()));
        });
        wrap.addView(eye, new FrameLayout.LayoutParams(dp(42), dp(44), Gravity.END | Gravity.CENTER_VERTICAL));
        wrap.setTag(input);
        return wrap;
    }

    private TextView createPrimaryButton(String label) {
        TextView btn = text(label, 15, Color.WHITE, true);
        btn.setGravity(Gravity.CENTER);
        btn.setBackground(rounded(OFFICIAL_BLUE, 0, 25));
        btn.setPadding(dp(16), dp(12), dp(16), dp(12));
        return btn;
    }

    private void setBusyButton(TextView btn, boolean enabled, String label) {
        if (btn == null) return;
        btn.setEnabled(enabled);
        btn.setText(label);
        btn.setBackground(rounded(enabled ? OFFICIAL_BLUE : 0xff7b97be, 0, 25));
        btn.setTextColor(Color.WHITE);
    }

    private LinearLayout.LayoutParams spacedParams(int top, int bottom) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = top;
        lp.bottomMargin = bottom;
        return lp;
    }

    private TextView text(String value, int sizeSp, int color, boolean bold) {
        TextView tv = new TextView(getContext());
        tv.setText(value);
        tv.setTextSize(sizeSp);
        tv.setTextColor(color);
        if (bold) tv.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        return tv;
    }

    private GradientDrawable rounded(int fill, int stroke, int radiusDp) {
        GradientDrawable gd = new GradientDrawable();
        gd.setColor(fill);
        gd.setCornerRadius(dp(radiusDp));
        if (stroke != 0) gd.setStroke(dp(1), stroke);
        return gd;
    }

    private int pageBg() { return dark ? 0xff101a28 : 0xffeef3fb; }
    private int cardBg() { return dark ? 0xff192538 : Color.WHITE; }
    private int cardStroke() { return dark ? 0xff293a54 : 0xffdce6f4; }
    private int inputBg() { return dark ? 0xff121c2b : Color.WHITE; }
    private int inputStroke() { return dark ? 0xff344a69 : 0xffc6d3e5; }
    private int readOnlyBg() { return dark ? 0xff1e2a3c : 0xfff1f5fa; }
    private int dividerColor() { return dark ? 0xff26364d : 0xffe8eef6; }
    private int primaryText() { return dark ? 0xffeef4fc : 0xff1a2433; }
    private int mutedText() { return dark ? 0xff9db0ca : 0xff5a6b82; }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private static Bitmap decodeDataUrl(String dataUrl) {
        try {
            int comma = dataUrl.indexOf(',');
            if (comma < 0) return null;
            byte[] decoded = Base64.decode(dataUrl.substring(comma + 1), Base64.DEFAULT);
            return BitmapFactory.decodeByteArray(decoded, 0, decoded.length);
        } catch (Exception malformed) {
            return null;
        }
    }

    private WebView detachActiveWebForHandoff() {
        WebView target = activeWebView();
        if (target == null) return null;
        handedOffWeb = (target == portal);
        target.removeJavascriptInterface("JalasiriBridge");
        if (target.getParent() instanceof ViewGroup) {
            ((ViewGroup) target.getParent()).removeView(target);
        }
        if (target == popup) popup = null;
        return target;
    }

    @Override protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        disposed = true;
        mainHandler.removeCallbacksAndMessages(null);
        if (popup != null) {
            disposeWebView(popup);
            popup = null;
        }
        if (!handedOffWeb) {
            disposeWebView(portal);
        }
    }

    private static void disposeWebView(WebView web) {
        web.stopLoading();
        web.removeJavascriptInterface("JalasiriBridge");
        if (web.getParent() instanceof ViewGroup) ((ViewGroup) web.getParent()).removeView(web);
        web.destroy();
    }

    private static String readScript(Context context) {
        try (InputStream input = context.getAssets().open("jalasiri-navigation.js");
                ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[4096];
            int count;
            while ((count = input.read(buffer)) != -1) output.write(buffer, 0, count);
            return new String(output.toByteArray(), StandardCharsets.UTF_8);
        } catch (IOException unavailable) {
            return "";
        }
    }
}
