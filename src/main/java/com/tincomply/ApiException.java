package com.tincomply;

import java.util.Collections;
import java.util.List;
import java.util.Map;

/**
 * The API answered with an error status: 400 the request could not be
 * processed, 401 the key is missing, not recognized or lacks permission,
 * 404 the request id was not found on your account.
 */
public class ApiException extends TinComplyException {
    private static final long serialVersionUID = 1L;

    private final int status;
    private final String body;
    private final transient Map<String, List<String>> errors;

    public ApiException(String message, int status, String body, Map<String, List<String>> errors) {
        super(message);
        this.status = status;
        this.body = body;
        this.errors = errors == null ? Collections.emptyMap() : errors;
    }

    /** The HTTP status code. */
    public int getStatus() {
        return status;
    }

    /** The raw response body. */
    public String getBody() {
        return body;
    }

    /** For a 400: each field at fault, with the problems found. Empty otherwise. */
    public Map<String, List<String>> getErrors() {
        return errors;
    }
}
