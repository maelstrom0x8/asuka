package com.iohaus.asuka.excavation;

import java.util.Objects;
import java.util.Optional;

public record AssociationClaim(
        String id,
        String sampleId,
        String contextId,
        LifecycleStage stage,
        AssociationRole associationRole,
        ConstraintType constraintType,
        ClaimStatus status,
        ConfidenceLevel confidence,
        Optional<String> noteId,
        String sourceQuote,
        String recordedBy,
        Optional<AssociationRole> previousActiveRole) {

    public AssociationClaim {
        if (id == null || id.isBlank()) {
            throw new IllegalArgumentException("id must not be blank");
        }
        if (sampleId == null || sampleId.isBlank()) {
            throw new IllegalArgumentException("sampleId must not be blank");
        }
        if (contextId == null || contextId.isBlank()) {
            throw new IllegalArgumentException("contextId must not be blank");
        }
        Objects.requireNonNull(stage, "stage must not be null");
        Objects.requireNonNull(associationRole, "associationRole must not be null");
        Objects.requireNonNull(constraintType, "constraintType must not be null");
        Objects.requireNonNull(status, "status must not be null");
        Objects.requireNonNull(confidence, "confidence must not be null");
        Objects.requireNonNull(noteId, "noteId must not be null");
        Objects.requireNonNull(sourceQuote, "sourceQuote must not be null");
        Objects.requireNonNull(recordedBy, "recordedBy must not be null");
        previousActiveRole = previousActiveRole == null ? Optional.empty() : previousActiveRole;
    }

    public AssociationClaim(
            String id,
            String sampleId,
            String contextId,
            LifecycleStage stage,
            AssociationRole associationRole,
            ConstraintType constraintType,
            ClaimStatus status,
            ConfidenceLevel confidence,
            Optional<String> noteId,
            String sourceQuote,
            String recordedBy) {
        this(
                id,
                sampleId,
                contextId,
                stage,
                associationRole,
                constraintType,
                status,
                confidence,
                noteId,
                sourceQuote,
                recordedBy,
                Optional.empty());
    }

    public boolean isActiveConstraint() {
        return status == ClaimStatus.ACCEPTED
                && !associationRole.isDetached()
                && constraintType != ConstraintType.NONE;
    }

    public AssociationClaim withStatus(ClaimStatus newStatus) {
        return new AssociationClaim(
                id,
                sampleId,
                contextId,
                stage,
                associationRole,
                constraintType,
                newStatus,
                confidence,
                noteId,
                sourceQuote,
                recordedBy,
                previousActiveRole);
    }

    public AssociationClaim withRole(AssociationRole newRole) {
        Optional<AssociationRole> nextPrevious = newRole.isDetached()
                ? (!associationRole.isDetached() ? Optional.of(associationRole) : previousActiveRole)
                : Optional.empty();
        return new AssociationClaim(
                id,
                sampleId,
                contextId,
                stage,
                newRole,
                constraintType,
                status,
                confidence,
                noteId,
                sourceQuote,
                recordedBy,
                nextPrevious);
    }
}
