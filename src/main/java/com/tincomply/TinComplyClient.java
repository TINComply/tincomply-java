package com.tincomply;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * A client for the TIN Comply API.
 *
 * <pre>{@code
 * TinComplyClient client = new TinComplyClient(); // reads TINCOMPLY_API_KEY
 * Map<String, Object> response = client.tinMatch("13-0871985", "International Business Machines Corp");
 * System.out.println(TinComplyClient.irsMatch(response));
 * }</pre>
 *
 * <p>Every method returns the API's JSON response as a {@code Map}. The fields of each
 * response are described at <a href="https://www.tincomply.com/help-center/api">the API reference</a>.
 * The client is safe to share between threads.
 */
public final class TinComplyClient {
    /** The library version. */
    public static final String VERSION = "0.1.2";

    /** The production API root. */
    public static final String DEFAULT_BASE_URL = "https://www.tincomply.com/api/v1";

    /** The service identifiers accepted in requestedServices and by {@link #serviceStatus}. */
    public static final List<String> SERVICES = Collections.unmodifiableList(Arrays.asList(
            "irs-tin-name-matching", "company-name-lookup-by-ein", "company-ein-lookup-by-name", "address-validation",
            "company-details-lookup-by-name-address", "list-sanctions", "fatca-giin", "legal-entity-identifier",
            "npi-registry", "medicare-enrollment", "fmcsa-carrier"));

    /** The key each service's result is returned under in a validation response. */
    public static final Map<String, String> RESULT_KEYS;

    static {
        Map<String, String> keys = new LinkedHashMap<>();
        keys.put("irs-tin-name-matching", "irsTinNameMatchingResult");
        keys.put("company-name-lookup-by-ein", "companyNameLookupByEinResult");
        keys.put("company-ein-lookup-by-name", "companyEinLookupByNameResult");
        keys.put("address-validation", "addressValidationResult");
        keys.put("company-details-lookup-by-name-address", "companyDetailsLookupByNameAddressResult");
        keys.put("list-sanctions", "listSanctionsMatchResult");
        keys.put("fatca-giin", "fatcaGiinResult");
        keys.put("legal-entity-identifier", "legalEntityIdentifierResult");
        keys.put("npi-registry", "npiRegistryResult");
        keys.put("medicare-enrollment", "medicareEnrollmentResult");
        keys.put("fmcsa-carrier", "fmcsaCarrierResult");
        RESULT_KEYS = Collections.unmodifiableMap(keys);
    }

    private final String apiKey;
    private final String baseUrl;
    private final Duration timeout;
    private final HttpClient http;

    /** Creates a client that reads the key from the TINCOMPLY_API_KEY environment variable. */
    public TinComplyClient() {
        this(null);
    }

    /** Creates a client with the given API key. When null, TINCOMPLY_API_KEY is used. */
    public TinComplyClient(String apiKey) {
        this(apiKey, DEFAULT_BASE_URL, Duration.ofSeconds(60));
    }

    /**
     * @param apiKey your API key. When null, the TINCOMPLY_API_KEY environment variable is used.
     * @param baseUrl the API root. Change it only for testing.
     * @param timeout how long to wait for each response.
     */
    public TinComplyClient(String apiKey, String baseUrl, Duration timeout) {
        this.apiKey = apiKey != null ? apiKey : System.getenv("TINCOMPLY_API_KEY");
        this.baseUrl = baseUrl.replaceAll("/+$", "");
        this.timeout = timeout;
        this.http = HttpClient.newBuilder().connectTimeout(timeout).build();
    }

    // ---------------------------------------------------------------- validations

    /** IRS TIN and name matching. One check. */
    public Map<String, Object> tinMatch(String tin, String name) {
        return validateOne("irs-tin-name-matching", fields("tin", tin, "name", name));
    }

    /** Looks up the company name registered to an EIN. */
    public Map<String, Object> companyNameByEin(String tin) {
        return validateOne("company-name-lookup-by-ein", fields("tin", tin));
    }

    /** Finds candidate companies, with masked EINs, for a company name. */
    public Map<String, Object> einByCompanyName(String name) {
        return validateOne("company-ein-lookup-by-name", fields("name", name));
    }

    /** Reveals the full EIN of one candidate from {@link #einByCompanyName}. */
    public Map<String, Object> revealEin(String id, String resultId) {
        return send("POST", "/request-details/reveal-ein", fields("id", id, "resultId", resultId), true);
    }

    /** USPS address validation, with the whole address on one line. */
    public Map<String, Object> validateAddress(String address) {
        return validateOne("address-validation", fields("address", address));
    }

