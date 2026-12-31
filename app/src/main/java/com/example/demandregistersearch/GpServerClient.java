package com.example.demandregistersearch;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.Map;

/**
 * Lightweight client for the hybrid GP Server SQLite API.
 * Keeps Android Daily Search on Firestore while serving Paid/Unpaid Reports
 * from GP Server (0 Firestore reads) and syncing payment updates to both.
 */
final class GpServerClient {
    static final String PREF_URL = "gp_server_url";

    static final class ReportPayload {
        final JSONArray rows;
        final ArrayList<String> headers;
        ReportPayload(JSONArray rows, ArrayList<String> headers) {
            this.rows = rows;
            this.headers = headers;
        }
    }

    private GpServerClient() {}

    static String normalizeBaseUrl(String raw) {
        String s = raw == null ? "" : raw.trim();
        while (s.endsWith("/")) s = s.substring(0, s.length() - 1);
        return s;
    }

    static boolean isValidBaseUrl(String raw) {
        String s = normalizeBaseUrl(raw);
        return s.startsWith("https://") || s.startsWith("http://127.0.0.1");
    }

    static String checkHealth(String baseUrl) throws Exception {
        String clean = normalizeBaseUrl(baseUrl);
        if (!isValidBaseUrl(clean)) throw new IllegalArgumentException("HTTPS URL required");
        JSONObject res = requestJson("GET", clean + "/health", null, null, 8000, 10000);
        if (!res.optBoolean("ok", false)) throw new IllegalStateException("Unexpected health response");
        return res.optString("service", "gp-demand-api") + " v" + res.optString("version", "1.0.0");
    }

    static ReportPayload fetchAllRecords(String baseUrl, String idToken, String panchayatKey) throws Exception {
        String clean = normalizeBaseUrl(baseUrl);
        String url = clean + "/api/records?panchayatKey="
                + URLEncoder.encode(panchayatKey, "UTF-8")
                + "&demandType=All&paid=all";
        JSONObject res = requestJson("GET", url, idToken, null, 10000, 25000);
        JSONArray apiRecords = res.optJSONArray("records");
        JSONArray rows = new JSONArray();
        LinkedHashSet<String> headerSet = new LinkedHashSet<>();

        if (apiRecords != null) {
            for (int i = 0; i < apiRecords.length(); i++) {
                JSONObject item = apiRecords.optJSONObject(i);
                if (item == null) continue;
                JSONObject row = new JSONObject();
                JSONObject fields = item.optJSONObject("fields");
                JSONArray rowHeaders = new JSONArray();
                LinkedHashSet<String> rowHeaderSet = new LinkedHashSet<>();
                JSONArray hdrs = item.optJSONArray("headers");
                if (hdrs != null) {
                    for (int h = 0; h < hdrs.length(); h++) {
                        String name = hdrs.optString(h, "").trim();
                        if (!name.isEmpty()) {
                            headerSet.add(name);
                            if (rowHeaderSet.add(name)) rowHeaders.put(name);
                        }
                    }
                }
                if (fields != null) {
                    Iterator<String> keys = fields.keys();
                    while (keys.hasNext()) {
                        String k = keys.next();
                        String v = fields.optString(k, "");
                        row.put(k, v);
                        headerSet.add(k);
                        if (rowHeaderSet.add(k)) rowHeaders.put(k);
                    }
                }
                if (rowHeaders.length() > 0) row.put("_headers", rowHeaders);
                row.put("_firestoreId", item.optString("id", ""));
                row.put("_sourceWorkbook", item.optString("workbook", "GP Server"));
                row.put("_demandType", item.optString("demandType", "Online"));
                row.put("_sheet", item.optInt("sourceSheet", 0));
                row.put("_row", item.optInt("sourceRow", 0));
                rows.put(row);
            }
        }
        return new ReportPayload(rows, new ArrayList<>(headerSet));
    }

