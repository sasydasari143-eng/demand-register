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
    private int navigation;
    private boolean closed;

    HouseTaxPortal(Context context, TextView status, String district, String mandal, String village) {
        super(context);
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
                return !TlrRoute.official(request.getUrl().toString());
            }

            @Override public void onPageFinished(WebView view, String url) {
                if (closed || !TlrRoute.official(url) || !url.equals(view.getUrl())) return;
                int page = ++navigation;
                autofill(script, profile, status, page, 0);
            }

            @Override public void onReceivedError(WebView view, WebResourceRequest request, WebResourceError error) {
                if (!request.isForMainFrame()) return;
                navigation++;
                status.setVisibility(View.VISIBLE);
                status.setText("The official House Tax portal could not be loaded.");
                setVisibility(View.INVISIBLE);
            }
        });
    }

    private void autofill(String script, String profile, TextView status, int page, int attempt) {
        if (closed || page != navigation || !TlrRoute.official(getUrl())) return;
        evaluateJavascript(script + "(" + profile + ")", result -> {
            if (closed || page != navigation) return;
            if ("\"ready\"".equals(result) || ("\"no-form\"".equals(result) && isShown())) {
                status.setVisibility(View.GONE);
                setVisibility(View.VISIBLE);
            } else if (attempt < 39 && script.length() > 0) {
                postDelayed(() -> autofill(script, profile, status, page, attempt + 1), 500);
            } else {
                status.setVisibility(View.VISIBLE);
                status.setText("Could not match your GP profile to the official search form.");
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
        if (closed) return;
        closed = true;
        stopLoading();
        new Handler(Looper.getMainLooper()).post(() -> {
            if (getParent() instanceof android.view.ViewGroup) {
                ((android.view.ViewGroup) getParent()).removeView(this);
            }
            destroy();
        });
    }
}
