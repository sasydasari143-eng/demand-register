package com.example.demandregistersearch;

import android.content.Context;
import android.content.SharedPreferences;
import android.webkit.CookieManager;
import android.webkit.WebView;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URI;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

/**
 * Shared, persisted session state between ePanchayat Site and Jalasiri Works Entry.
 *
 * Security notes:
 * - Stores ONLY login state flags and sync timestamps in SharedPreferences (never passwords/OTPs).
 * - Actual authentication cookies remain strictly inside Android CookieManager, flushed on every transition.
 * - Background keep-alive pings official HTTPS endpoints with the user's existing cookie only.
 * - Logging out from either ePanchayat Site or Jalasiri clears BOTH flags, cookies, and keep-alive.
 */
final class PortalSession {
    static final String START_URL = "https://epanchayat.telangana.gov.in/cs";
    static final String HOME_URL = "https://epanchayat.telangana.gov.in/ihome";
    static final String LOGOUT_URL = "https://epanchayat.telangana.gov.in/logout";
    static final String JALASIRI_PROGRESS_URL =
            "https://tgprepanchayat.telangana.gov.in/GPMWEBNEW/UI/GramPanchayat/SoakPitProgress.aspx";

    private static final String PREFS_NAME = "portal_session_sync";
    private static final String KEY_PRIMARY = "primary_logged_in";
    private static final String KEY_GPM = "gpm_logged_in";
    private static final String KEY_LAST_SYNC_MS = "last_sync_ms";
    private static final String KEY_LAST_SOURCE = "last_source";
    private static final long RESUME_CHECK_COOLDOWN_MS = TimeUnit.MINUTES.toMillis(2);

    private static final ExecutorService EXECUTOR = Executors.newSingleThreadExecutor();

    private static volatile boolean initialized;
    private static volatile boolean primaryLoggedIn;
    private static volatile boolean gpmLoggedIn;
    private static volatile long lastSyncMs;
    private static volatile String lastSource = "";

    interface SyncCallback {
        void onComplete(boolean primaryAlive, boolean gpmAlive, boolean networkError);
    }

    private PortalSession() {}

    static synchronized void init(Context context) {
        if (context == null) return;
        Context app = context.getApplicationContext();
        SharedPreferences prefs = app.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        primaryLoggedIn = prefs.getBoolean(KEY_PRIMARY, false);
        gpmLoggedIn = primaryLoggedIn && prefs.getBoolean(KEY_GPM, false);
        lastSyncMs = prefs.getLong(KEY_LAST_SYNC_MS, 0L);
        lastSource = prefs.getString(KEY_LAST_SOURCE, "");
        initialized = true;
        if (primaryLoggedIn) {
            PortalKeepAliveJobService.schedule(app);
        }
    }

    static void configureCookies(WebView webView) {
        CookieManager cookies = CookieManager.getInstance();
        cookies.setAcceptCookie(true);
        cookies.setAcceptThirdPartyCookies(webView, true);
    }

    static void flushCookies() {
        try {
            CookieManager.getInstance().flush();
        } catch (Throwable ignored) {}
    }

    static void markPrimaryLoggedIn() {
        markPrimaryLoggedIn(null, "");
    }

    static void markPrimaryLoggedIn(Context context, String source) {
        primaryLoggedIn = true;
        lastSyncMs = System.currentTimeMillis();
        if (source != null && !source.isEmpty()) lastSource = source;
        persist(context);
        flushCookies();
        if (context != null) PortalKeepAliveJobService.schedule(context.getApplicationContext());
    }

    static void markGpmLoggedIn() {
        markGpmLoggedIn(null, "");
    }

    static void markGpmLoggedIn(Context context, String source) {
        primaryLoggedIn = true;
        gpmLoggedIn = true;
        lastSyncMs = System.currentTimeMillis();
        if (source != null && !source.isEmpty()) lastSource = source;
        persist(context);
        flushCookies();
        if (context != null) PortalKeepAliveJobService.schedule(context.getApplicationContext());
    }

    static boolean isPrimaryLoggedIn() {
        return primaryLoggedIn;
    }

    static boolean isGpmLoggedIn() {
        return gpmLoggedIn;
    }

    static long getLastSyncMs() {
        return lastSyncMs;
    }

    static String getLastSource() {
        return lastSource;
    }

    static String initialJalasiriUrl() {
        return resolveInitialJalasiriUrl(primaryLoggedIn, gpmLoggedIn);
    }

    static String initialHubUrl() {
        return resolveInitialHubUrl(primaryLoggedIn);
    }

    static String resolveInitialJalasiriUrl(boolean primary, boolean gpm) {
        if (gpm) return JALASIRI_PROGRESS_URL;
        if (primary) return HOME_URL;
        return START_URL;
    }

    static String resolveInitialHubUrl(boolean primary) {
        return primary ? HOME_URL : START_URL;
    }

    static boolean isRedirectToLogin(int statusCode, String locationHeader) {
        if (statusCode < 300 || statusCode >= 400) return false;
        if (locationHeader == null || locationHeader.trim().isEmpty()) return false;
        String lower = locationHeader.trim().toLowerCase(Locale.ROOT);
        if (lower.contains("/cs") || lower.contains("/logout") || lower.contains("/login")) {
            return true;
        }
        try {
            String path = URI.create(locationHeader.trim()).getPath();
            return path == null || path.isEmpty() || "/".equals(path);
        } catch (IllegalArgumentException ignored) {
            return false;
        }
    }

