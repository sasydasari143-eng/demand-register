package com.example.demandregistersearch;

import android.util.Base64;
import org.json.JSONObject;
import org.jsoup.Connection;
import org.jsoup.Jsoup;
import org.jsoup.HttpStatusException;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jsoup.select.Elements;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.*;

final class LandUnitRates {
    static final String HOME = "https://registration.telangana.gov.in/UnitRateMV/";
    private static final String FORM = "getDistrictList.htm";
    final Connection session;
    private final String home;
    final Map<String,String> villages;
    final String district, mandal, districtId, mandalId;
    final Map<String,String> form;

    LandUnitRates(String district, String mandal) throws IOException {
        this(district, mandal, HOME);
    }

    // Alternate base is used only by local HTTP regression tests.
    LandUnitRates(String district, String mandal, String home) throws IOException {
        this.home = home;
        Area area;
        try {
            area = loadArea(district, mandal, home);
        } catch (HttpStatusException e) {
            if (e.getStatusCode() != 404) throw e;
            // Reopen the official form with a fresh cookie session once.
            area = loadArea(district, mandal, home);
        }
        session = area.session;
        districtId = area.districtId;
        mandalId = area.mandalId;
        this.district = area.district;
        this.mandal = area.mandal;
        villages = area.villages;
        form = area.form;
    }

    private static final class Area {
        Connection session;
        String districtId, mandalId, district, mandal;
        Map<String,String> villages, form;
    }

    private static Area loadArea(String district, String mandal, String home) throws IOException {
        Area a = new Area();
        a.session = Jsoup.newSession().timeout(20000).followRedirects(false);
        Document page = a.session.newRequest().url(home + FORM).get();
        Map<String,String> districts = new LinkedHashMap<>();
        for (Element o : page.select("#districtCode option[value]"))
            if (!o.val().isEmpty()) districts.put(o.val(), o.text());
        a.districtId = required(districts, district, "జిల్లా");
        a.district = districts.get(a.districtId);
        Map<String,String> mandals = list(a.session, home, "getMandalListByDistCode", "districtcode", a.districtId);
        a.mandalId = required(mandals, mandal, "మండలం");
        a.mandal = mandals.get(a.mandalId);
        a.villages = list(a.session, home, "getVillageListByDistCode", "districtcode", a.districtId, "mandalcode", a.mandalId, "sType", "U");
        a.form = new LinkedHashMap<>();
        for (Element field : page.select("#form_id input[type=hidden][name]")) a.form.put(field.attr("name"), field.val());
        return a;
    }

    private static Map<String,String> list(Connection session, String home, String path, String... parameters) throws IOException {
        // The official form calls these endpoints using same-origin jQuery AJAX GET.
        String body = session.newRequest().url(home + path).method(Connection.Method.GET)
                .referrer(home + FORM)
                .header("X-Requested-With", "XMLHttpRequest")
                .header("Accept", "*/*")
                .data(parameters).ignoreContentType(true).execute().body();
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
        Document report = session.newRequest().url(home + "unitRateMV").referrer(home + FORM).data(data).post();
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
