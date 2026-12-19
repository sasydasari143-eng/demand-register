package com.example.demandregistersearch;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import org.jsoup.Connection;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;

import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Map;

final class GpTaxStandards {
    private static final String ORIGIN = "https://epanchayat.telangana.gov.in";
    private static final String FORM = ORIGIN + "/propertytaxes";
    static final String[][] FIELDS = {
        {"gen_tax_r", "మూలధన విలువపై ఇంటి పన్ను / House Tax on Capital Value", "%"},
        {"lc", "ఇంటి పన్నుపై గ్రంథాలయ సెస్ / Library Cess on House Tax", "%"},
        {"drain_tax_r", "ఇంటి పన్నుపై డ్రైనేజీ పన్ను / Drainage Tax on House Tax", "%"},
        {"edu_tax_r", "ఇంటి పన్నుపై నీటి పన్ను / Water Tax on House Tax", "%"},
        {"light_tax_r", "ఇంటి పన్నుపై లైటింగ్ పన్ను / Lighting Tax on House Tax", "%"},
        {"ttp_fee", "యాజమాన్య మార్పిడి ఫీజు / Ownership Transfer Fee", "₹"},
        {"sew_tax_r", "పెంపు శాతం / Enhancement Percentage", "%"},
        {"cur_period_from", "ఆర్థిక కాలం ప్రారంభం / Period From", ""},
        {"cur_period_to", "ఆర్థిక కాలం ముగింపు / Period To", ""}
    };

    private final Connection session = Jsoup.newSession().timeout(20000);
    private JSONArray query(String path, String... parameters) throws IOException, JSONException {
        String response = session.newRequest().url(ORIGIN + path).referrer(FORM)
                .header("X-Requested-With", "XMLHttpRequest").data("ajax", "true").data(parameters)
                .ignoreContentType(true).execute().body();
        return new JSONArray(response);
    }

    static Map<String,String> options(JSONArray rows, String field) throws JSONException {
        Map<String,String> result = new LinkedHashMap<>();
        for (int i = 0; i < rows.length(); i++) {
            JSONObject row = rows.getJSONObject(i);
            result.put(row.getString(field + "Code"), row.getString(field + "Name").trim());
        }
        return result;
    }

    static String match(Map<String,String> options, String name, String code) throws IOException {
        String id = LandUnitRates.unique(options, name);
        if (!code.isEmpty() && TlrRoute.same(name, options.get(code))) return code;
        if (id == null || (!code.isEmpty() && !code.equals(id)))
            throw new IOException("పోర్టల్‌లో ప్రొఫైల్ వివరాలు సరిపోలలేదు: " + name);
        return id;
    }

    JSONObject load(String[] place) throws IOException, JSONException {
        session.newRequest().url(ORIGIN + "/cs").get();
        Document form = session.newRequest().url(FORM).referrer(ORIGIN + "/cs").get();
        Map<String,String> districts = new LinkedHashMap<>();
        for (Element o : form.select("#districtId option[value]"))
            if (!o.val().isEmpty()) districts.put(o.val(), o.text());
        String district = match(districts, place[0], "");
        Map<String,String> mandals = options(query("/mandals", "districtName", district), "mandal");
        String mandal = match(mandals, place[1], "");
        Map<String,String> villages = options(query("/villages", "districtName", district, "mandalName", mandal), "village");
        String gp = match(villages, place[2], place[3]);
        JSONArray rates = query("/propertyTaxStandards", "officeId", gp);
        if (rates.length() == 0) throw new IOException("ఈ GPకి పోర్టల్‌లో ప్రామాణిక రేట్లు అందుబాటులో లేవు.");
        for (int i = 0; i < rates.length(); i++) {
            JSONObject row = rates.getJSONObject(i);
            for (String[] field : FIELDS)
                if (!row.has(field[0])) throw new IOException("పోర్టల్ రేట్ల పట్టిక మారింది.");
        }
        return new JSONObject().put("gp", villages.get(gp)).put("id", gp).put("rates", rates);
    }

    static String display(JSONObject row, String[] field) {
        String value = row.isNull(field[0]) ? "" : row.optString(field[0]).trim();
        if (value.isEmpty()) return "—";
        return "₹".equals(field[2]) ? "₹" + value : value + field[2];
    }
}
