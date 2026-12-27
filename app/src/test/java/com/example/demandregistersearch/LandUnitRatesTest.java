package com.example.demandregistersearch;

import okhttp3.mockwebserver.Dispatcher;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import okhttp3.mockwebserver.RecordedRequest;
import org.junit.Test;
import org.jsoup.HttpStatusException;
import java.util.concurrent.atomic.AtomicInteger;
import static org.junit.Assert.*;

public class LandUnitRatesTest {
    private static MockResponse reply(int status, String type, String body) {
        return new MockResponse().setResponseCode(status)
                .setHeader("Content-Type", type + "; charset=UTF-8").setBody(body);
    }

    @Test public void ajaxHeadersSessionAndRetry() throws Exception { run(false); }
    @Test public void repeated404IsNotRetriedIndefinitely() throws Exception { run(true); }

    private void run(boolean always404) throws Exception {
        MockWebServer server = new MockWebServer();
        server.start();
        String home = server.url("/UnitRateMV/").toString();
        AtomicInteger forms = new AtomicInteger(), mandals = new AtomicInteger(), villages = new AtomicInteger();
        server.setDispatcher(new Dispatcher() {
            @Override public MockResponse dispatch(RecordedRequest e) {
                String path = e.getPath();
                if ("/UnitRateMV/getDistrictList.htm".equals(path)) {
                    int n = forms.incrementAndGet();
                    return reply(200, "text/html", "<select id='districtCode'><option value='17_1'>MEDAK</option></select>"
                            + "<form id='form_id'><input type='hidden' name='token' value='" + n + "'></form>")
                            .addHeader("Set-Cookie", "session=" + n + "; Path=/UnitRateMV/");
                }
                boolean common = "GET".equals(e.getMethod())
                        && (home + "getDistrictList.htm").equals(e.getHeader("Referer"))
                        && "XMLHttpRequest".equals(e.getHeader("X-Requested-With"));
                if (path.startsWith("/UnitRateMV/getMandalListByDistCode?")) {
                    int n = mandals.incrementAndGet();
                    boolean valid = common && path.endsWith("?districtcode=17_1")
                            && ("session=" + forms.get()).equals(e.getHeader("Cookie"));
                    return reply(!valid ? 400 : (n == 1 || always404 ? 404 : 200),
                            "text/plain", "15/SHANKARAMPET(A)##16/SHANKARAMPET(R)##");
                }
                if (path.startsWith("/UnitRateMV/getVillageListByDistCode?")) {
                    villages.incrementAndGet();
                    boolean valid = common && path.endsWith("?districtcode=17_1&mandalcode=15&sType=U")
                            && "session=2".equals(e.getHeader("Cookie"));
                    return reply(valid ? 200 : 400, "text/plain", "1706020/SHANKARAMPET[P] URBAN##1706022/BADDARAM##");
                }
                return reply(404, "text/plain", "unknown request");
            }
        });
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
        } finally { server.shutdown(); }
    }
}
