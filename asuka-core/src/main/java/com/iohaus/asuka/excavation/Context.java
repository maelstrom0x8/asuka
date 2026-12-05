package com.iohaus.asuka.excavation;

import java.util.Objects;

public record Context(
        String id,
        String code,
        String trench,
        String contextType,
        String description) {

    public Context {
        requireNonBlank(id, "id");
        requireNonBlank(code, "code");
        requireNonBlank(trench, "trench");
        requireNonBlank(contextType, "contextType");
        Objects.requireNonNull(description, "description must not be null");
    }

    private static void requireNonBlank(String value, String field) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(field + " must not be blank");
        }
    }
}
