package com.iohaus.asuka.excavation;

import java.util.List;
import java.util.Objects;

public record Interpretation(
        String id,
        String name,
        String summary,
        String hypothesisGroup,
        List<String> assumedRelationIds,
        List<String> assumedAssociationIds) {

    public Interpretation {
        if (id == null || id.isBlank()) {
            throw new IllegalArgumentException("id must not be blank");
        }
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("name must not be blank");
        }
        Objects.requireNonNull(summary, "summary must not be null");
        Objects.requireNonNull(hypothesisGroup, "hypothesisGroup must not be null");
        Objects.requireNonNull(assumedRelationIds, "assumedRelationIds must not be null");
        Objects.requireNonNull(assumedAssociationIds, "assumedAssociationIds must not be null");
        assumedRelationIds = List.copyOf(assumedRelationIds);
        assumedAssociationIds = List.copyOf(assumedAssociationIds);
    }
}
