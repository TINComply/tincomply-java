package com.tincomply;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Unit tests. They run against a local stub server, never the real API. */
class TinComplyClientTest {
    private static final String KEY = "test-key";
    private static HttpServer server;
    private static String url;
    private static final List<Map<String, Object>> calls = Collections.synchronizedList(new ArrayList<>());
    private static final AtomicInteger details = new AtomicInteger();

    @BeforeAll
    @SuppressWarnings("unchecked")
    static void start() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            String raw = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            Map<String, Object> body = raw.isEmpty() ? new LinkedHashMap<>() : (Map<String, Object>) Json.parse(raw);
            String path = exchange.getRequestURI().getPath();
            String key = exchange.getRequestHeaders().getFirst("X-API-Key");
            Map<String, Object> call = new LinkedHashMap<>();
            call.put("method", exchange.getRequestMethod());
            call.put("path", path);
            call.put("key", key);
            call.put("body", body);
            call.put("raw", raw);
            calls.add(call);

            int status = 200;
            String reply = "{\"id\":\"x\"}";
            if (exchange.getRequestMethod().equals("GET")) {
                reply = "{\"list-sanctions\":{\"code\":0,\"message\":\"Operational\"}}";
            } else if (!KEY.equals(key)) {
                status = 401;
                reply = "{\"message\":\"Invalid API Key\"}";
            } else if (path.equals("/validate/list-sanctions") && "".equals(body.get("name"))) {
                status = 400;
                reply = "{\"*\":[\"At least one field is required.\"],\"Request\":[\"Name missing for the requested List service\"]}";
            } else if (path.equals("/validate/irs-tin-name-matching")) {
                reply = "PENDING CO".equals(body.get("name"))
                        ? "{\"id\":\"pend\",\"irsTinNameMatchingResult\":{\"completed\":false}}"
                        : "{\"id\":\"irs1\",\"irsTinNameMatchingResult\":{\"result\":7,\"message\":\"TIN and Name combination matches IRS EIN records\",\"completed\":true}}";
            } else if (path.equals("/request-details")) {
                Object id = body.get("id");
                if ("pend".equals(id)) {
                    reply = details.incrementAndGet() >= 2
                            ? "{\"id\":\"pend\",\"irsTinNameMatchingResult\":{\"result\":3,\"completed\":true}}"
                            : "{\"id\":\"pend\",\"irsTinNameMatchingResult\":{\"completed\":false}}";
                } else if ("never".equals(id)) {
                    reply = "{\"id\":\"never\",\"irsTinNameMatchingResult\":{\"completed\":false}}";
                } else if (!"abc".equals(id)) {
                    status = 404;
                    reply = "{\"url\":\"/api/v1/request-details\",\"errors\":[\"The id provided could not be found\"]}";
                }
            }
            byte[] out = reply.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(status, out.length);
            exchange.getResponseBody().write(out);
            exchange.close();
        });
        server.start();
        url = "http://127.0.0.1:" + server.getAddress().getPort();
    }

    @AfterAll
    static void stop() {
        server.stop(0);
    }

    private static TinComplyClient client() {
        return new TinComplyClient(KEY, url + "/", Duration.ofSeconds(5));
    }

    private static Map<String, Object> last() {
        return calls.get(calls.size() - 1);
    }

    private static Map<String, Object> map(Object... pairs) {
        Map<String, Object> m = new LinkedHashMap<>();
        for (int i = 0; i < pairs.length; i += 2) {
            m.put((String) pairs[i], pairs[i + 1]);
        }
        return m;
    }

    private static Map<String, String> strings(String... pairs) {
        Map<String, String> m = new LinkedHashMap<>();
        for (int i = 0; i < pairs.length; i += 2) {
            m.put(pairs[i], pairs[i + 1]);
        }
        return m;
    }

    private static void sent(Supplier<Map<String, Object>> call, String path, Map<String, Object> body) {
        call.get();
        assertEquals(path, last().get("path"));
        assertEquals("POST", last().get("method"));
        assertEquals(KEY, last().get("key"));
        assertEquals(body, last().get("body"), path);
    }

    @Test
    void everyServiceGoesToItsEndpoint() {
        TinComplyClient c = client();
        sent(() -> c.tinMatch("130871985", "ACME"), "/validate/irs-tin-name-matching", map("tin", "130871985", "name", "ACME"));
        sent(() -> c.companyNameByEin("130871985"), "/validate/company-name-lookup-by-ein", map("tin", "130871985"));
        sent(() -> c.einByCompanyName("ACME"), "/validate/company-ein-lookup-by-name", map("name", "ACME"));
        sent(() -> c.validateAddress(strings("street", "1 Main St", "city", "Austin")), "/validate/address-validation", map("street", "1 Main St", "city", "Austin"));
        sent(() -> c.validateAddress("1 Main St, Austin TX"), "/validate/address-validation", map("address", "1 Main St, Austin TX"));
        sent(() -> c.companyDetails("ACME", strings("city", "Austin")), "/validate/company-details-lookup-by-name-address", map("name", "ACME", "city", "Austin"));
        sent(() -> c.companyDetails("ACME", null), "/validate/company-details-lookup-by-name-address", map("name", "ACME"));
        sent(() -> c.screenSanctions("ACME \"Quoted\" \\ Co"), "/validate/list-sanctions", map("name", "ACME \"Quoted\" \\ Co"));
        sent(() -> c.validateGiin("98Q96B.00000.LE.250"), "/validate/fatca-giin", map("giin", "98Q96B.00000.LE.250"));
        sent(() -> c.validateLei("5493001KJTIIGC8Y1R12"), "/validate/legal-entity-identifier", map("lei", "5493001KJTIIGC8Y1R12"));
        sent(() -> c.npiLookup("1234567893", null), "/validate/npi-registry", map("npi", "1234567893"));
        sent(() -> c.npiLookup("1234567893", "DR A"), "/validate/npi-registry", map("npi", "1234567893", "name", "DR A"));
        sent(() -> c.medicareEnrollment("1234567893"), "/validate/medicare-enrollment", map("npi", "1234567893"));
        sent(() -> c.carrier("123456"), "/validate/fmcsa-carrier", map("dot", "123456"));
        sent(() -> c.revealEin("abc", "r1"), "/request-details/reveal-ein", map("id", "abc", "resultId", "r1"));
        sent(() -> c.requestDetails("abc"), "/request-details", map("id", "abc"));
        sent(() -> c.history(2, 10, "acme", true), "/history", map("page", 2L, "count", 10L, "search", "acme", "includeApi", true));
        sent(() -> c.history(), "/history", map());
        assertEquals("{}", last().get("raw"));
        sent(() -> c.validate(map("tin", "130871985", "name", "ACME"), "irs-tin-name-matching", "list-sanctions"), "/validate",
                map("tin", "130871985", "name", "ACME", "requestedServices", Arrays.asList("irs-tin-name-matching", "list-sanctions")));
        sent(() -> c.validate(map("name", "ACME")), "/validate", map("name", "ACME"));
    }

    @Test
    void statusNeedsNoKey() {
        TinComplyClient anonymous = new TinComplyClient("", url, Duration.ofSeconds(5));
        anonymous.status();
        assertNull(last().get("key"));
        anonymous.serviceStatus("list-sanctions");
        assertEquals("/status/list-sanctions", last().get("path"));
        assertThrows(IllegalArgumentException.class, () -> anonymous.serviceStatus("nope"));
        int before = calls.size();
        ApiException missing = assertThrows(ApiException.class, () -> anonymous.screenSanctions("ACME"));
        assertEquals(401, missing.getStatus());
        assertEquals(before, calls.size());
    }

    @Test
    void errors() {
        ApiException e = assertThrows(ApiException.class, () -> new TinComplyClient("wrong", url, Duration.ofSeconds(5)).screenSanctions("ACME"));
        assertEquals(401, e.getStatus());
        assertEquals("Invalid API Key", e.getMessage());

        e = assertThrows(ApiException.class, () -> client().screenSanctions(""));
        assertEquals(400, e.getStatus());
        assertEquals(Collections.singletonList("Name missing for the requested List service"), e.getErrors().get("Request"));
        assertTrue(e.getMessage().contains("Name missing"));

        e = assertThrows(ApiException.class, () -> client().requestDetails("missing"));
        assertEquals(404, e.getStatus());
        assertEquals("The id provided could not be found", e.getMessage());

        assertThrows(ConnectionException.class, () -> new TinComplyClient(KEY, "http://127.0.0.1:1", Duration.ofSeconds(2)).screenSanctions("ACME"));
    }

    @Test
    void pendingAndWait() {
        TinComplyClient c = client();
        Map<String, Object> done = c.tinMatch("130871985", "ACME");
        assertTrue(TinComplyClient.isComplete(done));
        assertEquals(Boolean.TRUE, TinComplyClient.irsMatch(done));

        Map<String, Object> waiting = c.tinMatch("130871985", "PENDING CO");
        assertFalse(TinComplyClient.isComplete(waiting));
        assertNull(TinComplyClient.irsMatch(waiting));
        assertEquals(Collections.singletonList("irs-tin-name-matching"), TinComplyClient.pendingServices(waiting));

        Map<String, Object> result = c.waitForResult((String) waiting.get("id"), Duration.ofSeconds(10), Duration.ofMillis(10));
        assertEquals(Boolean.FALSE, TinComplyClient.irsMatch(result));

        ResultPendingException pending = assertThrows(ResultPendingException.class,
                () -> c.waitForResult("never", Duration.ofMillis(50), Duration.ofMillis(20)));
        assertEquals(Collections.singletonList("irs-tin-name-matching"), pending.getPending());
        assertEquals("never", pending.getResponse().get("id"));
    }

    @Test
    void json() {
        Object parsed = Json.parse(" {\"a\":[1,2.5,-3e2,true,false,null,\"x\\n\\u00e9\\\"\"],\"b\":{}} ");
        assertEquals(map("a", Arrays.asList(1L, 2.5, -300.0, true, false, null, "x\n\u00e9\""), "b", map()), parsed);
        assertEquals(parsed, Json.parse(Json.write(parsed)));
        assertThrows(IllegalArgumentException.class, () -> Json.parse("{\"a\":}"));
        assertThrows(IllegalArgumentException.class, () -> Json.parse("<html>"));
    }
}
