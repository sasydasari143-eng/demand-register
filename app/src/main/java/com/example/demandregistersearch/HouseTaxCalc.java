package com.example.demandregistersearch;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import org.jsoup.Connection;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jsoup.select.Elements;

import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

final class HouseTaxCalc {
    private static final String ORIGIN = "https://epanchayat.telangana.gov.in";
    private static final String FORM_URL = ORIGIN + "/houseTaxCalc";
    private static final String RESULT_URL = ORIGIN + "/getPropertyTaxDet";

    static final class Option {
        final String value;
        final String label;

        Option(String value, String label) {
            this.value = value;
            this.label = label;
        }

        @Override
        public String toString() {
            return label;
        }
    }

    static final class TaxResult {
        final String title;
        final List<String[]> rows;
        final String note;

        TaxResult(String title, List<String[]> rows, String note) {
            this.title = title;
            this.rows = rows;
            this.note = note;
        }
    }

    static final class LoadedProfile {
        final String districtCode;
        final String districtName;
        final String mandalCode;
        final String mandalName;
        final String gpCode;
        final String gpName;
        final List<Option> villages;
        final List<Option> usages;
        final List<Option> classifications;
        final List<Option> exemptions;

        LoadedProfile(String districtCode, String districtName, String mandalCode, String mandalName,
                      String gpCode, String gpName, List<Option> villages, List<Option> usages,
                      List<Option> classifications, List<Option> exemptions) {
            this.districtCode = districtCode;
            this.districtName = districtName;
            this.mandalCode = mandalCode;
            this.mandalName = mandalName;
            this.gpCode = gpCode;
            this.gpName = gpName;
            this.villages = villages;
            this.usages = usages;
            this.classifications = classifications;
            this.exemptions = exemptions;
        }
    }

    static final class CalculationInput {
        final String natureUse;
        final String districtCode;
        final String mandalCode;
        final String gpCode;
        final String villageValue;
        final String localityCode;
        final String plotLength;
        final String plotBreadth;
        final String plotArea;
        final String landValue;
        final String totalPlotValue;
        final String usageCode;
        final String buildingCode;
        final String exemptionCode;
        final String plinthLength;
        final String plinthBreadth;
        final String plinthArea;
        final String unitCost;
        final String totalUnitCost;

        CalculationInput(String natureUse, String districtCode, String mandalCode, String gpCode,
                         String villageValue, String localityCode, String plotLength, String plotBreadth,
                         String plotArea, String landValue, String totalPlotValue, String usageCode,
                         String buildingCode, String exemptionCode, String plinthLength, String plinthBreadth,
                         String plinthArea, String unitCost, String totalUnitCost) {
            this.natureUse = natureUse;
            this.districtCode = districtCode;
            this.mandalCode = mandalCode;
            this.gpCode = gpCode;
            this.villageValue = villageValue;
            this.localityCode = localityCode;
            this.plotLength = plotLength;
            this.plotBreadth = plotBreadth;
            this.plotArea = plotArea;
            this.landValue = landValue;
            this.totalPlotValue = totalPlotValue;
            this.usageCode = usageCode;
            this.buildingCode = buildingCode;
            this.exemptionCode = exemptionCode;
            this.plinthLength = plinthLength;
            this.plinthBreadth = plinthBreadth;
            this.plinthArea = plinthArea;
            this.unitCost = unitCost;
            this.totalUnitCost = totalUnitCost;
        }
    }

    private final Connection session = Jsoup.newSession().timeout(25000);

    private String queryRaw(String path, String... parameters) throws IOException {
        return session.newRequest()
                .url(ORIGIN + path)
                .referrer(FORM_URL)
                .header("X-Requested-With", "XMLHttpRequest")
                .data("ajax", "true")
                .data(parameters)
                .ignoreContentType(true)
                .execute()
                .body()
                .trim();
    }

    private JSONArray queryArray(String path, String... parameters) throws IOException, JSONException {
        String response = queryRaw(path, parameters);
        if (response.isEmpty()) return new JSONArray();
        return new JSONArray(response);
    }

