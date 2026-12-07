package com.iohaus.asuka.engine;

import com.iohaus.asuka.excavation.AssociationClaim;
import com.iohaus.asuka.excavation.ClaimStatus;
import com.iohaus.asuka.excavation.ConflictKind;
import com.iohaus.asuka.excavation.ConflictMinimality;
import com.iohaus.asuka.excavation.ConflictSet;
import com.iohaus.asuka.excavation.Context;
import com.iohaus.asuka.excavation.DatedSample;
import com.iohaus.asuka.excavation.Interpretation;
import com.iohaus.asuka.excavation.InterpretationOutcome;
import com.iohaus.asuka.excavation.InterpretationStatus;
import com.iohaus.asuka.excavation.ProvenanceRef;
import com.iohaus.asuka.excavation.RelationClaim;
import com.iohaus.asuka.excavation.SourceKind;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

public final class InterpretationEvaluator {

    private final StnGraphBuilder graphBuilder;
    private final BellmanFordSolver solver;
    private final BoundsComputer boundsComputer;
    private final QuickXplainConflictFinder conflictFinder;

    public InterpretationEvaluator(
            StnGraphBuilder graphBuilder,
            BellmanFordSolver solver,
            BoundsComputer boundsComputer,
            QuickXplainConflictFinder conflictFinder) {
        this.graphBuilder = Objects.requireNonNull(graphBuilder, "graphBuilder must not be null");
        this.solver = Objects.requireNonNull(solver, "solver must not be null");
        this.boundsComputer = Objects.requireNonNull(boundsComputer, "boundsComputer must not be null");
        this.conflictFinder = Objects.requireNonNull(conflictFinder, "conflictFinder must not be null");
    }

    public List<InterpretationOutcome> evaluateAll(
            List<Context> contexts,
            List<RelationClaim> relationClaims,
            List<AssociationClaim> associationClaims,
            List<DatedSample> datedSamples,
            List<Interpretation> interpretations,
            StnProtocol protocol) {
        return evaluateAll(
                contexts, relationClaims, associationClaims, datedSamples, interpretations, protocol, ClaimOverrides.NONE);
    }

    public List<InterpretationOutcome> evaluateAll(
            List<Context> contexts,
            List<RelationClaim> relationClaims,
            List<AssociationClaim> associationClaims,
            List<DatedSample> datedSamples,
            List<Interpretation> interpretations,
            StnProtocol protocol,
            ClaimOverrides overrides) {
        Objects.requireNonNull(interpretations, "interpretations must not be null");
        Objects.requireNonNull(overrides, "overrides must not be null");

        Optional<ImpliedBoundsResult> baseBounds = computeBaseBounds(
                contexts, relationClaims, associationClaims, datedSamples, protocol, overrides);

        List<Interpretation> sorted = interpretations.stream()
                .sorted(Comparator.comparing(Interpretation::id))
                .toList();

        List<InterpretationOutcome> outcomes = new ArrayList<>(sorted.size());
        for (Interpretation interpretation : sorted) {
            outcomes.add(evaluateOne(
                    contexts, relationClaims, associationClaims, datedSamples, interpretation, protocol, overrides, baseBounds));
        }
        return List.copyOf(outcomes);
    }

    public InterpretationOutcome evaluateOne(
            List<Context> contexts,
            List<RelationClaim> relationClaims,
            List<AssociationClaim> associationClaims,
            List<DatedSample> datedSamples,
            Interpretation interpretation,
            StnProtocol protocol) {
        Optional<ImpliedBoundsResult> baseBounds = computeBaseBounds(
                contexts, relationClaims, associationClaims, datedSamples, protocol, ClaimOverrides.NONE);
        return evaluateOne(
                contexts,
                relationClaims,
                associationClaims,
                datedSamples,
                interpretation,
                protocol,
                ClaimOverrides.NONE,
                baseBounds);
    }

    public boolean isFeasible(
            List<Context> contexts,
            List<RelationClaim> relationClaims,
            List<AssociationClaim> associationClaims,
            List<DatedSample> datedSamples,
            Interpretation interpretation,
            StnProtocol protocol,
            ClaimOverrides overrides) {
        Objects.requireNonNull(interpretation, "interpretation must not be null");
        Objects.requireNonNull(overrides, "overrides must not be null");

        Set<String> assumedRelations = new HashSet<>(interpretation.assumedRelationIds());
        Set<String> assumedAssociations = new HashSet<>(interpretation.assumedAssociationIds());

        if (findRejectedAssumption(relationClaims, associationClaims, assumedRelations, assumedAssociations, overrides)
                .isPresent()) {
            return false;
        }

        List<RelationClaim> effectiveRelations = applyRelationPrecedence(relationClaims, assumedRelations, overrides);
        List<AssociationClaim> effectiveAssociations =
                applyAssociationPrecedence(associationClaims, assumedAssociations, overrides);

        StnGraph graph = graphBuilder.build(
                contexts, effectiveRelations, effectiveAssociations, datedSamples, protocol);
        return solver.solve(graph) instanceof FeasibilityResult.Consistent;
    }