    /** USPS address validation, by parts: street, suite, city, state, zip5, zip4. */
    public Map<String, Object> validateAddress(Map<String, String> address) {
        return validateOne("address-validation", new LinkedHashMap<String, Object>(address));
    }

    /** Looks up company details by name, address or both. Either may be null. */
    public Map<String, Object> companyDetails(String name, Map<String, String> address) {
        Map<String, Object> body = fields("name", name);
        if (address != null) {
            body.putAll(address);
        }
        return validateOne("company-details-lookup-by-name-address", body);
    }

    /** Screens a name against sanctions and watchlists (OFAC SDN and 330+ others). */
    public Map<String, Object> screenSanctions(String name) {
        return validateOne("list-sanctions", fields("name", name));
    }

    /** Validates a FATCA GIIN against the IRS FFI list. */
    public Map<String, Object> validateGiin(String giin) {
        return validateOne("fatca-giin", fields("giin", giin));
    }

    /** Validates a Legal Entity Identifier. */
    public Map<String, Object> validateLei(String lei) {
        return validateOne("legal-entity-identifier", fields("lei", lei));
    }

    /** Looks up a provider in the NPI registry. Pass a name to have it compared, or null. */
    public Map<String, Object> npiLookup(String npi, String name) {
        return validateOne("npi-registry", fields("npi", npi, "name", name));
    }

    /** Checks a provider's Medicare enrollment and opt-out status. */
    public Map<String, Object> medicareEnrollment(String npi) {
        return validateOne("medicare-enrollment", fields("npi", npi));
    }

    /** Verifies a motor carrier with the FMCSA by USDOT number. */
    public Map<String, Object> carrier(String dot) {
        return validateOne("fmcsa-carrier", fields("dot", dot));
    }

    /**
     * Runs several services in one call, for one check.
     *
     * @param fields tin, name, street, suite, city, state, zip5, zip4, address, giin, lei, npi, dot
     * @param services the services to run. With none, the API runs every enabled service the fields support.
     */
    public Map<String, Object> validate(Map<String, ?> fields, String... services) {
        Map<String, Object> body = new LinkedHashMap<>();
        for (Map.Entry<String, ?> entry : fields.entrySet()) {
            if (entry.getValue() != null) {
                body.put(entry.getKey(), entry.getValue());
            }
        }
        if (services != null && services.length > 0) {
            body.put("requestedServices", Arrays.asList(services));
        }
        return send("POST", "/validate", body, true);
    }

    // ---------------------------------------------------------------- results

    /** Returns a check you already ran, with its full results. Uses no check. */
    public Map<String, Object> requestDetails(String id) {
        return send("POST", "/request-details", fields("id", id), true);
    }

    /** Lists past checks, newest first. */
    public Map<String, Object> history() {
        return history(null, null, null, null);
    }

    /** Lists past checks, newest first. Any argument may be null. */
    public Map<String, Object> history(Integer page, Integer count, String search, Boolean includeApi) {
        return send("POST", "/history", fields("page", page, "count", count, "search", search, "includeApi", includeApi), true);
    }

    /**
     * Polls {@link #requestDetails} until every result is final.
     *
     * @throws ResultPendingException when the timeout passes and a service is still working.
     */
    public Map<String, Object> waitForResult(String id, Duration timeout, Duration interval) {
        long deadline = System.nanoTime() + timeout.toNanos();
        while (true) {
            Map<String, Object> last = requestDetails(id);
            List<String> waiting = pendingServices(last);
            if (waiting.isEmpty()) {
                return last;
            }
            if (System.nanoTime() + interval.toNanos() > deadline) {
                throw new ResultPendingException("Still waiting on " + String.join(", ", waiting) + ".", last, waiting);
            }
            try {
                Thread.sleep(interval.toMillis());
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new ResultPendingException("Interrupted while waiting on " + String.join(", ", waiting) + ".", last, waiting);
            }
        }
    }

    // ---------------------------------------------------------------- status

    /** The operating status of every validation service. No API key needed. */
    public Map<String, Object> status() {
        return send("GET", "/status", null, false);
    }

    /** The operating status of one service. No API key needed. */
    public Map<String, Object> serviceStatus(String service) {
        if (!SERVICES.contains(service)) {
            throw new IllegalArgumentException("Unknown service \"" + service + "\". Expected one of: " + String.join(", ", SERVICES));
        }
        return send("GET", "/status/" + URLEncoder.encode(service, StandardCharsets.UTF_8), null, false);
    }

    // ---------------------------------------------------------------- helpers

