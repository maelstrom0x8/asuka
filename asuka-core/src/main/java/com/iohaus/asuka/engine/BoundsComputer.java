package com.iohaus.asuka.engine;

import com.iohaus.asuka.excavation.ImpliedBound;
import com.iohaus.asuka.excavation.LifecycleStage;
import com.iohaus.asuka.excavation.TemporalArithmetic;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.PriorityQueue;

public final class BoundsComputer {

    public static final int MAX_VERTEX_COUNT = 6_001;
    public static final int MAX_CONTEXT_COUNT = (MAX_VERTEX_COUNT - 1) / (LifecycleStage.values().length * 2);

    private record ReweightedEdge(int to, long weight, StnEdge source) {
    }

    private record QueueEntry(int vertex, long distance) {
    }

    public ImpliedBoundsResult compute(StnGraph graph, long[] potentials) {
        Objects.requireNonNull(graph, "graph must not be null");
        Objects.requireNonNull(potentials, "potentials must not be null");
        int n = graph.vertexCount();
        if (n > MAX_VERTEX_COUNT) {
            throw new IllegalArgumentException(
                    "STN vertex count " + n + " exceeds maximum supported limit of " + MAX_VERTEX_COUNT);
        }
        if (potentials.length != n) {
            throw new IllegalArgumentException("potentials length must equal vertex count");
        }

        List<List<ReweightedEdge>> adjacency = buildReweightedAdjacency(graph, potentials);
        long[][] distances = new long[n][n];
        for (int s = 0; s < n; s++) {
            long[] shiftedDist = runDijkstra(n, adjacency, s);
            for (int v = 0; v < n; v++) {
                if (shiftedDist[v] == ImpliedBoundsResult.UNREACHABLE) {
                    distances[s][v] = ImpliedBoundsResult.UNREACHABLE;
                } else {
                    distances[s][v] = TemporalArithmetic.add(
                            TemporalArithmetic.subtract(shiftedDist[v], potentials[s]),
                            potentials[v]);
                }
            }
        }

        List<ImpliedBound> bounds = new ArrayList<>(graph.contextIds().size() * LifecycleStage.values().length);
        for (String ctxId : graph.contextIds()) {
            for (LifecycleStage stage : LifecycleStage.values()) {
                TimePoint startPoint = new TimePoint.EventEndpoint(ctxId, stage, EndpointKind.START);
                if (!graph.indexByPoint().containsKey(startPoint)) {
                    continue;
                }
                int sIdx = graph.indexOf(ctxId, stage, EndpointKind.START);
                int eIdx = graph.indexOf(ctxId, stage, EndpointKind.END);

                long earliestStart = distances[sIdx][StnGraph.ORIGIN_INDEX] == ImpliedBoundsResult.UNREACHABLE
                        ? Long.MIN_VALUE
                        : TemporalArithmetic.negate(distances[sIdx][StnGraph.ORIGIN_INDEX]);
                long latestStart = distances[StnGraph.ORIGIN_INDEX][sIdx];
                long earliestEnd = distances[eIdx][StnGraph.ORIGIN_INDEX] == ImpliedBoundsResult.UNREACHABLE
                        ? Long.MIN_VALUE
                        : TemporalArithmetic.negate(distances[eIdx][StnGraph.ORIGIN_INDEX]);
                long latestEnd = distances[StnGraph.ORIGIN_INDEX][eIdx];

                long widthYears = (earliestStart != Long.MIN_VALUE && latestEnd != ImpliedBoundsResult.UNREACHABLE)
                        ? TemporalArithmetic.subtract(latestEnd, earliestStart)
                        : Long.MAX_VALUE;

                bounds.add(new ImpliedBound(
                        ctxId, stage, earliestStart, latestStart, earliestEnd, latestEnd, widthYears));
            }
        }

        return new ImpliedBoundsResult(graph.indexByPoint(), distances, bounds);
    }

