package com.example.demandregistersearch;

import android.util.Base64;
import org.json.JSONObject;
import org.jsoup.Connection;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jsoup.select.Elements;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.*;

final class LandUnitRates {
    static final String HOME = "https://registration.telangana.gov.in/UnitRateMV/";
    final Connection session = Jsoup.newSession().timeout(20000).followRedirects(false);
    final Map<String,String> villages;
    final String district, mandal, districtId, mandalId;
    final Map<String,String> form;

    LandUnitRates(String district, String mandal) throws IOException {
        Document page = session.newRequest().url(HOME + "getDistrictList.htm").get();
        Map<String,String> districts = new LinkedHashMap<>();
        for (Element o : page.select("#districtCode option[value]"))
            if (!o.val().isEmpty()) districts.put(o.val(), o.text());
        districtId = required(districts, district, "జిల్లా");
        this.district = districts.get(districtId);
        Map<String,String> mandals = list("getMandalListByDistCode", "districtcode", districtId);
        mandalId = required(mandals, mandal, "మండలం");
        this.mandal = mandals.get(mandalId);
        villages = list("getVillageListByDistCode", "districtcode", districtId, "mandalcode", mandalId, "sType", "U");
        form = new LinkedHashMap<>();
        for (Element field : page.select("#form_id input[type=hidden][name]")) form.put(field.attr("name"), field.val());
    }

    private Map<String,String> list(String path, String... parameters) throws IOException {
        String body = session.newRequest().url(HOME + path).data(parameters).ignoreContentType(true).execute().body();
        Map<String,String> items = new LinkedHashMap<>();
        for (String option : body.split("##")) {
            if (option.trim().isEmpty()) continue;
            String[] parts = option.trim().split("/", 2);
            if (parts.length != 2 || !parts[0].matches("[0-9]+") || parts[1].trim().isEmpty())
                throw new IOException("పోర్టల్ ప్రాంతాల జాబితా చదవలేకపోయాం.");
            items.put(parts[0], parts[1].trim());
        }
        if (items.isEmpty()) throw new IOException("పోర్టల్‌లో ప్రాంతాల జాబితా అందుబాటులో లేదు.");
        return items;
    }

    static String unique(Map<String,String> options, String name) {
        String id = null;
        for (Map.Entry<String,String> e : options.entrySet()) {
            if (!TlrRoute.same(name, e.getValue())) continue;
            if (id != null) return null;
            id = e.getKey();
        }
        return id;
    }

    private static String required(Map<String,String> options, String name, String level) throws IOException {
        String id = unique(options, name);
        if (id == null) throw new IOException(level + " పేరు ప్రొఫైల్‌తో సరిపోలలేదు: " + name);
        return id;
    }

    List<String[]> fetch(String villageId) throws IOException {
        String village = villages.get(villageId);
        if (village == null) throw new IOException("గ్రామాన్ని మళ్లీ ఎంచుకోండి.");
        Map<String,String> data = new LinkedHashMap<>(form);
        data.put("encodestr", "");
        data.put("search_by", "L");
        data.put("districtId", districtId);
        data.put("mandalCode", mandalId);
        data.put("divCode", "");
        data.put("villageCode", villageId);
        data.put("locality", "");
        data.put("mndlName", mandal);
        data.put("vlgName", village);
        String json = new JSONObject(data).toString();
        data.put("encodestr", Base64.encodeToString(json.getBytes(StandardCharsets.UTF_8), Base64.NO_WRAP));
        Document report = session.newRequest().url(HOME + "unitRateMV").referrer(HOME + "getDistrictList.htm").data(data).post();
        return rows(report, district, mandal, village);
    }

    static List<String[]> rows(Document page, String district, String mandal, String village) throws IOException {
        Elements places = page.select(".result1 p");
        String[] expected = {district, mandal, village};
        if (places.size() != 3) throw new IOException("రిపోర్ట్ ప్రాంతాన్ని నిర్ధారించలేకపోయాం.");
        for (int i = 0; i < expected.length; i++)
            if (!TlrRoute.same(expected[i], places.get(i).text())) throw new IOException("రిపోర్ట్ ప్రాంతం సరిపోలలేదు.");
        Element table = page.selectFirst("#form1 table");
        Elements h = table == null ? new Elements() : table.select("thead th");
        if (h.size() < 5 || !TlrRoute.same("Ward-Block", h.get(1).text()) || !TlrRoute.same("Locality", h.get(2).text())
                || !TlrRoute.same("Land Value Rs per Sq Yard", h.get(3).text()) || !h.get(4).text().startsWith("Effective Date"))
            throw new IOException("భూమి రేట్ల పట్టిక లేదా యూనిట్ మారింది.");
        List<String[]> result = new ArrayList<>();
        for (Element tr : table.select("tbody > tr")) {
            Elements c = tr.children();
            if (c.size() < 5 || !c.get(3).text().matches("[0-9][0-9,]*(\\.[0-9]+)?"))
                throw new IOException("పోర్టల్ రేటును ధృవీకరించలేకపోయాం.");
            result.add(new String[]{c.get(0).text(), c.get(1).text(), c.get(2).text(), c.get(3).text(), c.get(4).text()});
        }
        if (result.isEmpty()) throw new IOException("ఈ గ్రామానికి రేట్లు అందుబాటులో లేవు.");
        return result;
    }
}
