package com.iohaus.asuka.engine;

import com.iohaus.asuka.excavation.ConflictKind;
import com.iohaus.asuka.excavation.ConflictMinimality;
import com.iohaus.asuka.excavation.ConflictSet;
import com.iohaus.asuka.excavation.ConflictWitnessEdge;
import com.iohaus.asuka.excavation.ProvenanceRef;
import com.iohaus.asuka.excavation.SourceKind;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Queue;
import java.util.Set;

public final class QuickXplainConflictFinder {

    public static final int MAX_EXHAUSTIVE_COMPONENT_BUNDLES = 20;
    public static final int MAX_EXHAUSTIVE_CONFLICT_SIZE = 4;

    private final BellmanFordSolver solver;

    public QuickXplainConflictFinder(BellmanFordSolver solver) {
        this.solver = Objects.requireNonNull(solver, "solver must not be null");
    }

    public Optional<ConflictSet> findMinimalConflict(StnGraph graph) {
        Objects.requireNonNull(graph, "graph must not be null");

        if (!isConsistent(graph, List.of())) {
            throw new IllegalStateException("Background lifecycle invariants alone are inconsistent");
        }

        List<ConstraintBundle> candidates = graph.claimBundles();
        if (isConsistent(graph, candidates)) {
            return Optional.empty();
        }

        List<ConstraintBundle> minimal = quickXplain(graph, List.of(), List.of(), candidates);
        minimal = minimal.stream()
                .sorted(Comparator.comparing(ConstraintBundle::bundleId))
                .toList();

        ConflictMinimality minimality = ConflictMinimality.ONE_MINIMAL;
        List<ConstraintBundle> component = affectedComponent(graph, minimal);
        if (component.size() <= MAX_EXHAUSTIVE_COMPONENT_BUNDLES
                && minimal.size() <= MAX_EXHAUSTIVE_CONFLICT_SIZE) {
            Optional<List<ConstraintBundle>> strictlySmaller = findStrictlySmallerConflict(graph, component, minimal.size());
            if (strictlySmaller.isPresent()) {
                minimal = strictlySmaller.get().stream()
                        .sorted(Comparator.comparing(ConstraintBundle::bundleId))
                        .toList();
            }
            minimality = ConflictMinimality.GLOBALLY_MINIMUM;
        }

        boolean hasAssociation = minimal.stream()
                .anyMatch(b -> b.sourceKind() == SourceKind.ASSOCIATION_CLAIM);
        ConflictKind kind = hasAssociation
                ? ConflictKind.CHRONOLOGICAL_CONFLICT
                : ConflictKind.STRATIGRAPHIC_ONLY;

        List<ProvenanceRef> involved = minimal.stream()
                .map(b -> b.edges().getFirst().provenance())
                .toList();

        List<ConflictWitnessEdge> witnessCycle = extractWitnessCycle(graph, minimal);

        List<String> ids = minimal.stream()
                .map(ConstraintBundle::bundleId)
                .toList();
        String id = "conflict-" + String.join("+", ids);
        String summary = kind + " involving " + String.join(", ", ids);

        return Optional.of(new ConflictSet(id, minimality, kind, involved, summary, witnessCycle));
    }

    private List<ConflictWitnessEdge> extractWitnessCycle(StnGraph graph, List<ConstraintBundle> minimal) {
        FeasibilityResult result = solver.solve(graph.withBundles(minimal));
        if (!(result instanceof FeasibilityResult.Inconsistent inconsistent)) {
            throw new IllegalStateException("Minimal conflict set was unexpectedly consistent");
        }
        List<ConflictWitnessEdge> witness = new ArrayList<>(inconsistent.negativeCycleWitness().size());
        for (StnEdge edge : inconsistent.negativeCycleWitness()) {
            witness.add(new ConflictWitnessEdge(
                    formatTimePoint(graph.vertices().get(edge.from())),
                    formatTimePoint(graph.vertices().get(edge.to())),
                    edge.weight(),
                    edge.provenance()));
        }
        return List.copyOf(witness);
    }

    private static String formatTimePoint(TimePoint point) {
        if (point instanceof TimePoint.Origin) {
            return "ORIGIN";
        }
        TimePoint.EventEndpoint ep = (TimePoint.EventEndpoint) point;
        return ep.contextId() + "::" + ep.stage().name() + "::" + ep.kind().name();
    }

