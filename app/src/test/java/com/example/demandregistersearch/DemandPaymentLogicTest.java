package com.example.demandregistersearch;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;

import java.util.LinkedHashMap;

import static org.junit.Assert.*;

public class DemandPaymentLogicTest {

    private static JSONObject row(String docId, String demandType, String houseHeader, String house,
            String asmt, String owner, String arrears, String total, String paid) throws Exception {
        JSONObject obj = new JSONObject();
        obj.put("_firestoreId", docId);
        obj.put("_demandType", demandType);
        obj.put(houseHeader, house);
        if (asmt != null) obj.put("ASMTNo", asmt);
        obj.put("Owner Name", owner);
        obj.put("Arrears", arrears);
        obj.put("Total", total);
        obj.put("Paid", paid);
        return obj;
    }

    @Test
    public void matchesRecordsStrictlyByNormalizedHouseNumberIgnoringOwnerNames() throws Exception {
        JSONObject online = row("d1", "Online", "House Number", "1-1", "1001", "Ramaiah K", "150", "450", "");
        JSONObject offlineSpelling = row("d2", "Offline", "House No", "1 - 1", "1001", "K. Ramayya", "150", "450", "");
        JSONObject offlineOtherOwner = row("d3", "Offline", "ఇంటి నంబర్", "1\u20131", "1002", "Lakshmi Devi", "0", "300", "");
        JSONObject differentHouse = row("d4", "Offline", "House Number", "1-10", "1010", "Ramaiah K", "0", "200", "");

        assertTrue(DemandPaymentLogic.sameHouseNumber(online, offlineSpelling));
        assertTrue(DemandPaymentLogic.sameHouseNumber(online, offlineOtherOwner));
        assertFalse(DemandPaymentLogic.sameHouseNumber(online, differentHouse));
        assertEquals("1-1", DemandPaymentLogic.normalizeHouseNumber(" 1 \u2013 1 "));
    }

    @Test
    public void extractsAssessmentNumberAcrossHeaderVariants() throws Exception {
        JSONObject a = new JSONObject();
        a.put("ASMTNo", "1042");
        assertEquals("1042", DemandPaymentLogic.assessmentNumber(a));

        JSONObject b = new JSONObject();
        b.put("Assessment Number", "2055");
        assertEquals("2055", DemandPaymentLogic.assessmentNumber(b));

        JSONObject c = new JSONObject();
        c.put("అసెస్‌మెంట్ నంబర్", "3099");
        assertEquals("3099", DemandPaymentLogic.assessmentNumber(c));

        JSONObject d = new JSONObject();
        d.put("ASMTNo", "2261.0");
        assertEquals("2261", DemandPaymentLogic.assessmentNumber(d));
        assertEquals("2210", DemandPaymentLogic.cleanWholeNumber("2210.0"));
        assertEquals("2210", DemandPaymentLogic.cleanWholeNumber("2210.00"));
        assertEquals("13-39/1/A", DemandPaymentLogic.cleanWholeNumber("13-39/1/A"));
        assertEquals("10.5", DemandPaymentLogic.cleanWholeNumber("10.5"));
    }

    @Test
    public void syncPatchesLocalPhoneSnapshotAcrossOnlineOfflineAndMultiOwnerSameHouse() throws Exception {
        JSONArray snapshot = new JSONArray();
        JSONObject online1 = row("d1", "Online", "House Number", "1-1", "1001", "Ramaiah K", "150", "450", "");
        JSONObject offline1 = row("d2", "Offline", "House Number", "1-1", "1001", "K. Ramayya", "150", "450", "");
        JSONObject offline2 = row("d3", "Offline", "Door Number", "1-1", "1002", "Lakshmi Devi", "0", "300", "");
        JSONObject otherHouse = row("d4", "Online", "House Number", "1-2", "1003", "Suresh", "100", "400", "");
        snapshot.put(online1);
        snapshot.put(offline1);
        snapshot.put(offline2);
        snapshot.put(otherHouse);

        LinkedHashMap<String, String> shared = new LinkedHashMap<>();
        shared.put("Paid", "Paid");
        LinkedHashMap<String, String> sourceOnly = new LinkedHashMap<>();
        sourceOnly.put("Arrears", "200");

        int patched = DemandPaymentLogic.applyPaymentSyncToSnapshot(snapshot, online1, shared, "d1", sourceOnly);
        assertEquals(3, patched);

        assertTrue(DemandPaymentLogic.isPaidYes(online1));
        assertTrue(DemandPaymentLogic.isPaidYes(offline1));
        assertTrue(DemandPaymentLogic.isPaidYes(offline2));
        assertFalse(DemandPaymentLogic.isPaidYes(otherHouse));

        // Arrears edit applies only to the clicked record, preserving sibling records' own Arrears.
        assertEquals("200", online1.getString("Arrears"));
        assertEquals("150", offline1.getString("Arrears"));
        assertEquals("0", offline2.getString("Arrears"));
    }

