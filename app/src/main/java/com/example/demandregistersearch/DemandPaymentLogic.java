package com.example.demandregistersearch;

import org.json.JSONArray;
import org.json.JSONObject;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Pure business logic for House Number-based Paid synchronization and
 * local-first Paid/Unpaid report filtering (All / Online / Offline).
 */
final class DemandPaymentLogic {
    static final String FILTER_ALL = "All";
    static final String FILTER_ONLINE = "Online";
    static final String FILTER_OFFLINE = "Offline";

    static final String[] HOUSE_HEADERS = {
            "House Number", "House No", "H.No", "Door No", "Door Number",
            "ఇంటి నంబర్", "ఇంటి నంబరు"
    };

    static final String[] ASSESSMENT_HEADERS = {
            "ASMTNo", "Assessment No", "Assessment Number", "Asmt No",
            "అసెస్‌మెంట్ నంబర్", "అసెస్‌మెంట్ నంబరు"
    };

    static final String[] OWNER_HEADERS = {
            "Owner Name", "Name of Owner", "Name of the Owner",
            "Property Owner Name", "Assessee Name", "Name", "యజమాని పేరు"
    };

    static final class ReportItem {
        final JSONObject record;
        final String demandBadge;
        final String assessmentNo;
        final double arrears;
        final double currentDemand;
        final double totalAmount;

        ReportItem(JSONObject record, String demandBadge, String assessmentNo,
                double arrears, double currentDemand) {
            this.record = record;
            this.demandBadge = demandBadge;
            this.assessmentNo = assessmentNo == null ? "" : assessmentNo;
            this.arrears = arrears;
            this.currentDemand = currentDemand;
            this.totalAmount = Math.max(0, arrears + currentDemand);
        }
    }

    static final class ReportSlice {
        final String filter;
        final ArrayList<ReportItem> items;
        final double totalAmount;
        final ArrayList<ArrayList<JSONObject>> duplicates;
        final ArrayList<JSONObject> rawRows;

        ReportSlice(String filter, ArrayList<ReportItem> items, double totalAmount,
                ArrayList<ArrayList<JSONObject>> duplicates, ArrayList<JSONObject> rawRows) {
            this.filter = filter;
            this.items = items;
            this.totalAmount = totalAmount;
            this.duplicates = duplicates;
            this.rawRows = rawRows;
        }
    }

    private DemandPaymentLogic() {}

