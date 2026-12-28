package com.tincomply;

import java.util.List;
import java.util.Map;

/** {@code waitForResult} gave up before every service had a final answer. */
public class ResultPendingException extends TinComplyException {
    private static final long serialVersionUID = 1L;

    private final transient Map<String, Object> response;
    private final transient List<String> pending;

    public ResultPendingException(String message, Map<String, Object> response, List<String> pending) {
        super(message);
        this.response = response;
        this.pending = pending;
    }

    /** The last response seen. */
    public Map<String, Object> getResponse() {
        return response;
    }

    /** The services still working. */
    public List<String> getPending() {
        return pending;
    }
}
