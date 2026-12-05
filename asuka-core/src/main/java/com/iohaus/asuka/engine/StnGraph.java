package com.iohaus.asuka.engine;

import com.iohaus.asuka.excavation.LifecycleStage;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;

public record StnGraph(
        List<TimePoint> vertices,
        Map<TimePoint, Integer> indexByPoint,
        List<String> contextIds,
        List<StnEdge> backgroundEdges,
        List<ConstraintBundle> claimBundles) {

    public static final int ORIGIN_INDEX = 0;

    public StnGraph {
        Objects.requireNonNull(vertices, "vertices must not be null");
        Objects.requireNonNull(indexByPoint, "indexByPoint must not be null");
        Objects.requireNonNull(contextIds, "contextIds must not be null");
        Objects.requireNonNull(backgroundEdges, "backgroundEdges must not be null");
        Objects.requireNonNull(claimBundles, "claimBundles must not be null");
        vertices = List.copyOf(vertices);
        indexByPoint = Map.copyOf(indexByPoint);
        contextIds = List.copyOf(contextIds);
        backgroundEdges = List.copyOf(backgroundEdges);
        claimBundles = List.copyOf(claimBundles);
    }

    public int vertexCount() {
        return vertices.size();
    }

    public int indexOf(String contextId, LifecycleStage stage, EndpointKind kind) {
        Integer idx = indexByPoint.get(new TimePoint.EventEndpoint(contextId, stage, kind));
        if (idx == null) {
            throw new IllegalArgumentException("Unknown time point: " + contextId + ":" + stage + ":" + kind);
        }
        return idx;
    }

    public List<StnEdge> allEdges() {
        int total = backgroundEdges.size();
        for (ConstraintBundle bundle : claimBundles) {
            total += bundle.edges().size();
        }
        List<StnEdge> all = new ArrayList<>(total);
        all.addAll(backgroundEdges);
        for (ConstraintBundle bundle : claimBundles) {
            all.addAll(bundle.edges());
        }
        return List.copyOf(all);
    }

    public StnGraph withBundles(List<ConstraintBundle> selectedBundles) {
        return new StnGraph(vertices, indexByPoint, contextIds, backgroundEdges, selectedBundles);
    }
}
