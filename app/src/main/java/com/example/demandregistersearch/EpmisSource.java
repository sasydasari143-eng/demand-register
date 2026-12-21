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
import org.json.JSONException;
import org.json.JSONObject;
import org.json.JSONTokener;

import java.util.Collections;

final class EpmisSource {
    private static final String ORIGIN = "https://epanchayat.telangana.gov.in";
    private static final String HOME = ORIGIN + "/cs";
    private static final String ROOT = "/epmis/epmisPRHTAXDCBLive.jsp";
    private static final String DISTRICT = "/epmis/epmisPRHTAXMandDCBLive.jsp";
    private static final String MANDAL = "/epmis/epmisPRHTAXPancDCBLive.jsp";
    private static final String REPORT_SCRIPT =
            "(function(){const table=document.getElementById('report');if(!table||!table.tHead)return null;"
            + "const text=c=>c.textContent.replace(/\\s+/g,' ').trim();"
            + "const lines=Array.from(table.tHead.rows);const grid=lines.map(()=>[]);"
            + "lines.forEach((line,y)=>{let x=0;for(const cell of line.cells){"
            + "while(grid[y][x]!==undefined)x++;"
            + "for(let dy=0;dy<cell.rowSpan&&y+dy<lines.length;dy++)"
            + "for(let dx=0;dx<cell.colSpan;dx++)grid[y+dy][x+dx]=cell;"
            + "x+=cell.colSpan;}});"
            + "const headers=Array.from({length:grid[0].length},(_,i)=>"
            + "Array.from(new Set(grid.map(line=>line[i]))).filter(Boolean).map(text)"
            + ".filter(value=>value&&!/^District Wise DCB of GPs/i.test(value)).join(' / '));"
            + "const links=Array.from(table.querySelectorAll('tbody a[href]'),a=>[text(a),a.href]);"
            + "return JSON.stringify({headers,links,rows:Array.from(table.tBodies).flatMap(body=>"
            + "Array.from(body.rows,row=>Array.from(row.cells,text)))});})()";

    interface Result {
        void accept(JSONObject report, String message);
    }

    private final WebView web;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final String district;
    private final String mandal;
    private final String village;
    String savedVillage = "";
    private final String lgd;
    private final Result result;
    private final JSONObject reports = new JSONObject();
    private String expectedPath;
    private Uri districtLink;
    private Uri mandalLink;
    private boolean closed;
    private int generation;