    public List<StnEdge> shortestPath(
            StnGraph graph,
            long[] potentials,
            TimePoint from,
            TimePoint to) {
        Objects.requireNonNull(graph, "graph must not be null");
        Objects.requireNonNull(potentials, "potentials must not be null");
        Objects.requireNonNull(from, "from must not be null");
        Objects.requireNonNull(to, "to must not be null");

        int n = graph.vertexCount();
        if (n > MAX_VERTEX_COUNT) {
            throw new IllegalArgumentException(
                    "STN vertex count " + n + " exceeds maximum supported limit of " + MAX_VERTEX_COUNT);
        }
        if (potentials.length != n) {
            throw new IllegalArgumentException("potentials length must equal vertex count");
        }
        Integer source = graph.indexByPoint().get(from);
        Integer target = graph.indexByPoint().get(to);
        if (source == null || target == null) {
            throw new IllegalArgumentException("Unknown time point in shortest-path query");
        }
        if (source.equals(target)) {
            return List.of();
        }

        List<List<ReweightedEdge>> adjacency = buildReweightedAdjacency(graph, potentials);
        long[] distance = new long[n];
        Arrays.fill(distance, ImpliedBoundsResult.UNREACHABLE);
        StnEdge[] previous = new StnEdge[n];
        distance[source] = 0L;

        PriorityQueue<QueueEntry> queue = new PriorityQueue<>(
                Comparator.comparingLong(QueueEntry::distance).thenComparingInt(QueueEntry::vertex));
        queue.add(new QueueEntry(source, 0L));

        while (!queue.isEmpty()) {
            QueueEntry current = queue.poll();
            if (current.distance() > distance[current.vertex()]) {
                continue;
            }
            if (current.vertex() == target) {
                break;
            }
            for (ReweightedEdge edge : adjacency.get(current.vertex())) {
                long next = TemporalArithmetic.add(current.distance(), edge.weight());
                if (next < distance[edge.to()]) {
                    distance[edge.to()] = next;
                    previous[edge.to()] = edge.source();
                    queue.add(new QueueEntry(edge.to(), next));
                }
            }
        }

        if (distance[target] == ImpliedBoundsResult.UNREACHABLE) {
            return List.of();
        }

        List<StnEdge> reversed = new ArrayList<>();
        int cursor = target;
        while (cursor != source) {
            StnEdge edge = previous[cursor];
            if (edge == null || reversed.size() >= n) {
                throw new IllegalStateException("Could not reconstruct shortest STN path");
            }
            reversed.add(edge);
            cursor = edge.from();
        }
        Collections.reverse(reversed);
        return List.copyOf(reversed);
    }

    private static List<List<ReweightedEdge>> buildReweightedAdjacency(StnGraph graph, long[] potentials) {
        int n = graph.vertexCount();
        if (potentials.length != n) {
            throw new IllegalArgumentException("potentials length must equal vertex count");
        }
        List<List<ReweightedEdge>> adjacency = new ArrayList<>(n);
        for (int i = 0; i < n; i++) {
            adjacency.add(new ArrayList<>());
        }
        for (StnEdge edge : graph.allEdges()) {
            long shifted = TemporalArithmetic.subtract(
                    TemporalArithmetic.add(edge.weight(), potentials[edge.from()]),
                    potentials[edge.to()]);
            if (shifted < 0L) {
                throw new IllegalArgumentException("Invalid potentials: negative reweighted edge");
            }
            adjacency.get(edge.from()).add(new ReweightedEdge(edge.to(), shifted, edge));
        }
        return adjacency;
    }

    private static long[] runDijkstra(int n, List<List<ReweightedEdge>> adjacency, int source) {
        long[] dist = new long[n];
        Arrays.fill(dist, ImpliedBoundsResult.UNREACHABLE);
        dist[source] = 0L;

        PriorityQueue<QueueEntry> queue = new PriorityQueue<>(
                Comparator.comparingLong(QueueEntry::distance).thenComparingInt(QueueEntry::vertex));
        queue.add(new QueueEntry(source, 0L));

        while (!queue.isEmpty()) {
            QueueEntry current = queue.poll();
            if (current.distance() > dist[current.vertex()]) {
                continue;
            }
            for (ReweightedEdge edge : adjacency.get(current.vertex())) {
                long next = TemporalArithmetic.add(current.distance(), edge.weight());
                if (next < dist[edge.to()]) {
                    dist[edge.to()] = next;
                    queue.add(new QueueEntry(edge.to(), next));
                }
            }
        }
        return dist;
    }
}
