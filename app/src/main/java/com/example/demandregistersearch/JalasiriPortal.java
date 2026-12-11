package com.example.demandregistersearch;

import android.content.Context;
import android.os.Message;
import android.view.ViewGroup;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

final class JalasiriPortal extends FrameLayout {
    private static final String URL = "https://epanchayat.telangana.gov.in/cs";
    private final String navigationScript;
    private final WebView portal;
    private WebView popup;

    JalasiriPortal(Context context) {
        super(context);
        navigationScript = readScript(context);
        portal = createWebView();
        addView(portal, new LayoutParams(-1, -1));
        portal.loadUrl(URL);
    }

    private WebView createWebView() {
        WebView web = new WebView(getContext());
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
        web.setWebViewClient(new WebViewClient() {
            @Override public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                return !TlrRoute.official(request.getUrl().toString());
            }

            @Override public void onPageStarted(WebView view, String url, android.graphics.Bitmap icon) {
                if (!TlrRoute.official(url) && !"about:blank".equals(url)) {
                    view.stopLoading();
                    view.loadUrl("about:blank");
                }
            }

            @Override public void onPageFinished(WebView view, String url) {
                if (TlrRoute.official(url) && url.equals(view.getUrl())) {
                    PanchayatReportStyle.applyPortalHeadings(view);
                    if (!navigationScript.isEmpty()) view.evaluateJavascript(navigationScript, null);
                }
            }
        });
        web.setWebChromeClient(new WebChromeClient() {
            @Override public boolean onCreateWindow(WebView view, boolean dialog, boolean userGesture, Message result) {
                if (!TlrRoute.official(view.getUrl()) || popup != null) return false;
                popup = createWebView();
                addView(popup, new LayoutParams(-1, -1));
                ((WebView.WebViewTransport) result.obj).setWebView(popup);
                result.sendToTarget();
                return true;
            }

            @Override public void onCloseWindow(WebView view) {
                if (view != popup) return;
                popup = null;
                dispose(view);
            }
        });
        return web;
    }

    @Override protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        if (popup != null) {
            dispose(popup);
            popup = null;
        }
        dispose(portal);
    }

    private static void dispose(WebView web) {
        web.stopLoading();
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
