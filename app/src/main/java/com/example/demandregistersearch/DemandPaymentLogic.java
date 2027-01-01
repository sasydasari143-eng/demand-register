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
 * Pure business logic for payment synchronization and local-first Paid/Unpaid reports:
 * - Online Demand: Assessment Number (ASMTNo) is the standard.
 * - Offline Demand: House Number is the standard.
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

    static final class OnlineAssessmentChoice {
        final String assessmentKey;
        final String assessmentNo;
        final String houseNo;
        final String ownerName;
        final double totalAmount;
        final boolean alreadyPaid;

        OnlineAssessmentChoice(String assessmentKey, String assessmentNo, String houseNo,
                String ownerName, double totalAmount, boolean alreadyPaid) {
            this.assessmentKey = assessmentKey;
            this.assessmentNo = assessmentNo;
            this.houseNo = houseNo;
            this.ownerName = ownerName;
            this.totalAmount = totalAmount;
            this.alreadyPaid = alreadyPaid;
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
        final boolean hasOnlineAmount;
        final double onlineAmount;
        final boolean hasOfflineAmount;
        final double offlineAmount;

        ReportItem(JSONObject record, String demandBadge, String serialNo, String houseNo,
                String ownerName, String assessmentNo, double arrears, double currentDemand) {
            this(record, demandBadge, serialNo, houseNo, ownerName, assessmentNo,
                    arrears, currentDemand, false, 0, false, 0);
        }

        ReportItem(JSONObject record, String demandBadge, String serialNo, String houseNo,
                String ownerName, String assessmentNo, double arrears, double currentDemand,
                boolean hasOnlineAmount, double onlineAmount,
                boolean hasOfflineAmount, double offlineAmount) {
            this.record = record;
            this.demandBadge = demandBadge;
            this.serialNo = serialNo == null ? "" : serialNo;
            this.houseNo = houseNo == null ? "" : houseNo;
            this.ownerName = ownerName == null ? "" : ownerName;
            this.assessmentNo = assessmentNo == null ? "" : assessmentNo;
            this.arrears = arrears;
            this.currentDemand = currentDemand;
            this.totalAmount = Math.max(0, arrears + currentDemand);
            this.hasOnlineAmount = hasOnlineAmount;
            this.onlineAmount = onlineAmount;
            this.hasOfflineAmount = hasOfflineAmount;
            this.offlineAmount = offlineAmount;
        }
    }

    static final class ReportSlice {
        final String filter;
        final ArrayList<ReportItem> items;
        final double totalAmount;
        final ArrayList<ArrayList<JSONObject>> duplicates;
        final ArrayList<JSONObject> rawRows;
        final int onlineRecordCount;
        final double onlineTotalAmount;
        final int offlineRecordCount;
        final double offlineTotalAmount;
        final int combinedRecordCount;
        final double combinedTotalAmount;

        ReportSlice(String filter, ArrayList<ReportItem> items, double totalAmount,
                ArrayList<ArrayList<JSONObject>> duplicates, ArrayList<JSONObject> rawRows) {
            this(filter, items, totalAmount, duplicates, rawRows, 0, 0, 0, 0, 0, totalAmount);
        }

        ReportSlice(String filter, ArrayList<ReportItem> items, double totalAmount,
                ArrayList<ArrayList<JSONObject>> duplicates, ArrayList<JSONObject> rawRows,
                int onlineRecordCount, double onlineTotalAmount,
                int offlineRecordCount, double offlineTotalAmount,
                int combinedRecordCount, double combinedTotalAmount) {
            this.filter = filter;
            this.items = items;
            this.totalAmount = totalAmount;
            this.duplicates = duplicates;
            this.rawRows = rawRows;
            this.onlineRecordCount = onlineRecordCount;
            this.onlineTotalAmount = onlineTotalAmount;
            this.offlineRecordCount = offlineRecordCount;
            this.offlineTotalAmount = offlineTotalAmount;
            this.combinedRecordCount = combinedRecordCount;
            this.combinedTotalAmount = combinedTotalAmount;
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
        final String assessmentNorm;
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
            this.assessmentNorm = normalizeAssessmentNumber(assessment);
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

    static String normalizeAssessmentNumber(String value) {
        return normalizeIdentityPart(cleanWholeNumber(value));
    }

    static String recordField(JSONObject record, String... wantedHeaders) {
        if (record == null || wantedHeaders == null) return "";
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

    static String assessmentNumber(JSONObject record) {
        return cleanWholeNumber(recordField(record, ASSESSMENT_HEADERS));
    }

    static String ownerName(JSONObject record) {
        return recordField(record, OWNER_HEADERS);
    }

    static String ownerName(Map<String, Object> fields) {
        return mapFieldValue(fields, OWNER_HEADERS);
    }

    static boolean isOnlineDemand(String demandType) {
        return FILTER_ONLINE.equalsIgnoreCase(demandType);
    }

    static boolean isOfflineDemand(String demandType) {
        return FILTER_OFFLINE.equalsIgnoreCase(demandType);
    }

    static boolean sameHouseNumber(JSONObject left, JSONObject right) {
        String leftHouse = normalizeHouseNumber(houseNumber(left));
        String rightHouse = normalizeHouseNumber(houseNumber(right));
        return !leftHouse.isEmpty() && leftHouse.equals(rightHouse);
    }

    /**
     * Collects distinct Online Assessment choices among candidate records for the same House Number.
     * Used when marking an Offline record Paid/Unpaid and 2+ Online assessments exist for that house,
     * so the user can choose which Online assessment(s) should be updated.
     */
    static ArrayList<OnlineAssessmentChoice> findOnlineAssessmentChoices(
            JSONObject sourceRecord, String sourceDemandType, List<JSONObject> sameHouseCandidates) {
        ArrayList<OnlineAssessmentChoice> empty = new ArrayList<>();
        if (sourceRecord == null || sameHouseCandidates == null || sameHouseCandidates.isEmpty()) return empty;
        if (!isOfflineDemand(sourceDemandType)) return empty;
        String sourceAsmt = normalizeAssessmentNumber(assessmentNumber(sourceRecord));

        LinkedHashMap<String, OnlineAssessmentChoice> byAsmt = new LinkedHashMap<>();
        for (JSONObject candidate : sameHouseCandidates) {
            if (candidate == null || !sameHouseNumber(sourceRecord, candidate)) continue;
            if (!isOnlineDemand(rowDemandType(candidate))) continue;
            String rawAsmt = assessmentNumber(candidate);
            String asmtKey = normalizeAssessmentNumber(rawAsmt);
            if (asmtKey.isEmpty()) continue;
            if (!byAsmt.containsKey(asmtKey)) {
                byAsmt.put(asmtKey, new OnlineAssessmentChoice(
                        asmtKey,
                        rawAsmt,
                        houseNumber(candidate),
                        ownerName(candidate),
                        demandTotal(candidate),
                        isPaidYes(candidate)
                ));
            }
        }
        // If Offline record explicitly carries an Assessment No that matches one of the Online assessments,
        // there is no ambiguity; otherwise return all distinct Online assessments so the user can choose.
        if (!sourceAsmt.isEmpty() && byAsmt.containsKey(sourceAsmt)) return empty;
        return new ArrayList<>(byAsmt.values());
    }

    /**
     * Payment sync matching rule:
     * - Online Demand -> Assessment Number (ASMTNo) is the standard.
     *   * Online source + Online candidate: must share the same Assessment No (falls back to House No only if either lacks ASMTNo).
     *   * Online source + Offline candidate: matches by House No unless the Offline candidate explicitly has a different Assessment No.
     * - Offline Demand -> House Number is the standard.
     *   * Offline source + Offline candidate: matches by House No.
     *   * Offline source + Online candidate:
     *     - If selectedOnlineAssessmentKeys != null (user chose in popup): matches ONLY selected Online Assessment keys!
     *     - Else if Offline source has an Assessment No: matches ONLY that Online Assessment No.
     *     - Else (single Online assessment on this house): matches by House No.
     */
    static boolean shouldSyncPayment(JSONObject sourceRecord, String sourceDemandType,
            JSONObject candidateRecord, String candidateDemandType,
            Set<String> selectedOnlineAssessmentKeys) {
        if (!sameHouseNumber(sourceRecord, candidateRecord)) return false;
        boolean srcOnline = isOnlineDemand(sourceDemandType);
        boolean candOnline = isOnlineDemand(candidateDemandType);
        String srcAsmt = normalizeAssessmentNumber(assessmentNumber(sourceRecord));
        String candAsmt = normalizeAssessmentNumber(assessmentNumber(candidateRecord));

        if (srcOnline && candOnline) {
            if (!srcAsmt.isEmpty() && !candAsmt.isEmpty()) {
                return srcAsmt.equals(candAsmt);
            }
            return srcAsmt.isEmpty() && candAsmt.isEmpty();
        }
        if (srcOnline) {
            // Online -> Offline: Offline standard is House Number, unless Offline explicitly carries a different ASMTNo
            if (!srcAsmt.isEmpty() && !candAsmt.isEmpty()) {
                return srcAsmt.equals(candAsmt);
            }
            return true;
        }
        if (!candOnline) {
            // Offline -> Offline: House Number is the standard
            return true;
        }
        // Offline -> Online:
        if (selectedOnlineAssessmentKeys != null) {
            return !candAsmt.isEmpty() && selectedOnlineAssessmentKeys.contains(candAsmt);
        }
        if (!srcAsmt.isEmpty() && !candAsmt.isEmpty()) {
            return srcAsmt.equals(candAsmt);
        }
        return true;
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

    static int applyPaymentSyncToSnapshot(JSONArray rows, JSONObject sourceRecord,
            Map<String, String> sharedChanges, String sourceDocumentId,
            Map<String, String> sourceOnlyChanges) {
        return applyPaymentSyncToSnapshot(rows, sourceRecord, rowDemandType(sourceRecord),
                sharedChanges, sourceDocumentId, sourceOnlyChanges, null);
    }

    /**
     * Patches the locally cached phone report snapshot immediately after a Paid/Unpaid sync,
     * respecting Online = Assessment Number and Offline = House Number rules.
     */
    static int applyPaymentSyncToSnapshot(JSONArray rows, JSONObject sourceRecord, String sourceDemandType,
            Map<String, String> sharedChanges, String sourceDocumentId,
            Map<String, String> sourceOnlyChanges, Set<String> selectedOnlineAssessmentKeys) {
        if (rows == null || sourceRecord == null) return 0;
        int updated = 0;
        for (int i = 0; i < rows.length(); i++) {
            JSONObject row = rows.optJSONObject(i);
            if (row == null) continue;
            boolean sameDoc = sourceDocumentId != null && !sourceDocumentId.isEmpty()
                    && sourceDocumentId.equals(row.optString("_firestoreId", ""));
            boolean shouldSync = sameDoc || shouldSyncPayment(
                    sourceRecord, sourceDemandType, row, rowDemandType(row), selectedOnlineAssessmentKeys);
            if (!shouldSync) continue;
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
     * - Online records are keyed by Assessment Number (ASMTNo).
     * - Offline records are keyed by House Number.
     */
    static ReportSlice filterDemandReport(JSONArray allRows, boolean paidReport, String rawFilter) {
        String filter = normalizeFilter(rawFilter);
        int count = allRows == null ? 0 : allRows.length();
        ArrayList<ExtractedRow> scopedRows = new ArrayList<>(count);

        for (int i = 0; i < count; i++) {
            JSONObject row = allRows.optJSONObject(i);
            if (row == null) continue;
            ExtractedRow extracted = extractRow(row, i);
            if (FILTER_ALL.equals(filter) || filter.equalsIgnoreCase(extracted.demandType)) {
                scopedRows.add(extracted);
            }
        }

        if (FILTER_ALL.equals(filter)) {
            return buildAllFilterSlice(scopedRows, paidReport);
        }
        return buildSingleDemandSlice(scopedRows, filter, paidReport);
    }

    private static ReportSlice buildAllFilterSlice(List<ExtractedRow> scopedRows, boolean paidReport) {
        ArrayList<ExtractedRow> onlineRows = new ArrayList<>();
        ArrayList<ExtractedRow> offlineRows = new ArrayList<>();
        for (ExtractedRow row : scopedRows) {
            if (isOnlineDemand(row.demandType)) onlineRows.add(row);
            else offlineRows.add(row);
        }

        // Track which houses have Paid Online records in this snapshot
        // and which Online keys exist in the current paidReport slice.
        LinkedHashMap<String, ExtractedRow> primaryByKey = new LinkedHashMap<>();
        LinkedHashMap<String, LinkedHashSet<String>> badgesByKey = new LinkedHashMap<>();
        LinkedHashMap<String, String> assessmentByKey = new LinkedHashMap<>();
        LinkedHashMap<String, ArrayList<ExtractedRow>> onlineRowsByKey = new LinkedHashMap<>();
        LinkedHashMap<String, ArrayList<ExtractedRow>> offlineRowsByKey = new LinkedHashMap<>();
        HashMap<String, ArrayList<String>> onlineKeysByHouseInSlice = new HashMap<>();
        Set<String> onlinePaidHouses = new HashSet<>();
        ArrayList<ExtractedRow> filteredExtracted = new ArrayList<>();
        ArrayList<JSONObject> filteredRaw = new ArrayList<>();

        // 1) Process Online records first — Assessment Number is the standard!
        for (ExtractedRow row : onlineRows) {
            if (row.paid && !row.houseNorm.isEmpty()) onlinePaidHouses.add(row.houseNorm);
            if (row.paid != paidReport) continue;
            filteredExtracted.add(row);
            filteredRaw.add(row.record);

            String key = !row.assessmentNorm.isEmpty()
                    ? ("online:asmt:" + row.assessmentNorm)
                    : (!row.houseNorm.isEmpty()
                            ? ("house:" + row.houseNorm)
                            : ("row:" + sourceIdentity(row.record, row.index)));
            if (!primaryByKey.containsKey(key)) {
                primaryByKey.put(key, row);
                LinkedHashSet<String> types = new LinkedHashSet<>();
                types.add(FILTER_ONLINE);
                badgesByKey.put(key, types);
                assessmentByKey.put(key, row.assessment);
                if (!row.houseNorm.isEmpty()) {
                    onlineKeysByHouseInSlice.computeIfAbsent(row.houseNorm, k -> new ArrayList<>()).add(key);
                }
            } else {
                badgesByKey.get(key).add(FILTER_ONLINE);
            }
            onlineRowsByKey.computeIfAbsent(key, k -> new ArrayList<>()).add(row);
        }

        // 2) Process Offline records — House Number is the standard!
        //    Keep every Offline record's own amount separately (never overwrite Online amount).
        for (ExtractedRow row : offlineRows) {
            ArrayList<String> matchingOnlineKeys = row.houseNorm.isEmpty()
                    ? null : onlineKeysByHouseInSlice.get(row.houseNorm);
            if (row.paid != paidReport) {
                if (paidReport && matchingOnlineKeys != null && !matchingOnlineKeys.isEmpty()) {
                    for (String k : matchingOnlineKeys) {
                        if (assessmentByKey.get(k).isEmpty() && !row.assessment.isEmpty()) {
                            assessmentByKey.put(k, row.assessment);
                            badgesByKey.get(k).add(FILTER_OFFLINE);
                        }
                    }
                }
                continue;
            }
            filteredExtracted.add(row);
            filteredRaw.add(row.record);

            if (matchingOnlineKeys != null && !matchingOnlineKeys.isEmpty()) {
                boolean matchedSpecific = false;
                if (!row.assessmentNorm.isEmpty()) {
                    String exactKey = "online:asmt:" + row.assessmentNorm;
                    if (badgesByKey.containsKey(exactKey)) {
                        badgesByKey.get(exactKey).add(FILTER_OFFLINE);
                        offlineRowsByKey.computeIfAbsent(exactKey, k -> new ArrayList<>()).add(row);
                        matchedSpecific = true;
                    }
                }
                if (!matchedSpecific) {
                    for (String k : matchingOnlineKeys) {
                        badgesByKey.get(k).add(FILTER_OFFLINE);
                        offlineRowsByKey.computeIfAbsent(k, x -> new ArrayList<>()).add(row);
                        if (assessmentByKey.get(k).isEmpty() && !row.assessment.isEmpty()) {
                            assessmentByKey.put(k, row.assessment);
                        }
                    }
                }
                continue;
            }
            // In Unpaid All, if Online already marked this house Paid and this Offline row is a legacy unsynced
            // unpaid duplicate (with no unpaid Online record in this slice), avoid showing a stale ghost row.
            if (!paidReport && !row.houseNorm.isEmpty() && onlinePaidHouses.contains(row.houseNorm)) {
                continue;
            }

            String key = row.houseNorm.isEmpty()
                    ? ("row:" + sourceIdentity(row.record, row.index))
                    : ("offline:house:" + row.houseNorm);
            if (!primaryByKey.containsKey(key)) {
                primaryByKey.put(key, row);
                LinkedHashSet<String> types = new LinkedHashSet<>();
                types.add(FILTER_OFFLINE);
                badgesByKey.put(key, types);
                assessmentByKey.put(key, row.assessment);
            } else {
                badgesByKey.get(key).add(FILTER_OFFLINE);
                if (assessmentByKey.get(key).isEmpty() && !row.assessment.isEmpty()) {
                    assessmentByKey.put(key, row.assessment);
                }
            }
            offlineRowsByKey.computeIfAbsent(key, k -> new ArrayList<>()).add(row);
        }

        // Exact unique-record totals preserving each Online & Offline record's own amount (no double counting)
        Set<String> seenOnlineIds = new HashSet<>();
        Set<String> seenOfflineIds = new HashSet<>();
        double onlineTotal = 0;
        double offlineTotal = 0;
        for (ArrayList<ExtractedRow> list : onlineRowsByKey.values()) {
            for (ExtractedRow r : list) {
                String id = sourceIdentity(r.record, r.index);
                if (seenOnlineIds.add(id)) {
                    onlineTotal += Math.max(0, r.arrears + r.currentDemand);
                }
            }
        }
        for (ArrayList<ExtractedRow> list : offlineRowsByKey.values()) {
            for (ExtractedRow r : list) {
                String id = sourceIdentity(r.record, r.index);
                if (seenOfflineIds.add(id)) {
                    offlineTotal += Math.max(0, r.arrears + r.currentDemand);
                }
            }
        }

        ArrayList<ReportItem> items = new ArrayList<>(primaryByKey.size());
        double grandTotal = 0;
        for (Map.Entry<String, ExtractedRow> entry : primaryByKey.entrySet()) {
            String key = entry.getKey();
            ExtractedRow row = entry.getValue();
            String badge = joinBadges(badgesByKey.get(key));
            String asmt = assessmentByKey.get(key);
            ArrayList<ExtractedRow> onList = onlineRowsByKey.get(key);
            ArrayList<ExtractedRow> offList = offlineRowsByKey.get(key);
            boolean hasOn = onList != null && !onList.isEmpty();
            boolean hasOff = offList != null && !offList.isEmpty();
            double onAmt = 0;
            if (hasOn) {
                for (ExtractedRow r : onList) onAmt += Math.max(0, r.arrears + r.currentDemand);
            }
            double offAmt = 0;
            if (hasOff) {
                for (ExtractedRow r : offList) offAmt += Math.max(0, r.arrears + r.currentDemand);
            }
            ReportItem item = new ReportItem(row.record, badge, row.serial, row.houseRaw,
                    row.owner, asmt, row.arrears, row.currentDemand, hasOn, onAmt, hasOff, offAmt);
            items.add(item);
            grandTotal += item.totalAmount;
        }
        ArrayList<ArrayList<JSONObject>> duplicates = findDuplicates(filteredExtracted);
        return new ReportSlice(FILTER_ALL, items, grandTotal, duplicates, filteredRaw,
                seenOnlineIds.size(), onlineTotal, seenOfflineIds.size(), offlineTotal,
                seenOnlineIds.size() + seenOfflineIds.size(), onlineTotal + offlineTotal);
    }

    private static ReportSlice buildSingleDemandSlice(List<ExtractedRow> scopedRows,
            String filter, boolean paidReport) {
        LinkedHashMap<String, ExtractedRow> unique = new LinkedHashMap<>();
        ArrayList<ExtractedRow> filteredExtracted = new ArrayList<>();
        ArrayList<JSONObject> filteredRaw = new ArrayList<>();
        boolean onlineSide = FILTER_ONLINE.equalsIgnoreCase(filter);

        for (ExtractedRow row : scopedRows) {
            if (row.paid != paidReport) continue;
            filteredExtracted.add(row);
            filteredRaw.add(row.record);
            String identity = onlineSide ? onlineRecordIdentity(row) : recordIdentity(row);
            if (!unique.containsKey(identity)) {
                unique.put(identity, row);
            }
        }

        ArrayList<ReportItem> items = new ArrayList<>(unique.size());
        double grandTotal = 0;
        for (ExtractedRow row : unique.values()) {
            double rowAmt = Math.max(0, row.arrears + row.currentDemand);
            ReportItem item = new ReportItem(row.record, filter, row.serial, row.houseRaw,
                    row.owner, row.assessment, row.arrears, row.currentDemand,
                    onlineSide, onlineSide ? rowAmt : 0,
                    !onlineSide, !onlineSide ? rowAmt : 0);
            items.add(item);
            grandTotal += item.totalAmount;
        }
        ArrayList<ArrayList<JSONObject>> duplicates = findDuplicates(filteredExtracted);
        int onCount = onlineSide ? items.size() : 0;
        double onTotal = onlineSide ? grandTotal : 0;
        int offCount = onlineSide ? 0 : items.size();
        double offTotal = onlineSide ? 0 : grandTotal;
        return new ReportSlice(filter, items, grandTotal, duplicates, filteredRaw,
                onCount, onTotal, offCount, offTotal, items.size(), grandTotal);
    }

    private static String onlineRecordIdentity(ExtractedRow row) {
        if (!row.assessmentNorm.isEmpty()) {
            return "asmt|" + row.assessmentNorm;
        }
        return recordIdentity(row);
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
        if (!row.assessmentNorm.isEmpty()) {
            return "assessment|" + row.assessmentNorm + "|" + row.houseNorm;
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