    static String normalizedHeader(String value) {
        return value == null ? "" : value.toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}]", "");
    }

    static String normalizeIdentityPart(String value) {
        return value == null ? "" : value.trim().toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}]", "");
    }

    static String normalizeHouseNumber(String value) {
        if (value == null) return "";
        return Normalizer.normalize(value, Normalizer.Form.NFC)
                .replace('\u00A0', ' ')
                .replaceAll("[\u2010-\u2015\u2212]", "-")
                .trim()
                .toLowerCase(Locale.ROOT)
                .replaceAll("\\s*([-/.])\\s*", "$1")
                .replaceAll("[\\p{Z}\\s]+", "");
    }

    static String recordField(JSONObject record, String... wantedHeaders) {
        if (record == null || wantedHeaders == null) return "";
        for (String wanted : wantedHeaders) {
            String key = normalizedHeader(wanted);
            Iterator<String> keys = record.keys();
            while (keys.hasNext()) {
                String actual = keys.next();
                if (normalizedHeader(actual).equals(key)) {
                    String value = record.optString(actual, "").trim();
                    if (!value.isEmpty()) return value;
                }
            }
        }
        return "";
    }

    static String mapFieldValue(Map<String, Object> fields, String... wantedHeaders) {
        if (fields == null || wantedHeaders == null) return "";
        for (String wanted : wantedHeaders) {
            String wantedKey = normalizedHeader(wanted);
            for (Map.Entry<String, Object> entry : fields.entrySet()) {
                if (normalizedHeader(entry.getKey()).equals(wantedKey) && entry.getValue() != null) {
                    String value = String.valueOf(entry.getValue()).trim();
                    if (!value.isEmpty()) return value;
                }
            }
        }
        return "";
    }

    static String houseNumber(JSONObject record) {
        return recordField(record, HOUSE_HEADERS);
    }

    static String houseNumber(Map<String, Object> fields) {
        return mapFieldValue(fields, HOUSE_HEADERS);
    }

    static String assessmentNumber(JSONObject record) {
        return recordField(record, ASSESSMENT_HEADERS);
    }

    static String ownerName(JSONObject record) {
        return recordField(record, OWNER_HEADERS);
    }

    static String ownerName(Map<String, Object> fields) {
        return mapFieldValue(fields, OWNER_HEADERS);
    }

    /**
     * House Number is the sole standard for Paid synchronization across
     * Online, Offline, and multi-owner records.
     */
    static boolean sameHouseNumber(JSONObject left, JSONObject right) {
        String leftHouse = normalizeHouseNumber(houseNumber(left));
        String rightHouse = normalizeHouseNumber(houseNumber(right));
        return !leftHouse.isEmpty() && leftHouse.equals(rightHouse);
    }

    static boolean isPaidYes(JSONObject record) {
        if (record == null) return false;
        String value = record.optString("Paid", "").trim();
        return "Paid".equalsIgnoreCase(value) || "Yes".equalsIgnoreCase(value)
                || "S".equalsIgnoreCase(value) || "Y".equalsIgnoreCase(value)
                || "true".equalsIgnoreCase(value) || "1".equals(value);
    }

    static boolean isPaidNo(JSONObject record) {
        if (record == null) return false;
        String value = record.optString("Paid", "").trim();
        return "No".equalsIgnoreCase(value) || "N".equalsIgnoreCase(value)
                || "Unpaid".equalsIgnoreCase(value) || "false".equalsIgnoreCase(value) || "0".equals(value);
    }

    static double parseMoneyValue(String value) {
        if (value == null) return 0;
        String cleaned = value.replaceAll("[^0-9,.-]", "").replace(",", "").trim();
        if (cleaned.isEmpty() || cleaned.equals("-") || cleaned.equals(".")) return 0;
        try {
            return Double.parseDouble(cleaned);
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    static double arrearsAmount(JSONObject record) {
        return Math.max(0, parseMoneyValue(recordField(record, "Arrears")));
    }

    static double currentDemandAmount(JSONObject record) {
        return Math.max(0, parseMoneyValue(recordField(record, "Total", "Total Amount")));
    }

    /**
     * Paid (or Unpaid) amount for a record is Arrears + Current Year Demand (Total).
     */
    static double demandTotal(JSONObject record) {
        return Math.max(0, arrearsAmount(record) + currentDemandAmount(record));
    }

    static String rowDemandType(JSONObject record) {
        if (record == null) return FILTER_ONLINE;
        String type = record.optString("_demandType", "").trim();
        if (type.isEmpty()) type = recordField(record, "Demand Type", "Demand Source");
        if (type.isEmpty()) {
            String workbook = record.optString("_sourceWorkbook", "").toLowerCase(Locale.ROOT)
                    .replace(" ", "").replace("\u200c", "");
            if (workbook.contains("offline") || workbook.contains("ఆఫ్లైన్")) return FILTER_OFFLINE;
            return FILTER_ONLINE;
        }
        if (type.toLowerCase(Locale.ROOT).contains("offline")) return FILTER_OFFLINE;
        if (type.toLowerCase(Locale.ROOT).contains("online")) return FILTER_ONLINE;
        return type;
    }

    static String normalizeFilter(String filter) {
        if (FILTER_ONLINE.equalsIgnoreCase(filter)) return FILTER_ONLINE;
        if (FILTER_OFFLINE.equalsIgnoreCase(filter)) return FILTER_OFFLINE;
        return FILTER_ALL;
    }

    /**
     * Patches the locally cached phone report snapshot immediately after a Paid/Unpaid sync
     * so Paid/Unpaid reports reflect the change without re-downloading from Firestore.
     */
    static int applyPaymentSyncToSnapshot(JSONArray rows, JSONObject sourceRecord,
            Map<String, String> sharedChanges, String sourceDocumentId,
            Map<String, String> sourceOnlyChanges) {
        if (rows == null || sourceRecord == null) return 0;
        int updated = 0;
        for (int i = 0; i < rows.length(); i++) {
            JSONObject row = rows.optJSONObject(i);
            if (row == null) continue;
            boolean sameDoc = sourceDocumentId != null && !sourceDocumentId.isEmpty()
                    && sourceDocumentId.equals(row.optString("_firestoreId", ""));
            if (!sameDoc && !sameHouseNumber(sourceRecord, row)) continue;
            boolean changed = false;
            if (sharedChanges != null) {
                for (Map.Entry<String, String> entry : sharedChanges.entrySet()) {
                    try {
                        row.put(entry.getKey(), entry.getValue());
                        changed = true;
                    } catch (Exception ignored) {}
                }
            }
            if (sameDoc && sourceOnlyChanges != null) {
                for (Map.Entry<String, String> entry : sourceOnlyChanges.entrySet()) {
                    try {
                        row.put(entry.getKey(), entry.getValue());
                        changed = true;
                    } catch (Exception ignored) {}
                }
            }
            if (changed) updated++;
        }
        return updated;
    }

    /**
     * Filters a locally cached full snapshot (containing Online + Offline records) in memory
     * without making any server requests.
     */
    static ReportSlice filterDemandReport(JSONArray allRows, boolean paidReport, String rawFilter) {
        String filter = normalizeFilter(rawFilter);
        ArrayList<JSONObject> scopedRows = new ArrayList<>();
        Set<String> paidHousesAcrossAll = new HashSet<>();

        if (allRows != null) {
            for (int i = 0; i < allRows.length(); i++) {
                JSONObject row = allRows.optJSONObject(i);
                if (row == null) continue;
                String house = normalizeHouseNumber(houseNumber(row));
                if (!house.isEmpty() && isPaidYes(row)) {
                    paidHousesAcrossAll.add(house);
                }
                if (FILTER_ALL.equals(filter) || filter.equalsIgnoreCase(rowDemandType(row))) {
                    scopedRows.add(row);
                }
            }
        }

        if (FILTER_ALL.equals(filter)) {
            return buildAllFilterSlice(scopedRows, paidHousesAcrossAll, paidReport);
        }
        return buildSingleDemandSlice(scopedRows, filter, paidReport);
    }

    private static ReportSlice buildAllFilterSlice(List<JSONObject> scopedRows,
            Set<String> paidHousesAcrossAll, boolean paidReport) {
        // Order Online first so Online is the primary representative when a House Number
        // exists in both Online and Offline, preventing double counting in Total (All).
        ArrayList<JSONObject> ordered = new ArrayList<>(scopedRows.size());
        for (JSONObject row : scopedRows) {
            if (FILTER_ONLINE.equalsIgnoreCase(rowDemandType(row))) ordered.add(row);
        }
        for (JSONObject row : scopedRows) {
            if (!FILTER_ONLINE.equalsIgnoreCase(rowDemandType(row))) ordered.add(row);
        }

        LinkedHashMap<String, JSONObject> primaryByHouse = new LinkedHashMap<>();
        LinkedHashMap<String, LinkedHashSet<String>> badgesByHouse = new LinkedHashMap<>();
        LinkedHashMap<String, String> assessmentByHouse = new LinkedHashMap<>();
        ArrayList<JSONObject> filteredRaw = new ArrayList<>();

        for (int i = 0; i < ordered.size(); i++) {
            JSONObject row = ordered.get(i);
            String houseKey = normalizeHouseNumber(houseNumber(row));
            boolean rowPaid = isPaidYes(row) || (!houseKey.isEmpty() && paidHousesAcrossAll.contains(houseKey));
            if (rowPaid != paidReport) continue;
            filteredRaw.add(row);

            String key = houseKey.isEmpty() ? ("row:" + sourceIdentity(row, i)) : ("house:" + houseKey);
            String demand = rowDemandType(row);
            String asmt = assessmentNumber(row);
            JSONObject existing = primaryByHouse.get(key);
            if (existing == null) {
                primaryByHouse.put(key, row);
                LinkedHashSet<String> types = new LinkedHashSet<>();
                types.add(demand);
                badgesByHouse.put(key, types);
                assessmentByHouse.put(key, asmt);
            } else {
                badgesByHouse.get(key).add(demand);
                if (assessmentByHouse.get(key).isEmpty() && !asmt.isEmpty()) {
                    assessmentByHouse.put(key, asmt);
                }
            }
        }

        ArrayList<ReportItem> items = new ArrayList<>(primaryByHouse.size());
        double grandTotal = 0;
        for (Map.Entry<String, JSONObject> entry : primaryByHouse.entrySet()) {
            JSONObject record = entry.getValue();
            String badge = joinBadges(badgesByHouse.get(entry.getKey()));
            String asmt = assessmentByHouse.get(entry.getKey());
            double arrears = arrearsAmount(record);
            double current = currentDemandAmount(record);
            ReportItem item = new ReportItem(record, badge, asmt, arrears, current);
            items.add(item);
            grandTotal += item.totalAmount;
        }
        ArrayList<ArrayList<JSONObject>> duplicates = findDuplicates(filteredRaw);
        return new ReportSlice(FILTER_ALL, items, grandTotal, duplicates, filteredRaw);
    }

    private static ReportSlice buildSingleDemandSlice(List<JSONObject> scopedRows,
            String filter, boolean paidReport) {
        LinkedHashMap<String, JSONObject> unique = new LinkedHashMap<>();
        ArrayList<JSONObject> filteredRaw = new ArrayList<>();

        for (int i = 0; i < scopedRows.size(); i++) {
            JSONObject row = scopedRows.get(i);
            if (isPaidYes(row) != paidReport) continue;
            filteredRaw.add(row);
            String identity = recordIdentity(row, i);
            if (!unique.containsKey(identity)) {
                unique.put(identity, row);
            }
        }

        ArrayList<ReportItem> items = new ArrayList<>(unique.size());
        double grandTotal = 0;
        for (JSONObject record : unique.values()) {
            double arrears = arrearsAmount(record);
            double current = currentDemandAmount(record);
            ReportItem item = new ReportItem(record, filter, assessmentNumber(record), arrears, current);
            items.add(item);
            grandTotal += item.totalAmount;
        }
        ArrayList<ArrayList<JSONObject>> duplicates = findDuplicates(filteredRaw);
        return new ReportSlice(filter, items, grandTotal, duplicates, filteredRaw);
    }

    private static String joinBadges(LinkedHashSet<String> types) {
        if (types == null || types.isEmpty()) return FILTER_ONLINE;
        StringBuilder sb = new StringBuilder();
        for (String type : types) {
            if (sb.length() > 0) sb.append(" · ");
            sb.append(type);
        }
        return sb.toString();
    }

    private static String recordIdentity(JSONObject record, int fallbackIndex) {
        String house = houseNumber(record);
        String owner = ownerName(record);
        if (!house.isEmpty() && !owner.isEmpty()) {
            return "person|" + normalizeHouseNumber(house) + "|" + normalizeIdentityPart(owner);
        }
        String assessment = assessmentNumber(record);
        if (!assessment.isEmpty()) {
            return "assessment|" + normalizeIdentityPart(assessment) + "|" + normalizeIdentityPart(house);
        }
        return sourceIdentity(record, fallbackIndex);
    }

    private static String sourceIdentity(JSONObject record, int fallbackIndex) {
        String id = record.optString("_firestoreId", "").trim();
        if (!id.isEmpty()) return "doc|" + id;
        String source = record.optString("_sourceWorkbook", "").trim().toLowerCase(Locale.ROOT);
        String sheet = record.optString("_sheet", "0");
        String row = record.optString("_row", String.valueOf(fallbackIndex));
        return "source|" + source + "|" + sheet + "|" + row;
    }

    private static ArrayList<ArrayList<JSONObject>> findDuplicates(List<JSONObject> rows) {
        LinkedHashMap<String, ArrayList<JSONObject>> groups = new LinkedHashMap<>();
        for (JSONObject record : rows) {
            String house = normalizeHouseNumber(houseNumber(record));
            String owner = Normalizer.normalize(ownerName(record), Normalizer.Form.NFC)
                    .toLowerCase(Locale.ROOT).replaceAll("[\\p{Z}\\s]+", " ").trim();
            if (house.isEmpty() || owner.isEmpty()) continue;
            groups.computeIfAbsent(house + "|" + owner, key -> new ArrayList<>()).add(record);
        }
        ArrayList<ArrayList<JSONObject>> duplicates = new ArrayList<>(groups.values());
        duplicates.removeIf(group -> group.size() < 2);
        return duplicates;
    }
}
