package com.tincomply;

/** Base class for every error this library throws. */
public class TinComplyException extends RuntimeException {
    private static final long serialVersionUID = 1L;

    public TinComplyException(String message) {
        super(message);
    }

    public TinComplyException(String message, Throwable cause) {
        super(message, cause);
    }
}