    private InterpretationOutcome evaluateOne(
            List<Context> contexts,
            List<RelationClaim> relationClaims,
            List<AssociationClaim> associationClaims,
            List<DatedSample> datedSamples,
            Interpretation interpretation,
            StnProtocol protocol,
            ClaimOverrides overrides,
            Optional<ImpliedBoundsResult> baseBounds) {
        Objects.requireNonNull(interpretation, "interpretation must not be null");

        Set<String> assumedRelations = new HashSet<>(interpretation.assumedRelationIds());
        Set<String> assumedAssociations = new HashSet<>(interpretation.assumedAssociationIds());

        Optional<ProvenanceRef> rejectedAssumption = findRejectedAssumption(
                relationClaims, associationClaims, assumedRelations, assumedAssociations, overrides);
        if (rejectedAssumption.isPresent()) {
            ProvenanceRef ref = rejectedAssumption.get();
            ConflictKind kind = ref.sourceKind() == SourceKind.RELATION_CLAIM
                    ? ConflictKind.STRATIGRAPHIC_ONLY
                    : ConflictKind.CHRONOLOGICAL_CONFLICT;
            ConflictSet conflict = new ConflictSet(
                    "conflict-rejected-" + interpretation.id() + "-" + ref.sourceNodeId(),
                    ConflictMinimality.GLOBALLY_MINIMUM,
                    kind,
                    List.of(ref),
                    "Assumed claim " + ref.sourceNodeId() + " is rejected by evidence");
            return new InterpretationOutcome(
                    interpretation.id(),
                    InterpretationStatus.INCONSISTENT_WITH_EVIDENCE,
                    Optional.of(conflict),
                    List.of());
        }

        List<RelationClaim> effectiveRelations = applyRelationPrecedence(relationClaims, assumedRelations, overrides);
        List<AssociationClaim> effectiveAssociations =
                applyAssociationPrecedence(associationClaims, assumedAssociations, overrides);

        StnGraph graph = graphBuilder.build(
                contexts, effectiveRelations, effectiveAssociations, datedSamples, protocol);
        FeasibilityResult result = solver.solve(graph);

        if (result instanceof FeasibilityResult.Consistent consistent) {
            ImpliedBoundsResult bounds = boundsComputer.compute(graph, consistent.potentials());
            boolean entailed = baseBounds.isPresent()
                    && isEntailedByBase(graph, baseBounds.get(), assumedRelations, assumedAssociations);
            InterpretationStatus status = entailed
                    ? InterpretationStatus.ENTAILED_BY_ACCEPTED_CONSTRAINTS
                    : InterpretationStatus.CONSISTENT_WITH_EVIDENCE;
            return new InterpretationOutcome(
                    interpretation.id(),
                    status,
                    Optional.empty(),
                    bounds.bounds());
        }

        ConflictSet conflict = conflictFinder.findMinimalConflict(graph)
                .orElseThrow(() -> new IllegalStateException(
                        "Inconsistent interpretation produced no conflict set: " + interpretation.id()));
        return new InterpretationOutcome(
                interpretation.id(),
                InterpretationStatus.INCONSISTENT_WITH_EVIDENCE,
                Optional.of(conflict),
                List.of());
    }

    private Optional<ImpliedBoundsResult> computeBaseBounds(
            List<Context> contexts,
            List<RelationClaim> relationClaims,
            List<AssociationClaim> associationClaims,
            List<DatedSample> datedSamples,
            StnProtocol protocol,
            ClaimOverrides overrides) {
        List<RelationClaim> baseRelations = applyRelationPrecedence(relationClaims, Set.of(), overrides);
        List<AssociationClaim> baseAssociations = applyAssociationPrecedence(associationClaims, Set.of(), overrides);
        StnGraph baseGraph = graphBuilder.build(contexts, baseRelations, baseAssociations, datedSamples, protocol);
        FeasibilityResult result = solver.solve(baseGraph);
        if (result instanceof FeasibilityResult.Consistent consistent) {
            return Optional.of(boundsComputer.compute(baseGraph, consistent.potentials()));
        }
        return Optional.empty();
    }

