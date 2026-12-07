package com.iohaus.asuka.engine;

import com.iohaus.asuka.excavation.AssociationClaim;
import com.iohaus.asuka.excavation.ClaimStatus;
import com.iohaus.asuka.excavation.Context;
import com.iohaus.asuka.excavation.DatedSample;
import com.iohaus.asuka.excavation.LifecycleStage;
import com.iohaus.asuka.excavation.ProvenanceRef;
import com.iohaus.asuka.excavation.RelationClaim;
import com.iohaus.asuka.excavation.SourceKind;
import com.iohaus.asuka.excavation.TemporalArithmetic;
import com.iohaus.asuka.excavation.UseLifecycleMode;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

public final class StnGraphBuilder {

    private static final String RULE_LIFECYCLE = "LIFECYCLE_ORDER";

    public StnGraph build(
            List<Context> contexts,
            List<RelationClaim> relationClaims,
            List<AssociationClaim> associationClaims,
            List<DatedSample> datedSamples,
            StnProtocol protocol) {
        Objects.requireNonNull(contexts, "contexts must not be null");
        Objects.requireNonNull(relationClaims, "relationClaims must not be null");
        Objects.requireNonNull(associationClaims, "associationClaims must not be null");
        Objects.requireNonNull(datedSamples, "datedSamples must not be null");
        Objects.requireNonNull(protocol, "protocol must not be null");

        List<Context> sortedContexts = contexts.stream()
                .sorted(Comparator.comparing(Context::id))
                .toList();

        List<TimePoint> vertices = new ArrayList<>(1 + sortedContexts.size() * 6);
        Map<TimePoint, Integer> indexByPoint = new LinkedHashMap<>();
        List<String> contextIds = new ArrayList<>(sortedContexts.size());

        TimePoint origin = new TimePoint.Origin();
        vertices.add(origin);
        indexByPoint.put(origin, StnGraph.ORIGIN_INDEX);

        List<StnEdge> backgroundEdges = new ArrayList<>(sortedContexts.size() * 5);

        for (Context ctx : sortedContexts) {
            if (contextIds.contains(ctx.id())) {
                throw new IllegalArgumentException("Duplicate context id: " + ctx.id());
            }
            contextIds.add(ctx.id());

            int formStart = addVertex(vertices, indexByPoint, ctx.id(), LifecycleStage.FORMATION, EndpointKind.START);
            int formEnd = addVertex(vertices, indexByPoint, ctx.id(), LifecycleStage.FORMATION, EndpointKind.END);
            int closeStart = addVertex(vertices, indexByPoint, ctx.id(), LifecycleStage.CLOSURE, EndpointKind.START);
            int closeEnd = addVertex(vertices, indexByPoint, ctx.id(), LifecycleStage.CLOSURE, EndpointKind.END);

            ProvenanceRef prov = new ProvenanceRef(ctx.id(), SourceKind.LIFECYCLE_INVARIANT, RULE_LIFECYCLE);
            backgroundEdges.add(new StnEdge(formEnd, formStart, 0L, prov));
            if (ctx.useLifecycleMode() == UseLifecycleMode.ABSENT) {
                backgroundEdges.add(new StnEdge(closeStart, formEnd, 0L, prov));
            } else {
                int useStart = addVertex(vertices, indexByPoint, ctx.id(), LifecycleStage.USE, EndpointKind.START);
                int useEnd = addVertex(vertices, indexByPoint, ctx.id(), LifecycleStage.USE, EndpointKind.END);
                backgroundEdges.add(new StnEdge(useStart, formEnd, 0L, prov));
                backgroundEdges.add(new StnEdge(useEnd, useStart, 0L, prov));
                if (ctx.useLifecycleMode() == UseLifecycleMode.INSTANTANEOUS) {
                    backgroundEdges.add(new StnEdge(useStart, useEnd, 0L, prov));
                }
                backgroundEdges.add(new StnEdge(closeStart, useEnd, 0L, prov));
            }
            backgroundEdges.add(new StnEdge(closeEnd, closeStart, 0L, prov));
        }

        Map<String, DatedSample> samplesById = new LinkedHashMap<>();
        for (DatedSample sample : datedSamples) {
            if (samplesById.put(sample.id(), sample) != null) {
                throw new IllegalArgumentException("Duplicate sample id: " + sample.id());
            }
        }

        List<ConstraintBundle> bundles = new ArrayList<>();

        List<RelationClaim> sortedRelations = relationClaims.stream()
                .filter(c -> c.status() == ClaimStatus.ACCEPTED)
                .sorted(Comparator.comparing(RelationClaim::id))
                .toList();

        for (RelationClaim claim : sortedRelations) {
            List<StnEdge> edges = translateRelation(claim, indexByPoint, protocol);
            if (!edges.isEmpty()) {
                bundles.add(new ConstraintBundle(claim.id(), SourceKind.RELATION_CLAIM, edges));
            }
        }

        List<AssociationClaim> sortedAssociations = associationClaims.stream()
                .filter(AssociationClaim::isActiveConstraint)
                .sorted(Comparator.comparing(AssociationClaim::id))
                .toList();

        for (AssociationClaim claim : sortedAssociations) {
            DatedSample sample = samplesById.get(claim.sampleId());
            if (sample == null) {
                throw new IllegalArgumentException(
                        "AssociationClaim " + claim.id() + " references unknown DatedSample " + claim.sampleId());
            }
            List<StnEdge> edges = translateAssociation(claim, sample, indexByPoint);
            if (!edges.isEmpty()) {
                bundles.add(new ConstraintBundle(claim.id(), SourceKind.ASSOCIATION_CLAIM, edges));
            }
        }

        return new StnGraph(vertices, indexByPoint, contextIds, backgroundEdges, bundles);
    }

