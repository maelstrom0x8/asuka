package com.iohaus.asuka.excavation;

import java.util.List;
import java.util.Objects;

public record ConflictSet(
        String id,
        ConflictMinimality minimality,
        ConflictKind kind,
        List<ProvenanceRef> involvedClaims,
        String summary) {

    public ConflictSet {
        if (id == null || id.isBlank()) {
            throw new IllegalArgumentException("id must not be blank");
        }
        Objects.requireNonNull(minimality, "minimality must not be null");
        Objects.requireNonNull(kind, "kind must not be null");
        Objects.requireNonNull(involvedClaims, "involvedClaims must not be null");
        involvedClaims = List.copyOf(involvedClaims);
        if (involvedClaims.isEmpty()) {
            throw new IllegalArgumentException("ConflictSet must involve at least one claim");
        }
        Objects.requireNonNull(summary, "summary must not be null");
    }
}
