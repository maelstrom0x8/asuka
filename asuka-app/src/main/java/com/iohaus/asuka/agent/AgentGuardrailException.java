package com.iohaus.asuka.agent;

public final class AgentGuardrailException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public AgentGuardrailException(String message) {
        super(message);
    }

    public AgentGuardrailException(String message, Throwable cause) {
        super(message, cause);
    }
}
