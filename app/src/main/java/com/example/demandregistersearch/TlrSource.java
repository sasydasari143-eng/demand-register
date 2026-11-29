package com.example.demandregistersearch;

import android.content.Context;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import org.json.JSONArray;
import org.json.JSONObject;
import org.json.JSONTokener;

import java.util.Locale;

final class TlrSource {
    static final String PORTAL = "https://epanchayat.telangana.gov.in/DashboradC?servtype=TLR";
    private static final String HOST = "epanchayat.telangana.gov.in";
    private static final String READ_REPORT =
            "(function(){var text=e=>(e.innerText||e.textContent||'').trim();"
            + "var selected=Array.from(document.querySelectorAll('select')).map(s=>({"
            + "key:((s.labels&&s.labels[0]&&text(s.labels[0]))||s.name||s.id||''),"
            + "value:s.selectedOptions[0]?text(s.selectedOptions[0]):'',code:s.value}));"
            + "var facts=Array.from(document.querySelectorAll('tr')).map(r=>Array.from(r.cells).map(text))"
            + ".filter(r=>r.length>=2&&r.length<=4);"
            + "document.querySelectorAll('dt').forEach(e=>{if(e.nextElementSibling)facts.push([text(e),text(e.nextElementSibling)])});"
            + "var links=Array.from(document.querySelectorAll('a[href]')).filter(a=>/\\/TLR(?:\\/|$)/i.test(new URL(a.href).pathname))"
            + ".map(a=>a.href);"
            + "var tables=Array.from(document.querySelectorAll('table')).map(function(t){"
            + "var headers=t.tHead&&t.tHead.rows.length?Array.from(t.tHead.rows[t.tHead.rows.length-1].cells).map(text):[];"
            + "var rows=Array.from(t.tBodies).flatMap(b=>Array.from(b.rows));"
            + "var expected=rows.length;"
            + "if(window.jQuery&&jQuery.fn.dataTable&&jQuery.fn.dataTable.isDataTable(t)){"
            + "var api=jQuery(t).DataTable(); expected=api.page.info().recordsTotal;"
            + "rows=api.rows().nodes().toArray();}"
            + "if(!headers.length&&rows.length&&rows[0].querySelector('th'))headers=Array.from(rows.shift().cells).map(text);"
            + "return {headers,rows:rows.map(r=>Array.from(r.cells).map(text)),expected:expected};});"
            + "return JSON.stringify({url:location.href,title:document.title,heading:"
            + "Array.from(document.querySelectorAll('h1,h2,h3,h4,h5,caption')).map(text).join(' '),selected,facts,links,tables});})()";

    interface Result {
        void accept(JSONObject report, String message);
    }

    static boolean official(String url) {
        Uri parsed = Uri.parse(url);
        return "https".equalsIgnoreCase(parsed.getScheme()) && HOST.equalsIgnoreCase(parsed.getHost())
                && parsed.getUserInfo() == null && (parsed.getPort() == -1 || parsed.getPort() == 443);
    }

    private final WebView web;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final String district;
    private final String mandal;
    private final String village;
    private final String lgd;
    private final Result result;
    private boolean finished;
    private int lookups;
    private int polls;
    private int navigation;
    private final Runnable timeout = () -> finish(null, "The official TLR report could not be verified.");

