package com.iohaus.asuka.excavation;

import java.util.Objects;

public record FieldNote(
        String id,
        String contextId,
        String author,
        String recordedAt,
        String text) {

    public FieldNote {
        if (id == null || id.isBlank()) {
            throw new IllegalArgumentException("id must not be blank");
        }
        if (contextId == null || contextId.isBlank()) {
            throw new IllegalArgumentException("contextId must not be blank");
        }
        Objects.requireNonNull(author, "author must not be null");
        Objects.requireNonNull(recordedAt, "recordedAt must not be null");
        if (text == null || text.isBlank()) {
            throw new IllegalArgumentException("text must not be blank");
        }
    }
}
