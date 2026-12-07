package com.iohaus.asuka.excavation;

import java.util.Objects;

public record Context(
        String id,
        String code,
        String trench,
        String contextType,
        String description,
        UseLifecycleMode useLifecycleMode) {

    public Context {
        requireNonBlank(id, "id");
        requireNonBlank(code, "code");
        requireNonBlank(trench, "trench");
        requireNonBlank(contextType, "contextType");
        Objects.requireNonNull(description, "description must not be null");
        useLifecycleMode = useLifecycleMode == null ? UseLifecycleMode.INTERVAL : useLifecycleMode;
    }

    public Context(String id, String code, String trench, String contextType, String description) {
        this(id, code, trench, contextType, description, UseLifecycleMode.INTERVAL);
    }

    public boolean hasUseStage() {
        return useLifecycleMode != UseLifecycleMode.ABSENT;
    }

    private static void requireNonBlank(String value, String field) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(field + " must not be blank");
        }
    }
}
