package com.iohaus.asuka.engine;

import com.iohaus.asuka.excavation.SourceKind;
import java.util.List;
import java.util.Objects;

public record ConstraintBundle(String bundleId, SourceKind sourceKind, List<StnEdge> edges) {

    public ConstraintBundle {
        if (bundleId == null || bundleId.isBlank()) {
            throw new IllegalArgumentException("bundleId must not be blank");
        }
        Objects.requireNonNull(sourceKind, "sourceKind must not be null");
        Objects.requireNonNull(edges, "edges must not be null");
        edges = List.copyOf(edges);
        if (edges.isEmpty()) {
            throw new IllegalArgumentException("ConstraintBundle must contain at least one edge");
        }
    }
}
