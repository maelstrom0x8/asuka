package com.iohaus.asuka.engine;

import com.iohaus.asuka.excavation.ImpliedBound;
import com.iohaus.asuka.excavation.LifecycleStage;
import com.iohaus.asuka.excavation.ProvenanceRef;
import com.iohaus.asuka.excavation.SourceKind;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.TreeSet;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class BellmanFordAndBoundsTest {

    private final BellmanFordSolver solver = new BellmanFordSolver();
    private final BoundsComputer boundsComputer = new BoundsComputer();
    private final TransitiveReducer reducer = new TransitiveReducer();

    @Test
    void randomStnsSatisfyBellmanFordSoundnessAndValidNegativeCycleWitnesses() {
        Random rng = new Random(1337L);
        ProvenanceRef prov = new ProvenanceRef("gen", SourceKind.RELATION_CLAIM, "GEN");

        for (int trial = 0; trial < 100; trial++) {
            int n = 4 + rng.nextInt(8);
            int edgeCount = n + rng.nextInt(n * 2);
            List<StnEdge> edges = new ArrayList<>(edgeCount);
            for (int e = 0; e < edgeCount; e++) {
                int u = rng.nextInt(n);
                int v = rng.nextInt(n);
                if (u == v) {
                    v = (v + 1) % n;
                }
                long w = rng.nextInt(41) - 15;
                edges.add(new StnEdge(u, v, w, prov));
            }

            FeasibilityResult result = solver.solve(n, edges);
            if (result instanceof FeasibilityResult.Consistent consistent) {
                long[] d = consistent.potentials();
                for (StnEdge edge : edges) {
                    assertThat(d[edge.to()] - d[edge.from()]).isLessThanOrEqualTo(edge.weight());
                }
            } else if (result instanceof FeasibilityResult.Inconsistent inconsistent) {
                List<StnEdge> cycle = inconsistent.negativeCycleWitness();
                assertThat(cycle).isNotEmpty();
                long totalWeight = 0L;
                for (int i = 0; i < cycle.size(); i++) {
                    StnEdge curr = cycle.get(i);
                    StnEdge next = cycle.get((i + 1) % cycle.size());
                    assertThat(curr.to()).isEqualTo(next.from());
                    totalWeight += curr.weight();
                }
                assertThat(totalWeight).isLessThan(0L);
            }
        }
    }

    @Test
    void computesTightestImpliedBoundsAndEntailedOrdering() {
        StnGraphBuilder builder = new StnGraphBuilder();
        var ctxA = new com.iohaus.asuka.excavation.Context("ctx-a", "A", "T1", "DEPOSIT", "");
        var ctxB = new com.iohaus.asuka.excavation.Context("ctx-b", "B", "T1", "DEPOSIT", "");
        var rel = new com.iohaus.asuka.excavation.RelationClaim(
                "rel-1",
                "ctx-a",
                "ctx-b",
                com.iohaus.asuka.excavation.RelationType.ABOVE,
                com.iohaus.asuka.excavation.ClaimStatus.ACCEPTED,
                com.iohaus.asuka.excavation.ConfidenceLevel.HIGH,
                java.util.Optional.empty(),
                "",
                "test");
        var sampleB = new com.iohaus.asuka.excavation.DatedSample(
                "smp-b",
                "find-b",
                java.util.Optional.empty(),
                java.util.Optional.empty(),
                java.util.Optional.empty(),
                "OxCal",
                0.954,
                List.of(new com.iohaus.asuka.excavation.CalibratedInterval(1000, 1100, 0.954)),
                1000,
                1100,
                true);
        var sampleA = new com.iohaus.asuka.excavation.DatedSample(
                "smp-a",
                "find-a",
                java.util.Optional.empty(),
                java.util.Optional.empty(),
                java.util.Optional.empty(),
                "OxCal",
                0.954,
                List.of(new com.iohaus.asuka.excavation.CalibratedInterval(1050, 1200, 0.954)),
                1050,
                1200,
                true);
        var assocB = new com.iohaus.asuka.excavation.AssociationClaim(
                "assoc-b",
                "smp-b",
                "ctx-b",
                LifecycleStage.FORMATION,
                com.iohaus.asuka.excavation.AssociationRole.PRIMARY_DEPOSITION,
                com.iohaus.asuka.excavation.ConstraintType.CONTAINED_WITHIN,
                com.iohaus.asuka.excavation.ClaimStatus.ACCEPTED,
                com.iohaus.asuka.excavation.ConfidenceLevel.HIGH,
                java.util.Optional.empty(),
                "",
                "test");
        var assocA = new com.iohaus.asuka.excavation.AssociationClaim(
                "assoc-a",
                "smp-a",
                "ctx-a",
                LifecycleStage.FORMATION,
                com.iohaus.asuka.excavation.AssociationRole.PRIMARY_DEPOSITION,
                com.iohaus.asuka.excavation.ConstraintType.CONTAINED_WITHIN,
                com.iohaus.asuka.excavation.ClaimStatus.ACCEPTED,
                com.iohaus.asuka.excavation.ConfidenceLevel.HIGH,
                java.util.Optional.empty(),
                "",
                "test");

        StnGraph graph = builder.build(
                List.of(ctxA, ctxB),
                List.of(rel),
                List.of(assocA, assocB),
                List.of(sampleA, sampleB),
                new StnProtocol(1L, false));

        FeasibilityResult result = solver.solve(graph);
        assertThat(result).isInstanceOf(FeasibilityResult.Consistent.class);

        ImpliedBoundsResult bounds = boundsComputer.compute(graph, ((FeasibilityResult.Consistent) result).potentials());
        ImpliedBound boundA = bounds.boundFor("ctx-a", LifecycleStage.FORMATION).orElseThrow();
        ImpliedBound boundB = bounds.boundFor("ctx-b", LifecycleStage.FORMATION).orElseThrow();

        assertThat(boundA.earliestStart()).isEqualTo(1050L);
        assertThat(boundA.latestEnd()).isEqualTo(1200L);
        assertThat(boundB.earliestStart()).isEqualTo(1000L);
        assertThat(boundB.latestEnd()).isEqualTo(1100L);
        assertThat(bounds.isEntailedBefore(
                new TimePoint.EventEndpoint("ctx-b", LifecycleStage.FORMATION, EndpointKind.END),
                new TimePoint.EventEndpoint("ctx-a", LifecycleStage.FORMATION, EndpointKind.START))).isTrue();

        StnGraph transitiveGraph = builder.build(
                List.of(ctxA, ctxB),
                List.of(rel),
                List.of(assocB),
                List.of(sampleB),
                new StnProtocol(1L, false));
        FeasibilityResult transitiveResult = solver.solve(transitiveGraph);
        assertThat(transitiveResult).isInstanceOf(FeasibilityResult.Consistent.class);
        List<StnEdge> earliestStartPath = boundsComputer.shortestPath(
                transitiveGraph,
                ((FeasibilityResult.Consistent) transitiveResult).potentials(),
                new TimePoint.EventEndpoint("ctx-a", LifecycleStage.FORMATION, EndpointKind.START),
                new TimePoint.Origin());
        assertThat(earliestStartPath)
                .extracting(edge -> edge.provenance().sourceNodeId())
                .contains("rel-1", "assoc-b");
        assertThat(earliestStartPath.getFirst().from())
                .isEqualTo(transitiveGraph.indexOf("ctx-a", LifecycleStage.FORMATION, EndpointKind.START));
        assertThat(earliestStartPath.getLast().to()).isEqualTo(StnGraph.ORIGIN_INDEX);
    }

    @Test
    void transitiveReductionPreservesReachabilityAndRejectsCycles() {
        Random rng = new Random(99L);
        for (int trial = 0; trial < 30; trial++) {
            int n = 5 + rng.nextInt(8);
            List<PrecedenceEdge> dag = new ArrayList<>();
            for (int i = 0; i < n; i++) {
                for (int j = i + 1; j < n; j++) {
                    if (rng.nextDouble() < 0.45) {
                        dag.add(new PrecedenceEdge("c-" + i, "c-" + j));
                    }
                }
            }

            List<PrecedenceEdge> reduced = reducer.reduce(dag);
            assertThat(reachabilityPairs(reduced)).isEqualTo(reachabilityPairs(dag));
            assertThat(reduced.size()).isLessThanOrEqualTo(dag.size());
        }

        List<PrecedenceEdge> cyclic = List.of(
                new PrecedenceEdge("c-1", "c-2"),
                new PrecedenceEdge("c-2", "c-1"));
        assertThatThrownBy(() -> reducer.reduce(cyclic)).isInstanceOf(IllegalArgumentException.class);
    }

    private static Set<String> reachabilityPairs(List<PrecedenceEdge> edges) {
        Map<String, List<String>> adj = new LinkedHashMap<>();
        for (PrecedenceEdge edge : edges) {
            adj.computeIfAbsent(edge.fromContextId(), k -> new ArrayList<>()).add(edge.toContextId());
            adj.computeIfAbsent(edge.toContextId(), k -> new ArrayList<>());
        }
        Set<String> pairs = new TreeSet<>();
        for (String start : adj.keySet()) {
            Set<String> visited = new TreeSet<>();
            dfs(adj, start, visited);
            for (String target : visited) {
                pairs.add(start + "->" + target);
            }
        }
        return pairs;
    }

    private static void dfs(Map<String, List<String>> adj, String current, Set<String> visited) {
        for (String next : adj.getOrDefault(current, List.of())) {
            if (visited.add(next)) {
                dfs(adj, next, visited);
            }
        }
    }
}
