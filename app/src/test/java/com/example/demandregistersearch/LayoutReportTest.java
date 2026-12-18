package com.example.demandregistersearch;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;

import static org.junit.Assert.*;

public class LayoutReportTest {
    private static final String DISTRICT = "Medak";
    private static final String MANDAL = "Shankarampet (A)";
    private static final String GP = "Shankarampet – A";
    private static final String HOST = "https://epanchayat.telangana.gov.in";
    private static final String URL = HOST + "/DashboradP/LP/1620/Shankarampet%20-%20A/NA/NA"
            + "?dist_name=Medak&mand_name=Shankarampet%20(A)";

    private static JSONArray cells(String... data) {
        return new JSONArray(Arrays.asList(data));
    }

    // Synthetic data with the same field names as the portal, in a different order.
    private static JSONObject table(String service) throws JSONException {
        return new JSONObject()
                .put("facts", new JSONArray().put(cells("District", DISTRICT))
                        .put(cells("Mandal", MANDAL)).put(cells("PanchayatName", "Shankarampet - A")))
                .put("headers", cells("Applicant Name", "Sl.No", "Application Number", "Name of the GP",
                        "Name of the Service", "Date of Submission of Application", "Approval Date"))
                .put("rows", new JSONArray().put(cells("Example", "1", "00042", GP, service, "01-10-2026", "")))
                .put("expected", 1);
    }

    private static boolean valid(JSONObject t) throws JSONException {
        return TlrSource.verified(t, DISTRICT, MANDAL, GP, "1620", "LP");
    }

    @Test public void followsOnlyTheRightServiceAndProfile() throws Exception {
        assertTrue(TlrRoute.dashboard(HOST + "/DashboradC?servtype=LP", "LP"));
        assertFalse(TlrRoute.dashboard(HOST + "/DashboradC?servtype=TLR", "LP"));
        assertTrue(TlrRoute.matchesStage(URL, 4, DISTRICT, MANDAL, GP, "LP"));
        assertFalse(TlrRoute.matchesStage(URL, 4, DISTRICT, MANDAL, GP, "TLR"));
        assertFalse(TlrRoute.matchesStage(URL, 4, DISTRICT, "Shankarampet (R)", GP, "LP"));
        assertFalse(TlrRoute.matchesStage(URL, 4, DISTRICT, MANDAL, "Other", "LP"));
        assertFalse(TlrRoute.matchesStage(URL.replace(HOST, "https://example.org"), 4, DISTRICT, MANDAL, GP, "LP"));
        JSONArray links = new JSONArray().put(cells(GP, URL.replace("/LP/", "/TLR/"))).put(cells(GP, URL));
        assertEquals(URL, TlrSource.nextLink(links, 3, DISTRICT, MANDAL, GP, "LP"));
        links.put(cells(GP, URL.replace("/1620/", "/1111/")));
        assertNull(TlrSource.nextLink(links, 3, DISTRICT, MANDAL, GP, "LP"));
    }

    @Test public void keepsFiveFieldsAndIncludesPendingApplications() throws Exception {
        JSONObject data = table("LP");
        assertTrue(valid(data));
        JSONObject layout = TlrSource.layoutColumns(data);
        assertEquals(cells("Serial Number", "GP Name", "Application Number", "Applicant Name",
                "Application Submission Date").toString(), layout.getJSONArray("headers").toString());
        assertEquals(cells("1", GP, "00042", "Example", "01-10-2026").toString(),
                layout.getJSONArray("rows").getJSONArray(0).toString());
        assertTrue(valid(table("Layout Permissions")));
    }

    @Test public void rejectsIncorrectAndIncompleteReports() throws Exception {
        assertFalse(valid(table("BP")));
        assertFalse(valid(table("TLR")));
        assertFalse(valid(table("LP").put("expected", 2)));
        JSONObject data = table("LP");
        data.getJSONArray("facts").put(cells("LGD Code", "9999"));
        assertFalse(valid(data));
        data = table("LP");
        data.getJSONArray("rows").getJSONArray(0).put(3, "Other GP");
        assertFalse(valid(data));
        assertFalse(TlrSource.verified(table("LP"), "Other District", MANDAL, GP, "1620", "LP"));
    }

    @Test(expected=JSONException.class) public void missingSubmissionDateDoesNotBecomeApprovalDate() throws Exception {
        JSONObject data = table("LP");
        data.getJSONArray("headers").put(5, "Other field");
        TlrSource.layoutColumns(data);
    }

    @Test public void acceptsAnEmptyTableOnlyForTheCorrectGp() throws Exception {
        JSONObject data = table("LP").put("rows", new JSONArray()).put("expected", 0);
        assertTrue(valid(data));
        assertFalse(TlrSource.verified(data, DISTRICT, MANDAL, "Other", "1620", "LP"));
        assertEquals(0, TlrSource.layoutColumns(data).getJSONArray("rows").length());
    }

    @Test public void tradeLicenseAndOtherServicesStillValidateSeparately() throws Exception {
        assertTrue(TlrSource.verified(table("Trade License Renewal"), DISTRICT, MANDAL, GP, "1620"));
        for (String code : Arrays.asList("MP", "AS", "BP")) {
            assertTrue(TlrSource.verified(table(code), DISTRICT, MANDAL, GP, "1620", code));
            assertFalse(valid(table(code)));
        }
        assertTrue(TlrTableHtml.renderBlueWithTotals(Arrays.asList("Sl.No", "Fee Details / Fee"),
                Collections.singletonList(Arrays.asList("1", "20"))).contains("₹20"));
        assertFalse(TlrTableHtml.renderBlue(Collections.singletonList("GP Name"),
                Collections.singletonList(Collections.singletonList(GP))).contains("Total Amount"));
    }

    @Test public void tapDuringPreloadSharesRequestAndAnotherTapReadsCache() throws Exception {
        OfficialReportPreload preload = new OfficialReportPreload();
        JSONObject layout = TlrSource.layoutColumns(table("LP"));
        OfficialReportPreload.Result[] holder = new OfficialReportPreload.Result[1];
        int[] requests = {0}, replies = {0};
        OfficialReportPreload.Source source = done -> {
            requests[0]++;
            holder[0] = done;
            return () -> {};
        };
        OfficialReportPreload.Result listener = (report, message) -> {
            assertSame(layout, report);
            replies[0]++;
        };
        preload.load("LP", false, source, listener);
        preload.load("LP", false, source, listener);
        assertEquals(1, requests[0]);
        assertFalse(preload.isReady("LP"));
        holder[0].ready(layout, "");
        assertTrue(preload.isReady("LP"));
        assertFalse(preload.isReady("TLR"));
        preload.load("LP", false, source, listener);
        assertEquals(3, replies[0]);
        assertEquals(1, requests[0]);
        preload.load("TLR", false, source, listener);
        assertEquals(2, requests[0]);
        preload.load("LP", true, source, listener);
        assertEquals(3, requests[0]);
        OfficialReportPreload.Result old = holder[0];
        assertFalse(preload.isReady("LP"));
        preload.clear();
        assertFalse(preload.isReady("LP"));
        preload.load("LP", false, source, listener);
        old.ready(layout, "");
        assertEquals(3, replies[0]);
        assertEquals(4, requests[0]);
    }
}
