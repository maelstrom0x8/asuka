package com.iohaus.asuka.store;

public final class ReadOnlyViolationException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public ReadOnlyViolationException(String message) {
        super(message);
    }
}
