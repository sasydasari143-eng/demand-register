package com.example.demandregistersearch;

import org.json.JSONArray;
import org.json.JSONObject;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Pure business logic for House Number-based Paid synchronization and
 * fast, local-first Paid/Unpaid report filtering (All / Online / Offline).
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

    static final String[] SERIAL_HEADERS = {
            "S.NO", "S No", "Serial No", "SR No", "Sl No", "Serial Number"
    };

    private static final Pattern UNICODE_DASHES = Pattern.compile("[\u2010-\u2015\u2212]");
    private static final Pattern SPACES_AROUND_SEP = Pattern.compile("\\s*([-/.])\\s*");
    private static final Pattern ANY_WHITESPACE = Pattern.compile("[\\p{Z}\\s]+");

    private static final int SLOT_HOUSE = 1;
    private static final int SLOT_ASSESSMENT = 2;
    private static final int SLOT_OWNER = 3;
    private static final int SLOT_ARREARS = 4;
    private static final int SLOT_TOTAL = 5;
    private static final int SLOT_DEMAND_TYPE = 6;
    private static final int SLOT_SERIAL = 7;

    private static final HashMap<String, Integer> HEADER_SLOT = new HashMap<>();
    private static final HashMap<String, Integer> HEADER_PRIORITY = new HashMap<>();

    static {
        registerHeaders(SLOT_HOUSE, HOUSE_HEADERS);
        registerHeaders(SLOT_ASSESSMENT, ASSESSMENT_HEADERS);
        registerHeaders(SLOT_OWNER, OWNER_HEADERS);
        registerHeaders(SLOT_ARREARS, new String[]{"Arrears"});
        registerHeaders(SLOT_TOTAL, new String[]{"Total", "Total Amount"});
        registerHeaders(SLOT_DEMAND_TYPE, new String[]{"Demand Type", "Demand Source"});
        registerHeaders(SLOT_SERIAL, SERIAL_HEADERS);
    }

    private static void registerHeaders(int slot, String[] headers) {
        for (int i = 0; i < headers.length; i++) {
            String key = normalizedHeader(headers[i]);
            if (!HEADER_SLOT.containsKey(key)) {
                HEADER_SLOT.put(key, slot);
                HEADER_PRIORITY.put(key, i);
            }
        }
    }

    static final class ReportItem {
        final JSONObject record;
        final String demandBadge;
        final String serialNo;
        final String houseNo;
        final String ownerName;
        final String assessmentNo;
        final double arrears;
        final double currentDemand;
        final double totalAmount;

        ReportItem(JSONObject record, String demandBadge, String serialNo, String houseNo,
                String ownerName, String assessmentNo, double arrears, double currentDemand) {
            this.record = record;
            this.demandBadge = demandBadge;
            this.serialNo = serialNo == null ? "" : serialNo;
            this.houseNo = houseNo == null ? "" : houseNo;
            this.ownerName = ownerName == null ? "" : ownerName;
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

    static final class SnapshotStats {
        final int totalRecords;
        final int onlineRecords;
        final int offlineRecords;
        final int paidRecords;
        final int unpaidRecords;

        SnapshotStats(int totalRecords, int onlineRecords, int offlineRecords, int paidRecords, int unpaidRecords) {
            this.totalRecords = totalRecords;
            this.onlineRecords = onlineRecords;
            this.offlineRecords = offlineRecords;
            this.paidRecords = paidRecords;
            this.unpaidRecords = unpaidRecords;
        }
    }

    private static final class ExtractedRow {
        final JSONObject record;
        final int index;
        final String demandType;
        final String houseRaw;
        final String houseNorm;
        final String assessment;
        final String owner;
        final String serial;
        final double arrears;
        final double currentDemand;
        final boolean paid;

        ExtractedRow(JSONObject record, int index, String demandType, String houseRaw, String houseNorm,
                String assessment, String owner, String serial, double arrears, double currentDemand, boolean paid) {
            this.record = record;
            this.index = index;
            this.demandType = demandType;
            this.houseRaw = houseRaw;
            this.houseNorm = houseNorm;
            this.assessment = assessment;
            this.owner = owner;
            this.serial = serial;
            this.arrears = arrears;
            this.currentDemand = currentDemand;
            this.paid = paid;
        }
    }

    private DemandPaymentLogic() {}

    /** Fast regex-free header normalization (keeps Unicode letters and digits lowercased). */
    static String normalizedHeader(String value) {
        if (value == null || value.isEmpty()) return "";
        String lower = value.toLowerCase(Locale.ROOT);
        StringBuilder out = new StringBuilder(lower.length());
        for (int i = 0; i < lower.length(); i++) {
            char c = lower.charAt(i);
            if (Character.isLetterOrDigit(c)) out.append(c);
        }
        return out.toString();
    }

    static String normalizeIdentityPart(String value) {
        return normalizedHeader(value);
    }

    static String normalizeHouseNumber(String value) {
        if (value == null || value.isEmpty()) return "";
        String normalized = value;
        boolean needsNfc = false;
        for (int i = 0; i < value.length(); i++) {
            if (value.charAt(i) >= 128) { needsNfc = true; break; }
        }
        if (needsNfc) {
            normalized = Normalizer.normalize(normalized, Normalizer.Form.NFC);
            normalized = normalized.replace('\u00A0', ' ');
            normalized = UNICODE_DASHES.matcher(normalized).replaceAll("-");
        }
        normalized = normalized.trim().toLowerCase(Locale.ROOT);
        if (normalized.isEmpty()) return "";
        normalized = SPACES_AROUND_SEP.matcher(normalized).replaceAll("$1");
        return ANY_WHITESPACE.matcher(normalized).replaceAll("");
    }

    static String recordField(JSONObject record, String... wantedHeaders) {
        if (record == null || wantedHeaders == null) return "";
        // Fast exact key check first before scanning all keys
        for (String wanted : wantedHeaders) {
            String direct = record.optString(wanted, "").trim();
            if (!direct.isEmpty()) return direct;
        }
        for (String wanted : wantedHeaders) {
            String key = normalizedHeader(wanted);
            Iterator<String> keys = record.keys();
            while (keys.hasNext()) {
                String actual = keys.next();
                if (actual.startsWith("_")) continue;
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
            Object direct = fields.get(wanted);
            if (direct != null) {
                String value = String.valueOf(direct).trim();
                if (!value.isEmpty()) return value;
            }
        }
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

    /** Strips trailing ".0" / ".00" from Excel numeric IDs like "2210.0" -> "2210". */
    static String cleanWholeNumber(String value) {
        if (value == null) return "";
        String trimmed = value.trim();
        int dot = trimmed.indexOf('.');
        if (dot <= 0) return trimmed;
        for (int i = 0; i < dot; i++) {
            char c = trimmed.charAt(i);
            if (c < '0' || c > '9') return trimmed;
        }
        for (int i = dot + 1; i < trimmed.length(); i++) {
            if (trimmed.charAt(i) != '0') return trimmed;
        }
        return trimmed.substring(0, dot);
    }

    static String assessmentNumber(JSONObject record) {
        return cleanWholeNumber(recordField(record, ASSESSMENT_HEADERS));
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

    /** Fast regex-free numeric parser for currency strings. */
    static double parseMoneyValue(String value) {
        if (value == null || value.isEmpty()) return 0;
        StringBuilder sb = new StringBuilder(value.length());
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if ((c >= '0' && c <= '9') || c == '.' || c == '-') sb.append(c);
        }
        String cleaned = sb.toString();
        if (cleaned.isEmpty() || "-".equals(cleaned) || ".".equals(cleaned)) return 0;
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
        return resolveDemandType(record, recordField(record, "Demand Type", "Demand Source"));
    }

    private static String resolveDemandType(JSONObject record, String fieldType) {
        String type = record.optString("_demandType", "").trim();
        if (type.isEmpty()) type = fieldType == null ? "" : fieldType.trim();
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

    /** Single-pass extraction of all needed fields from a JSONObject row. */
    private static ExtractedRow extractRow(JSONObject row, int index) {
        String house = "", assessment = "", owner = "", arrearsStr = "", totalStr = "", fieldDemandType = "", serial = "";
        int houseP = Integer.MAX_VALUE, asmtP = Integer.MAX_VALUE, ownerP = Integer.MAX_VALUE;
        int arrearsP = Integer.MAX_VALUE, totalP = Integer.MAX_VALUE, demandP = Integer.MAX_VALUE, serialP = Integer.MAX_VALUE;

        Iterator<String> keys = row.keys();
        while (keys.hasNext()) {
            String actual = keys.next();
            if (actual.isEmpty() || actual.charAt(0) == '_') continue;
            String norm = normalizedHeader(actual);
            Integer slot = HEADER_SLOT.get(norm);
            if (slot == null) continue;
            String val = row.optString(actual, "").trim();
            if (val.isEmpty()) continue;
            int priority = HEADER_PRIORITY.get(norm);
            switch (slot) {
                case SLOT_HOUSE:
                    if (priority < houseP) { house = val; houseP = priority; }
                    break;
                case SLOT_ASSESSMENT:
                    if (priority < asmtP) { assessment = val; asmtP = priority; }
                    break;
                case SLOT_OWNER:
                    if (priority < ownerP) { owner = val; ownerP = priority; }
                    break;
                case SLOT_ARREARS:
                    if (priority < arrearsP) { arrearsStr = val; arrearsP = priority; }
                    break;
                case SLOT_TOTAL:
                    if (priority < totalP) { totalStr = val; totalP = priority; }
                    break;
                case SLOT_DEMAND_TYPE:
                    if (priority < demandP) { fieldDemandType = val; demandP = priority; }
                    break;
                case SLOT_SERIAL:
                    if (priority < serialP) { serial = val; serialP = priority; }
                    break;
                default:
                    break;
            }
        }
        String demandType = resolveDemandType(row, fieldDemandType);
        String houseNorm = normalizeHouseNumber(house);
        double arrears = Math.max(0, parseMoneyValue(arrearsStr));
        double current = Math.max(0, parseMoneyValue(totalStr));
        boolean paid = isPaidYes(row);
        return new ExtractedRow(row, index, demandType, house, houseNorm,
                cleanWholeNumber(assessment), owner, cleanWholeNumber(serial), arrears, current, paid);
    }

    static SnapshotStats summarizeSnapshot(JSONArray allRows) {
        int total = 0, online = 0, offline = 0, paid = 0, unpaid = 0;
        if (allRows != null) {
            for (int i = 0; i < allRows.length(); i++) {
                JSONObject row = allRows.optJSONObject(i);
                if (row == null) continue;
                total++;
                String type = rowDemandType(row);
                if (FILTER_OFFLINE.equalsIgnoreCase(type)) offline++;
                else online++;
                if (isPaidYes(row)) paid++;
                else unpaid++;
            }
        }
        return new SnapshotStats(total, online, offline, paid, unpaid);
    }

    /**
     * Patches the locally cached phone report snapshot immediately after a Paid/Unpaid sync
     * so Paid/Unpaid reports reflect the change without re-downloading from Firestore.
     */
    static int applyPaymentSyncToSnapshot(JSONArray rows, JSONObject sourceRecord,
            Map<String, String> sharedChanges, String sourceDocumentId,
            Map<String, String> sourceOnlyChanges) {
        if (rows == null || sourceRecord == null) return 0;
        String targetHouse = normalizeHouseNumber(houseNumber(sourceRecord));
        int updated = 0;
        for (int i = 0; i < rows.length(); i++) {
            JSONObject row = rows.optJSONObject(i);
            if (row == null) continue;
            boolean sameDoc = sourceDocumentId != null && !sourceDocumentId.isEmpty()
                    && sourceDocumentId.equals(row.optString("_firestoreId", ""));
            boolean sameHouse = !targetHouse.isEmpty()
                    && targetHouse.equals(normalizeHouseNumber(houseNumber(row)));
            if (!sameDoc && !sameHouse) continue;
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
     * without making any server requests. Runs in a single pass per row for speed on large GPs.
     */
    static ReportSlice filterDemandReport(JSONArray allRows, boolean paidReport, String rawFilter) {
        String filter = normalizeFilter(rawFilter);
        int count = allRows == null ? 0 : allRows.length();
        ArrayList<ExtractedRow> scopedRows = new ArrayList<>(count);
        Set<String> paidHousesAcrossAll = new HashSet<>();

        for (int i = 0; i < count; i++) {
            JSONObject row = allRows.optJSONObject(i);
            if (row == null) continue;
            ExtractedRow extracted = extractRow(row, i);
            if (!extracted.houseNorm.isEmpty() && extracted.paid) {
                paidHousesAcrossAll.add(extracted.houseNorm);
            }
            if (FILTER_ALL.equals(filter) || filter.equalsIgnoreCase(extracted.demandType)) {
                scopedRows.add(extracted);
            }
        }

        if (FILTER_ALL.equals(filter)) {
            return buildAllFilterSlice(scopedRows, paidHousesAcrossAll, paidReport);
        }
        return buildSingleDemandSlice(scopedRows, filter, paidReport);
    }

    private static ReportSlice buildAllFilterSlice(List<ExtractedRow> scopedRows,
            Set<String> paidHousesAcrossAll, boolean paidReport) {
        ArrayList<ExtractedRow> ordered = new ArrayList<>(scopedRows.size());
        for (ExtractedRow row : scopedRows) {
            if (FILTER_ONLINE.equalsIgnoreCase(row.demandType)) ordered.add(row);
        }
        for (ExtractedRow row : scopedRows) {
            if (!FILTER_ONLINE.equalsIgnoreCase(row.demandType)) ordered.add(row);
        }

        LinkedHashMap<String, ExtractedRow> primaryByHouse = new LinkedHashMap<>();
        LinkedHashMap<String, LinkedHashSet<String>> badgesByHouse = new LinkedHashMap<>();
        LinkedHashMap<String, String> assessmentByHouse = new LinkedHashMap<>();
        ArrayList<ExtractedRow> filteredExtracted = new ArrayList<>();
        ArrayList<JSONObject> filteredRaw = new ArrayList<>();

        for (ExtractedRow row : ordered) {
            boolean rowPaid = row.paid || (!row.houseNorm.isEmpty() && paidHousesAcrossAll.contains(row.houseNorm));
            if (rowPaid != paidReport) continue;
            filteredExtracted.add(row);
            filteredRaw.add(row.record);

            String key = row.houseNorm.isEmpty() ? ("row:" + sourceIdentity(row.record, row.index)) : ("house:" + row.houseNorm);
            ExtractedRow existing = primaryByHouse.get(key);
            if (existing == null) {
                primaryByHouse.put(key, row);
                LinkedHashSet<String> types = new LinkedHashSet<>();
                types.add(row.demandType);
                badgesByHouse.put(key, types);
                assessmentByHouse.put(key, row.assessment);
            } else {
                badgesByHouse.get(key).add(row.demandType);
                if (assessmentByHouse.get(key).isEmpty() && !row.assessment.isEmpty()) {
                    assessmentByHouse.put(key, row.assessment);
                }
            }
        }

        ArrayList<ReportItem> items = new ArrayList<>(primaryByHouse.size());
        double grandTotal = 0;
        for (Map.Entry<String, ExtractedRow> entry : primaryByHouse.entrySet()) {
            ExtractedRow row = entry.getValue();
            String badge = joinBadges(badgesByHouse.get(entry.getKey()));
            String asmt = assessmentByHouse.get(entry.getKey());
            ReportItem item = new ReportItem(row.record, badge, row.serial, row.houseRaw,
                    row.owner, asmt, row.arrears, row.currentDemand);
            items.add(item);
            grandTotal += item.totalAmount;
        }
        ArrayList<ArrayList<JSONObject>> duplicates = findDuplicates(filteredExtracted);
        return new ReportSlice(FILTER_ALL, items, grandTotal, duplicates, filteredRaw);
    }

    private static ReportSlice buildSingleDemandSlice(List<ExtractedRow> scopedRows,
            String filter, boolean paidReport) {
        LinkedHashMap<String, ExtractedRow> unique = new LinkedHashMap<>();
        ArrayList<ExtractedRow> filteredExtracted = new ArrayList<>();
        ArrayList<JSONObject> filteredRaw = new ArrayList<>();

        for (ExtractedRow row : scopedRows) {
            if (row.paid != paidReport) continue;
            filteredExtracted.add(row);
            filteredRaw.add(row.record);
            String identity = recordIdentity(row);
            if (!unique.containsKey(identity)) {
                unique.put(identity, row);
            }
        }

        ArrayList<ReportItem> items = new ArrayList<>(unique.size());
        double grandTotal = 0;
        for (ExtractedRow row : unique.values()) {
            ReportItem item = new ReportItem(row.record, filter, row.serial, row.houseRaw,
                    row.owner, row.assessment, row.arrears, row.currentDemand);
            items.add(item);
            grandTotal += item.totalAmount;
        }
        ArrayList<ArrayList<JSONObject>> duplicates = findDuplicates(filteredExtracted);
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

    private static String recordIdentity(ExtractedRow row) {
        if (!row.houseNorm.isEmpty() && !row.owner.isEmpty()) {
            return "person|" + row.houseNorm + "|" + normalizeIdentityPart(row.owner);
        }
        if (!row.assessment.isEmpty()) {
            return "assessment|" + normalizeIdentityPart(row.assessment) + "|" + row.houseNorm;
        }
        return sourceIdentity(row.record, row.index);
    }

    private static String sourceIdentity(JSONObject record, int fallbackIndex) {
        String id = record.optString("_firestoreId", "").trim();
        if (!id.isEmpty()) return "doc|" + id;
        String source = record.optString("_sourceWorkbook", "").trim().toLowerCase(Locale.ROOT);
        String sheet = record.optString("_sheet", "0");
        String row = record.optString("_row", String.valueOf(fallbackIndex));
        return "source|" + source + "|" + sheet + "|" + row;
    }

    private static ArrayList<ArrayList<JSONObject>> findDuplicates(List<ExtractedRow> rows) {
        LinkedHashMap<String, ArrayList<JSONObject>> groups = new LinkedHashMap<>();
        for (ExtractedRow row : rows) {
            if (row.houseNorm.isEmpty() || row.owner.isEmpty()) continue;
            String ownerNorm = ANY_WHITESPACE.matcher(
                    Normalizer.normalize(row.owner, Normalizer.Form.NFC).toLowerCase(Locale.ROOT)).replaceAll(" ").trim();
            if (ownerNorm.isEmpty()) continue;
            groups.computeIfAbsent(row.houseNorm + "|" + ownerNorm, key -> new ArrayList<>()).add(row.record);
        }
        ArrayList<ArrayList<JSONObject>> duplicates = new ArrayList<>(groups.values());
        duplicates.removeIf(group -> group.size() < 2);
        return duplicates;
    }
}