    EpmisSource(Context context, String district, String mandal, String village, String lgd, Result result) {
        this.district = district;
        this.mandal = mandal;
        this.village = village;
        this.lgd = lgd;
        this.result = result;
        web = new WebView(context);
        web.getSettings().setJavaScriptEnabled(true);
        web.getSettings().setAllowFileAccess(false);
        web.getSettings().setAllowContentAccess(false);
        web.setWebViewClient(new WebViewClient() {
            @Override public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                return request.isForMainFrame() && !TlrRoute.official(request.getUrl().toString());
            }

            @Override public void onPageFinished(WebView view, String url) {
                if (closed || !url.equals(view.getUrl())) return;
                if (!TlrRoute.official(url) || !expectedPath.equals(Uri.parse(url).getPath())) {
                    finish(null, "The official EPMIS page could not be reached.");
                } else if (HOME.equals(url)) {
                    load(ORIGIN + ROOT, url);
                } else {
                    int request = generation;
                    handler.postDelayed(() -> read(url, request), 150);
                }
            }

            @Override public void onReceivedError(WebView view, WebResourceRequest request, WebResourceError error) {
                if (request.isForMainFrame()) finish(null, "Could not read the official EPMIS report.");
            }
        });
    }

    void start() {
        handler.postDelayed(() -> finish(null, "The official EPMIS report timed out."), 45000);
        load(HOME, null);
    }

    void cancel() {
        if (closed) return;
        closed = true;
        handler.removeCallbacksAndMessages(null);
        web.stopLoading();
        web.destroy();
    }

    private void load(String url, String referer) {
        expectedPath = Uri.parse(url).getPath();
        generation++;
        if (referer == null) web.loadUrl(url);
        else web.loadUrl(url, Collections.singletonMap("Referer", referer));
    }

    private void read(String url, int request) {
        if (closed || request != generation) return;
        String stage = expectedPath;
        web.evaluateJavascript(REPORT_SCRIPT, raw -> {
            if (closed || request != generation) return;
            try {
                Object decoded = new JSONTokener(raw).nextValue();
                if (!(decoded instanceof String)) {
                    finish(null, "The official EPMIS report table was unavailable.");
                    return;
                }
                JSONObject data = new JSONObject((String) decoded);
                Uri current = Uri.parse(url);
                if (ROOT.equals(stage)) {
                    reports.put("district", selectArea(data, "district", district, ""));
                    String link = findLink(data.getJSONArray("links"), district, DISTRICT);
                    if (mandal.isEmpty()) {
                        if (link != null) reports.put("year", Uri.parse(link).getQueryParameter("finyear"));
                        finish(reports, "");
                        return;
                    }
                    if (link == null) {
                        finish(null, "The official mandal report link was unavailable for " + district + ".");
                        return;
                    }
                    districtLink = Uri.parse(link);
                    reports.put("year", districtLink.getQueryParameter("finyear"));
                    load(link, url);
                } else if (DISTRICT.equals(stage)) {
                    if (!sameParam(current, districtLink, "distcode")
                            || !sameParam(current, districtLink, "finyear")) {
                        finish(null, "The EPMIS page no longer matches the selected district and year.");
                        return;
                    }
                    reports.put("mandal", selectArea(data, "mandal", mandal, ""));
                    if (village.isEmpty()) {
                        finish(reports, "");
                        return;
                    }
                    String link = findLink(data.getJSONArray("links"), mandal, MANDAL);
                    if (link == null) {
                        finish(null, "The official Gram Panchayat report link was unavailable for " + mandal + ".");
                        return;
                    }
                    mandalLink = Uri.parse(link);
                    load(link, url);
                } else {
                    if (!sameParam(current, mandalLink, "distcode")
                            || !sameParam(current, mandalLink, "mandcode")
                            || !sameParam(current, mandalLink, "finyear")) {
                        finish(null, "The EPMIS page no longer matches the selected mandal and year.");
                        return;
                    }
                    try {
                        reports.put("panchayat", selectGp(data, village, savedVillage, lgd));
                    } catch (VillageMatch.Ambiguous e) {
                        finish(VillageChoice.report(e), e.getMessage());
                        return;
                    } catch (java.io.IOException missing) {
                        finish(null, missing.getMessage());
                        return;
                    }
                    finish(reports, "");
                }
            } catch (JSONException malformed) {
                String area = ROOT.equals(stage) ? district : DISTRICT.equals(stage) ? mandal : village;
                finish(null, "Could not read a unique EPMIS report row for " + area + ".");
            }
        });
    }

    private String findLink(JSONArray links, String name, String target) throws JSONException {
        String chosen = null;
        for (int i = 0; i < links.length(); i++) {
            JSONArray entry = links.getJSONArray(i);
            if (!TlrRoute.same(name, entry.getString(0))) continue;
            String url = entry.getString(1);
            if (!TlrRoute.official(url)) continue;
            Uri uri = Uri.parse(url);
            if (!target.equals(uri.getPath()) || uri.getQueryParameter("distcode") == null
                    || uri.getQueryParameter("finyear") == null) continue;
            if (MANDAL.equals(target) && (districtLink == null
                    || !sameParam(uri, districtLink, "distcode")
                    || !sameParam(uri, districtLink, "finyear")
                    || uri.getQueryParameter("mandcode") == null)) continue;
            if (chosen != null && !chosen.equals(url)) return null;
            chosen = url;
        }
        return chosen;
    }

    private static boolean sameParam(Uri first, Uri other, String name) {
        String expected = other.getQueryParameter(name);
        return expected != null && expected.equals(first.getQueryParameter(name));
    }

    private static JSONObject selectGp(JSONObject data, String village, String saved, String lgd)
            throws JSONException, java.io.IOException {
        JSONArray headers = data.getJSONArray("headers"), rows = data.getJSONArray("rows");
        int name = -1, code = -1;
        for (int j = 0; j < headers.length(); j++) {
            String key = TlrRoute.key(headers.getString(j));
            if ("panchayat".equals(key) || "grampanchayat".equals(key)) name = j;
            if ("lgdcode".equals(key) || "gplgdcode".equals(key)) code = j;
        }
        if (name < 0) throw new JSONException("Panchayat column missing");
        java.util.Map<String,String> options = new java.util.LinkedHashMap<>();
        java.util.Map<String,JSONArray> byId = new java.util.HashMap<>();
        for (int i = 0; i < rows.length(); i++) {
            JSONArray row = rows.getJSONArray(i);
            if (row.length() != headers.length()) continue;
            String label = row.getString(name);
            String id = code >= 0 ? row.optString(code).trim() : label;
            if (byId.containsKey(id) && VillageMatch.matches(village, label))
                throw new JSONException("Duplicate portal row without a distinct GP identifier");
            options.put(id, label);
            byId.put(id, row);
        }
        String chosen = VillageMatch.resolve(options, village, saved);
        if (code >= 0 && !lgd.isEmpty() && !chosen.equals(lgd))
            throw new java.io.IOException("ఎంచుకున్న GP యొక్క LGD కోడ్ ప్రొఫైల్‌తో సరిపోలలేదు.");
        return new JSONObject().put("headers", headers).put("values", byId.get(chosen));
    }

    static JSONObject selectReport(JSONObject data, String village, String lgd) throws JSONException {
        return selectArea(data, "panchayat", village, lgd);
    }

    static JSONObject selectArea(JSONObject data, String areaType, String area, String lgd) throws JSONException {
        JSONArray headers = data.getJSONArray("headers");
        JSONArray rows = data.getJSONArray("rows");
        int gp = -1;
        int lgdColumn = -1;
        for (int j = 0; j < headers.length(); j++) {
            String key = TlrRoute.key(headers.getString(j));
            if (areaType.equals(key) || ("panchayat".equals(areaType) && "grampanchayat".equals(key))) gp = j;
            if ("lgdcode".equals(key) || "gplgdcode".equals(key)) lgdColumn = j;
        }
        if (gp < 0) throw new JSONException("Panchayat column missing");
        JSONArray match = null;
        for (int i = 0; i < rows.length(); i++) {
            JSONArray row = rows.getJSONArray(i);
            if (row.length() != headers.length() || !TlrRoute.same(area, row.optString(gp))) continue;
            if ("panchayat".equals(areaType) && lgdColumn >= 0 && !lgd.equals(row.optString(lgdColumn).trim())) continue;
            if (match != null) throw new JSONException("Ambiguous Panchayat");
            match = row;
        }
        if (match == null) throw new JSONException("Profile Panchayat not found");
        return new JSONObject().put("headers", headers).put("values", match);
    }

    private void finish(JSONObject report, String message) {
        if (closed) return;
        cancel();
        result.accept(report == null && reports.length() > 0 ? reports : report, message);
    }
}