    private static boolean isEntailedByBase(
            StnGraph graph,
            ImpliedBoundsResult baseBounds,
            Set<String> assumedRelations,
            Set<String> assumedAssociations) {
        if (assumedRelations.isEmpty() && assumedAssociations.isEmpty()) {
            return false;
        }
        int checkedEdges = 0;
        for (ConstraintBundle bundle : graph.claimBundles()) {
            boolean isAssumed = (bundle.sourceKind() == SourceKind.RELATION_CLAIM
                    && assumedRelations.contains(bundle.bundleId()))
                    || (bundle.sourceKind() == SourceKind.ASSOCIATION_CLAIM
                            && assumedAssociations.contains(bundle.bundleId()));
            if (!isAssumed) {
                continue;
            }
            for (StnEdge edge : bundle.edges()) {
                checkedEdges++;
                TimePoint fromPoint = graph.vertices().get(edge.from());
                TimePoint toPoint = graph.vertices().get(edge.to());
                long baseDist = baseBounds.distance(fromPoint, toPoint);
                if (baseDist == ImpliedBoundsResult.UNREACHABLE || baseDist > edge.weight()) {
                    return false;
                }
            }
        }
        return checkedEdges > 0;
    }

    private static Optional<ProvenanceRef> findRejectedAssumption(
            List<RelationClaim> relationClaims,
            List<AssociationClaim> associationClaims,
            Set<String> assumedRelations,
            Set<String> assumedAssociations,
            ClaimOverrides overrides) {
        for (RelationClaim claim : relationClaims) {
            if (!assumedRelations.contains(claim.id())) {
                continue;
            }
            if (overrides.forcedRejectedRelations().contains(claim.id())) {
                return Optional.of(new ProvenanceRef(claim.id(), SourceKind.RELATION_CLAIM, "REJECTED_ASSUMPTION"));
            }
            if (!overrides.forcedAcceptedRelations().contains(claim.id())
                    && claim.status() == ClaimStatus.REJECTED) {
                return Optional.of(new ProvenanceRef(claim.id(), SourceKind.RELATION_CLAIM, "REJECTED_ASSUMPTION"));
            }
        }
        for (AssociationClaim claim : associationClaims) {
            if (!assumedAssociations.contains(claim.id())) {
                continue;
            }
            if (overrides.forcedRejectedAssociations().contains(claim.id())) {
                return Optional.of(
                        new ProvenanceRef(claim.id(), SourceKind.ASSOCIATION_CLAIM, "REJECTED_ASSUMPTION"));
            }
            if (!overrides.forcedAcceptedAssociations().contains(claim.id())
                    && claim.status() == ClaimStatus.REJECTED) {
                return Optional.of(
                        new ProvenanceRef(claim.id(), SourceKind.ASSOCIATION_CLAIM, "REJECTED_ASSUMPTION"));
            }
        }
        return Optional.empty();
    }

    private static List<RelationClaim> applyRelationPrecedence(
            List<RelationClaim> relationClaims,
            Set<String> assumedRelations,
            ClaimOverrides overrides) {
        return relationClaims.stream()
                .map(c -> {
                    if (overrides.forcedRejectedRelations().contains(c.id())) {
                        return c.withStatus(ClaimStatus.REJECTED);
                    }
                    if (overrides.forcedAcceptedRelations().contains(c.id())) {
                        return c.withStatus(ClaimStatus.ACCEPTED);
                    }
                    if (c.status() == ClaimStatus.REJECTED) {
                        return c;
                    }
                    if (assumedRelations.contains(c.id())) {
                        return c.withStatus(ClaimStatus.ACCEPTED);
                    }
                    return c;
                })
                .toList();
    }

    private static List<AssociationClaim> applyAssociationPrecedence(
            List<AssociationClaim> associationClaims,
            Set<String> assumedAssociations,
            ClaimOverrides overrides) {
        return associationClaims.stream()
                .map(c -> {
                    if (overrides.forcedRejectedAssociations().contains(c.id())) {
                        return c.withStatus(ClaimStatus.REJECTED);
                    }
                    if (overrides.forcedAcceptedAssociations().contains(c.id())) {
                        return c.withStatus(ClaimStatus.ACCEPTED);
                    }
                    if (c.status() == ClaimStatus.REJECTED) {
                        return c;
                    }
                    if (assumedAssociations.contains(c.id())) {
                        return c.withStatus(ClaimStatus.ACCEPTED);
                    }
                    return c;
                })
                .toList();
    }
}
