package com.tincomply;

/** The API could not be reached (DNS, TLS, timeout, connection refused). */
public class ConnectionException extends TinComplyException {
    private static final long serialVersionUID = 1L;

    public ConnectionException(String message, Throwable cause) {
        super(message, cause);
    }
}