    private static List<Option> parseSelectOptions(Document doc, String selectId, boolean skipZero) {
        List<Option> list = new ArrayList<>();
        for (Element o : doc.select("#" + selectId + " option[value]")) {
            String value = o.val().trim();
            String label = o.text().trim();
            if (value.isEmpty() || (skipZero && "0".equals(value))) continue;
            list.add(new Option(value, label));
        }
        return list;
    }

    LoadedProfile loadProfile(String[] place) throws IOException, JSONException {
        session.newRequest().url(ORIGIN + "/cs").get();
        Document form = session.newRequest().url(FORM_URL).referrer(ORIGIN + "/cs").get();

        Map<String, String> districts = new LinkedHashMap<>();
        for (Element o : form.select("#preDistrict option[value]")) {
            String v = o.val().trim();
            if (!v.isEmpty()) districts.put(v, o.text().trim());
        }
        String districtCode = GpTaxStandards.match(districts, place[0], "");
        Map<String, String> mandals = GpTaxStandards.options(
                queryArray("/mandals", "districtName", districtCode), "mandal");
        String mandalCode = GpTaxStandards.match(mandals, place[1], "");
        Map<String, String> gps = GpTaxStandards.options(
                queryArray("/villages", "districtName", districtCode, "mandalName", mandalCode), "village");
        String gpCode = GpTaxStandards.match(gps, place[2], place.length > 3 ? place[3] : "");

        JSONArray revVillages = queryArray("/gpVillages",
                "districtName", districtCode,
                "mandalName", mandalCode,
                "village", gpCode);
        List<Option> villages = new ArrayList<>();
        for (int i = 0; i < revVillages.length(); i++) {
            JSONObject row = revVillages.getJSONObject(i);
            String code = row.optString("villageCode").trim();
            String name = row.optString("villageName").trim();
            if (!code.isEmpty() && !name.isEmpty()) {
                villages.add(new Option(code + "&" + name, name));
            }
        }
        if (villages.isEmpty()) {
            throw new IOException("ఈ గ్రామ పంచాయతీకి రెవెన్యూ గ్రామాలు అందుబాటులో లేవు.");
        }

        List<Option> usages = parseSelectOptions(form, "usgcode1", true);
        List<Option> classifications = parseSelectOptions(form, "bldgCode1", true);
        List<Option> exemptions = parseSelectOptions(form, "exmpcode1", true);
        if (usages.isEmpty() || classifications.isEmpty() || exemptions.isEmpty()) {
            throw new IOException("పోర్టల్ ఫారమ్ వివరాలు చదవలేకపోయాం. మళ్లీ ప్రయత్నించండి.");
        }

        return new LoadedProfile(
                districtCode, districts.get(districtCode),
                mandalCode, mandals.get(mandalCode),
                gpCode, gps.get(gpCode),
                villages, usages, classifications, exemptions
        );
    }

    List<Option> loadLocalities(String villageValue, String gpCode, String natureUse) throws IOException, JSONException {
        String rawVillageCode = villageValue.split("&", 2)[0];
        JSONArray rows = queryArray("/getVillLocalitiesNew",
                "vilCode", rawVillageCode,
                "officeid", gpCode,
                "natUse", natureUse);
        List<Option> localities = new ArrayList<>();
        for (int i = 0; i < rows.length(); i++) {
            JSONObject row = rows.getJSONObject(i);
            String ward = row.optString("wardNo").trim();
            String block = row.optString("blockNo").trim();
            String locCode = row.optString("habLocCode").trim();
            String locName = row.optString("habLocName").trim();
            if (locCode.isEmpty() && locName.isEmpty()) continue;
            String value = ward + "@" + block + "@" + locCode;
            String label = "Ward: " + ward + " Block: " + block + " Locality: " + locName;
            localities.add(new Option(value, label));
        }
        return localities;
    }

    String loadUnitCost(String buildingCode, String gpCode) throws IOException {
        String raw = queryRaw("/getUnitCost", "roof", buildingCode, "officeid", gpCode);
        if (raw.isEmpty() || !raw.matches("[0-9]+(\\.[0-9]+)?")) {
            throw new IOException("యూనిట్ కాస్ట్ పోర్టల్ నుండి రాలేదు.");
        }
        return raw;
    }

