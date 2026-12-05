package com.iohaus.asuka.engine;

import com.iohaus.asuka.excavation.ImpliedBound;
import com.iohaus.asuka.excavation.LifecycleStage;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

public final class ImpliedBoundsResult {

    public static final long UNREACHABLE = Long.MAX_VALUE;

    private final Map<TimePoint, Integer> indexByPoint;
    private final long[][] distances;
    private final List<ImpliedBound> bounds;

    public ImpliedBoundsResult(
            Map<TimePoint, Integer> indexByPoint,
            long[][] distances,
            List<ImpliedBound> bounds) {
        this.indexByPoint = Map.copyOf(Objects.requireNonNull(indexByPoint, "indexByPoint must not be null"));
        Objects.requireNonNull(distances, "distances must not be null");
        this.distances = new long[distances.length][];
        for (int i = 0; i < distances.length; i++) {
            this.distances[i] = distances[i].clone();
        }
        this.bounds = List.copyOf(Objects.requireNonNull(bounds, "bounds must not be null"));
    }

    public List<ImpliedBound> bounds() {
        return bounds;
    }

    public Optional<ImpliedBound> boundFor(String contextId, LifecycleStage stage) {
        return bounds.stream()
                .filter(b -> b.contextId().equals(contextId) && b.stage() == stage)
                .findFirst();
    }

    public long distance(TimePoint from, TimePoint to) {
        Integer u = indexByPoint.get(from);
        Integer v = indexByPoint.get(to);
        if (u == null || v == null) {
            throw new IllegalArgumentException("Unknown time point in distance query");
        }
        return distances[u][v];
    }

    public boolean isEntailedBefore(TimePoint earlier, TimePoint later) {
        long d = distance(later, earlier);
        return d != UNREACHABLE && d < 0L;
    }
}
