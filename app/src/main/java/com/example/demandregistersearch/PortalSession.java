package com.example.demandregistersearch;

import android.webkit.CookieManager;
import android.webkit.WebView;

final class PortalSession {
    static final String START_URL = "https://epanchayat.telangana.gov.in/cs";
    static final String HOME_URL = "https://epanchayat.telangana.gov.in/ihome";
    static final String LOGOUT_URL = "https://epanchayat.telangana.gov.in/logout";
    static final String JALASIRI_PROGRESS_URL =
            "https://tgprepanchayat.telangana.gov.in/GPMWEBNEW/UI/GramPanchayat/SoakPitProgress.aspx";

    private static boolean primaryLoggedIn;
    private static boolean gpmLoggedIn;

    private PortalSession() {}

    static void configureCookies(WebView webView) {
        CookieManager cookies = CookieManager.getInstance();
        cookies.setAcceptCookie(true);
        cookies.setAcceptThirdPartyCookies(webView, true);
    }

    static void markPrimaryLoggedIn() {
        primaryLoggedIn = true;
        CookieManager.getInstance().flush();
    }

    static void markGpmLoggedIn() {
        primaryLoggedIn = true;
        gpmLoggedIn = true;
        CookieManager.getInstance().flush();
    }

    static boolean isPrimaryLoggedIn() {
        return primaryLoggedIn;
    }

    static boolean isGpmLoggedIn() {
        return gpmLoggedIn;
    }

    static String initialJalasiriUrl() {
        if (gpmLoggedIn) return JALASIRI_PROGRESS_URL;
        if (primaryLoggedIn) return HOME_URL;
        return START_URL;
    }

    static String initialHubUrl() {
        return primaryLoggedIn ? HOME_URL : START_URL;
    }

    static void resetFlags() {
        primaryLoggedIn = false;
        gpmLoggedIn = false;
    }

    static void clear(Runnable afterClear) {
        primaryLoggedIn = false;
        gpmLoggedIn = false;
        CookieManager cookies = CookieManager.getInstance();
        cookies.removeAllCookies(ignored -> {
            cookies.flush();
            if (afterClear != null) afterClear.run();
        });
    }
}
