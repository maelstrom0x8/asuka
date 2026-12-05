package com.iohaus.asuka.excavation;

import java.util.Objects;
import java.util.Optional;

public record RelationClaim(
        String id,
        String fromContextId,
        String toContextId,
        RelationType relationType,
        ClaimStatus status,
        ConfidenceLevel confidence,
        Optional<String> noteId,
        String sourceQuote,
        String recordedBy) {

    public RelationClaim {
        if (id == null || id.isBlank()) {
            throw new IllegalArgumentException("id must not be blank");
        }
        if (fromContextId == null || fromContextId.isBlank()) {
            throw new IllegalArgumentException("fromContextId must not be blank");
        }
        if (toContextId == null || toContextId.isBlank()) {
            throw new IllegalArgumentException("toContextId must not be blank");
        }
        if (fromContextId.equals(toContextId)) {
            throw new IllegalArgumentException("RelationClaim cannot reference the same context on both sides: " + fromContextId);
        }
        Objects.requireNonNull(relationType, "relationType must not be null");
        Objects.requireNonNull(status, "status must not be null");
        Objects.requireNonNull(confidence, "confidence must not be null");
        Objects.requireNonNull(noteId, "noteId must not be null");
        Objects.requireNonNull(sourceQuote, "sourceQuote must not be null");
        Objects.requireNonNull(recordedBy, "recordedBy must not be null");
    }

    public RelationClaim withStatus(ClaimStatus newStatus) {
        return new RelationClaim(
                id, fromContextId, toContextId, relationType, newStatus, confidence, noteId, sourceQuote, recordedBy);
    }
}