    /**
     * The services in a validation response whose result is not final yet. A result with
     * {@code completed} false means its source (the IRS, for example) was unavailable;
     * TIN Comply retries it. Call {@link #requestDetails} later, or {@link #waitForResult}.
     */
    public static List<String> pendingServices(Map<String, Object> response) {
        List<String> waiting = new ArrayList<>();
        for (Map.Entry<String, String> entry : RESULT_KEYS.entrySet()) {
            Object result = response.get(entry.getValue());
            if (result instanceof Map && Boolean.FALSE.equals(((Map<?, ?>) result).get("completed"))) {
                waiting.add(entry.getKey());
            }
        }
        return waiting;
    }

    /** True when every result in a validation response is final. */
    public static boolean isComplete(Map<String, Object> response) {
        return pendingServices(response).isEmpty();
    }

    /**
     * Whether an IRS TIN match came back as a match: true for result codes 0, 6, 7 and 8,
     * false for any other code, and null when there is no final IRS result yet.
     */
    public static Boolean irsMatch(Map<String, Object> response) {
        Object result = response.get("irsTinNameMatchingResult");
        if (!(result instanceof Map)) {
            return null;
        }
        Map<?, ?> irs = (Map<?, ?>) result;
        if (Boolean.FALSE.equals(irs.get("completed")) || !(irs.get("result") instanceof Number)) {
            return null;
        }
        int code = ((Number) irs.get("result")).intValue();
        return code == 0 || code == 6 || code == 7 || code == 8;
    }

    // ---------------------------------------------------------------- plumbing

    private static Map<String, Object> fields(Object... pairs) {
        Map<String, Object> body = new LinkedHashMap<>();
        for (int i = 0; i < pairs.length; i += 2) {
            if (pairs[i + 1] != null) {
                body.put((String) pairs[i], pairs[i + 1]);
            }
        }
        return body;
    }

    private Map<String, Object> validateOne(String service, Map<String, Object> body) {
        return send("POST", "/validate/" + service, body, true);
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> send(String method, String path, Map<String, Object> body, boolean auth) {
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create(baseUrl + path))
                .timeout(timeout)
                .header("Accept", "application/json")
                .header("User-Agent", "tincomply-java/" + VERSION);
        if (auth) {
            if (apiKey == null || apiKey.isEmpty()) {
                throw new ApiException("No API key. Pass one to the constructor or set the TINCOMPLY_API_KEY environment variable.", 401, null, null);
            }
            request.header("X-API-Key", apiKey);
        }
        if (body != null) {
            request.header("Content-Type", "application/json")
                    .method(method, HttpRequest.BodyPublishers.ofString(Json.write(body), StandardCharsets.UTF_8));
        } else {
            request.method(method, HttpRequest.BodyPublishers.noBody());
        }

        HttpResponse<String> response;
        try {
            response = http.send(request.build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        } catch (IOException e) {
            throw new ConnectionException("Could not reach " + baseUrl + ": " + e, e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new ConnectionException("Interrupted while calling " + baseUrl, e);
        }

        int status = response.statusCode();
        String text = response.body();
        Object parsed = null;
        try {
            parsed = Json.parse(text);
        } catch (RuntimeException notJson) {
            // Left as null: handled below.
        }
        if (status >= 200 && status < 300) {
            if (!(parsed instanceof Map)) {
                throw new ApiException("The API answered " + status + " without a JSON object.", status, text, null);
            }
            return (Map<String, Object>) parsed;
        }
        throw errorFor(status, text, parsed);
    }

    private static ApiException errorFor(int status, String text, Object parsed) {
        String message = "The API answered HTTP " + status + ".";
        Map<String, List<String>> errors = new LinkedHashMap<>();
        if (parsed instanceof Map) {
            Map<?, ?> body = (Map<?, ?>) parsed;
            if (body.get("message") instanceof String) {
                message = (String) body.get("message");
            } else if (body.get("errors") instanceof List && !((List<?>) body.get("errors")).isEmpty()) {
                List<String> parts = new ArrayList<>();
                for (Object item : (List<?>) body.get("errors")) {
                    parts.add(String.valueOf(item));
                }
                message = String.join("; ", parts);
            } else {
                List<String> problems = new ArrayList<>();
                for (Map.Entry<?, ?> entry : body.entrySet()) {
                    String field = String.valueOf(entry.getKey());
                    List<?> items = entry.getValue() instanceof List ? (List<?>) entry.getValue() : Collections.singletonList(entry.getValue());
                    for (Object item : items) {
                        String problem = String.valueOf(item);
                        errors.computeIfAbsent(field, k -> new ArrayList<>()).add(problem);
                        problems.add(field.equals("*") || field.equals("Request") ? problem : field + ": " + problem);
                    }
                }
                if (!problems.isEmpty()) {
                    message = String.join("; ", problems);
                }
            }
        }
        return new ApiException(message, status, text, errors);
    }
}
