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
import android.widget.HorizontalScrollView;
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
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

final class EpanchayatHub extends FrameLayout {
    private static final String START_URL = "https://epanchayat.telangana.gov.in/cs";
    private static final String HOME_URL = "https://epanchayat.telangana.gov.in/ihome";
    private static final int OFFICIAL_BLUE = 0xff174887;
    private static final int OFFICIAL_BLUE_DARK = 0xff11386b;
    private static final int SUCCESS_GREEN = 0xff1b7f55;
    private static final int ERROR_RED = 0xffb42318;
    private static final int WARN_TEXT = 0xff8a5300;
    private static final int WARN_BG = 0xfffff3d6;

    private final boolean dark;
    private final Runnable backAction;
    private final Runnable openJalasiriAction;
    private final Runnable restartLogin;
    private final String bridgeScript;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final WebView web;
    private WebView popup;

    private final LinearLayout nativeRoot;
    private final LinearLayout headerBar;
    private final TextView headerTitle;
    private final TextView headerSub;
    private final TextView headerRightBtn;
    private final LinearLayout leafActionStrip;
    private final FrameLayout bodyHost;
    private final ScrollView bodyScroll;
    private final LinearLayout bodyContent;

    private boolean webVisible;
    private boolean disposed;
    private boolean restartingLogin;
    private String activeScreen = "";
    private String lastCaptchaUrl = "";
    private String pendingAlert = "";
    private String currentModuleTitle = "";
    private String currentMenuUrl = "";
    private String lastNativePageSignature = "";
    private String lastPopupShown = "";
    private JSONObject lastHubState;
    private JSONObject lastDashboard;
    private final Deque<MenuFrame> menuStack = new ArrayDeque<>();
    private String searchQuery = "";
    private String hubFilter = "all";
    private String selectedHeadingTab = "";
    private String selectedLeafTab = "all";
    private JSONObject lastNativePage;
    private boolean suppressYearChange;

    // Form input references
    private EditText loginUser;
    private EditText loginPass;
    private EditText loginCaptcha;
    private ImageView captchaImg;
    private ProgressBar captchaSpinner;
    private TextView loginError;
    private TextView loginBtn;

    private EditText otpInput;
    private TextView otpMsg;
    private TextView otpError;
    private TextView otpBtn;
    private TextView otpResend;

    private EditText secPass;
    private TextView secUser;
    private TextView secError;
    private TextView secBtn;

    private LinearLayout menuGridHost;

    private static final class MenuFrame {
        final String title;
        final JSONArray items;
        MenuFrame(String title, JSONArray items) {
            this.title = title;
            this.items = items;
        }
    }

    private final Runnable loadTimeout = () -> {
        if (disposed || webVisible) return;
        if ("connecting".equals(activeScreen) || activeScreen.isEmpty()) {
            renderError("Taking longer than expected to load ePanchayat. You can retry or tap Open Web.");
        }
    };

    EpanchayatHub(Context context, boolean dark, Runnable backAction, Runnable openJalasiriAction, Runnable restartLogin) {
        this(context, dark, backAction, openJalasiriAction, restartLogin, null, "");
    }

    EpanchayatHub(Context context, boolean dark, Runnable backAction, Runnable openJalasiriAction,
                  Runnable restartLogin, WebView handedOffWeb, String initialHubJson) {
        super(context);
        this.dark = dark;
        this.backAction = backAction;
        this.openJalasiriAction = openJalasiriAction;
        this.restartLogin = restartLogin;
        this.bridgeScript = readAsset(context, "epanchayat-hub.js");
        PortalSession.init(context);

        if (handedOffWeb != null) {
            web = configureWebView(handedOffWeb);
        } else {
            web = createWebView();
        }
        addView(web, new LayoutParams(-1, -1));

        nativeRoot = new LinearLayout(context);
        nativeRoot.setOrientation(LinearLayout.VERTICAL);
        nativeRoot.setBackgroundColor(pageBg());
        nativeRoot.setClickable(true);
        nativeRoot.setFocusable(true);

        // #174887 Header matching approved mockups
        headerBar = new LinearLayout(context);
        headerBar.setOrientation(LinearLayout.HORIZONTAL);
        headerBar.setGravity(Gravity.CENTER_VERTICAL);
        headerBar.setBackgroundColor(dark ? 0xff102c52 : OFFICIAL_BLUE);
        headerBar.setPadding(dp(8), dp(11), dp(12), dp(11));

        TextView backBtn = text("‹", 30, Color.WHITE, true);
        backBtn.setGravity(Gravity.CENTER);
        backBtn.setContentDescription("Back");
        backBtn.setOnClickListener(v -> handleBackTap());
        headerBar.addView(backBtn, new LinearLayout.LayoutParams(dp(40), dp(42)));

        LinearLayout titleCol = new LinearLayout(context);
        titleCol.setOrientation(LinearLayout.VERTICAL);
        titleCol.setPadding(dp(4), 0, dp(8), 0);
        headerSub = text("Demand Register", 12, 0xffd7e5fb, false);
        titleCol.addView(headerSub);
        headerTitle = text("ePanchayat Site", 19, Color.WHITE, true);
        titleCol.addView(headerTitle);
        headerBar.addView(titleCol, new LinearLayout.LayoutParams(0, -2, 1));

        headerRightBtn = text("Open Web", 12, Color.WHITE, true);
        headerRightBtn.setPadding(dp(11), dp(5), dp(11), dp(5));
        headerRightBtn.setBackground(rounded(0x33ffffff, 0, 14));
        headerRightBtn.setOnClickListener(v -> onRightHeaderTap());
        headerBar.addView(headerRightBtn, new LinearLayout.LayoutParams(-2, -2));
        nativeRoot.addView(headerBar, new LinearLayout.LayoutParams(-1, -2));

        // Slim action strip used for Leaf Page Viewer (Mockup 4 right phone)
        leafActionStrip = new LinearLayout(context);
        leafActionStrip.setOrientation(LinearLayout.HORIZONTAL);
        leafActionStrip.setGravity(Gravity.CENTER_VERTICAL);
        leafActionStrip.setPadding(dp(12), dp(8), dp(12), dp(8));
        leafActionStrip.setBackgroundColor(pageBg());
        leafActionStrip.setVisibility(View.GONE);
        leafActionStrip.addView(stripButton("‹ Menu Tiles", v -> returnToMenuTiles()));
        leafActionStrip.addView(stripGap(dp(8)));
        leafActionStrip.addView(stripButton("⌂ Hub", v -> goToHubHome()));
        leafActionStrip.addView(stripGap(dp(8)));
        leafActionStrip.addView(stripButton("↻ Refresh", v -> activeWeb().reload()));
        leafActionStrip.addView(stripGap(dp(8)));
        TextView stripLogout = stripButton("Logout", v -> confirmHubLogout());
        stripLogout.setTextColor(ERROR_RED);
        leafActionStrip.addView(stripLogout);
        nativeRoot.addView(leafActionStrip, new LinearLayout.LayoutParams(-1, -2));

        bodyHost = new FrameLayout(context);
        bodyScroll = new ScrollView(context);
        bodyScroll.setFillViewport(true);
        bodyContent = new LinearLayout(context);
        bodyContent.setOrientation(LinearLayout.VERTICAL);
        bodyContent.setPadding(dp(14), dp(10), dp(14), dp(22));
        bodyScroll.addView(bodyContent, new FrameLayout.LayoutParams(-1, -2));
        bodyHost.addView(bodyScroll, new FrameLayout.LayoutParams(-1, -1));
        nativeRoot.addView(bodyHost, new LinearLayout.LayoutParams(-1, 0, 1));

        addView(nativeRoot, new FrameLayout.LayoutParams(-1, -1));

        boolean renderedInitial = false;
        if (initialHubJson != null && !initialHubJson.trim().isEmpty()) {
            try {
                JSONObject initial = new JSONObject(initialHubJson);
                JSONArray mods = initial.optJSONArray("modules");
                if (mods != null && mods.length() > 0) {
                    onHubHome(initial);
                    renderedInitial = true;
                }
            } catch (Exception ignored) {}
        }
        if (!renderedInitial) {
            renderConnecting(PortalSession.isPrimaryLoggedIn()
                    ? "Resuming your ePanchayat session..."
                    : "Connecting to Telangana ePanchayat...");
            mainHandler.postDelayed(loadTimeout, 25000);
        }

        if (handedOffWeb != null) {
            if (!bridgeScript.isEmpty()) {
                web.evaluateJavascript(bridgeScript, null);
                mainHandler.postDelayed(() -> {
                    if (!disposed) web.evaluateJavascript("if(window.epHubEmitNow){window.epHubEmitNow();}", null);
                }, 250);
                mainHandler.postDelayed(() -> {
                    if (!disposed) web.evaluateJavascript("if(window.epHubEmitNow){window.epHubEmitNow();}", null);
                }, 900);
            }
        } else {
            web.loadUrl(PortalSession.initialHubUrl());
        }
    }