    static boolean looksLikeUnauthenticatedHome(String bodySnippet) {
        if (bodySnippet == null) return false;
        String lower = bodySnippet.toLowerCase(Locale.ROOT);
        boolean hasLoginForm = lower.contains("id=\"npwd\"") || lower.contains("id='npwd'")
                || lower.contains("department login");
        boolean hasModules = lower.contains("gp monitoring new") || lower.contains("house tax new")
                || lower.contains("ihome") || lower.contains("epmis");
        return hasLoginForm && !hasModules;
    }

    static void onAppResume(Context context) {
        if (context == null) return;
        Context app = context.getApplicationContext();
        if (!initialized) init(app);
        flushCookies();
        if (!primaryLoggedIn) return;
        PortalKeepAliveJobService.schedule(app);
        long elapsed = System.currentTimeMillis() - lastSyncMs;
        if (elapsed < 0 || elapsed >= RESUME_CHECK_COOLDOWN_MS) {
            verifyAndKeepAlive(app, null);
        }
    }

    static void resetFlags() {
        resetFlags(null);
    }

    static void resetFlags(Context context) {
        primaryLoggedIn = false;
        gpmLoggedIn = false;
        lastSource = "";
        lastSyncMs = 0L;
        persist(context);
        if (context != null) PortalKeepAliveJobService.cancel(context.getApplicationContext());
    }

    static void clear(Runnable afterClear) {
        clear(null, afterClear);
    }

    static void clear(Context context, Runnable afterClear) {
        primaryLoggedIn = false;
        gpmLoggedIn = false;
        lastSource = "";
        lastSyncMs = 0L;
        persist(context);
        if (context != null) PortalKeepAliveJobService.cancel(context.getApplicationContext());
        CookieManager cookies = CookieManager.getInstance();
        cookies.removeAllCookies(ignored -> {
            cookies.flush();
            if (afterClear != null) afterClear.run();
        });
    }

    static void verifyAndKeepAlive(Context context, SyncCallback callback) {
        Context app = context != null ? context.getApplicationContext() : null;
        if (app != null && !initialized) init(app);
        if (!primaryLoggedIn) {
            if (callback != null) callback.onComplete(false, false, false);
            return;
        }
        EXECUTOR.execute(() -> {
            boolean primaryAlive = primaryLoggedIn;
            boolean gpmAlive = gpmLoggedIn;
            boolean networkError = false;
            try {
                String epCookie = CookieManager.getInstance().getCookie(HOME_URL);
                if (epCookie == null || epCookie.trim().isEmpty()) {
                    primaryAlive = false;
                    gpmAlive = false;
                } else {
                    int check = pingSessionUrl(HOME_URL, epCookie, true);
                    if (check == 0) {
                        primaryAlive = false;
                        gpmAlive = false;
                    } else if (check == -1) {
                        networkError = true;
                    }
                }

                if (primaryAlive && gpmAlive) {
                    String gpmCookie = CookieManager.getInstance().getCookie(JALASIRI_PROGRESS_URL);
                    if (gpmCookie == null || gpmCookie.trim().isEmpty()) {
                        gpmAlive = false;
                    } else {
                        int gpmCheck = pingSessionUrl(JALASIRI_PROGRESS_URL, gpmCookie, false);
                        if (gpmCheck == 0) gpmAlive = false;
                        else if (gpmCheck == -1) networkError = true;
                    }
                }

                if (!networkError) {
                    if (!primaryAlive) {
                        resetFlags(app);
                    } else {
                        primaryLoggedIn = true;
                        gpmLoggedIn = gpmAlive;
                        lastSyncMs = System.currentTimeMillis();
                        persist(app);
                        flushCookies();
                    }
                }
            } catch (Throwable ignored) {
                networkError = true;
            }
            if (callback != null) {
                callback.onComplete(primaryAlive, gpmAlive, networkError);
            }
        });
    }

    /**
     * @return 1 = alive, 0 = redirected to login / expired, -1 = transient network error
     */
    private static int pingSessionUrl(String targetUrl, String cookieHeader, boolean inspectBody) {
        HttpURLConnection conn = null;
        try {
            conn = (HttpURLConnection) new URL(targetUrl).openConnection();
            conn.setRequestMethod("GET");
            conn.setConnectTimeout(10000);
            conn.setReadTimeout(10000);
            conn.setInstanceFollowRedirects(false);
            conn.setRequestProperty("Cookie", cookieHeader);
            conn.setRequestProperty("User-Agent", "DemandRegister-Android/7.2");
            int code = conn.getResponseCode();
            if (code >= 300 && code < 400) {
                String loc = conn.getHeaderField("Location");
                return isRedirectToLogin(code, loc) ? 0 : 1;
            }
            if (code == HttpURLConnection.HTTP_OK) {
                if (inspectBody) {
                    StringBuilder sb = new StringBuilder();
                    try (BufferedReader br = new BufferedReader(
                            new InputStreamReader(conn.getInputStream(), StandardCharsets.UTF_8))) {
                        char[] buf = new char[2048];
                        int n;
                        while ((n = br.read(buf)) != -1 && sb.length() < 16384) {
                            sb.append(buf, 0, n);
                        }
                    }
                    if (looksLikeUnauthenticatedHome(sb.toString())) return 0;
                }
                return 1;
            }
            if (code == HttpURLConnection.HTTP_UNAUTHORIZED || code == HttpURLConnection.HTTP_FORBIDDEN) {
                return 0;
            }
            return -1;
        } catch (Throwable ignored) {
            return -1;
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    private static void persist(Context context) {
        if (context == null) return;
        context.getApplicationContext()
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putBoolean(KEY_PRIMARY, primaryLoggedIn)
                .putBoolean(KEY_GPM, gpmLoggedIn)
                .putLong(KEY_LAST_SYNC_MS, lastSyncMs)
                .putString(KEY_LAST_SOURCE, lastSource)
                .apply();
    }
}
