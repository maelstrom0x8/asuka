package com.iohaus.asuka.store;

import java.util.Objects;
import java.util.Optional;

public record AnalysisRunSummary(
        String id,
        String excavationId,
        String createdAt,
        String triggerDescription,
        boolean isFeasible,
        String algorithmVersion,
        Optional<String> supersedesRunId,
        String inputFingerprint) {

    public AnalysisRunSummary {
        if (id == null || id.isBlank()) {
            throw new IllegalArgumentException("id must not be blank");
        }
        if (excavationId == null || excavationId.isBlank()) {
            throw new IllegalArgumentException("excavationId must not be blank");
        }
        if (createdAt == null || createdAt.isBlank()) {
            throw new IllegalArgumentException("createdAt must not be blank");
        }
        Objects.requireNonNull(triggerDescription, "triggerDescription must not be null");
        if (algorithmVersion == null || algorithmVersion.isBlank()) {
            throw new IllegalArgumentException("algorithmVersion must not be blank");
        }
        Objects.requireNonNull(supersedesRunId, "supersedesRunId must not be null");
        Objects.requireNonNull(inputFingerprint, "inputFingerprint must not be null");
    }
}
