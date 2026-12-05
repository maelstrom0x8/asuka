package com.iohaus.asuka.excavation;

import java.util.Objects;

public record Find(
        String id,
        String contextId,
        String code,
        String material,
        boolean isDatable,
        String notes) {

    public Find {
        if (id == null || id.isBlank()) {
            throw new IllegalArgumentException("id must not be blank");
        }
        if (contextId == null || contextId.isBlank()) {
            throw new IllegalArgumentException("contextId must not be blank");
        }
        if (code == null || code.isBlank()) {
            throw new IllegalArgumentException("code must not be blank");
        }
        if (material == null || material.isBlank()) {
            throw new IllegalArgumentException("material must not be blank");
        }
        Objects.requireNonNull(notes, "notes must not be null");
    }
}
