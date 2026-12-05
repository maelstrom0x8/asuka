package com.iohaus.asuka.engine;

import com.iohaus.asuka.excavation.ProvenanceRef;
import java.util.Objects;

public record StnEdge(int from, int to, long weight, ProvenanceRef provenance) {

    public StnEdge {
        if (from < 0) {
            throw new IllegalArgumentException("from vertex index must be non-negative");
        }
        if (to < 0) {
            throw new IllegalArgumentException("to vertex index must be non-negative");
        }
        Objects.requireNonNull(provenance, "provenance must not be null");
    }
}
