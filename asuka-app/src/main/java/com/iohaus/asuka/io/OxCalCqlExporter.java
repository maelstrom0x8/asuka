package com.iohaus.asuka.io;

import com.iohaus.asuka.engine.PrecedenceEdge;
import com.iohaus.asuka.engine.TransitiveReducer;
import com.iohaus.asuka.excavation.AssociationClaim;
import com.iohaus.asuka.excavation.ClaimStatus;
import com.iohaus.asuka.excavation.ConstraintType;
import com.iohaus.asuka.excavation.Context;
import com.iohaus.asuka.excavation.DatedSample;
import com.iohaus.asuka.excavation.RelationClaim;
import com.iohaus.asuka.excavation.RelationType;
import com.iohaus.asuka.store.ExcavationSnapshot;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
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

    public OxCalCqlExporter(TransitiveReducer transitiveReducer) {
        this.transitiveReducer = Objects.requireNonNull(transitiveReducer, "transitiveReducer must not be null");
    }

    public String export(ExcavationSnapshot snapshot) {
        Objects.requireNonNull(snapshot, "snapshot must not be null");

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

        List<List<String>> layers = topologicalLayers(contextById.keySet(), reduced);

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

        StringBuilder cql = new StringBuilder();
        cql.append("Plot()\n{\n");
        cql.append("  Sequence(\"").append(escape(snapshot.excavation().name())).append("\")\n  {\n");
        cql.append("    Boundary(\"Start\");\n");

        int phaseIndex = 1;
        for (List<String> layer : layers) {
            List<String> layerCommands = new ArrayList<>();
            for (String ctxId : layer) {
                List<AssociationClaim> assocs = activeAssocsByContext.getOrDefault(ctxId, List.of());
                for (AssociationClaim assoc : assocs) {
                    DatedSample sample = samplesById.get(assoc.sampleId());
                    if (sample == null) {
                        continue;
                    }
                    formatConstraint(assoc, sample).ifPresent(layerCommands::add);
                }
            }
            if (!layerCommands.isEmpty()) {
                cql.append("    Phase(\"Layer ").append(phaseIndex++).append("\")\n    {\n");
                for (String cmd : layerCommands) {
                    cql.append("      ").append(cmd).append("\n");
                }
                cql.append("    };\n");
            }
        }

        cql.append("    Boundary(\"End\");\n");
        cql.append("  };\n");
        cql.append("};\n");
        return cql.toString();
    }

    private static Optional<String> formatConstraint(AssociationClaim assoc, DatedSample sample) {
        if (sample.supportsRawOxCalDate()) {
            Matcher matcher = RAW_BP_PATTERN.matcher(sample.rawMeasurement().get());
            if (matcher.matches()) {
                String labCode = escape(sample.labCode().get());
                String bp = matcher.group(1);
                String err = matcher.group(2);
                String rDate = "R_Date(\"" + labCode + "\", " + bp + ", " + err + ");";
                if (assoc.constraintType() == ConstraintType.TPQ) {
                    return Optional.of("After(\"" + labCode + "\") { " + rDate + " };");
                }
                if (assoc.constraintType() == ConstraintType.TAQ) {
                    return Optional.of("Before(\"" + labCode + "\") { " + rDate + " };");
                }
                return Optional.of(rDate);
            }
        }

        if (assoc.constraintType() == ConstraintType.TPQ) {
            return Optional.of("After(\"" + escape(sample.id()) + "\", " + sample.hullEarliest() + ");");
        }
        if (assoc.constraintType() == ConstraintType.TAQ) {
            return Optional.of("Before(\"" + escape(sample.id()) + "\", " + sample.hullLatest() + ");");
        }
        return Optional.empty();
    }

    private static boolean isStrictPrecedence(RelationType type) {
        return type == RelationType.ABOVE
                || type == RelationType.CUTS
                || type == RelationType.FILLS
                || type == RelationType.SEALS;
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