    @Test
    public void filtersPaidAndUnpaidReportsLocallyAcrossAllOnlineAndOfflineWithoutDoubleCounting() throws Exception {
        JSONArray snapshot = new JSONArray();
        // House 1-1 exists in both Online (600) and Offline (600 + 300 second owner) -> Paid
        snapshot.put(row("d1", "Online", "House Number", "1-1", "1001", "Ramaiah K", "150", "450", "Paid"));
        snapshot.put(row("d2", "Offline", "House Number", "1-1", "1001", "K. Ramayya", "150", "450", "Paid"));
        snapshot.put(row("d3", "Offline", "House Number", "1-1", "1002", "Lakshmi Devi", "0", "300", "Paid"));
        // House 1-2 exists only in Online -> Paid (500)
        snapshot.put(row("d4", "Online", "House Number", "1-2", "1003", "Suresh", "100", "400", "Paid"));
        // House 1-3 exists only in Offline -> Paid (250)
        snapshot.put(row("d5", "Offline", "House Number", "1-3", "1004", "Padma", "50", "200", "Paid"));
        // House 1-4 exists in both Online (700) and Offline (700) -> Unpaid
        snapshot.put(row("d6", "Online", "House Number", "1-4", "1005", "Venkat", "200", "500", ""));
        snapshot.put(row("d7", "Offline", "House Number", "1-4", "1005", "Venkataiah", "200", "500", "No"));

        // ALL Paid: 1-1 counted once (600, badge Online · Offline) + 1-2 (500) + 1-3 (250) = 1350
        DemandPaymentLogic.ReportSlice allPaid = DemandPaymentLogic.filterDemandReport(
                snapshot, true, DemandPaymentLogic.FILTER_ALL);
        assertEquals(3, allPaid.items.size());
        assertEquals(1350.0, allPaid.totalAmount, 0.001);
        assertEquals("Online · Offline", allPaid.items.get(0).demandBadge);
        assertEquals("1001", allPaid.items.get(0).assessmentNo);
        assertEquals(600.0, allPaid.items.get(0).totalAmount, 0.001);

        // ONLINE Paid: 1-1 (600) + 1-2 (500) = 1100
        DemandPaymentLogic.ReportSlice onlinePaid = DemandPaymentLogic.filterDemandReport(
                snapshot, true, DemandPaymentLogic.FILTER_ONLINE);
        assertEquals(2, onlinePaid.items.size());
        assertEquals(1100.0, onlinePaid.totalAmount, 0.001);

        // OFFLINE Paid: 1-1 K. Ramayya (600) + 1-1 Lakshmi Devi (300) + 1-3 Padma (250) = 1150
        DemandPaymentLogic.ReportSlice offlinePaid = DemandPaymentLogic.filterDemandReport(
                snapshot, true, DemandPaymentLogic.FILTER_OFFLINE);
        assertEquals(3, offlinePaid.items.size());
        assertEquals(1150.0, offlinePaid.totalAmount, 0.001);

        // ALL Unpaid: 1-4 counted once (700, badge Online · Offline)
        DemandPaymentLogic.ReportSlice allUnpaid = DemandPaymentLogic.filterDemandReport(
                snapshot, false, DemandPaymentLogic.FILTER_ALL);
        assertEquals(1, allUnpaid.items.size());
        assertEquals(700.0, allUnpaid.totalAmount, 0.001);
        assertEquals("Online · Offline", allUnpaid.items.get(0).demandBadge);
        assertEquals("1005", allUnpaid.items.get(0).assessmentNo);

        // ONLINE Unpaid: 1-4 (700)
        DemandPaymentLogic.ReportSlice onlineUnpaid = DemandPaymentLogic.filterDemandReport(
                snapshot, false, DemandPaymentLogic.FILTER_ONLINE);
        assertEquals(1, onlineUnpaid.items.size());
        assertEquals(700.0, onlineUnpaid.totalAmount, 0.001);
    }

    @Test
    public void allFilterTreatsHousePaidIfPaidInAnySourceAndFillsMissingAssessment() throws Exception {
        JSONArray snapshot = new JSONArray();
        // Online record paid without ASMTNo, Offline record still unpaid with ASMTNo 2222
        snapshot.put(row("d1", "Online", "House Number", "2-5", "", "Raju", "0", "400", "Paid"));
        snapshot.put(row("d2", "Offline", "House Number", "2-5", "2222", "Raju G", "0", "400", ""));

        DemandPaymentLogic.ReportSlice allPaid = DemandPaymentLogic.filterDemandReport(
                snapshot, true, DemandPaymentLogic.FILTER_ALL);
        assertEquals(1, allPaid.items.size());
        assertEquals("2222", allPaid.items.get(0).assessmentNo);
        assertEquals("Online · Offline", allPaid.items.get(0).demandBadge);

        DemandPaymentLogic.ReportSlice allUnpaid = DemandPaymentLogic.filterDemandReport(
                snapshot, false, DemandPaymentLogic.FILTER_ALL);
        assertEquals(0, allUnpaid.items.size());
    }
}
