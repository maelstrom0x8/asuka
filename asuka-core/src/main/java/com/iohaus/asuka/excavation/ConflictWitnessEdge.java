package com.iohaus.asuka.excavation;

import java.util.Objects;

public record ConflictWitnessEdge(
        String fromVertex,
        String toVertex,
        long weight,
        ProvenanceRef provenance) {

    public ConflictWitnessEdge {
        if (fromVertex == null || fromVertex.isBlank()) {
            throw new IllegalArgumentException("fromVertex must not be blank");
        }
        if (toVertex == null || toVertex.isBlank()) {
            throw new IllegalArgumentException("toVertex must not be blank");
        }
        Objects.requireNonNull(provenance, "provenance must not be null");
    }
}
