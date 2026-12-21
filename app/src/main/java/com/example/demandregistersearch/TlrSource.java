package com.example.demandregistersearch;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import org.json.JSONArray;
import org.json.JSONObject;
import org.json.JSONTokener;

import java.util.Collections;

final class TlrSource {
    static final String PORTAL = "https://epanchayat.telangana.gov.in/DashboradC?servtype=TLR";
    static final String HOME = "https://epanchayat.telangana.gov.in/cs";
    private static final String[] LGD = {"lgd", "lgdcode", "gplgdcode", "grampanchayatlgdcode"};
    private static final String READ_LINKS =
            "(function(){var t=document.getElementById('tableID');if(!t)return null;"
            + "var roots=[t];if(window.jQuery&&jQuery.fn.dataTable&&jQuery.fn.dataTable.isDataTable(t))"
            + "roots=jQuery(t).DataTable().rows().nodes().toArray();"
            + "var links=[];roots.forEach(r=>r.querySelectorAll('a[href]').forEach(a=>"
            + "links.push([a.textContent.trim(),a.href])));return JSON.stringify(links);})()";
    private static final String READ_REPORT =
            "(function(){var t=document.getElementById('tableID');if(!t||!t.tHead)return null;"
            + "var text=e=>(e.innerText||e.textContent||'').trim();"
            + "var headings=Array.from(t.tHead.rows),parents=Array.from(headings[0].cells);"
            + "var nested=parents.reduce((n,c)=>n+(c.colSpan>1?c.colSpan:0),0);"
            + "var children=headings.length===2?Array.from(headings[1].cells).map(text):[];"
            + "if(nested&&children.length!==nested){"
            + "if(children.length===nested+1&&/^At Technical Sanction Authority/i.test(children[0]))children.shift();"
            + "else return null;}"
            + "var headers=[];for(var c of parents){var name=text(c);"
            + "if(c.colSpan===1)headers.push(name);"
            + "else for(var i=0;i<c.colSpan;i++)headers.push(name+' / '+children.shift());}"
            + "var rows=Array.from(t.tBodies).flatMap(b=>Array.from(b.rows));rows=rows.filter(r=>!(r.cells.length===1&&r.cells[0].colSpan>1));var expected=rows.length;"
            + "if(window.jQuery&&jQuery.fn.dataTable&&jQuery.fn.dataTable.isDataTable(t)){"
            + "var api=jQuery(t).DataTable();expected=api.page.info().recordsTotal;rows=api.rows().nodes().toArray();}"
            + "var facts=Array.from(document.querySelectorAll('span')).map(text)"
            + ".map(line=>{var split=line.indexOf(':');return split<0?[]:[line.slice(0,split).trim(),line.slice(split+1).trim()];})"
            + ".filter(pair=>pair.length===2&&pair[0].length<40);"
            + "return JSON.stringify({headers,rows:rows.map(r=>Array.from(r.cells).map(text)),expected,facts});})()";

    private static final String READ_APPLICATION_REPORT = READ_REPORT.substring(0,
            READ_REPORT.indexOf("var headings="))
            + "var lines=Array.from(t.tHead.rows),grid=lines.map(()=>[]);"
            + "lines.forEach((line,y)=>{let x=0;for(const cell of line.cells){"
            + "while(grid[y][x]!==undefined)x++;"
            + "for(let dy=0;dy<cell.rowSpan&&y+dy<lines.length;dy++)"
            + "for(let dx=0;dx<cell.colSpan;dx++)grid[y+dy][x+dx]=cell;"
            + "x+=cell.colSpan;}});"
            + "var headers=Array.from({length:grid[0].length},(_,i)=>"
            + "Array.from(new Set(grid.map(line=>line[i]))).filter(Boolean).map(text).join(' / '));"
            + READ_REPORT.substring(READ_REPORT.indexOf("var rows="));

    interface Result {
        void accept(JSONObject report, String message);
    }

    static boolean official(String url) {
        return TlrRoute.official(url);
    }

    private final WebView web;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final String district;
    private final String mandal;
    private String village;
    String savedVillage = "";
    private final String lgd;
    private final String service;
    private final String reportTitle;
    private final Result result;
    private boolean finished;
    private int stage;
    private int generation;
    private int attempts;

    TlrSource(Context context, String district, String mandal, String village, String lgd, Result result) {
        this(context, district, mandal, village, lgd, "TLR", result);
    }

