package com.iohaus.asuka.engine;

import com.iohaus.asuka.excavation.TemporalArithmetic;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

public final class BellmanFordSolver {

    public FeasibilityResult solve(StnGraph graph) {
        Objects.requireNonNull(graph, "graph must not be null");
        return solve(graph.vertexCount(), graph.allEdges());
    }

    public FeasibilityResult solve(int vertexCount, List<StnEdge> edges) {
        if (vertexCount <= 0) {
            throw new IllegalArgumentException("vertexCount must be positive");
        }
        Objects.requireNonNull(edges, "edges must not be null");

        long[] dist = new long[vertexCount];
        StnEdge[] predEdge = new StnEdge[vertexCount];

        int lastRelaxed = -1;
        for (int iter = 0; iter < vertexCount; iter++) {
            lastRelaxed = -1;
            for (StnEdge edge : edges) {
                long candidate = TemporalArithmetic.add(dist[edge.from()], edge.weight());
                if (candidate < dist[edge.to()]) {
                    dist[edge.to()] = candidate;
                    predEdge[edge.to()] = edge;
                    lastRelaxed = edge.to();
                }
            }
            if (lastRelaxed == -1) {
                return new FeasibilityResult.Consistent(dist);
            }
        }

        int cycleVertex = lastRelaxed;
        for (int i = 0; i < vertexCount; i++) {
            cycleVertex = predEdge[cycleVertex].from();
        }

        List<StnEdge> witnessReversed = new ArrayList<>();
        int curr = cycleVertex;
        do {
            StnEdge incoming = predEdge[curr];
            witnessReversed.add(incoming);
            curr = incoming.from();
        } while (curr != cycleVertex);

        Collections.reverse(witnessReversed);
        return new FeasibilityResult.Inconsistent(witnessReversed);
    }
}