    private void confirmHubLogout() {
        new AlertDialog.Builder(getContext())
                .setTitle("Logout")
                .setMessage("Log out from Telangana ePanchayat? This also logs out Jalasiri Works.")
                .setPositiveButton("Logout", (d, w) -> performHubLogout())
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void performHubLogout() {
        if (webVisible) toggleWeb(false);
        lastHubState = null;
        lastNativePageSignature = "";
        lastPopupShown = "";
        menuStack.clear();
        renderConnecting("Logging out safely...");
        web.loadUrl(PortalSession.LOGOUT_URL);
        mainHandler.postDelayed(() -> PortalSession.clear(getContext(), () -> mainHandler.post(() -> {
            if (disposed) return;
            restartingLogin = false;
            web.loadUrl(PortalSession.START_URL);
            mainHandler.postDelayed(loadTimeout, 25000);
        })), 700);
    }

    private void onRightHeaderTap() {
        if ("module_menu".equals(activeScreen) && !webVisible) {
            goToHubHome();
        } else {
            toggleWeb(!webVisible);
        }
    }

    private void handleBackTap() {
        if (handleSystemBack()) return;
        if (backAction != null) backAction.run();
    }

    boolean handleSystemBack() {
        if (webVisible) {
            toggleWeb(false);
            return true;
        }
        if ("native_page".equals(activeScreen)) {
            if (!menuStack.isEmpty()) {
                returnToMenuTiles();
                return true;
            }
            goToHubHome();
            return true;
        }
        if ("module_menu".equals(activeScreen)) {
            if (!selectedHeadingTab.isEmpty()) {
                selectedHeadingTab = "";
                searchQuery = "";
                renderCurrentMenuFrame();
                return true;
            }
            if (menuStack.size() > 1) {
                menuStack.pop();
                searchQuery = "";
                selectedHeadingTab = "";
                renderCurrentMenuFrame();
                return true;
            }
            goToHubHome();
            return true;
        }
        if ("secondary_login".equals(activeScreen)) {
            goToHubHome();
            return true;
        }
        return false;
    }

    private void returnToMenuTiles() {
        toggleWeb(false);
        if (!menuStack.isEmpty()) {
            activeScreen = "module_menu";
            renderCurrentMenuFrame();
        } else {
            goToHubHome();
        }
    }

    private void goToHubHome() {
        menuStack.clear();
        searchQuery = "";
        selectedHeadingTab = "";
        lastDashboard = null;
        if (webVisible) toggleWeb(false);
        if (lastHubState != null) {
            activeScreen = "hub_home";
            renderHubHome(lastHubState);
        } else {
            renderConnecting("Returning to ePanchayat Hub...");
        }
        web.loadUrl(HOME_URL);
        mainHandler.removeCallbacks(loadTimeout);
        mainHandler.postDelayed(loadTimeout, 20000);
    }

    private void toggleWeb(boolean showWeb) {
        webVisible = showWeb;
        if (showWeb) {
            bodyHost.setVisibility(View.GONE);
            leafActionStrip.setVisibility("native_page".equals(activeScreen) ? View.VISIBLE : View.GONE);
            nativeRoot.setBackgroundColor(Color.TRANSPARENT);
            ViewGroup.LayoutParams rlp = nativeRoot.getLayoutParams();
            rlp.height = ViewGroup.LayoutParams.WRAP_CONTENT;
            nativeRoot.setLayoutParams(rlp);
            nativeRoot.post(() -> {
                if (!webVisible || disposed) return;
                LayoutParams wp = (LayoutParams) web.getLayoutParams();
                wp.topMargin = nativeRoot.getHeight();
                web.setLayoutParams(wp);
                if (popup != null) {
                    LayoutParams pp = (LayoutParams) popup.getLayoutParams();
                    pp.topMargin = nativeRoot.getHeight();
                    popup.setLayoutParams(pp);
                }
            });
            web.setVisibility(View.VISIBLE);
            headerRightBtn.setText("Native View");
        } else {
            LayoutParams wp = (LayoutParams) web.getLayoutParams();
            wp.topMargin = 0;
            web.setLayoutParams(wp);
            if (popup != null) {
                LayoutParams pp = (LayoutParams) popup.getLayoutParams();
                pp.topMargin = 0;
                popup.setLayoutParams(pp);
            }
            ViewGroup.LayoutParams rlp = nativeRoot.getLayoutParams();
            rlp.height = ViewGroup.LayoutParams.MATCH_PARENT;
            nativeRoot.setLayoutParams(rlp);
            nativeRoot.setBackgroundColor(pageBg());
            leafActionStrip.setVisibility(View.GONE);
            bodyHost.setVisibility(View.VISIBLE);
            headerRightBtn.setText("module_menu".equals(activeScreen) ? "⌂ Hub" : "Open Web");
            activeWeb().evaluateJavascript("if(window.epHubEmitNow){window.epHubEmitNow();}", null);
        }
    }

    private WebView createWebView() {
        return configureWebView(new WebView(getContext()));
    }

    private WebView configureWebView(WebView w) {
        PortalSession.configureCookies(w);
        w.getSettings().setJavaScriptEnabled(true);
        w.getSettings().setDomStorageEnabled(true);
        w.getSettings().setAllowFileAccess(false);
        w.getSettings().setAllowContentAccess(false);
        w.getSettings().setUseWideViewPort(true);
        w.getSettings().setLoadWithOverviewMode(true);
        w.getSettings().setBuiltInZoomControls(true);
        w.getSettings().setDisplayZoomControls(false);
        w.getSettings().setSupportMultipleWindows(true);
        w.getSettings().setJavaScriptCanOpenWindowsAutomatically(true);
        w.removeJavascriptInterface("EpanchayatHubBridge");
        w.addJavascriptInterface(new Bridge(), "EpanchayatHubBridge");
        w.setWebViewClient(new WebViewClient() {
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
                if (!bridgeScript.isEmpty()) {
                    view.evaluateJavascript(bridgeScript, null);
                    mainHandler.postDelayed(() -> {
                        if (!disposed) view.evaluateJavascript("if(window.epHubEmitNow){window.epHubEmitNow();}", null);
                    }, 350);
                }
            }

            @Override public void onReceivedError(WebView view, WebResourceRequest request, WebResourceError error) {
                if (disposed || !request.isForMainFrame()) return;
                mainHandler.post(() -> {
                    if (disposed || webVisible) return;
                    renderError("Could not connect to the official portal. Please check your internet and retry.");
                });
            }
        });
        w.setWebChromeClient(new WebChromeClient() {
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
                disposeWeb(view);
            }

            @Override public boolean onJsAlert(WebView view, String url, String message, JsResult result) {
                result.confirm();
                if (disposed) return true;
                String msg = message == null ? "" : message.trim();
                mainHandler.post(() -> {
                    if (disposed) return;
                    pendingAlert = msg;
                    if ("dept_login".equals(activeScreen) && loginError != null) {
                        showBanner(loginError, msg, true);
                        setBusy(loginBtn, true, "Generate OTP to Login");
                    } else if ("otp".equals(activeScreen) && otpError != null) {
                        showBanner(otpError, msg, true);
                        setBusy(otpBtn, true, "Verify & Continue");
                    } else if ("secondary_login".equals(activeScreen) && secError != null) {
                        showBanner(secError, msg, true);
                        setBusy(secBtn, true, "Continue");
                    }
                    if (!msg.isEmpty()) {
                        new AlertDialog.Builder(getContext())
                                .setTitle("Portal Message")
                                .setMessage(msg)
                                .setPositiveButton("OK", (d, w) ->
                                        activeWeb().evaluateJavascript("if(window.epHubEmitNow){window.epHubEmitNow();}", null))
                                .setOnCancelListener(d ->
                                        activeWeb().evaluateJavascript("if(window.epHubEmitNow){window.epHubEmitNow();}", null))
                                .show();
                    }
                    mainHandler.postDelayed(() -> {
                        if (!disposed) activeWeb().evaluateJavascript("if(window.epHubEmitNow){window.epHubEmitNow();}", null);
                    }, 300);
                    mainHandler.postDelayed(() -> {
                        if (!disposed) activeWeb().evaluateJavascript("if(window.epHubEmitNow){window.epHubEmitNow();}", null);
                    }, 850);
                });
                return true;
            }

            @Override public boolean onJsConfirm(WebView view, String url, String message, JsResult result) {
                if (disposed) { result.cancel(); return true; }
                new AlertDialog.Builder(getContext())
                        .setTitle("Confirm")
                        .setMessage(message == null ? "" : message)
                        .setPositiveButton("OK", (d, x) -> result.confirm())
                        .setNegativeButton("Cancel", (d, x) -> result.cancel())
                        .setOnCancelListener(d -> result.cancel())
                        .show();
                return true;
            }
        });
        return w;
    }

    private WebView activeWeb() { return popup != null ? popup : web; }

    private final class Bridge {
        @JavascriptInterface
        public void onState(String json) {
            mainHandler.post(() -> {
                if (disposed) return;
                handleState(json);
            });
        }
    }

    private void handleState(String raw) {
        try {
            JSONObject s = new JSONObject(raw);
            String screen = s.optString("screen", "");
            if (screen.isEmpty()) return;
            if (!"connecting".equals(screen)) mainHandler.removeCallbacks(loadTimeout);
            switch (screen) {
                case "dept_login":
                case "otp":
                    if (!restartingLogin) {
                        restartingLogin = true;
                        PortalSession.resetFlags(getContext());
                        restartLogin.run();
                    }
                    break;
                case "secondary_login":
                    PortalSession.markPrimaryLoggedIn(getContext(), "epanchayat");
                    onSecondaryLogin(s);
                    break;
                case "hub_home":
                    PortalSession.markPrimaryLoggedIn(getContext(), "epanchayat");
                    onHubHome(s);
                    break;
                case "module_menu":
                    PortalSession.markPrimaryLoggedIn(getContext(), "epanchayat");
                    if (s.optString("url", "").toLowerCase().contains("/gpmwebnew/")) {
                        PortalSession.markGpmLoggedIn(getContext(), "epanchayat");
                    }
                    onModuleMenu(s);
                    break;
                case "native_page":
                case "page_view":
                    PortalSession.markPrimaryLoggedIn(getContext(), "epanchayat");
                    if (s.optString("url", "").toLowerCase().contains("/gpmwebnew/")) {
                        PortalSession.markGpmLoggedIn(getContext(), "epanchayat");
                    }
                    onNativePage(s);
                    break;
                case "connecting":
                    if (!"connecting".equals(activeScreen)) {
                        renderConnecting(s.optString("label", "Connecting..."));
                    }
                    break;
            }
        } catch (Exception e) {
            if (!webVisible && !"hub_home".equals(activeScreen)) {
                renderError("Unable to display this portal screen. Tap Retry or Open Web.");
            }
        }
    }

    // ---- Screen 1A: Department Login ----
    private void onDeptLogin(JSONObject s) {
        if (webVisible) toggleWeb(false);
        String cap = s.optString("captchaDataUrl", "");
        String err = s.optString("error", "");
        if (err.isEmpty() && !pendingAlert.isEmpty() && "dept_login".equals(activeScreen)) err = pendingAlert;

        if (!"dept_login".equals(activeScreen)) {
            pendingAlert = "";
            activeScreen = "dept_login";
            lastCaptchaUrl = "";
            setHeader("ePanchayat Site", "Demand Register", "Open Web");
            bodyContent.removeAllViews();

            addBadge(bodyContent, "Official ePanchayat Session");
            LinearLayout card = card(bodyContent);
            card.addView(h2("Department Login"));
            TextView sub = text("One login unlocks all 10 portal modules", 13, mutedText(), false);
            sub.setPadding(0, dp(2), 0, dp(12));
            card.addView(sub);

            loginError = banner();
            card.addView(loginError);

            card.addView(lbl("User Name"));
            loginUser = input("Enter user name", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS, false);
            String preUser = s.optString("username", "");
            if (!preUser.isEmpty()) loginUser.setText(preUser);
            card.addView(loginUser, margins(0, dp(4), 0, dp(12)));

            card.addView(lbl("Password"));
            FrameLayout pw = passwordInput("Enter password");
            loginPass = (EditText) pw.getTag();
            card.addView(pw, margins(0, dp(4), 0, dp(12)));

            card.addView(lbl("Enter Captcha"));
            LinearLayout row = new LinearLayout(getContext());
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            FrameLayout cBox = new FrameLayout(getContext());
            cBox.setBackground(rounded(Color.WHITE, 0xffc6d3e5, 10));
            cBox.setPadding(dp(6), dp(5), dp(6), dp(5));
            captchaImg = new ImageView(getContext());
            captchaImg.setScaleType(ImageView.ScaleType.FIT_CENTER);
            cBox.addView(captchaImg, new FrameLayout.LayoutParams(-1, dp(48)));
            captchaSpinner = new ProgressBar(getContext());
            cBox.addView(captchaSpinner, new FrameLayout.LayoutParams(dp(24), dp(24), Gravity.CENTER));
            row.addView(cBox, new LinearLayout.LayoutParams(0, dp(58), 1));

            TextView rf = text("↻", 24, OFFICIAL_BLUE, true);
            rf.setGravity(Gravity.CENTER);
            rf.setBackground(rounded(dark ? 0xff22334d : 0xffe4eefc, dark ? 0xff3b5b8a : 0xffbfd4f2, 12));
            rf.setOnClickListener(v -> {
                lastCaptchaUrl = "";
                captchaSpinner.setVisibility(View.VISIBLE);
                captchaImg.setVisibility(View.INVISIBLE);
                loginCaptcha.setText("");
                activeWeb().evaluateJavascript("window.epHubActions && window.epHubActions.refreshCaptcha()", null);
            });
            LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(dp(50), dp(50));
            rp.leftMargin = dp(10);
            row.addView(rf, rp);
            card.addView(row, margins(0, dp(5), 0, dp(10)));

            loginCaptcha = input("Type characters above", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS, false);
            card.addView(loginCaptcha, margins(0, 0, 0, dp(16)));

            loginBtn = primaryBtn("Generate OTP to Login");
            loginBtn.setOnClickListener(v -> {
                String u = loginUser.getText().toString().trim();
                String p = loginPass.getText().toString();
                String c = loginCaptcha.getText().toString().trim();
                if (u.isEmpty() || p.isEmpty() || c.isEmpty()) {
                    showBanner(loginError, "Please enter User Name, Password, and Captcha.", true);
                    return;
                }
                pendingAlert = "";
                loginError.setVisibility(View.GONE);
                setBusy(loginBtn, false, "Generating OTP...");
                activeWeb().evaluateJavascript("window.epHubActions && window.epHubActions.submitDeptLogin("
                        + JSONObject.quote(u) + "," + JSONObject.quote(p) + "," + JSONObject.quote(c) + ")", null);
            });
            card.addView(loginBtn, new LinearLayout.LayoutParams(-1, dp(48)));

            TextView hint = text("Next step: 6-digit OTP verification → All 10 module tiles", 12, mutedText(), false);
            hint.setGravity(Gravity.CENTER);
            hint.setPadding(dp(8), dp(12), dp(8), 0);
            bodyContent.addView(hint);
            bodyScroll.scrollTo(0, 0);
        }

        if (!cap.isEmpty() && !cap.equals(lastCaptchaUrl)) {
            Bitmap b = decodeDataUrl(cap);
            if (b != null) {
                lastCaptchaUrl = cap;
                captchaImg.setImageBitmap(b);
                captchaImg.setVisibility(View.VISIBLE);
                captchaSpinner.setVisibility(View.GONE);
            }
        }
        if (!err.isEmpty()) {
            showBanner(loginError, err, true);
            setBusy(loginBtn, true, "Generate OTP to Login");
        }
    }

    // ---- Screen 1B: OTP Verification ----
    private void onOtp(JSONObject s) {
        if (webVisible) toggleWeb(false);
        String msg = s.optString("message", "Enter the OTP sent to your registered mobile.");
        String err = s.optString("error", "");
        if (err.isEmpty() && !pendingAlert.isEmpty() && "otp".equals(activeScreen)) err = pendingAlert;
        int maxLen = Math.max(4, Math.min(10, s.optInt("maxLength", 6)));
        boolean resend = s.optBoolean("resendAvailable", false);

        if (!"otp".equals(activeScreen)) {
            pendingAlert = "";
            activeScreen = "otp";
            setHeader("ePanchayat Site", "Demand Register", "Open Web");
            bodyContent.removeAllViews();

            addBadge(bodyContent, "Official ePanchayat Session");
            LinearLayout card = card(bodyContent);
            card.addView(h2("Verify OTP"));
            otpMsg = text(msg, 13, mutedText(), false);
            otpMsg.setPadding(0, dp(2), 0, dp(14));
            card.addView(otpMsg);
            otpError = banner();
            card.addView(otpError);

            otpInput = input("Enter OTP", InputType.TYPE_CLASS_NUMBER, false);
            otpInput.setGravity(Gravity.CENTER);
            otpInput.setTextSize(22);
            otpInput.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
            otpInput.setLetterSpacing(0.35f);
            otpInput.setFilters(new InputFilter[]{new InputFilter.LengthFilter(maxLen)});
            card.addView(otpInput, margins(0, dp(4), 0, dp(16)));

            otpBtn = primaryBtn("Verify & Continue");
            otpBtn.setOnClickListener(v -> {
                String code = otpInput.getText().toString().trim();
                if (code.length() < 4) {
                    showBanner(otpError, "Please enter a valid OTP.", true);
                    return;
                }
                pendingAlert = "";
                otpError.setVisibility(View.GONE);
                setBusy(otpBtn, false, "Verifying...");
                activeWeb().evaluateJavascript("window.epHubActions && window.epHubActions.submitOtp("
                        + JSONObject.quote(code) + ")", null);
            });
            card.addView(otpBtn, new LinearLayout.LayoutParams(-1, dp(48)));

            LinearLayout links = new LinearLayout(getContext());
            links.setOrientation(LinearLayout.HORIZONTAL);
            links.setGravity(Gravity.CENTER);
            links.setPadding(0, dp(12), 0, 0);
            otpResend = text("Resend OTP", 13, dark ? 0xff9ec5ff : OFFICIAL_BLUE, true);
            otpResend.setPadding(dp(10), dp(6), dp(10), dp(6));
            otpResend.setVisibility(resend ? View.VISIBLE : View.GONE);
            otpResend.setOnClickListener(v ->
                    activeWeb().evaluateJavascript("window.epHubActions && window.epHubActions.resendOtp()", null));
            links.addView(otpResend);
            TextView backLogin = text("Back to Login", 13, dark ? 0xff9ec5ff : OFFICIAL_BLUE, true);
            backLogin.setPadding(dp(10), dp(6), dp(10), dp(6));
            backLogin.setOnClickListener(v -> {
                activeScreen = "";
                renderConnecting("Reloading login...");
                web.loadUrl(START_URL);
            });
            links.addView(backLogin);
            card.addView(links);
        } else {
            otpMsg.setText(msg);
            otpResend.setVisibility(resend ? View.VISIBLE : View.GONE);
        }
        if (!err.isEmpty()) {
            showBanner(otpError, err, true);
            setBusy(otpBtn, true, "Verify & Continue");
        }
    }

    // ---- Screen 2: 10-Module Native Tile Hub (Mockup 2 left phone) ----
    private void onHubHome(JSONObject s) {
        if (webVisible) toggleWeb(false);
        lastHubState = s;
        activeScreen = "hub_home";
        menuStack.clear();
        renderHubHome(s);
    }

    private void renderHubHome(JSONObject s) {
        setHeader("ePanchayat Site", "Demand Register", "Open Web");
        bodyContent.removeAllViews();

        String office = s.optString("officeInfo", "");
        if (!office.isEmpty()) {
            TextView pill = text(office, 12, dark ? 0xffcfe0f9 : OFFICIAL_BLUE_DARK, true);
            pill.setGravity(Gravity.CENTER);
            pill.setPadding(dp(12), dp(8), dp(12), dp(8));
            pill.setBackground(rounded(cardBg(), cardStroke(), 16));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
            lp.bottomMargin = dp(8);
            bodyContent.addView(pill, lp);
        }

        // Synced session status badge (confirms ePanchayat + Jalasiri share one active session)
        if (PortalSession.isPrimaryLoggedIn()) {
            String syncText = PortalSession.isGpmLoggedIn()
                    ? "● Session synced: ePanchayat & Jalasiri (Full Access)"
                    : "● Session synced with Jalasiri Works (Keep-Alive ON)";
            TextView syncPill = text(syncText, 11, dark ? 0xff93e0b8 : SUCCESS_GREEN, true);
            syncPill.setGravity(Gravity.CENTER);
            syncPill.setPadding(dp(10), dp(5), dp(10), dp(5));
            syncPill.setBackground(rounded(dark ? 0xff163326 : 0xffe4f5ec, dark ? 0xff275f44 : 0xffb3e3c9, 12));
            LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(-1, -2);
            sp.bottomMargin = dp(8);
            bodyContent.addView(syncPill, sp);
        }

        JSONArray mods = s.optJSONArray("modules");
        if (mods == null || mods.length() == 0) {
            renderError("ePanchayat modules did not finish loading. Tap Retry or Open Web to view the live portal.");
            return;
        }
        if (mods != null) {
            int directCount = 0;
            int secondCount = 0;
            for (int i = 0; i < mods.length(); i++) {
                JSONObject m = mods.optJSONObject(i);
                if (m == null) continue;
                if (m.optBoolean("needsSecondLogin", false)) secondCount++;
                else directCount++;
            }

            List<TabItem> hubTabs = new ArrayList<>();
            hubTabs.add(new TabItem("all", "All (" + mods.length() + ")"));
            hubTabs.add(new TabItem("direct", "Direct (" + directCount + ")"));
            hubTabs.add(new TabItem("second", "2nd Login (" + secondCount + ")"));
            bodyContent.addView(buildSlidingTabStrip(hubTabs, hubFilter, key -> {
                hubFilter = key;
                renderHubHome(s);
            }), margins(0, 0, 0, dp(10)));

            List<JSONObject> visibleMods = new ArrayList<>();
            for (int i = 0; i < mods.length(); i++) {
                JSONObject m = mods.optJSONObject(i);
                if (m == null) continue;
                boolean needs2nd = m.optBoolean("needsSecondLogin", false);
                if ("direct".equals(hubFilter) && needs2nd) continue;
                if ("second".equals(hubFilter) && !needs2nd) continue;
                visibleMods.add(m);
            }

            LinearLayout row = null;
            for (int i = 0; i < visibleMods.size(); i++) {
                JSONObject m = visibleMods.get(i);
                if (i % 2 == 0) {
                    row = new LinearLayout(getContext());
                    row.setOrientation(LinearLayout.HORIZONTAL);
                    row.setWeightSum(2);
                    LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(-1, -2);
                    rlp.bottomMargin = dp(8);
                    bodyContent.addView(row, rlp);
                }
                View tile = buildModuleTile(m);
                LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(0, dp(90), 1);
                if (i % 2 == 0) tp.rightMargin = dp(4);
                else tp.leftMargin = dp(4);
                row.addView(tile, tp);
            }
            if (visibleMods.size() % 2 == 1 && row != null) {
                View spacer = new View(getContext());
                LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(0, 1, 1);
                sp.leftMargin = dp(4);
                row.addView(spacer, sp);
            }
        }

        // Bottom Profile action strip
        JSONArray prof = s.optJSONArray("profileItems");
        if (prof != null && prof.length() > 0) {
            LinearLayout strip = new LinearLayout(getContext());
            strip.setOrientation(LinearLayout.HORIZONTAL);
            strip.setGravity(Gravity.CENTER);
            strip.setPadding(dp(10), dp(11), dp(10), dp(11));
            strip.setBackground(rounded(cardBg(), cardStroke(), 16));
            LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(-1, -2);
            sp.topMargin = dp(6);
            bodyContent.addView(strip, sp);

            for (int i = 0; i < prof.length(); i++) {
                JSONObject item = prof.optJSONObject(i);
                if (item == null) continue;
                final int fIdx = item.optInt("formIndex", -1);
                final boolean isLogout = item.optBoolean("isLogout", false);
                TextView btn = text(item.optString("label", ""), 12,
                        isLogout ? ERROR_RED : (dark ? 0xff9ec5ff : OFFICIAL_BLUE), true);
                btn.setPadding(dp(10), dp(4), dp(10), dp(4));
                btn.setOnClickListener(v -> {
                    if (isLogout) {
                        confirmHubLogout();
                    } else {
                        triggerForm(fIdx);
                    }
                });
                strip.addView(btn);
                if (i < prof.length() - 1) {
                    strip.addView(text("·", 14, mutedText(), true));
                }
            }
        }
        bodyScroll.scrollTo(0, 0);
    }

    private View buildModuleTile(JSONObject m) {
        String label = m.optString("label", "");
        String badge = m.optString("badge", "Direct");
        boolean needs2nd = m.optBoolean("needsSecondLogin", false);
        int formIdx = m.optInt("formIndex", -1);

        LinearLayout tile = new LinearLayout(getContext());
        tile.setOrientation(LinearLayout.VERTICAL);
        tile.setPadding(dp(11), dp(9), dp(11), dp(10));
        tile.setBackground(rounded(cardBg(), needs2nd ? (dark ? 0xff6e5a2b : 0xffe8d2a0) : cardStroke(), 14));
        tile.setElevation(dp(1));

        LinearLayout top = new LinearLayout(getContext());
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.addView(text(moduleGlyph(label), 20, OFFICIAL_BLUE, false));
        View gap = new View(getContext());
        top.addView(gap, new LinearLayout.LayoutParams(0, 1, 1));
        TextView chip = text(badge, 10,
                needs2nd ? WARN_TEXT : (badge.equals("Direct") ? SUCCESS_GREEN : OFFICIAL_BLUE), true);
        chip.setPadding(dp(7), dp(2), dp(7), dp(2));
        chip.setBackground(rounded(
                needs2nd ? WARN_BG : (badge.equals("Direct") ? 0xffe4f5ec : 0xffe3eefc), 0, 10));
        top.addView(chip);
        tile.addView(top);

        View vGap = new View(getContext());
        tile.addView(vGap, new LinearLayout.LayoutParams(1, 0, 1));

        TextView title = text(label, 14, primaryText(), true);
        title.setMaxLines(2);
        tile.addView(title);

        String actionUrl = EpanchayatNavHelper.resolveSafeUrl(currentMenuUrl.isEmpty() ? HOME_URL : currentMenuUrl,
                m.optString("action", ""));
        tile.setOnClickListener(v -> {
            if (formIdx >= 0) triggerForm(formIdx);
            else if (!actionUrl.isEmpty()) openLeafPage(label, actionUrl);
        });
        return tile;
    }

    private void triggerForm(int idx) {
        if (idx < 0) return;
        renderConnecting("Opening selected module...");
        mainHandler.removeCallbacks(loadTimeout);
        mainHandler.postDelayed(loadTimeout, 25000);
        web.evaluateJavascript("window.epHubActions && window.epHubActions.openFormByIndex(" + idx + ")", null);
    }

    // ---- Screen 2B: Secondary Password Login (Mockup 2 right phone) ----
    private void onSecondaryLogin(JSONObject s) {
        if (webVisible) toggleWeb(false);
        String modTitle = s.optString("moduleTitle", "Secondary Login");
        String user = s.optString("username", "");
        String err = s.optString("error", "");
        if (err.isEmpty() && !pendingAlert.isEmpty() && "secondary_login".equals(activeScreen)) err = pendingAlert;

        if (!"secondary_login".equals(activeScreen)) {
            pendingAlert = "";
            activeScreen = "secondary_login";
            setHeader(modTitle, "Demand Register", "2nd Login");
            bodyContent.removeAllViews();

            TextView badge = text("Additional verification required", 12, dark ? 0xfff8dfa4 : WARN_TEXT, true);
            badge.setGravity(Gravity.CENTER);
            badge.setPadding(dp(12), dp(7), dp(12), dp(7));
            badge.setBackground(rounded(dark ? 0xff3b3018 : WARN_BG, dark ? 0xff705926 : 0xfff0d08a, 12));
            LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(-1, -2);
            bp.bottomMargin = dp(12);
            bodyContent.addView(badge, bp);

            LinearLayout card = card(bodyContent);
            card.addView(h2("Secondary Login"));
            TextView sub = text("Confirm password to open " + modTitle, 13, mutedText(), false);
            sub.setPadding(0, dp(2), 0, dp(14));
            card.addView(sub);

            secError = banner();
            card.addView(secError);

            card.addView(lbl("User Name"));
            LinearLayout uRow = new LinearLayout(getContext());
            uRow.setOrientation(LinearLayout.HORIZONTAL);
            uRow.setGravity(Gravity.CENTER_VERTICAL);
            uRow.setPadding(dp(12), dp(11), dp(12), dp(11));
            uRow.setBackground(rounded(dark ? 0xff1e2a3c : 0xfff1f5fa, 0xffd2dce9, 10));
            uRow.addView(text("🔒", 14, mutedText(), false));
            secUser = text(user.isEmpty() ? "Pre-filled User ID" : user, 14, primaryText(), true);
            secUser.setPadding(dp(8), 0, dp(8), 0);
            uRow.addView(secUser, new LinearLayout.LayoutParams(0, -2, 1));
            TextView pf = text("Pre-filled", 11, mutedText(), true);
            pf.setPadding(dp(7), dp(2), dp(7), dp(2));
            pf.setBackground(rounded(dark ? 0xff364152 : 0xffe0e8f3, 0, 10));
            uRow.addView(pf);
            card.addView(uRow, margins(0, dp(4), 0, dp(14)));

            card.addView(lbl("Password"));
            FrameLayout pw = passwordInput("Enter password");
            secPass = (EditText) pw.getTag();
            card.addView(pw, margins(0, dp(4), 0, dp(16)));

            secBtn = primaryBtn("Continue");
            secBtn.setOnClickListener(v -> {
                String p = secPass.getText().toString();
                if (p.isEmpty()) {
                    showBanner(secError, "Please enter your password.", true);
                    return;
                }
                pendingAlert = "";
                secError.setVisibility(View.GONE);
                setBusy(secBtn, false, "Signing in...");
                activeWeb().evaluateJavascript("window.epHubActions && window.epHubActions.submitSecondaryLogin("
                        + JSONObject.quote(p) + ")", null);
            });
            card.addView(secBtn, new LinearLayout.LayoutParams(-1, dp(48)));

            TextView info = text("Only 3 modules ask for this password (House Tax New, eGramSwaraj, GP Monitoring New). The other 7 modules open directly with your first login.",
                    12, dark ? 0xffbfd7fa : OFFICIAL_BLUE_DARK, false);
            info.setPadding(dp(12), dp(10), dp(12), dp(10));
            info.setBackground(rounded(dark ? 0xff1e2d44 : 0xffe3eefc, dark ? 0xff34507a : 0xffc0d6f4, 12));
            LinearLayout.LayoutParams ip = new LinearLayout.LayoutParams(-1, -2);
            ip.topMargin = dp(10);
            bodyContent.addView(info, ip);
            bodyScroll.scrollTo(0, 0);
        } else if (!user.isEmpty()) {
            secUser.setText(user);
        }
        if (!err.isEmpty()) {
            showBanner(secError, err, true);
            setBusy(secBtn, true, "Continue");
        }
    }

    // ---- Screen 3 & 4 & 5: Dynamic Module Menu Browser (House Tax / House Tax New / eGramSwaraj / GP Monitoring New / PRIS / EPMIS / HRMS / Support) ----
    private void onModuleMenu(JSONObject s) {
        if (webVisible) toggleWeb(false);
        String modTitle = s.optString("moduleTitle", "Portal Menu");
        String url = s.optString("url", "");
        JSONArray items = s.optJSONArray("items");
        if (items == null || items.length() == 0) return;

        lastDashboard = s.optJSONObject("dashboard");
        if (!modTitle.equals(currentModuleTitle) || !url.equals(currentMenuUrl) || menuStack.isEmpty()) {
            currentModuleTitle = modTitle;
            currentMenuUrl = url;
            searchQuery = "";
            selectedHeadingTab = "";
            menuStack.clear();
            menuStack.push(new MenuFrame(modTitle, items));
        }
        activeScreen = "module_menu";
        renderCurrentMenuFrame();
    }

    private void renderCurrentMenuFrame() {
        if (menuStack.isEmpty()) {
            goToHubHome();
            return;
        }
        MenuFrame current = menuStack.peek();
        setHeader(current.title, "Demand Register", "⌂ Hub");
        bodyContent.removeAllViews();

        // Breadcrumb pill
        StringBuilder crumb = new StringBuilder("Hub");
        List<MenuFrame> ordered = new ArrayList<>(menuStack);
        for (int i = ordered.size() - 1; i >= 0; i--) {
            crumb.append(" › ").append(ordered.get(i).title);
        }
        TextView crumbPill = text(crumb.toString(), 11, dark ? 0xffc7d9f5 : OFFICIAL_BLUE_DARK, true);
        crumbPill.setPadding(dp(11), dp(5), dp(11), dp(5));
        crumbPill.setBackground(rounded(dark ? 0xff1e2d44 : 0xffdfeafb, 0, 12));
        LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(-2, -2);
        cp.bottomMargin = dp(10);
        bodyContent.addView(crumbPill, cp);

        // eGramSwaraj Activities Dashboard KPI cards (only on eGramSwaraj root!)
        if (menuStack.size() == 1 && lastDashboard != null) {
            renderEgramDashboardCards(lastDashboard);
        }

        // Sliding horizontal Heading Tabs so every heading & sub-heading opens as a clean native tab/slide!
        if (current.items.length() >= 2) {
            List<TabItem> headingTabs = new ArrayList<>();
            headingTabs.add(new TabItem("", "All (" + current.items.length() + ")"));
            boolean selectedExists = selectedHeadingTab.isEmpty();
            for (int i = 0; i < current.items.length(); i++) {
                JSONObject item = current.items.optJSONObject(i);
                if (item == null) continue;
                String lblText = item.optString("label", "").trim();
                if (lblText.isEmpty()) continue;
                String tabKey = "idx:" + i;
                if (tabKey.equals(selectedHeadingTab)) selectedExists = true;
                String shortLbl = lblText.length() > 22 ? lblText.substring(0, 20) + "…" : lblText;
                JSONArray ch = item.optJSONArray("children");
                if (ch != null && ch.length() > 0) shortLbl = shortLbl + " (" + ch.length() + ")";
                headingTabs.add(new TabItem(tabKey, shortLbl));
            }
            if (!selectedExists) selectedHeadingTab = "";
            bodyContent.addView(buildSlidingTabStrip(headingTabs, selectedHeadingTab, key -> {
                selectedHeadingTab = key;
                searchQuery = "";
                renderCurrentMenuFrame();
            }), margins(0, 0, 0, dp(10)));
        }

        // Determine active items based on selected Heading Tab
        JSONArray activeItems = current.items;
        String activeTabTitle = "";
        if (selectedHeadingTab.startsWith("idx:")) {
            try {
                int idx = Integer.parseInt(selectedHeadingTab.substring(4));
                JSONObject picked = current.items.optJSONObject(idx);
                if (picked != null) {
                    activeTabTitle = picked.optString("label", "");
                    JSONArray ch = picked.optJSONArray("children");
                    if (ch != null && ch.length() > 0) {
                        activeItems = ch;
                    } else {
                        JSONArray single = new JSONArray();
                        single.put(picked);
                        activeItems = single;
                    }
                }
            } catch (NumberFormatException ignored) {
                selectedHeadingTab = "";
            }
        }

        if (!activeTabTitle.isEmpty()) {
            TextView headingCard = text(activeTabTitle, 13, dark ? 0xffcfe0f9 : OFFICIAL_BLUE_DARK, true);
            headingCard.setPadding(dp(12), dp(9), dp(12), dp(9));
            headingCard.setBackground(rounded(dark ? 0xff1e2f48 : 0xffeef4fd, dark ? 0xff34507a : 0xffbfd4f2, 12));
            LinearLayout.LayoutParams hp = new LinearLayout.LayoutParams(-1, -2);
            hp.bottomMargin = dp(8);
            bodyContent.addView(headingCard, hp);
        }

        final JSONArray itemsForSearch = activeItems;
        // Live Search box (super useful for House Tax 60+, PRIS 64, GP Monitoring 50+, GP Monitoring New 13!)
        int total = itemsForSearch.length();
        if (total >= 5) {
            EditText search = input("Search " + total + " items...", InputType.TYPE_CLASS_TEXT, false);
            search.setText(searchQuery);
            search.setPadding(dp(13), dp(10), dp(13), dp(10));
            search.addTextChangedListener(new TextWatcher() {
                @Override public void beforeTextChanged(CharSequence s, int st, int c, int a) {}
                @Override public void onTextChanged(CharSequence s, int st, int b, int c) {}
                @Override public void afterTextChanged(Editable s) {
                    searchQuery = s.toString();
                    populateMenuGrid(itemsForSearch);
                }
            });
            LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(-1, -2);
            sp.bottomMargin = dp(10);
            bodyContent.addView(search, sp);
        }

        menuGridHost = new LinearLayout(getContext());
        menuGridHost.setOrientation(LinearLayout.VERTICAL);
        bodyContent.addView(menuGridHost, new LinearLayout.LayoutParams(-1, -2));

        populateMenuGrid(itemsForSearch);
        bodyScroll.scrollTo(0, 0);
    }

    private void renderEgramDashboardCards(JSONObject dash) {
        JSONArray years = dash.optJSONArray("years");
        if (years != null && years.length() > 0) {
            LinearLayout yrRow = new LinearLayout(getContext());
            yrRow.setOrientation(LinearLayout.HORIZONTAL);
            yrRow.setGravity(Gravity.CENTER_VERTICAL);
            yrRow.setPadding(dp(14), dp(10), dp(14), dp(10));
            yrRow.setBackground(rounded(cardBg(), cardStroke(), 14));
            yrRow.addView(text("Plan Year", 14, primaryText(), true), new LinearLayout.LayoutParams(0, -2, 1));
            List<String> yVals = new ArrayList<>();
            List<String> yNames = new ArrayList<>();
            String sel = dash.optString("selectedYear", "");
            int selIdx = 0;
            for (int i = 0; i < years.length(); i++) {
                JSONObject o = years.optJSONObject(i);
                if (o == null) continue;
                String v = o.optString("value", "");
                if (v.equals(sel)) selIdx = yVals.size();
                yVals.add(v);
                yNames.add(o.optString("label", v));
            }
            Spinner sp = new Spinner(getContext());
            ArrayAdapter<String> ad = new ArrayAdapter<>(getContext(), android.R.layout.simple_spinner_item, yNames);
            ad.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
            suppressYearChange = true;
            sp.setAdapter(ad);
            sp.setSelection(selIdx);
            sp.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
                @Override public void onItemSelected(AdapterView<?> p, View v, int pos, long id) {
                    if (suppressYearChange) { suppressYearChange = false; return; }
                    if (pos < 0 || pos >= yVals.size()) return;
                    web.evaluateJavascript("window.epHubActions && window.epHubActions.selectPlanYear("
                            + JSONObject.quote(yVals.get(pos)) + ")", null);
                }
                @Override public void onNothingSelected(AdapterView<?> p) {}
            });
            yrRow.addView(sp, new LinearLayout.LayoutParams(-2, -2));
            LinearLayout.LayoutParams yp = new LinearLayout.LayoutParams(-1, -2);
            yp.bottomMargin = dp(8);
            bodyContent.addView(yrRow, yp);
        }

        JSONArray cards = dash.optJSONArray("cards");
        if (cards != null) {
            for (int i = 0; i < cards.length(); i++) {
                JSONObject c = cards.optJSONObject(i);
                if (c == null) continue;
                LinearLayout kCard = card(bodyContent);
                kCard.setPadding(dp(14), dp(11), dp(14), dp(11));
                kCard.addView(text(c.optString("title", ""), 14, OFFICIAL_BLUE, true));
                JSONArray rows = c.optJSONArray("rows");
                if (rows != null) {
                    for (int r = 0; r < Math.min(rows.length(), 4); r++) {
                        JSONObject rowObj = rows.optJSONObject(r);
                        if (rowObj == null) continue;
                        LinearLayout lr = new LinearLayout(getContext());
                        lr.setOrientation(LinearLayout.HORIZONTAL);
                        lr.setPadding(0, dp(3), 0, dp(1));
                        lr.addView(text(rowObj.optString("label", ""), 12, mutedText(), false),
                                new LinearLayout.LayoutParams(0, -2, 1));
                        lr.addView(text(rowObj.optString("value", ""), 12, primaryText(), true));
                        kCard.addView(lr);
                    }
                }
            }
        }
    }

    private void populateMenuGrid(JSONArray items) {
        if (menuGridHost == null) return;
        menuGridHost.removeAllViews();
        List<JSONObject> filtered = new ArrayList<>();
        for (int i = 0; i < items.length(); i++) {
            JSONObject obj = items.optJSONObject(i);
            if (obj == null) continue;
            if (EpanchayatNavHelper.matchesSearch(obj.optString("label", ""), searchQuery)) {
                filtered.add(obj);
            }
        }
        if (filtered.isEmpty()) {
            TextView empty = text("No matching menu items found.", 13, mutedText(), false);
            empty.setGravity(Gravity.CENTER);
            empty.setPadding(dp(12), dp(24), dp(12), dp(12));
            menuGridHost.addView(empty);
            return;
        }

        LinearLayout row = null;
        for (int i = 0; i < filtered.size(); i++) {
            JSONObject item = filtered.get(i);
            String label = item.optString("label", "");
            JSONArray children = item.optJSONArray("children");
            int childCount = children != null ? children.length() : 0;
            String leafUrl = EpanchayatNavHelper.resolveSafeUrl(currentMenuUrl, item.optString("url", ""));
            boolean isJalasiriLeaf = item.optBoolean("isJalasiriEntry", false);
            boolean highlight = item.optBoolean("highlight", false);

            if (i % 2 == 0) {
                row = new LinearLayout(getContext());
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setWeightSum(2);
                LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(-1, -2);
                rlp.bottomMargin = dp(8);
                menuGridHost.addView(row, rlp);
            }

            LinearLayout tile = new LinearLayout(getContext());
            tile.setOrientation(LinearLayout.VERTICAL);
            tile.setPadding(dp(11), dp(10), dp(11), dp(10));
            tile.setBackground(rounded(
                    highlight ? (dark ? 0xff1e2f48 : 0xffeef4fd) : cardBg(),
                    highlight ? OFFICIAL_BLUE : cardStroke(), 14));
            tile.setElevation(dp(1));

            LinearLayout top = new LinearLayout(getContext());
            top.setOrientation(LinearLayout.HORIZONTAL);
            top.setGravity(Gravity.CENTER_VERTICAL);
            top.addView(text(childCount > 0 ? "📁" : (isJalasiriLeaf ? "💧" : "📄"), 17, OFFICIAL_BLUE, false));
            top.addView(new View(getContext()), new LinearLayout.LayoutParams(0, 1, 1));
            if (isJalasiriLeaf) {
                TextView badge = text("Native UI", 9, SUCCESS_GREEN, true);
                badge.setPadding(dp(6), dp(2), dp(6), dp(2));
                badge.setBackground(rounded(0xffe4f5ec, 0, 8));
                top.addView(badge);
            } else if (childCount > 0) {
                TextView badge = text(childCount + " items", 9, OFFICIAL_BLUE, true);
                badge.setPadding(dp(6), dp(2), dp(6), dp(2));
                badge.setBackground(rounded(0xffe3eefc, 0, 8));
                top.addView(badge);
            }
            tile.addView(top);

            View gap = new View(getContext());
            tile.addView(gap, new LinearLayout.LayoutParams(1, 0, 1));

            TextView tv = text(label, 13, primaryText(), true);
            tv.setMaxLines(3);
            tile.addView(tv);

            tile.setOnClickListener(v -> {
                if (childCount > 0) {
                    searchQuery = "";
                    selectedHeadingTab = "";
                    menuStack.push(new MenuFrame(label, children));
                    renderCurrentMenuFrame();
                } else if (isJalasiriLeaf && openJalasiriAction != null) {
                    openJalasiriAction.run();
                } else if (!leafUrl.isEmpty()) {
                    openLeafPage(label, leafUrl);
                }
            });

            LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(0, dp(96), 1);
            if (i % 2 == 0) tp.rightMargin = dp(4);
            else tp.leftMargin = dp(4);
            row.addView(tile, tp);
        }
        if (filtered.size() % 2 == 1 && row != null) {
            LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(0, 1, 1);
            sp.leftMargin = dp(4);
            row.addView(new View(getContext()), sp);
        }
    }

    private void openLeafPage(String title, String url) {
        activeScreen = "connecting";
        lastNativePageSignature = "";
        selectedLeafTab = "all";
        leafActionStrip.setVisibility(View.VISIBLE);
        renderConnecting("Loading " + title + "...");
        setHeader(title, currentModuleTitle.isEmpty() ? "ePanchayat Site" : currentModuleTitle, "Open Web");
        mainHandler.removeCallbacks(loadTimeout);
        mainHandler.postDelayed(loadTimeout, 25000);
        web.loadUrl(url);
    }

    private void onNativePage(JSONObject s) {
        if (webVisible) return; // User explicitly opened raw WebView; don't yank them back.
        JSONObject pop = s.optJSONObject("popup");
        if (pop != null) {
            String pm = pop.optString("message", "").trim();
            if (!pm.isEmpty() && !pm.equals(lastPopupShown)) {
                lastPopupShown = pm;
                new AlertDialog.Builder(getContext())
                        .setTitle(pop.optString("title", "Portal Message"))
                        .setMessage(pm)
                        .setPositiveButton("OK", (d, w) -> {
                            lastPopupShown = "";
                            activeWeb().evaluateJavascript("window.epHubActions && window.epHubActions.dismissPopup()", null);
                        })
                        .setOnCancelListener(d -> {
                            lastPopupShown = "";
                            activeWeb().evaluateJavascript("window.epHubActions && window.epHubActions.dismissPopup()", null);
                        })
                        .show();
            }
        }

        String title = s.optString("title", "Portal Page");
        String url = s.optString("url", "");
        JSONArray fields = s.optJSONArray("fields");
        JSONArray tables = s.optJSONArray("tables");
        JSONArray links = s.optJSONArray("links");
        JSONArray alerts = s.optJSONArray("alerts");
        JSONArray buttons = s.optJSONArray("buttons");
        JSONArray paragraphs = s.optJSONArray("paragraphs");

        // Guard active typing: only rebuild native page when URL, fields, table row count, or alerts change.
        String sig = url + "|" + (fields != null ? fields.length() : 0)
                + "|" + (tables != null ? tables.toString().length() : 0)
                + "|" + (links != null ? links.length() : 0)
                + "|" + (alerts != null ? alerts.toString() : "");
        if ("native_page".equals(activeScreen) && sig.equals(lastNativePageSignature)) return;
        lastNativePageSignature = sig;
        lastNativePage = s;
        activeScreen = "native_page";
        renderNativePageView(s);
    }

    private void renderNativePageView(JSONObject s) {
        String title = s.optString("title", "Portal Page");
        String url = s.optString("url", "");
        JSONArray fields = s.optJSONArray("fields");
        JSONArray tables = s.optJSONArray("tables");
        JSONArray links = s.optJSONArray("links");
        JSONArray alerts = s.optJSONArray("alerts");
        JSONArray buttons = s.optJSONArray("buttons");
        JSONArray paragraphs = s.optJSONArray("paragraphs");

        boolean hasLinks = links != null && links.length() > 0;
        boolean hasFields = (fields != null && fields.length() > 0) || (buttons != null && buttons.length() > 0);
        boolean hasTables = tables != null && tables.length() > 0;
        boolean hasParagraphs = paragraphs != null && paragraphs.length() > 0;

        setHeader(title, currentModuleTitle.isEmpty() ? "ePanchayat Site" : currentModuleTitle, "Open Web");
        leafActionStrip.setVisibility(View.VISIBLE);
        bodyContent.removeAllViews();

        // Sliding horizontal Section Tabs whenever a page has 2+ sections
        int sectionCount = (hasLinks ? 1 : 0) + (hasFields ? 1 : 0) + (hasTables ? 1 : 0) + (hasParagraphs ? 1 : 0);
        if (sectionCount >= 2) {
            List<TabItem> leafTabs = new ArrayList<>();
            leafTabs.add(new TabItem("all", "All Sections"));
            if (hasLinks) leafTabs.add(new TabItem("links", "Links (" + links.length() + ")"));
            if (hasFields) {
                int fc = fields != null ? fields.length() : 0;
                leafTabs.add(new TabItem("form", fc > 0 ? "Form (" + fc + ")" : "Actions"));
            }
            if (hasTables) leafTabs.add(new TabItem("table", "Tables (" + tables.length() + ")"));
            if (hasParagraphs) leafTabs.add(new TabItem("summary", "Summary"));
            boolean validTab = false;
            for (TabItem t : leafTabs) if (t.key.equals(selectedLeafTab)) validTab = true;
            if (!validTab) selectedLeafTab = "all";
            bodyContent.addView(buildSlidingTabStrip(leafTabs, selectedLeafTab, key -> {
                selectedLeafTab = key;
                if (lastNativePage != null) renderNativePageView(lastNativePage);
            }), margins(0, 0, 0, dp(10)));
        } else {
            selectedLeafTab = "all";
        }

        boolean showLinks = hasLinks && ("all".equals(selectedLeafTab) || "links".equals(selectedLeafTab));
        boolean showFields = hasFields && ("all".equals(selectedLeafTab) || "form".equals(selectedLeafTab));
        boolean showTables = hasTables && ("all".equals(selectedLeafTab) || "table".equals(selectedLeafTab));
        boolean showParagraphs = hasParagraphs && ("all".equals(selectedLeafTab) || "summary".equals(selectedLeafTab));

        // Alerts / status messages
        if (alerts != null) {
            for (int i = 0; i < alerts.length(); i++) {
                String msg = alerts.optString(i, "").trim();
                if (msg.isEmpty()) continue;
                boolean ok = msg.toLowerCase().contains("success") || msg.toLowerCase().contains("saved")
                        || msg.toLowerCase().contains("submitted");
                TextView ab = banner();
                showBanner(ab, msg, !ok);
                bodyContent.addView(ab);
            }
        }

        // Dynamic sub-page links rendered as 2-column Native Tiles!
        if (showLinks) {
            LinearLayout lHeadCard = card(bodyContent);
            lHeadCard.setPadding(dp(12), dp(10), dp(12), dp(10));
            lHeadCard.addView(h2("Sections & Links"));
            LinearLayout row = null;
            for (int i = 0; i < links.length(); i++) {
                JSONObject lk = links.optJSONObject(i);
                if (lk == null) continue;
                String lbl = lk.optString("label", "");
                String lUrl = EpanchayatNavHelper.resolveSafeUrl(url, lk.optString("url", ""));
                if (lbl.isEmpty() || lUrl.isEmpty()) continue;
                if (i % 2 == 0) {
                    row = new LinearLayout(getContext());
                    row.setOrientation(LinearLayout.HORIZONTAL);
                    row.setWeightSum(2);
                    LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(-1, -2);
                    rlp.topMargin = dp(8);
                    lHeadCard.addView(row, rlp);
                }
                TextView tile = text(lbl, 12, dark ? 0xffcfe0f9 : OFFICIAL_BLUE_DARK, true);
                tile.setPadding(dp(10), dp(10), dp(10), dp(10));
                tile.setMinHeight(dp(52));
                tile.setGravity(Gravity.CENTER_VERTICAL);
                tile.setBackground(rounded(dark ? 0xff1e2f48 : 0xffedf3fc, cardStroke(), 10));
                tile.setMaxLines(2);
                tile.setOnClickListener(v -> openLeafPage(lbl, lUrl));
                LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(0, -2, 1);
                if (i % 2 == 0) tp.rightMargin = dp(4);
                else tp.leftMargin = dp(4);
                row.addView(tile, tp);
            }
            if (links.length() % 2 == 1 && row != null) {
                LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(0, 1, 1);
                sp.leftMargin = dp(4);
                row.addView(new View(getContext()), sp);
            }
        }

        // Dynamic Form Fields (select, input, textarea, checkbox, radio)
        if (showFields && fields != null && fields.length() > 0) {
            LinearLayout formCard = card(bodyContent);
            formCard.addView(h2("Filters & Entry Fields"));
            for (int i = 0; i < fields.length(); i++) {
                JSONObject f = fields.optJSONObject(i);
                if (f == null) continue;
                addNativePageField(formCard, f);
            }
        }

        // Action Buttons (Search, Get Report, Submit, Save, etc.)
        if (showFields && buttons != null && buttons.length() > 0) {
            LinearLayout btnCard = card(bodyContent);
            btnCard.setPadding(dp(12), dp(10), dp(12), dp(10));
            for (int i = 0; i < buttons.length(); i++) {
                JSONObject b = buttons.optJSONObject(i);
                if (b == null) continue;
                String bLbl = b.optString("label", "Submit");
                String bId = b.optString("id", "");
                String bName = b.optString("name", "");
                TextView btn = primaryBtn(bLbl);
                btn.setEnabled(!b.optBoolean("disabled", false));
                if (b.optBoolean("disabled", false)) btn.setBackground(rounded(0xff9aa8bc, 0, 24));
                btn.setOnClickListener(v -> {
                    lastNativePageSignature = "";
                    activeWeb().evaluateJavascript(
                            "window.epHubActions && window.epHubActions.clickPageButton("
                                    + JSONObject.quote(bId) + "," + JSONObject.quote(bName) + ","
                                    + JSONObject.quote(bLbl) + ")", null);
                });
                LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(-1, dp(44));
                if (i > 0) bp.topMargin = dp(8);
                btnCard.addView(btn, bp);
            }
        }

        // Data Tables (crisp blue-header scrollable Android tables!)
        if (showTables) {
            for (int t = 0; t < tables.length(); t++) {
                JSONObject tbl = tables.optJSONObject(t);
                if (tbl == null) continue;
                addNativeTable(bodyContent, tbl);
            }
        }

        // Plain summary paragraphs if no table/form/links
        if (showParagraphs) {
            LinearLayout pCard = card(bodyContent);
            for (int i = 0; i < paragraphs.length(); i++) {
                TextView pv = text(paragraphs.optString(i, ""), 13, primaryText(), false);
                pv.setPadding(0, dp(3), 0, dp(3));
                pCard.addView(pv);
            }
        }

        // Gentle hint pill
        TextView hint = text("Native view auto-generated from live portal · Tap Open Web anytime for original layout",
                11, mutedText(), false);
        hint.setGravity(Gravity.CENTER);
        hint.setPadding(dp(8), dp(8), dp(8), dp(2));
        bodyContent.addView(hint);
        bodyScroll.scrollTo(0, 0);
    }

    private void addNativePageField(LinearLayout parent, JSONObject f) {
        String key = f.optString("key", "");
        String kind = f.optString("kind", "input");
        String label = f.optString("label", key);
        boolean readOnly = f.optBoolean("readOnly", false);
        if (key.isEmpty()) return;

        if ("checkbox".equals(kind)) {
            CheckBox cb = new CheckBox(getContext());
            cb.setText(label);
            cb.setTextColor(primaryText());
            cb.setTextSize(13);
            cb.setEnabled(!readOnly);
            cb.setChecked(f.optBoolean("checked", false));
            cb.setOnCheckedChangeListener((bv, isChecked) ->
                    activeWeb().evaluateJavascript("window.epHubActions && window.epHubActions.setPageCheck("
                            + JSONObject.quote(key) + "," + isChecked + ")", null));
            parent.addView(cb, margins(0, dp(6), 0, dp(6)));
            return;
        }

        parent.addView(lbl(label), margins(0, dp(8), 0, dp(2)));
        if ("select".equals(kind)) {
            JSONArray opts = f.optJSONArray("options");
            List<String> vals = new ArrayList<>();
            List<String> names = new ArrayList<>();
            String sel = f.optString("value", "");
            int selIdx = 0;
            if (opts != null) {
                for (int i = 0; i < opts.length(); i++) {
                    JSONObject o = opts.optJSONObject(i);
                    if (o == null) continue;
                    String v = o.optString("value", "");
                    if (v.equals(sel)) selIdx = vals.size();
                    vals.add(v);
                    names.add(o.optString("label", v));
                }
            }
            Spinner sp = new Spinner(getContext());
            ArrayAdapter<String> ad = new ArrayAdapter<>(getContext(), android.R.layout.simple_spinner_item, names);
            ad.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
            sp.setAdapter(ad);
            if (!names.isEmpty()) sp.setSelection(selIdx);
            sp.setEnabled(!readOnly);
            sp.setBackground(rounded(dark ? 0xff121c2b : Color.WHITE, dark ? 0xff344a69 : 0xffc6d3e5, 10));
            sp.setPadding(dp(10), dp(8), dp(10), dp(8));
            final boolean[] init = {true};
            sp.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
                @Override public void onItemSelected(AdapterView<?> p, View v, int pos, long id) {
                    if (init[0]) { init[0] = false; return; }
                    if (pos < 0 || pos >= vals.size()) return;
                    if (f.optBoolean("hasPostBack", false)) lastNativePageSignature = "";
                    activeWeb().evaluateJavascript("window.epHubActions && window.epHubActions.setPageSelect("
                            + JSONObject.quote(key) + "," + JSONObject.quote(vals.get(pos)) + ")", null);
                }
                @Override public void onNothingSelected(AdapterView<?> p) {}
            });
            parent.addView(sp, margins(0, dp(2), 0, dp(6)));
        } else if ("radio".equals(kind)) {
            JSONArray opts = f.optJSONArray("options");
            RadioGroup rg = new RadioGroup(getContext());
            if (opts != null) {
                for (int i = 0; i < opts.length(); i++) {
                    JSONObject o = opts.optJSONObject(i);
                    if (o == null) continue;
                    String val = o.optString("value", o.optString("id", ""));
                    RadioButton rb = new RadioButton(getContext());
                    rb.setText(o.optString("label", val));
                    rb.setTextColor(primaryText());
                    rb.setTextSize(13);
                    rb.setEnabled(!o.optBoolean("readOnly", false));
                    rb.setId(View.generateViewId());
                    rb.setTag(val);
                    rg.addView(rb);
                    if (o.optBoolean("checked", false)) rg.check(rb.getId());
                }
            }
            rg.setOnCheckedChangeListener((g, cid) -> {
                View c = g.findViewById(cid);
                if (c == null || c.getTag() == null) return;
                activeWeb().evaluateJavascript("window.epHubActions && window.epHubActions.setPageRadio("
                        + JSONObject.quote(key) + "," + JSONObject.quote(String.valueOf(c.getTag())) + ")", null);
            });
            parent.addView(rg, margins(0, dp(2), 0, dp(6)));
        } else {
            String it = f.optString("inputType", "text");
            int androidType = "textarea".equals(kind)
                    ? (InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE)
                    : ("number".equals(it) ? InputType.TYPE_CLASS_NUMBER
                    : ("password".equals(it) ? (InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD)
                    : InputType.TYPE_CLASS_TEXT));
            EditText et = input(f.optString("placeholder", ""), androidType, "password".equals(it));
            if ("textarea".equals(kind)) { et.setSingleLine(false); et.setMinLines(2); }
            et.setText(f.optString("value", ""));
            et.setEnabled(!readOnly);
            int maxLen = Math.max(1, Math.min(500, f.optInt("maxLength", 120)));
            et.setFilters(new InputFilter[]{new InputFilter.LengthFilter(maxLen)});
            et.addTextChangedListener(new TextWatcher() {
                @Override public void beforeTextChanged(CharSequence s, int st, int c, int a) {}
                @Override public void onTextChanged(CharSequence s, int st, int b, int c) {}
                @Override public void afterTextChanged(Editable s) {
                    activeWeb().evaluateJavascript("window.epHubActions && window.epHubActions.setPageField("
                            + JSONObject.quote(key) + "," + JSONObject.quote(s.toString()) + ")", null);
                }
            });
            parent.addView(et, margins(0, dp(2), 0, dp(6)));
        }
    }

    private void addNativeTable(LinearLayout parent, JSONObject tbl) {
        JSONArray headers = tbl.optJSONArray("headers");
        JSONArray rows = tbl.optJSONArray("rows");
        if (headers == null || rows == null) return;

        LinearLayout wrapper = card(parent);
        wrapper.setPadding(dp(4), dp(4), dp(4), dp(6));

        HorizontalScrollView hScroll = new HorizontalScrollView(getContext());
        LinearLayout table = new LinearLayout(getContext());
        table.setOrientation(LinearLayout.VERTICAL);

        // Blue header row matching approved Mockup 4
        LinearLayout hRow = new LinearLayout(getContext());
        hRow.setOrientation(LinearLayout.HORIZONTAL);
        hRow.setBackgroundColor(OFFICIAL_BLUE);
        for (int c = 0; c < headers.length(); c++) {
            TextView tv = text(headers.optString(c, ""), 12, Color.WHITE, true);
            tv.setPadding(dp(10), dp(9), dp(10), dp(9));
            tv.setMinWidth(dp(96));
            tv.setMaxWidth(dp(200));
            hRow.addView(tv);
        }
        table.addView(hRow);

        for (int r = 0; r < rows.length(); r++) {
            JSONArray rowArr = rows.optJSONArray(r);
            if (rowArr == null) continue;
            LinearLayout dRow = new LinearLayout(getContext());
            dRow.setOrientation(LinearLayout.HORIZONTAL);
            dRow.setBackgroundColor(r % 2 == 0 ? cardBg() : (dark ? 0xff1e2a3c : 0xfff4f7fc));
            for (int c = 0; c < rowArr.length(); c++) {
                TextView tv = text(rowArr.optString(c, ""), 12, primaryText(), false);
                tv.setPadding(dp(10), dp(8), dp(10), dp(8));
                tv.setMinWidth(dp(96));
                tv.setMaxWidth(dp(200));
                dRow.addView(tv);
            }
            table.addView(dRow);
        }

        hScroll.addView(table);
        wrapper.addView(hScroll);
        TextView cue = text("↔ Scroll horizontally for more columns", 10, mutedText(), false);
        cue.setGravity(Gravity.CENTER);
        cue.setPadding(0, dp(4), 0, 0);
        wrapper.addView(cue);
    }

    // ---- Connecting & Error States ----
    private void renderConnecting(String message) {
        activeScreen = "connecting";
        setHeader("ePanchayat Site", "Demand Register", "Open Web");
        bodyContent.removeAllViews();
        LinearLayout card = card(bodyContent);
        card.setGravity(Gravity.CENTER_HORIZONTAL);
        card.setPadding(dp(20), dp(30), dp(20), dp(26));
        ProgressBar pb = new ProgressBar(getContext());
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(dp(42), dp(42));
        p.gravity = Gravity.CENTER_HORIZONTAL;
        p.bottomMargin = dp(14);
        card.addView(pb, p);
        TextView tv = h2(message);
        tv.setGravity(Gravity.CENTER);
        card.addView(tv);
        TextView openWebBtn = stripButton("Open Web View", v -> toggleWeb(true));
        LinearLayout.LayoutParams wp = new LinearLayout.LayoutParams(-2, -2);
        wp.topMargin = dp(16);
        wp.gravity = Gravity.CENTER_HORIZONTAL;
        card.addView(openWebBtn, wp);
    }

    private void renderError(String message) {
        activeScreen = "error";
        bodyContent.removeAllViews();
        LinearLayout card = card(bodyContent);
        card.setGravity(Gravity.CENTER_HORIZONTAL);
        card.setPadding(dp(20), dp(24), dp(20), dp(20));
        card.addView(h2("Connection Issue"));
        TextView msg = text(message, 13, mutedText(), false);
        msg.setGravity(Gravity.CENTER);
        msg.setPadding(0, dp(8), 0, dp(16));
        card.addView(msg);
        TextView retry = primaryBtn("Retry");
        retry.setOnClickListener(v -> {
            activeScreen = "";
            renderConnecting("Connecting to Telangana ePanchayat...");
            mainHandler.postDelayed(loadTimeout, 25000);
            web.loadUrl(PortalSession.initialHubUrl());
        });
        card.addView(retry, new LinearLayout.LayoutParams(-1, dp(46)));
        TextView openWebBtn = stripButton("Open Web View", v -> toggleWeb(true));
        LinearLayout.LayoutParams wp = new LinearLayout.LayoutParams(-2, -2);
        wp.topMargin = dp(12);
        wp.gravity = Gravity.CENTER_HORIZONTAL;
        card.addView(openWebBtn, wp);
    }

    // ---- Sliding Tabs Helper ----
    private interface TabListener { void onSelect(String key); }
    private static final class TabItem {
        final String key;
        final String label;
        TabItem(String key, String label) { this.key = key; this.label = label; }
    }

    private HorizontalScrollView buildSlidingTabStrip(List<TabItem> tabs, String activeKey, TabListener listener) {
        HorizontalScrollView scroll = new HorizontalScrollView(getContext());
        scroll.setHorizontalScrollBarEnabled(false);
        LinearLayout row = new LinearLayout(getContext());
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(2), 0, dp(2));
        for (int i = 0; i < tabs.size(); i++) {
            TabItem tab = tabs.get(i);
            boolean active = tab.key.equals(activeKey);
            TextView pill = text(tab.label, 12,
                    active ? Color.WHITE : (dark ? 0xffcfe0f9 : OFFICIAL_BLUE_DARK), true);
            pill.setSingleLine(true);
            pill.setPadding(dp(13), dp(7), dp(13), dp(7));
            pill.setBackground(rounded(
                    active ? OFFICIAL_BLUE : cardBg(),
                    active ? OFFICIAL_BLUE : cardStroke(), 18));
            pill.setElevation(active ? dp(2) : dp(0));
            pill.setOnClickListener(v -> listener.onSelect(tab.key));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
            if (i > 0) lp.leftMargin = dp(7);
            row.addView(pill, lp);
        }
        scroll.addView(row);
        return scroll;
    }

    // ---- UI Helpers ----
    private void setHeader(String title, String sub, String rightText) {
        headerTitle.setText(title);
        headerSub.setText(sub);
        headerRightBtn.setText(rightText);
    }

    private TextView stripButton(String label, OnClickListener click) {
        TextView tv = text(label, 12, dark ? 0xffcfe0f9 : OFFICIAL_BLUE_DARK, true);
        tv.setPadding(dp(11), dp(6), dp(11), dp(6));
        tv.setBackground(rounded(cardBg(), cardStroke(), 16));
        tv.setOnClickListener(click);
        return tv;
    }

    private View stripGap(int widthPx) {
        return new View(getContext()) {
            @Override protected void onMeasure(int w, int h) { setMeasuredDimension(widthPx, 1); }
        };
    }

    private void addBadge(LinearLayout parent, String label) {
        LinearLayout w = new LinearLayout(getContext());
        w.setGravity(Gravity.CENTER);
        w.setPadding(0, 0, 0, dp(10));
        TextView b = text("🛡  " + label, 12, dark ? 0xff93e0b8 : SUCCESS_GREEN, true);
        b.setPadding(dp(12), dp(5), dp(12), dp(5));
        b.setBackground(rounded(dark ? 0xff163326 : 0xffe4f5ec, 0, 14));
        w.addView(b);
        parent.addView(w);
    }

    private LinearLayout card(LinearLayout parent) {
        LinearLayout c = new LinearLayout(getContext());
        c.setOrientation(LinearLayout.VERTICAL);
        c.setPadding(dp(16), dp(15), dp(16), dp(15));
        c.setBackground(rounded(cardBg(), cardStroke(), 16));
        c.setElevation(dp(1));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.bottomMargin = dp(10);
        parent.addView(c, lp);
        return c;
    }

    private TextView banner() {
        TextView b = text("", 13, ERROR_RED, false);
        b.setPadding(dp(11), dp(8), dp(11), dp(8));
        b.setVisibility(View.GONE);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.bottomMargin = dp(10);
        b.setLayoutParams(lp);
        return b;
    }

    private void showBanner(TextView b, String msg, boolean error) {
        if (b == null) return;
        b.setText(msg);
        b.setTextColor(error ? (dark ? 0xffffb4ab : ERROR_RED) : (dark ? 0xff93e0b8 : SUCCESS_GREEN));
        b.setBackground(rounded(
                error ? (dark ? 0xff421c19 : 0xfffdecea) : (dark ? 0xff163326 : 0xffe4f5ec),
                error ? (dark ? 0xff7b2f28 : 0xfff5c2bd) : (dark ? 0xff275f44 : 0xffb3e3c9), 10));
        b.setVisibility(View.VISIBLE);
    }

    private TextView h2(String s) { return text(s, 17, primaryText(), true); }
    private TextView lbl(String s) { return text(s, 12, mutedText(), true); }

    private EditText input(String hint, int type, boolean pass) {
        EditText e = new EditText(getContext());
        e.setHint(hint);
        e.setHintTextColor(dark ? 0xff7e8fa6 : 0xff8a99ad);
        e.setTextColor(primaryText());
        e.setTextSize(15);
        e.setInputType(type);
        if (pass) e.setTransformationMethod(PasswordTransformationMethod.getInstance());
        e.setSingleLine(true);
        e.setPadding(dp(13), dp(11), dp(13), dp(11));
        e.setBackground(rounded(dark ? 0xff121c2b : Color.WHITE, dark ? 0xff344a69 : 0xffc6d3e5, 10));
        return e;
    }

    private FrameLayout passwordInput(String hint) {
        FrameLayout wrap = new FrameLayout(getContext());
        EditText e = input(hint, InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD, true);
        e.setPadding(dp(13), dp(11), dp(42), dp(11));
        wrap.addView(e, new FrameLayout.LayoutParams(-1, -2));
        final boolean[] shown = {false};
        TextView eye = text("👁", 16, mutedText(), false);
        eye.setGravity(Gravity.CENTER);
        eye.setOnClickListener(v -> {
            shown[0] = !shown[0];
            int sel = e.getSelectionEnd();
            e.setTransformationMethod(shown[0] ? null : PasswordTransformationMethod.getInstance());
            if (sel >= 0) e.setSelection(Math.min(sel, e.getText().length()));
        });
        wrap.addView(eye, new FrameLayout.LayoutParams(dp(40), dp(44), Gravity.END | Gravity.CENTER_VERTICAL));
        wrap.setTag(e);
        return wrap;
    }

    private TextView primaryBtn(String label) {
        TextView b = text(label, 15, Color.WHITE, true);
        b.setGravity(Gravity.CENTER);
        b.setBackground(rounded(OFFICIAL_BLUE, 0, 24));
        return b;
    }

    private void setBusy(TextView b, boolean enabled, String label) {
        if (b == null) return;
        b.setEnabled(enabled);
        b.setText(label);
        b.setBackground(rounded(enabled ? OFFICIAL_BLUE : 0xff7b97be, 0, 24));
    }

    private TextView text(String v, int sp, int color, boolean bold) {
        TextView tv = new TextView(getContext());
        tv.setText(v);
        tv.setTextSize(sp);
        tv.setTextColor(color);
        if (bold) tv.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        return tv;
    }

    private LinearLayout.LayoutParams margins(int l, int t, int r, int b) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.setMargins(l, t, r, b);
        return lp;
    }

    private GradientDrawable rounded(int fill, int stroke, int radiusDp) {
        GradientDrawable gd = new GradientDrawable();
        gd.setColor(fill);
        gd.setCornerRadius(dp(radiusDp));
        if (stroke != 0) gd.setStroke(dp(1), stroke);
        return gd;
    }

    private static String moduleGlyph(String label) {
        String k = label.toLowerCase();
        if (k.contains("house tax new")) return "🏘";
        if (k.contains("house tax")) return "🏠";
        if (k.contains("egramswaraj")) return "🏛";
        if (k.contains("pris")) return "👥";
        if (k.contains("gp monitoring new")) return "🖥";
        if (k.contains("gp monitoring")) return "📊";
        if (k.contains("grant")) return "₹";
        if (k.contains("epmis")) return "📑";
        if (k.contains("hrms")) return "🪪";
        if (k.contains("support")) return "🎧";
        return "🌐";
    }

    private int pageBg() { return dark ? 0xff101a28 : 0xffeef3fb; }
    private int cardBg() { return dark ? 0xff192538 : Color.WHITE; }
    private int cardStroke() { return dark ? 0xff293a54 : 0xffdce6f4; }
    private int primaryText() { return dark ? 0xffeef4fc : 0xff1a2433; }
    private int mutedText() { return dark ? 0xff9db0ca : 0xff5a6b82; }
    private int dp(int n) { return Math.round(n * getResources().getDisplayMetrics().density); }

    private static Bitmap decodeDataUrl(String dataUrl) {
        try {
            int comma = dataUrl.indexOf(',');
            if (comma < 0) return null;
            byte[] bytes = Base64.decode(dataUrl.substring(comma + 1), Base64.DEFAULT);
            return BitmapFactory.decodeByteArray(bytes, 0, bytes.length);
        } catch (Exception e) {
            return null;
        }
    }

    @Override protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        disposed = true;
        mainHandler.removeCallbacksAndMessages(null);
        if (popup != null) { disposeWeb(popup); popup = null; }
        disposeWeb(web);
    }

    private static void disposeWeb(WebView w) {
        w.stopLoading();
        w.removeJavascriptInterface("EpanchayatHubBridge");
        if (w.getParent() instanceof ViewGroup) ((ViewGroup) w.getParent()).removeView(w);
        w.destroy();
    }

    private static String readAsset(Context ctx, String name) {
        try (InputStream in = ctx.getAssets().open(name);
                ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            byte[] buf = new byte[4096];
            int n;
            while ((n = in.read(buf)) != -1) out.write(buf, 0, n);
            return new String(out.toByteArray(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            return "";
        }
    }
}
