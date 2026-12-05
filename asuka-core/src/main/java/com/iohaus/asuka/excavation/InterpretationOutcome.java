package com.iohaus.asuka.excavation;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

public record InterpretationOutcome(
        String interpretationId,
        InterpretationStatus status,
        Optional<ConflictSet> conflictSet,
        List<ImpliedBound> impliedBounds) {

    public InterpretationOutcome {
        if (interpretationId == null || interpretationId.isBlank()) {
            throw new IllegalArgumentException("interpretationId must not be blank");
        }
        Objects.requireNonNull(status, "status must not be null");
        Objects.requireNonNull(conflictSet, "conflictSet must not be null");
        Objects.requireNonNull(impliedBounds, "impliedBounds must not be null");
        impliedBounds = List.copyOf(impliedBounds);
    }
}