    String[] loadLandValue(String gpCode, String plotAreaText, String localityCode,
                           String natureUse, String villageValue) throws IOException {
        double plotArea = parsePositive(plotAreaText);
        if (plotArea <= 0) return new String[]{"", ""};
        String raw = queryRaw("/getLandValue",
                "vilCode", gpCode,
                "pltArea", plotAreaText,
                "locCode", localityCode,
                "natUse", natureUse,
                "gp", villageValue);
        if (raw.isEmpty()) return new String[]{"", ""};
        double marketTotal = parsePositive(raw);
        if (marketTotal <= 0) return new String[]{"", ""};
        double perSqYard = marketTotal / plotArea;
        String perSqYardStr = String.format(Locale.US, "%.2f", perSqYard);
        long totalRounded = Math.round(plotArea * Double.parseDouble(perSqYardStr));
        return new String[]{perSqYardStr, String.valueOf(totalRounded)};
    }

    TaxResult calculate(CalculationInput input) throws IOException {
        Connection.Response response = session.newRequest()
                .url(RESULT_URL)
                .referrer(FORM_URL)
                .method(Connection.Method.POST)
                .data("natureUse", input.natureUse)
                .data("district", input.districtCode)
                .data("mandal", input.mandalCode)
                .data("villCode", input.gpCode)
                .data("gp", input.villageValue)
                .data("loccode", "")
                .data("locCode", input.localityCode)
                .data("plotLength", input.plotLength)
                .data("plotBreadth", input.plotBreadth)
                .data("plotArea", input.plotArea)
                .data("landValue", input.landValue)
                .data("totEstpValue", input.totalPlotValue)
                .data("usgcode", input.usageCode)
                .data("bldgCode", input.buildingCode)
                .data("exmpcode", input.exemptionCode)
                .data("plinthLength", input.plinthLength)
                .data("plinthBreadth", input.plinthBreadth)
                .data("plinthArea", input.plinthArea)
                .data("plinthSFcost", input.unitCost)
                .data("cost", input.totalUnitCost)
                .execute();
        return parseResult(response.parse());
    }

    static TaxResult parseResult(Document doc) throws IOException {
        Element resultTable = null;
        for (Element table : doc.select("form#assmtpage table")) {
            String text = table.text();
            if (text.contains("Tentative House Tax Details") || text.contains("Total Tax")) {
                resultTable = table;
                break;
            }
        }
        if (resultTable == null) {
            throw new IOException("లెక్కింపు ఫలితం పోర్టల్ నుండి రాలేదు. వివరాలను సరిచూసి మళ్లీ ప్రయత్నించండి.");
        }
        String title = "తాత్కాలిక ఇంటి పన్ను వివరాలు (రూ. లలో)";
        List<String[]> rows = new ArrayList<>();
        String note = "";
        for (Element tr : resultTable.select("tr")) {
            Elements cells = tr.select("> td, > th");
            if (cells.size() == 1) {
                String text = cells.get(0).text().trim();
                if (text.startsWith("Note:")) {
                    note = text;
                } else if (!text.isEmpty() && text.contains("House Tax Details")) {
                    title = text;
                }
            } else if (cells.size() == 2) {
                String label = cells.get(0).text().trim();
                String amount = cells.get(1).text().replace("\u00a0", " ").trim();
                if (!label.isEmpty() && !amount.isEmpty()) {
                    rows.add(new String[]{label, amount});
                }
            }
        }
        if (rows.isEmpty()) {
            throw new IOException("పన్ను వివరాల పట్టిక ఖాళీగా వచ్చింది.");
        }
        return new TaxResult(title, rows, note);
    }

    static double parsePositive(String value) {
        if (value == null) return 0;
        String clean = value.trim().replace(",", "");
        if (clean.isEmpty()) return 0;
        try {
            double number = Double.parseDouble(clean);
            return Double.isFinite(number) && number > 0 ? number : 0;
        } catch (NumberFormatException ignored) {
            return 0;
        }
    }
}
