package com.iohaus.asuka.engine;

public record StnProtocol(long precedenceEpsilon, boolean abutsConstrains) {

    public static final StnProtocol DEFAULT = new StnProtocol(0L, false);

    public StnProtocol {
        if (precedenceEpsilon < 0L) {
            throw new IllegalArgumentException("precedenceEpsilon must be non-negative");
        }
    }
}
