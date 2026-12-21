package com.example.demandregistersearch;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.TextView;

import org.json.JSONArray;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

final class HouseTaxPortal extends WebView {
    static final String URL = "https://epanchayat.telangana.gov.in/houseTaxAssesseeDetails";
    private static final String BACK_TO_REPORTS = "demandregister://house-tax/back";
    private final Handler handler = new Handler(Looper.getMainLooper());
    private int navigation;
    private boolean closed;
    private String villageId = "";
    private Runnable pendingChoice;
    private boolean opened;
    private final MainActivity activity;
    private final String profileKey;

    void openSelections() {
        opened = true;
        if (pendingChoice != null) pendingChoice.run();
    }

    HouseTaxPortal(MainActivity context, TextView status, TextView searchAgain, Runnable back,
            String district, String mandal, String village) {
        super(context);
        activity = context;
        profileKey = context.tlrProfile();
        String script = readAutofill(context);
        String profile = new JSONArray(Arrays.asList(district, mandal, village)).toString();
        setVisibility(View.INVISIBLE);
        getSettings().setJavaScriptEnabled(true);
        getSettings().setDomStorageEnabled(true);
        getSettings().setAllowFileAccess(false);
        getSettings().setAllowContentAccess(false);
        getSettings().setUseWideViewPort(true);
        getSettings().setLoadWithOverviewMode(true);
        getSettings().setBuiltInZoomControls(true);
        getSettings().setDisplayZoomControls(false);
        getSettings().setSupportMultipleWindows(false);
        setWebViewClient(new WebViewClient() {
            @Override public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                String target = request.getUrl().toString();
                if (BACK_TO_REPORTS.equals(target) && TlrRoute.official(view.getUrl())) {
                    post(() -> { if (!closed) back.run(); });
                    return true;
                }
                return !TlrRoute.official(target);
            }

            @Override public void onPageStarted(WebView view, String url, android.graphics.Bitmap icon) {
                navigation++;
                villageId = "";
                pendingChoice = null;
                searchAgain.setEnabled(false);
            }

            @Override public void onPageFinished(WebView view, String url) {
                if (closed || !TlrRoute.official(url) || !url.equals(view.getUrl())) return;
                PanchayatReportStyle.applyPortalHeadings(view);
                int page = ++navigation;
                autofill(script, profile, status, searchAgain, page, 0);
            }

            @Override public void onReceivedError(WebView view, WebResourceRequest request, WebResourceError error) {
                if (!request.isForMainFrame()) return;
                navigation++;
                status.setVisibility(View.VISIBLE);
                status.setText("The official House Tax portal could not be loaded.");
                searchAgain.setEnabled(true);
                setVisibility(View.INVISIBLE);
            }
        });
    }

    private void autofill(String script, String profile, TextView status, TextView searchAgain, int page, int attempt) {
        if (closed || page != navigation || !TlrRoute.official(getUrl())) return;
        evaluateJavascript(script + "(" + profile + "," + org.json.JSONObject.quote(villageId) + ")", result -> {
            if (closed || page != navigation) return;
            if (result != null && result.startsWith("[")) {
                try {
                    JSONArray entries = new JSONArray(result);
                    java.util.Map<String,String> options = new java.util.LinkedHashMap<>();
                    for (int i = 0; i < entries.length(); i++) {
                        JSONArray entry = entries.getJSONArray(i);
                        options.put(entry.getString(0), entry.getString(1));
                    }
                    String gp = new JSONArray(profile).getString(2);
                    villageId = VillageMatch.resolve(options, gp, activity.savedGp("assessee", profileKey));
                    autofill(script, profile, status, searchAgain, page, attempt);
                } catch (VillageMatch.Ambiguous e) {
                    pendingChoice = () -> {
                        if (closed || navigation != page) return;
                        pendingChoice = null;
                        activity.chooseGp(e.options, "assessee", profileKey,
                                () -> autofill(script, profile, status, searchAgain, page, attempt));
                    };
                    status.setVisibility(View.VISIBLE);
                    status.setText(e.getMessage());
                    searchAgain.setEnabled(true);
                    if (opened) openSelections();
                } catch (Exception missing) {
                    status.setVisibility(View.VISIBLE);
                    status.setText(missing.getMessage());
                    searchAgain.setEnabled(true);
                }
                return;
            }
            if ("\"ready\"".equals(result) || ("\"no-form\"".equals(result) && isShown())) {
                status.setVisibility(View.GONE);
                searchAgain.setEnabled(true);
                setVisibility(View.VISIBLE);
            } else if (attempt < 39 && script.length() > 0) {
                handler.postDelayed(() -> autofill(script, profile, status, searchAgain, page, attempt + 1), 500);
            } else {
                status.setVisibility(View.VISIBLE);
                status.setText("Could not match your GP profile to the official search form.");
                searchAgain.setEnabled(true);
                setVisibility(View.INVISIBLE);
            }
        });
    }

    private static String readAutofill(Context context) {
        try (InputStream input = context.getAssets().open("house-tax-autofill.js");
                ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            byte[] bytes = new byte[4096];
            int count;
            while ((count = input.read(bytes)) != -1) output.write(bytes, 0, count);
            return new String(output.toByteArray(), StandardCharsets.UTF_8).trim();
        } catch (IOException unavailable) {
            return "";
        }
    }

    @Override protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        close();
    }

    void close() {
        if (closed) return;
        closed = true;
        stopLoading();
        handler.removeCallbacksAndMessages(null);
        handler.post(() -> {
            if (getParent() instanceof android.view.ViewGroup) {
                ((android.view.ViewGroup) getParent()).removeView(this);
            }
            destroy();
        });
    }
}
