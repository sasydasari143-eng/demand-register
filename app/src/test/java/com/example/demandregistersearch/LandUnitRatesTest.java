package com.example.demandregistersearch;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import org.junit.Test;
import org.jsoup.HttpStatusException;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicInteger;
import static org.junit.Assert.*;

public class LandUnitRatesTest {
    private static void reply(HttpExchange e, int status, String type, String body) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        e.getResponseHeaders().set("Content-Type", type + "; charset=UTF-8");
        e.sendResponseHeaders(status, bytes.length);
        try (java.io.OutputStream out = e.getResponseBody()) { out.write(bytes); }
    }

    @Test public void ajaxHeadersSessionAndRetry() throws Exception { run(false); }
    @Test public void repeated404IsNotRetriedIndefinitely() throws Exception { run(true); }

    private void run(boolean always404) throws Exception {
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        String home = "http://127.0.0.1:" + server.getAddress().getPort() + "/UnitRateMV/";
        AtomicInteger forms = new AtomicInteger(), mandals = new AtomicInteger(), villages = new AtomicInteger();
        server.createContext("/UnitRateMV/getDistrictList.htm", e -> {
            int n = forms.incrementAndGet();
            e.getResponseHeaders().add("Set-Cookie", "session=" + n + "; Path=/UnitRateMV/");
            reply(e, 200, "text/html", "<select id='districtCode'><option value='17_1'>MEDAK</option></select>"
                    + "<form id='form_id'><input type='hidden' name='token' value='" + n + "'></form>");
        });
        server.createContext("/UnitRateMV/getMandalListByDistCode", e -> {
            int n = mandals.incrementAndGet();
            boolean valid = "GET".equals(e.getRequestMethod())
                    && "districtcode=17_1".equals(e.getRequestURI().getRawQuery())
                    && (home + "getDistrictList.htm").equals(e.getRequestHeaders().getFirst("Referer"))
                    && "XMLHttpRequest".equals(e.getRequestHeaders().getFirst("X-Requested-With"))
                    && ("session=" + forms.get()).equals(e.getRequestHeaders().getFirst("Cookie"));
            reply(e, !valid ? 400 : (n == 1 || always404 ? 404 : 200), "text/plain", "15/SHANKARAMPET(A)##16/SHANKARAMPET(R)##");
        });
        server.createContext("/UnitRateMV/getVillageListByDistCode", e -> {
            villages.incrementAndGet();
            boolean valid = "GET".equals(e.getRequestMethod())
                    && "districtcode=17_1&mandalcode=15&sType=U".equals(e.getRequestURI().getRawQuery())
                    && (home + "getDistrictList.htm").equals(e.getRequestHeaders().getFirst("Referer"))
                    && "XMLHttpRequest".equals(e.getRequestHeaders().getFirst("X-Requested-With"))
                    && "session=2".equals(e.getRequestHeaders().getFirst("Cookie"));
            reply(e, valid ? 200 : 400, "text/plain", "1706020/SHANKARAMPET[P] URBAN##1706022/BADDARAM##");
        });
        server.start();
        try {
            if (always404) {
                try {
                    new LandUnitRates("Medak", "Shankarampet (A)", home);
                    fail("Expected 404 after two attempts");
                } catch (HttpStatusException e) { assertEquals(404, e.getStatusCode()); }
                assertEquals(0, villages.get());
            } else {
                LandUnitRates source = new LandUnitRates("Medak", "Shankarampet (A)", home);
                assertEquals("17_1", source.districtId);
                assertEquals("15", source.mandalId);
                assertEquals("SHANKARAMPET[P] URBAN", source.villages.get("1706020"));
                assertEquals(2, source.villages.size());
                assertEquals("2", source.form.get("token"));
                assertEquals(1, villages.get());
            }
            assertEquals(2, forms.get());
            assertEquals(2, mandals.get());
        } finally { server.stop(0); }
    }
}