    private static int addVertex(
            List<TimePoint> vertices,
            Map<TimePoint, Integer> indexByPoint,
            String contextId,
            LifecycleStage stage,
            EndpointKind kind) {
        TimePoint point = new TimePoint.EventEndpoint(contextId, stage, kind);
        int idx = vertices.size();
        vertices.add(point);
        indexByPoint.put(point, idx);
        return idx;
    }

    private static List<StnEdge> translateRelation(
            RelationClaim claim,
            Map<TimePoint, Integer> indexByPoint,
            StnProtocol protocol) {
        String from = claim.fromContextId();
        String to = claim.toContextId();
        ProvenanceRef prov = new ProvenanceRef(claim.id(), SourceKind.RELATION_CLAIM, claim.relationType().name());
        long negEpsilon = TemporalArithmetic.negate(protocol.precedenceEpsilon());

        return switch (claim.relationType()) {
            case ABOVE, CUTS, FILLS -> List.of(new StnEdge(
                    requireIdx(indexByPoint, from, LifecycleStage.FORMATION, EndpointKind.START),
                    requireIdx(indexByPoint, to, LifecycleStage.FORMATION, EndpointKind.END),
                    negEpsilon,
                    prov));
            case SEALS -> List.of(new StnEdge(
                    requireIdx(indexByPoint, from, LifecycleStage.FORMATION, EndpointKind.START),
                    requireIdx(indexByPoint, to, LifecycleStage.CLOSURE, EndpointKind.END),
                    0L,
                    prov));
            case EQUIVALENT_INTERVAL -> {
                int sA = requireIdx(indexByPoint, from, LifecycleStage.FORMATION, EndpointKind.START);
                int sB = requireIdx(indexByPoint, to, LifecycleStage.FORMATION, EndpointKind.START);
                int eA = requireIdx(indexByPoint, from, LifecycleStage.CLOSURE, EndpointKind.END);
                int eB = requireIdx(indexByPoint, to, LifecycleStage.CLOSURE, EndpointKind.END);
                yield List.of(
                        new StnEdge(sA, sB, 0L, prov),
                        new StnEdge(sB, sA, 0L, prov),
                        new StnEdge(eA, eB, 0L, prov),
                        new StnEdge(eB, eA, 0L, prov));
            }
            case CONTEMPORARY_WITH -> {
                int sA = requireIdx(indexByPoint, from, LifecycleStage.FORMATION, EndpointKind.START);
                int eA = requireIdx(indexByPoint, from, LifecycleStage.CLOSURE, EndpointKind.END);
                int sB = requireIdx(indexByPoint, to, LifecycleStage.FORMATION, EndpointKind.START);
                int eB = requireIdx(indexByPoint, to, LifecycleStage.CLOSURE, EndpointKind.END);
                yield List.of(
                        new StnEdge(eB, sA, 0L, prov),
                        new StnEdge(eA, sB, 0L, prov));
            }
            case CORRELATES_WITH -> List.of();
            case ABUTS -> protocol.abutsConstrains()
                    ? List.of(new StnEdge(
                            requireIdx(indexByPoint, from, LifecycleStage.FORMATION, EndpointKind.END),
                            requireIdx(indexByPoint, to, LifecycleStage.FORMATION, EndpointKind.START),
                            0L,
                            prov))
                    : List.of();
        };
    }

    private static List<StnEdge> translateAssociation(
            AssociationClaim claim,
            DatedSample sample,
            Map<TimePoint, Integer> indexByPoint) {
        if (!sample.isAdmissibleConstraint()) {
            return List.of();
        }
        int startIdx = requireIdx(indexByPoint, claim.contextId(), claim.stage(), EndpointKind.START);
        int endIdx = requireIdx(indexByPoint, claim.contextId(), claim.stage(), EndpointKind.END);
        ProvenanceRef prov = new ProvenanceRef(claim.id(), SourceKind.ASSOCIATION_CLAIM, claim.constraintType().name());

        long negLower = TemporalArithmetic.negate(sample.hullEarliest());
        long upper = sample.hullLatest();

        return switch (claim.constraintType()) {
            case TPQ -> List.of(new StnEdge(startIdx, StnGraph.ORIGIN_INDEX, negLower, prov));
            case TAQ -> List.of(new StnEdge(StnGraph.ORIGIN_INDEX, endIdx, upper, prov));
            case CONTAINED_WITHIN -> List.of(
                    new StnEdge(startIdx, StnGraph.ORIGIN_INDEX, negLower, prov),
                    new StnEdge(StnGraph.ORIGIN_INDEX, endIdx, upper, prov));
            case NONE -> List.of();
        };
    }

    private static int requireIdx(
            Map<TimePoint, Integer> indexByPoint,
            String contextId,
            LifecycleStage stage,
            EndpointKind kind) {
        Integer idx = indexByPoint.get(new TimePoint.EventEndpoint(contextId, stage, kind));
        if (idx == null) {
            throw new IllegalArgumentException("Claim references unknown context: " + contextId);
        }
        return idx;
    }
}
