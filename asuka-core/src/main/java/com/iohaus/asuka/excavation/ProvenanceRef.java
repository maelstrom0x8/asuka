package com.iohaus.asuka.excavation;

import java.util.Objects;

public record ProvenanceRef(String sourceNodeId, SourceKind sourceKind, String ruleId) {

    public ProvenanceRef {
        if (sourceNodeId == null || sourceNodeId.isBlank()) {
            throw new IllegalArgumentException("sourceNodeId must not be blank");
        }
        Objects.requireNonNull(sourceKind, "sourceKind must not be null");
        if (ruleId == null || ruleId.isBlank()) {
            throw new IllegalArgumentException("ruleId must not be blank");
        }
    }
}