    static int syncHouseUpdate(String baseUrl,
                               String idToken,
                               String panchayatKey,
                               String recordId,
                               String houseNumber,
                               Map<String, String> changes,
                               Map<String, String> sharedChanges) throws Exception {
        return syncHouseUpdate(baseUrl, idToken, panchayatKey, recordId, houseNumber, "", "", null, changes, sharedChanges);
    }

    static int syncHouseUpdate(String baseUrl,
                               String idToken,
                               String panchayatKey,
                               String recordId,
                               String houseNumber,
                               String demandType,
                               String assessmentNumber,
                               java.util.List<String> targetRecordIds,
                               Map<String, String> changes,
                               Map<String, String> sharedChanges) throws Exception {
        String clean = normalizeBaseUrl(baseUrl);
        JSONObject payload = new JSONObject();
        payload.put("panchayatKey", panchayatKey);
        payload.put("recordId", recordId == null ? "" : recordId);
        payload.put("houseNumber", houseNumber == null ? "" : houseNumber);
        if (demandType != null && !demandType.isEmpty()) payload.put("demandType", demandType);
        if (assessmentNumber != null && !assessmentNumber.isEmpty()) payload.put("assessmentNumber", assessmentNumber);
        if (targetRecordIds != null && !targetRecordIds.isEmpty()) {
            payload.put("targetRecordIds", new JSONArray(targetRecordIds));
        }
        JSONObject ch = new JSONObject();
        if (changes != null) {
            for (Map.Entry<String, String> e : changes.entrySet()) {
                ch.put(e.getKey(), e.getValue());
            }
        }
        JSONObject sh = new JSONObject();
        if (sharedChanges != null) {
            for (Map.Entry<String, String> e : sharedChanges.entrySet()) {
                sh.put(e.getKey(), e.getValue());
            }
        }
        payload.put("changes", ch);
        payload.put("sharedChanges", sh);
        JSONObject res = requestJson("POST", clean + "/api/records/house-update", idToken, payload, 10000, 20000);
        return res.optInt("updatedCount", 0);
    }

    private static JSONObject requestJson(String method,
                                          String urlString,
                                          String idToken,
                                          JSONObject body,
                                          int connectTimeoutMs,
                                          int readTimeoutMs) throws Exception {
        HttpURLConnection conn = (HttpURLConnection) new URL(urlString).openConnection();
        conn.setRequestMethod(method);
        conn.setConnectTimeout(connectTimeoutMs);
        conn.setReadTimeout(readTimeoutMs);
        conn.setUseCaches(false);
        conn.setRequestProperty("Accept", "application/json");
        if (idToken != null && !idToken.isEmpty()) {
            conn.setRequestProperty("Authorization", "Bearer " + idToken);
        }
        if (body != null) {
            byte[] bytes = body.toString().getBytes(StandardCharsets.UTF_8);
            conn.setDoOutput(true);
            conn.setRequestProperty("Content-Type", "application/json; charset=utf-8");
            conn.setFixedLengthStreamingMode(bytes.length);
            try (OutputStream out = conn.getOutputStream()) {
                out.write(bytes);
            }
        }
        int status = conn.getResponseCode();
        InputStream stream = status >= 200 && status < 300 ? conn.getInputStream() : conn.getErrorStream();
        String text = stream == null ? "" : readAll(stream);
        conn.disconnect();
        if (status < 200 || status >= 300) {
            String errMsg = "HTTP " + status;
            try {
                JSONObject errJson = new JSONObject(text);
                if (errJson.has("error")) errMsg = errJson.optString("error", errMsg);
            } catch (Exception ignored) {}
            throw new IllegalStateException(errMsg);
        }
        return text.isEmpty() ? new JSONObject() : new JSONObject(text);
    }

    private static String readAll(InputStream in) throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int n;
        while ((n = in.read(buf)) >= 0) out.write(buf, 0, n);
        return out.toString(StandardCharsets.UTF_8.name());
    }
}
