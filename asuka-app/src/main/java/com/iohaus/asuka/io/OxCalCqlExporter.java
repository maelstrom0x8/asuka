package com.iohaus.asuka.io;

import com.iohaus.asuka.engine.BellmanFordSolver;
import com.iohaus.asuka.engine.FeasibilityResult;
import com.iohaus.asuka.engine.PrecedenceEdge;
import com.iohaus.asuka.engine.StnGraph;
import com.iohaus.asuka.engine.StnGraphBuilder;
import com.iohaus.asuka.engine.StnProtocol;
import com.iohaus.asuka.engine.TransitiveReducer;
import com.iohaus.asuka.excavation.AssociationClaim;
import com.iohaus.asuka.excavation.ClaimStatus;
import com.iohaus.asuka.excavation.ConstraintType;
import com.iohaus.asuka.excavation.Context;
import com.iohaus.asuka.excavation.DatedSample;
import com.iohaus.asuka.excavation.LifecycleStage;
import com.iohaus.asuka.excavation.RelationClaim;
import com.iohaus.asuka.excavation.RelationType;
import com.iohaus.asuka.store.ExcavationSnapshot;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Queue;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class OxCalCqlExporter {

    private static final Pattern RAW_BP_PATTERN = Pattern.compile(
            "^\\s*(\\d+)\\s*(?:\\+/-|±)\\s*(\\d+)\\s*(?:BP)?\\s*$",
            Pattern.CASE_INSENSITIVE);

    private final TransitiveReducer transitiveReducer;
    private final StnGraphBuilder graphBuilder;
    private final BellmanFordSolver solver;

    public OxCalCqlExporter(TransitiveReducer transitiveReducer) {
        this(transitiveReducer, new StnGraphBuilder(), new BellmanFordSolver());
    }

    public OxCalCqlExporter(
            TransitiveReducer transitiveReducer,
            StnGraphBuilder graphBuilder,
            BellmanFordSolver solver) {
        this.transitiveReducer = Objects.requireNonNull(transitiveReducer, "transitiveReducer must not be null");
        this.graphBuilder = Objects.requireNonNull(graphBuilder, "graphBuilder must not be null");
        this.solver = Objects.requireNonNull(solver, "solver must not be null");
    }

    public String export(ExcavationSnapshot snapshot) {
        Objects.requireNonNull(snapshot, "snapshot must not be null");

        for (RelationClaim claim : snapshot.relationClaims()) {
            if (claim.status() == ClaimStatus.ACCEPTED && isUnsupportedActiveTemporalRelation(claim.relationType())) {
                throw new ExportException(
                        "Cannot export unsupported active relation constraint to OxCal CQL: " + claim.relationType());
            }
        }

        StnGraph stn = graphBuilder.build(
                snapshot.contexts(),
                snapshot.relationClaims(),
                snapshot.associationClaims(),
                snapshot.datedSamples(),
                StnProtocol.DEFAULT);
        FeasibilityResult feasibility = solver.solve(stn);
        if (feasibility instanceof FeasibilityResult.Inconsistent) {
            throw new ExportException("Cannot export inconsistent excavation chronology to OxCal CQL");
        }

        Map<String, Context> contextById = new LinkedHashMap<>();
        snapshot.contexts().stream()
                .sorted(Comparator.comparing(Context::id))
                .forEach(c -> contextById.put(c.id(), c));

        List<PrecedenceEdge> olderToYounger = new ArrayList<>();
        for (RelationClaim claim : snapshot.relationClaims()) {
            if (claim.status() == ClaimStatus.ACCEPTED && isStrictPrecedence(claim.relationType())) {
                olderToYounger.add(new PrecedenceEdge(claim.toContextId(), claim.fromContextId()));
            }
        }

        List<PrecedenceEdge> reduced;
        try {
            reduced = transitiveReducer.reduce(olderToYounger);
        } catch (IllegalArgumentException e) {
            throw new ExportException("Cannot export cyclic accepted stratigraphy to OxCal CQL", e);
        }

        Map<String, DatedSample> samplesById = new HashMap<>();
        for (DatedSample sample : snapshot.datedSamples()) {
            samplesById.put(sample.id(), sample);
        }

        Map<String, List<AssociationClaim>> activeAssocsByContext = new HashMap<>();
        snapshot.associationClaims().stream()
                .filter(AssociationClaim::isActiveConstraint)
                .sorted(Comparator.comparing(AssociationClaim::id))
                .forEach(a -> activeAssocsByContext
                        .computeIfAbsent(a.contextId(), k -> new ArrayList<>())
                        .add(a));

        Set<String> contextsWithYoungerSuccessors = new HashSet<>();
        for (PrecedenceEdge edge : reduced) {
            contextsWithYoungerSuccessors.add(edge.fromContextId());
        }

        List<Set<String>> components = weaklyConnectedComponents(contextById.keySet(), reduced);
        List<List<List<String>>> datedComponentPhases = new ArrayList<>();

        for (Set<String> component : components) {
            List<PrecedenceEdge> componentEdges = reduced.stream()
                    .filter(e -> component.contains(e.fromContextId()) && component.contains(e.toContextId()))
                    .toList();
            List<List<String>> layers = topologicalLayers(component, componentEdges);

            List<List<String>> datedContextLayers = new ArrayList<>();
            List<List<String>> commandLayers = new ArrayList<>();
            for (List<String> layer : layers) {
                List<String> datedCtxs = new ArrayList<>();
                List<String> commands = new ArrayList<>();
                for (String ctxId : layer) {
                    List<String> ctxCommands = formatContextCommands(
                            contextById.get(ctxId),
                            activeAssocsByContext,
                            samplesById,
                            contextsWithYoungerSuccessors.contains(ctxId));
                    if (!ctxCommands.isEmpty()) {
                        datedCtxs.add(ctxId);
                        commands.addAll(ctxCommands);
                    }
                }
                if (!commands.isEmpty()) {
                    datedContextLayers.add(datedCtxs);
                    commandLayers.add(commands);
                }
            }

            if (datedContextLayers.size() > 1) {
                assertFaithfulLayeredOrder(datedContextLayers, component, componentEdges);
            }
            if (!commandLayers.isEmpty()) {
                datedComponentPhases.add(commandLayers);
            }
        }

        StringBuilder cql = new StringBuilder();
        cql.append("Plot()\n{\n");

        if (datedComponentPhases.size() <= 1) {
            List<List<String>> phases = datedComponentPhases.isEmpty()
                    ? List.of()
                    : datedComponentPhases.getFirst();
            appendSequence(cql, "  ", escape(snapshot.excavation().name()), phases);
        } else {
            cql.append("  Phase(\"").append(escape(snapshot.excavation().name())).append("\")\n  {\n");
            for (int i = 0; i < datedComponentPhases.size(); i++) {
                appendSequence(cql, "    ", "Component " + (i + 1), datedComponentPhases.get(i));
            }
            cql.append("  };\n");
        }

        cql.append("};\n");
        return cql.toString();
    }

    private static void appendSequence(
            StringBuilder cql,
            String indent,
            String name,
            List<List<String>> commandLayers) {
        cql.append(indent).append("Sequence(\"").append(name).append("\")\n").append(indent).append("{\n");
        cql.append(indent).append("  Boundary(\"Start\");\n");
        int phaseIndex = 1;
        for (List<String> commands : commandLayers) {
            cql.append(indent).append("  Phase(\"Layer ").append(phaseIndex++).append("\")\n")
                    .append(indent).append("  {\n");
            for (String cmd : commands) {
                cql.append(indent).append("    ").append(cmd).append("\n");
            }
            cql.append(indent).append("  };\n");
        }
        cql.append(indent).append("  Boundary(\"End\");\n");
        cql.append(indent).append("};\n");
    }

    private static List<String> formatContextCommands(
            Context context,
            Map<String, List<AssociationClaim>> activeAssocsByContext,
            Map<String, DatedSample> samplesById,
            boolean hasYoungerSuccessor) {
        List<AssociationClaim> assocs = activeAssocsByContext.getOrDefault(context.id(), List.of());
        if (assocs.isEmpty()) {
            return List.of();
        }

        Map<LifecycleStage, List<String>> byStage = new LinkedHashMap<>();
        for (LifecycleStage stage : LifecycleStage.values()) {
            byStage.put(stage, new ArrayList<>());
        }

        for (AssociationClaim assoc : assocs) {
            DatedSample sample = samplesById.get(assoc.sampleId());
            if (sample == null) {
                throw new ExportException(
                        "Active association " + assoc.id() + " references missing DatedSample " + assoc.sampleId());
            }
            if (!sample.isAdmissibleConstraint()) {
                continue;
            }
            if (assoc.stage() != LifecycleStage.FORMATION && hasYoungerSuccessor) {
                throw new ExportException(
                        "Cannot faithfully export " + assoc.stage() + " lifecycle-stage association " + assoc.id()
                                + " on context " + context.id()
                                + " because OxCal Sequence layers order FORMATION precedence only");
            }
            byStage.get(assoc.stage()).add(formatConstraint(assoc, sample));
        }

        boolean hasNonFormation = !byStage.get(LifecycleStage.USE).isEmpty()
                || !byStage.get(LifecycleStage.CLOSURE).isEmpty();
        if (!hasNonFormation) {
            return List.copyOf(byStage.get(LifecycleStage.FORMATION));
        }

        StringBuilder seq = new StringBuilder();
        seq.append("Sequence(\"").append(escape(context.code())).append(" lifecycle\") { ");
        for (LifecycleStage stage : LifecycleStage.values()) {
            List<String> stageCmds = byStage.get(stage);
            if (!stageCmds.isEmpty()) {
                seq.append("Phase(\"").append(stage.name()).append("\") { ");
                for (String cmd : stageCmds) {
                    seq.append(cmd).append(" ");
                }
                seq.append("}; ");
            }
        }
        seq.append("};");
        return List.of(seq.toString());
    }

    private static void assertFaithfulLayeredOrder(
            List<List<String>> datedContextLayers,
            Set<String> component,
            List<PrecedenceEdge> componentEdges) {
        Map<String, Set<String>> adj = new HashMap<>();
        for (String id : component) {
            adj.put(id, new HashSet<>());
        }
        for (PrecedenceEdge edge : componentEdges) {
            adj.get(edge.fromContextId()).add(edge.toContextId());
        }

        Map<String, Set<String>> reachable = new HashMap<>();
        for (String id : component) {
            Set<String> visited = new HashSet<>();
            Queue<String> queue = new ArrayDeque<>(adj.get(id));
            while (!queue.isEmpty()) {
                String curr = queue.poll();
                if (visited.add(curr)) {
                    queue.addAll(adj.get(curr));
                }
            }
            reachable.put(id, visited);
        }

        for (int i = 0; i < datedContextLayers.size(); i++) {
            for (int j = i + 1; j < datedContextLayers.size(); j++) {
                for (String earlier : datedContextLayers.get(i)) {
                    for (String later : datedContextLayers.get(j)) {
                        if (!reachable.get(earlier).contains(later)) {
                            throw new ExportException(
                                    "Cannot export non-layered partial order to OxCal Sequence without inventing precedence between "
                                            + earlier + " and " + later);
                        }
                    }
                }
            }
        }
    }

    private static List<Set<String>> weaklyConnectedComponents(
            Set<String> contextIds,
            List<PrecedenceEdge> edges) {
        Map<String, Set<String>> undirected = new LinkedHashMap<>();
        for (String id : contextIds) {
            undirected.put(id, new TreeSet<>());
        }
        for (PrecedenceEdge edge : edges) {
            undirected.get(edge.fromContextId()).add(edge.toContextId());
            undirected.get(edge.toContextId()).add(edge.fromContextId());
        }

        Set<String> visited = new HashSet<>();
        List<Set<String>> components = new ArrayList<>();
        for (String id : contextIds) {
            if (!visited.add(id)) {
                continue;
            }
            Set<String> comp = new TreeSet<>();
            Queue<String> queue = new ArrayDeque<>();
            queue.add(id);
            while (!queue.isEmpty()) {
                String curr = queue.poll();
                comp.add(curr);
                for (String next : undirected.get(curr)) {
                    if (visited.add(next)) {
                        queue.add(next);
                    }
                }
            }
            components.add(comp);
        }
        return components;
    }

    private static String formatConstraint(AssociationClaim assoc, DatedSample sample) {
        if (sample.supportsRawOxCalDate()) {
            Matcher matcher = RAW_BP_PATTERN.matcher(sample.rawMeasurement().get());
            if (matcher.matches()) {
                String labCode = escape(sample.labCode().get());
                String bp = matcher.group(1);
                String err = matcher.group(2);
                String rDate = "R_Date(\"" + labCode + "\", " + bp + ", " + err + ");";
                if (assoc.constraintType() == ConstraintType.TPQ) {
                    return "After(\"" + labCode + "\") { " + rDate + " };";
                }
                if (assoc.constraintType() == ConstraintType.TAQ) {
                    return "Before(\"" + labCode + "\") { " + rDate + " };";
                }
                return rDate;
            }
        }

        if (assoc.constraintType() == ConstraintType.TPQ) {
            return "After(\"" + escape(sample.id()) + "\", " + sample.hullEarliest() + ");";
        }
        if (assoc.constraintType() == ConstraintType.TAQ) {
            return "Before(\"" + escape(sample.id()) + "\", " + sample.hullLatest() + ");";
        }
        throw new ExportException(
                "Cannot faithfully export active association " + assoc.id() + " (" + assoc.constraintType()
                        + ") without a parseable raw laboratory radiocarbon measurement");
    }

    private static boolean isStrictPrecedence(RelationType type) {
        return type == RelationType.ABOVE
                || type == RelationType.CUTS
                || type == RelationType.FILLS
                || type == RelationType.SEALS;
    }

    private static boolean isUnsupportedActiveTemporalRelation(RelationType type) {
        return type == RelationType.EQUIVALENT_INTERVAL
                || type == RelationType.CONTEMPORARY_WITH;
    }

    private static List<List<String>> topologicalLayers(Set<String> contextIds, List<PrecedenceEdge> edges) {
        Map<String, Set<String>> adj = new LinkedHashMap<>();
        Map<String, Integer> inDegree = new LinkedHashMap<>();
        for (String id : contextIds) {
            adj.put(id, new TreeSet<>());
            inDegree.put(id, 0);
        }
        for (PrecedenceEdge edge : edges) {
            if (adj.get(edge.fromContextId()).add(edge.toContextId())) {
                inDegree.put(edge.toContextId(), inDegree.get(edge.toContextId()) + 1);
            }
        }

        Queue<String> currentLayer = new ArrayDeque<>();
        for (Map.Entry<String, Integer> entry : inDegree.entrySet()) {
            if (entry.getValue() == 0) {
                currentLayer.add(entry.getKey());
            }
        }

        List<List<String>> layers = new ArrayList<>();
        while (!currentLayer.isEmpty()) {
            List<String> batch = new ArrayList<>(currentLayer);
            batch.sort(Comparator.naturalOrder());
            layers.add(batch);
            currentLayer.clear();

            for (String node : batch) {
                for (String next : adj.get(node)) {
                    int rem = inDegree.get(next) - 1;
                    inDegree.put(next, rem);
                    if (rem == 0) {
                        currentLayer.add(next);
                    }
                }
            }
        }
        return layers;
    }

    private static String escape(String value) {
        return value.replace("\\", "\\\\").replace("\"", "\\\"");
    }
}
