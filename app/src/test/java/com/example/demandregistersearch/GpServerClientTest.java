package com.example.demandregistersearch;

import org.json.JSONObject;
import org.junit.Test;

import java.net.InetAddress;
import java.util.Arrays;
import java.util.LinkedHashMap;

import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import okhttp3.mockwebserver.RecordedRequest;

import static org.junit.Assert.*;

public class GpServerClientTest {

    @Test
    public void normalizesAndValidatesBaseUrls() {
        assertEquals("https://api.example.com", GpServerClient.normalizeBaseUrl("  https://api.example.com///  "));
        assertEquals("", GpServerClient.normalizeBaseUrl(null));
        assertTrue(GpServerClient.isValidBaseUrl("https://demand-api.example.com/"));
        assertTrue(GpServerClient.isValidBaseUrl("http://127.0.0.1:8787"));
        assertFalse(GpServerClient.isValidBaseUrl("http://demand-api.example.com"));
        assertFalse(GpServerClient.isValidBaseUrl(""));
    }

    @Test
    public void checksHealthFetchesRecordsAndSyncsHouseUpdates() throws Exception {
        try (MockWebServer server = new MockWebServer()) {
            server.start(InetAddress.getByName("127.0.0.1"), 0);
            String baseUrl = "http://127.0.0.1:" + server.getPort();

            server.enqueue(new MockResponse()
                    .setResponseCode(200)
                    .setBody("{\"ok\":true,\"service\":\"gp-demand-api\",\"version\":\"1.2.0\"}"));
            assertEquals("gp-demand-api v1.2.0", GpServerClient.checkHealth(baseUrl));
            assertEquals("/health", server.takeRequest().getPath());

            server.enqueue(new MockResponse()
                    .setResponseCode(200)
                    .setBody("{\"records\":[{\"id\":\"doc1\",\"workbook\":\"Online.xlsx\",\"demandType\":\"Online\","
                            + "\"sourceSheet\":0,\"sourceRow\":12,\"headers\":[\"House Number\",\"Owner Name\",\"Total\"],"
                            + "\"fields\":{\"House Number\":\"1-1\",\"Owner Name\":\"Ramaiah\",\"Total\":\"450\",\"Paid\":\"Paid\"}}]}"));
            GpServerClient.ReportPayload payload = GpServerClient.fetchAllRecords(baseUrl, "tok-123", "gp-key-1");
            RecordedRequest fetchReq = server.takeRequest();
            assertEquals("Bearer tok-123", fetchReq.getHeader("Authorization"));
            assertTrue(fetchReq.getPath().contains("panchayatKey=gp-key-1"));
            assertEquals(1, payload.rows.length());
            JSONObject row = payload.rows.optJSONObject(0);
            assertNotNull(row);
            assertEquals("doc1", row.optString("_firestoreId"));
            assertEquals("Online.xlsx", row.optString("_sourceWorkbook"));
            assertEquals("Online", row.optString("_demandType"));
            assertEquals("1-1", row.optString("House Number"));
            assertEquals("Paid", row.optString("Paid"));
            assertNotNull(row.optJSONArray("_headers"));
            assertTrue(row.optJSONArray("_headers").length() >= 3);

            server.enqueue(new MockResponse()
                    .setResponseCode(200)
                    .setBody("{\"updatedCount\":3}"));
            LinkedHashMap<String, String> changes = new LinkedHashMap<>();
            changes.put("Paid", "Paid");
            changes.put("Arrears", "200");
            LinkedHashMap<String, String> shared = new LinkedHashMap<>();
            shared.put("Paid", "Paid");
            int updated = GpServerClient.syncHouseUpdate(baseUrl, "tok-123", "gp-key-1", "doc1", "1-1",
                    "Online", "1001", Arrays.asList("doc1", "doc2"), changes, shared);
            assertEquals(3, updated);

            RecordedRequest syncReq = server.takeRequest();
            assertEquals("POST", syncReq.getMethod());
            assertEquals("/api/records/house-update", syncReq.getPath());
            assertEquals("Bearer tok-123", syncReq.getHeader("Authorization"));
            JSONObject sent = new JSONObject(syncReq.getBody().readUtf8());
            assertEquals("gp-key-1", sent.getString("panchayatKey"));
            assertEquals("doc1", sent.getString("recordId"));
            assertEquals("1-1", sent.getString("houseNumber"));
            assertEquals("Online", sent.getString("demandType"));
            assertEquals("1001", sent.getString("assessmentNumber"));
            assertEquals(2, sent.getJSONArray("targetRecordIds").length());
            assertEquals("doc2", sent.getJSONArray("targetRecordIds").getString(1));
            assertEquals("200", sent.getJSONObject("changes").getString("Arrears"));
            assertFalse(sent.getJSONObject("sharedChanges").has("Arrears"));
            assertEquals("Paid", sent.getJSONObject("sharedChanges").getString("Paid"));

            server.enqueue(new MockResponse()
                    .setResponseCode(401)
                    .setBody("{\"error\":\"Invalid token\"}"));
            try {
                GpServerClient.fetchAllRecords(baseUrl, "bad", "gp-key-1");
                fail("Expected HTTP 401 failure");
            } catch (IllegalStateException expected) {
                assertEquals("Invalid token", expected.getMessage());
            }
        }
    }
}
