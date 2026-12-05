package com.iohaus.asuka.excavation;

import java.util.Objects;

public record LifecycleEvent(String id, String contextId, LifecycleStage stage) {

    public LifecycleEvent {
        if (id == null || id.isBlank()) {
            throw new IllegalArgumentException("id must not be blank");
        }
        if (contextId == null || contextId.isBlank()) {
            throw new IllegalArgumentException("contextId must not be blank");
        }
        Objects.requireNonNull(stage, "stage must not be null");
    }
}