    TlrSource(Context context, String district, String mandal, String village, String lgd, String service, Result result) {
        this.service = service;
        switch (service) {
            case "LP": this.reportTitle = "Layout"; break;
            case "BP": this.reportTitle = "Building Permission"; break;
            case "AS": this.reportTitle = "House Tax Assessment"; break;
            case "MP": this.reportTitle = "Mutation"; break;
            default: this.reportTitle = "TLR";
        }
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
                if (finished || !official(url) || !url.equals(view.getUrl())) return;
                if (stage == 0) {
                    openDashboard();
                    return;
                }
                int current = generation;
                handler.postDelayed(() -> readPage(current), 250);
            }

            @Override public void onReceivedError(WebView view, WebResourceRequest request, WebResourceError error) {
                if (request.isForMainFrame()) retryOrFinish();
            }
        });
    }

    void start() {
        handler.postDelayed(() -> finish(null, "The official " + reportTitle + " report timed out."), 45000);
        load(0, HOME);
    }

    void cancel() {
        if (finished) return;
        finished = true;
        handler.removeCallbacksAndMessages(null);
        web.stopLoading();
        web.destroy();
    }

    private void readPage(int current) {
        if (finished || current != generation) return;
        String url = web.getUrl();
        if (!TlrRoute.matchesStage(url, stage, district, mandal, village, service)) {
            retryOrFinish();
            return;
        }
        web.evaluateJavascript(stage == 4 ? ("TLR".equals(service) ? READ_REPORT : READ_APPLICATION_REPORT) : READ_LINKS, reply -> {
            if (finished || current != generation) return;
            try {
                Object decoded = new JSONTokener(reply).nextValue();
                if (decoded instanceof String) {
                    if (stage == 4) {
                        JSONObject table = new JSONObject((String) decoded);
                        if (verified(table, district, mandal, village, lgd, service)) {
                            if ("LP".equals(service)) table = layoutColumns(table);
                            table.put("url", url);
                            table.put("verifiedGp", village);
                            finish(table, "");
                            return;
                        }
                    } else {
                        JSONArray links = new JSONArray((String) decoded);
                        String candidate;
                        if (stage == 3) {
                            java.util.Map<String,String> options = new java.util.LinkedHashMap<>();
                            for (int i = 0; i < links.length(); i++) {
                                JSONArray link = links.getJSONArray(i);
                                String name = link.getString(0), target = link.getString(1);
                                if (TlrRoute.matchesStage(target, 4, district, mandal, name, service))
                                    options.put(target, name);
                            }
                            try {
                                candidate = VillageMatch.resolve(options, village, savedVillage);
                                village = options.get(candidate);
                            } catch (VillageMatch.Ambiguous e) {
                                finish(VillageChoice.report(e), e.getMessage());
                                return;
                            } catch (java.io.IOException missing) {
                                candidate = null;
                            }
                        } else {
                            candidate = nextLink(links, stage, district, mandal, village, service);
                        }
                        if (candidate != null) {
                            load(stage + 1, candidate);
                            return;
                        }
                    }
                }
            } catch (org.json.JSONException unreadable) {
                // The portal may still be rendering its table.
            }
            if (++attempts < 5) handler.postDelayed(() -> readPage(current), 500);
            else retryOrFinish();
        });
    }

    static String nextLink(JSONArray links, int stage, String district, String mandal, String village, String service)
            throws org.json.JSONException {
        String wanted = stage == 1 ? district : stage == 2 ? mandal : village;
        String unique = null;
        for (int i = 0; i < links.length(); i++) {
            JSONArray link = links.getJSONArray(i);
            String url = link.getString(1);
            if (!TlrRoute.same(wanted, link.getString(0))
                    || !TlrRoute.matchesStage(url, stage + 1, district, mandal, village, service)) continue;
            if (unique != null && !unique.equals(url)) return null;
            unique = url;
        }
        return unique;
    }

    static boolean verified(JSONObject table, String district, String mandal, String village, String lgd)
            throws org.json.JSONException {
        return verified(table, district, mandal, village, lgd, "TLR");
    }

    static boolean verified(JSONObject table, String district, String mandal, String village, String lgd,
            String serviceCode) throws org.json.JSONException {
        JSONArray headers = table.getJSONArray("headers");
        JSONArray rows = table.getJSONArray("rows");
        JSONArray facts = table.getJSONArray("facts");
        int gp = column(headers, "nameofthegp", "gpname", "grampanchayatname", "panchayatname");
        int service = column(headers, "nameoftheservice", "servicename", "service");
        int application = column(headers, "applicationnumber", "applicationno");
        int lgdColumn = column(headers, LGD);
        if (gp < 0 || service < 0 || application < 0 || rows.length() != table.getInt("expected")
                || !factMatches(facts, district, "district", "districtname")
                || !factMatches(facts, mandal, "mandal", "mandalname")
                || !factMatches(facts, village, "panchayatname", "gpname", "grampanchayatname")) return false;
        for (int i = 0; i < facts.length(); i++) {
            JSONArray fact = facts.getJSONArray(i);
            if (sameLabel(fact.optString(0), LGD) && !lgd.equals(fact.optString(1))) return false;
        }
        for (int i = 0; i < rows.length(); i++) {
            JSONArray row = rows.getJSONArray(i);
            String serviceName = TlrRoute.key(row.optString(service));
            if (row.length() != headers.length() || !TlrRoute.same(village, row.optString(gp))
                    || !matchesService(serviceCode, serviceName)
                    || (lgdColumn >= 0 && !lgd.equals(row.optString(lgdColumn)))) return false;
        }
        return true;
    }

    private static boolean matchesService(String code, String name) {
        switch (code) {
            case "LP": return "lp".equals(name) || "layoutpermission".equals(name) || "layoutpermissions".equals(name);
            case "BP": return "bp".equals(name) || "buildingpermissions".equals(name);
            case "MP": return "mp".equals(name) || "mutationpermissions".equals(name);
            case "AS": return "as".equals(name) || "assessment".equals(name) || "housetaxassessment".equals(name);
            case "TLR": return "tlr".equals(name) || "tradelicenserenewal".equals(name);
            default: return false;
        }
    }

    // Keep only the requested fields, after validating the service, location and full row count.
    static JSONObject layoutColumns(JSONObject table) throws org.json.JSONException {
        JSONArray source = table.getJSONArray("headers");
        int[] columns = {
                column(source, "slno", "serialnumber", "sno"),
                column(source, "nameofthegp", "gpname", "grampanchayatname", "panchayatname"),
                column(source, "applicationnumber", "applicationno"),
                column(source, "applicantname", "nameoftheapplicant"),
                column(source, "dateofsubmissionofapplication", "applicationsubmissiondate", "dateofsubmission", "applicationdate")
        };
        for (int index : columns) if (index < 0) throw new org.json.JSONException("Missing Layout report column");
        JSONArray headers = new JSONArray().put("Serial Number").put("GP Name").put("Application Number")
                .put("Applicant Name").put("Application Submission Date");
        JSONArray rows = table.getJSONArray("rows");
        JSONArray selected = new JSONArray();
        for (int i = 0; i < rows.length(); i++) {
            JSONArray row = rows.getJSONArray(i);
            JSONArray cells = new JSONArray();
            for (int index : columns) cells.put(row.getString(index));
            selected.put(cells);
        }
        return new JSONObject().put("headers", headers).put("rows", selected);
    }

    private static boolean factMatches(JSONArray facts, String expected, String... labels)
            throws org.json.JSONException {
        for (int i = 0; i < facts.length(); i++) {
            JSONArray fact = facts.getJSONArray(i);
            if (sameLabel(fact.optString(0), labels) && TlrRoute.same(expected, fact.optString(1))) return true;
        }
        return false;
    }

    private static int column(JSONArray headers, String... labels) {
        for (int i = 0; i < headers.length(); i++) if (sameLabel(headers.optString(i), labels)) return i;
        return -1;
    }

    private static boolean sameLabel(String value, String... labels) {
        String key = TlrRoute.key(value);
        for (String label : labels) if (key.equals(label)) return true;
        return false;
    }

    private void retryOrFinish() {
        if (finished) return;
        finish(null, "The official " + reportTitle + " report could not be reached or verified.");
    }

    private void openDashboard() {
        load(1, PORTAL.replace("servtype=TLR", "servtype=" + service));
    }

    private void load(int nextStage, String url) {
        String previous = web.getUrl();
        stage = nextStage;
        attempts = 0;
        generation++;
        if (official(previous)) web.loadUrl(url, Collections.singletonMap("Referer", previous));
        else web.loadUrl(url);
    }

    private void finish(JSONObject report, String message) {
        if (finished) return;
        cancel();
        result.accept(report, message);
    }
}