    private List<ConstraintBundle> quickXplain(
            StnGraph graph,
            List<ConstraintBundle> background,
            List<ConstraintBundle> delta,
            List<ConstraintBundle> candidates) {
        if (!delta.isEmpty() && !isConsistent(graph, background)) {
            return List.of();
        }
        if (candidates.size() == 1) {
            return candidates;
        }

        int split = candidates.size() / 2;
        List<ConstraintBundle> c1 = candidates.subList(0, split);
        List<ConstraintBundle> c2 = candidates.subList(split, candidates.size());

        List<ConstraintBundle> bgWithC1 = concat(background, c1);
        List<ConstraintBundle> d2 = quickXplain(graph, bgWithC1, c1, c2);

        List<ConstraintBundle> bgWithD2 = concat(background, d2);
        List<ConstraintBundle> d1 = quickXplain(graph, bgWithD2, d2, c1);

        return concat(d1, d2);
    }

    private Optional<List<ConstraintBundle>> findStrictlySmallerConflict(
            StnGraph graph,
            List<ConstraintBundle> component,
            int currentSize) {
        for (int targetSize = 1; targetSize < currentSize; targetSize++) {
            List<ConstraintBundle> buffer = new ArrayList<>(targetSize);
            Optional<List<ConstraintBundle>> found = searchSubset(graph, component, 0, targetSize, buffer);
            if (found.isPresent()) {
                return found;
            }
        }
        return Optional.empty();
    }

    private Optional<List<ConstraintBundle>> searchSubset(
            StnGraph graph,
            List<ConstraintBundle> component,
            int startIndex,
            int targetSize,
            List<ConstraintBundle> current) {
        if (current.size() == targetSize) {
            return isConsistent(graph, current) ? Optional.empty() : Optional.of(List.copyOf(current));
        }
        int remainingNeeded = targetSize - current.size();
        for (int i = startIndex; i <= component.size() - remainingNeeded; i++) {
            current.add(component.get(i));
            Optional<List<ConstraintBundle>> found = searchSubset(graph, component, i + 1, targetSize, current);
            if (found.isPresent()) {
                return found;
            }
            current.removeLast();
        }
        return Optional.empty();
    }

    private static List<ConstraintBundle> affectedComponent(StnGraph graph, List<ConstraintBundle> seed) {
        Set<String> activeContexts = new LinkedHashSet<>();
        Queue<String> queue = new ArrayDeque<>();

        for (ConstraintBundle bundle : seed) {
            for (String ctx : contextsOf(graph, bundle)) {
                if (activeContexts.add(ctx)) {
                    queue.add(ctx);
                }
            }
        }

        List<ConstraintBundle> allBundles = graph.claimBundles();
        List<Set<String>> bundleContexts = allBundles.stream()
                .map(b -> contextsOf(graph, b))
                .toList();

        boolean[] included = new boolean[allBundles.size()];
        while (!queue.isEmpty()) {
            String ctx = queue.poll();
            for (int i = 0; i < allBundles.size(); i++) {
                if (!included[i] && bundleContexts.get(i).contains(ctx)) {
                    included[i] = true;
                    for (String neighborCtx : bundleContexts.get(i)) {
                        if (activeContexts.add(neighborCtx)) {
                            queue.add(neighborCtx);
                        }
                    }
                }
            }
        }

        List<ConstraintBundle> component = new ArrayList<>();
        for (int i = 0; i < allBundles.size(); i++) {
            if (included[i]) {
                component.add(allBundles.get(i));
            }
        }
        return component;
    }

    private static Set<String> contextsOf(StnGraph graph, ConstraintBundle bundle) {
        Set<String> contexts = new LinkedHashSet<>();
        for (StnEdge edge : bundle.edges()) {
            addContext(graph, edge.from(), contexts);
            addContext(graph, edge.to(), contexts);
        }
        return contexts;
    }

    private static void addContext(StnGraph graph, int vertexIndex, Set<String> out) {
        TimePoint point = graph.vertices().get(vertexIndex);
        if (point instanceof TimePoint.EventEndpoint ep) {
            out.add(ep.contextId());
        }
    }

    private boolean isConsistent(StnGraph graph, List<ConstraintBundle> selectedBundles) {
        FeasibilityResult result = solver.solve(graph.withBundles(selectedBundles));
        return result instanceof FeasibilityResult.Consistent;
    }

    private static List<ConstraintBundle> concat(List<ConstraintBundle> a, List<ConstraintBundle> b) {
        List<ConstraintBundle> merged = new ArrayList<>(a.size() + b.size());
        merged.addAll(a);
        merged.addAll(b);
        return merged;
    }
}
