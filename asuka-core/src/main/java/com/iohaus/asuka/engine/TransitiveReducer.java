package com.iohaus.asuka.engine;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Queue;
import java.util.Set;
import java.util.TreeSet;

public final class TransitiveReducer {

    public List<PrecedenceEdge> reduce(List<PrecedenceEdge> edges) {
        Objects.requireNonNull(edges, "edges must not be null");
        Set<PrecedenceEdge> uniqueEdges = new TreeSet<>(edges);
        Map<String, Set<String>> adjacency = new LinkedHashMap<>();

        for (PrecedenceEdge edge : uniqueEdges) {
            adjacency.computeIfAbsent(edge.fromContextId(), k -> new TreeSet<>()).add(edge.toContextId());
            adjacency.computeIfAbsent(edge.toContextId(), k -> new TreeSet<>());
        }

        verifyAcyclic(adjacency);

        List<PrecedenceEdge> reduced = new ArrayList<>();
        for (PrecedenceEdge edge : uniqueEdges) {
            if (!isReachableWithoutDirectEdge(adjacency, edge.fromContextId(), edge.toContextId())) {
                reduced.add(edge);
            }
        }
        return List.copyOf(reduced);
    }

    private static void verifyAcyclic(Map<String, Set<String>> adjacency) {
        Map<String, Integer> inDegree = new LinkedHashMap<>();
        for (String node : adjacency.keySet()) {
            inDegree.put(node, 0);
        }
        for (Set<String> neighbors : adjacency.values()) {
            for (String target : neighbors) {
                inDegree.put(target, inDegree.get(target) + 1);
            }
        }

        Queue<String> queue = new ArrayDeque<>();
        for (Map.Entry<String, Integer> entry : inDegree.entrySet()) {
            if (entry.getValue() == 0) {
                queue.add(entry.getKey());
            }
        }

        int visited = 0;
        while (!queue.isEmpty()) {
            String node = queue.poll();
            visited++;
            for (String neighbor : adjacency.get(node)) {
                int remaining = inDegree.get(neighbor) - 1;
                inDegree.put(neighbor, remaining);
                if (remaining == 0) {
                    queue.add(neighbor);
                }
            }
        }

        if (visited != adjacency.size()) {
            throw new IllegalArgumentException("TransitiveReducer requires an acyclic precedence graph");
        }
    }

    private static boolean isReachableWithoutDirectEdge(
            Map<String, Set<String>> adjacency,
            String source,
            String target) {
        Set<String> visited = new LinkedHashSet<>();
        Queue<String> queue = new ArrayDeque<>();

        for (String neighbor : adjacency.get(source)) {
            if (!neighbor.equals(target)) {
                visited.add(neighbor);
                queue.add(neighbor);
            }
        }

        while (!queue.isEmpty()) {
            String current = queue.poll();
            if (current.equals(target)) {
                return true;
            }
            for (String next : adjacency.get(current)) {
                if (visited.add(next)) {
                    queue.add(next);
                }
            }
        }
        return false;
    }
}