    TlrSource(Context context, String district, String mandal, String village, String lgd, Result result) {
        this.district = district;
        this.mandal = mandal;
        this.village = village;
        this.lgd = lgd;
        this.result = result;
        web = new WebView(context);
        web.getSettings().setJavaScriptEnabled(true);
        web.getSettings().setDomStorageEnabled(true);
        web.getSettings().setAllowFileAccess(false);
        web.getSettings().setAllowContentAccess(false);
        web.setWebViewClient(new WebViewClient() {
            @Override public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                return request.isForMainFrame() && !official(request.getUrl().toString());
            }

            @Override public void onPageFinished(WebView view, String url) {
                if (!finished && official(url)) {
                    if ("/cs".equals(Uri.parse(url).getPath())) {
                        finish(null, "The official dashboard returned to the e-Panchayat home page. Open the dashboard and try Sync Now again.");
                        return;
                    }
                    int page = navigation;
                    handler.postDelayed(() -> readPage(page), 350);
                }
            }

            @Override public void onReceivedError(WebView view, WebResourceRequest request, WebResourceError error) {
                if (request.isForMainFrame() && !finished) retryDashboard();
            }
        });
    }

    void start(String url) {
        handler.postDelayed(timeout, 15000);
        load(official(url) ? url : PORTAL);
    }

    void cancel() {
        if (finished) return;
        finished = true;
        handler.removeCallbacksAndMessages(null);
        web.stopLoading();
        web.destroy();
    }

    private void readPage(int page) {
        if (finished || page != navigation) return;
        web.evaluateJavascript(READ_REPORT, reply -> {
            if (finished || page != navigation) return;
            try {
                Object decoded = new JSONTokener(reply).nextValue();
                if (decoded instanceof String && inspect(new JSONObject((String) decoded))) return;
            } catch (Exception unreadable) {
                // The official page can still be loading.
            }
            if (++polls < 4) handler.postDelayed(() -> readPage(page), 650);
            else retryDashboard();
        });
    }

    private boolean inspect(JSONObject data) throws Exception {
        String url = data.getString("url");
        if (!official(url)) return false;
        String path = Uri.parse(url).getPath();
        boolean tlr = path != null && path.toLowerCase(Locale.ROOT).contains("/tlr/");
        String heading = key(data.getString("title") + " " + data.getString("heading"));
        tlr |= heading.contains("tradelicenserenewal") || heading.contains("tlrreport");
        if (tlr && matchesProfile(data)) {
            JSONArray tables = data.getJSONArray("tables");
            for (int i = 0; i < tables.length(); i++) {
                JSONObject table = tables.getJSONObject(i);
                JSONArray headers = table.getJSONArray("headers");
                int gp = column(headers, "gpname", "grampanchayat", "grampanchayatname", "panchayatname");
                int application = column(headers, "applicationnumber", "applicationno", "applicationid", "applno");
                if (gp < 0 || application < 0) continue;
                JSONArray rows = table.getJSONArray("rows");
                if (rows.length() < table.getInt("expected")) continue;
                boolean verified = true;
                for (int r = 0; r < rows.length(); r++) {
                    JSONArray row = rows.getJSONArray(r);
                    if (row.length() != headers.length() || !key(village).equals(key(row.optString(gp)))) {
                        verified = false;
                        break;
                    }
                }
                if (!verified) continue;
                table.put("url", url);
                finish(table, "");
                return true;
            }
        }
        if (!tlr && matchesProfile(data) && lookups < 3) {
            JSONArray links = data.getJSONArray("links");
            String unique = "";
            for (int i = 0; i < links.length(); i++) {
                String link = links.optString(i);
                if (!official(link)) continue;
                if (!unique.isEmpty() && !unique.equals(link)) return false;
                unique = link;
            }
            if (!unique.isEmpty()) {
                load(unique);
                return true;
            }
        }
        return false;
    }

    private boolean matchesProfile(JSONObject data) throws Exception {
        JSONArray facts = data.getJSONArray("facts");
        JSONArray selected = data.getJSONArray("selected");
        return matches(facts, selected, district, "district", "districtname")
                && matches(facts, selected, mandal, "mandal", "mandalname", "block")
                && matches(facts, selected, village, "gp", "gpname", "grampanchayat", "grampanchayatname", "panchayatname", "village")
                && matches(facts, selected, lgd, "lgd", "lgdcode", "gplgdcode", "grampanchayatlgdcode");
    }

    private boolean matches(JSONArray facts, JSONArray selected, String expected, String... labels) throws Exception {
        for (int i = 0; i < selected.length(); i++) {
            JSONObject item = selected.getJSONObject(i);
            if (sameLabel(item.optString("key"), labels) && key(expected).equals(key(item.optString("value")))) return true;
        }
        for (int i = 0; i < facts.length(); i++) {
            JSONArray row = facts.getJSONArray(i);
            for (int cell = 0; cell + 1 < row.length(); cell += 2) {
                if (sameLabel(row.optString(cell), labels)
                        && key(expected).equals(key(row.optString(cell + 1)))) return true;
            }
        }
        return false;
    }

    private static int column(JSONArray headers, String... labels) {
        for (int i = 0; i < headers.length(); i++) if (sameLabel(headers.optString(i), labels)) return i;
        return -1;
    }

    private static boolean sameLabel(String value, String... labels) {
        String key = key(value);
        for (String label : labels) if (key.equals(label)) return true;
        return false;
    }

    private static String key(String text) {
        return text.toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{M}\\p{N}]", "");
    }

    private void retryDashboard() {
        if (finished) return;
        if (lookups < 2 && !PORTAL.equals(web.getUrl())) load(PORTAL);
        else finish(null, "Profile details or the official TLR report could not be verified. No new records were saved.");
    }

    private void load(String url) {
        lookups++;
        polls = 0;
        navigation++;
        web.loadUrl(url);
    }

    private void finish(JSONObject report, String message) {
        if (finished) return;
        cancel();
        result.accept(report, message);
    }
}
