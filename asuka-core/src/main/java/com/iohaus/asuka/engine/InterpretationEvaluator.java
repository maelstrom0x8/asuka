package com.iohaus.asuka.engine;

import com.iohaus.asuka.excavation.AssociationClaim;
import com.iohaus.asuka.excavation.ClaimStatus;
import com.iohaus.asuka.excavation.ConflictSet;
import com.iohaus.asuka.excavation.Context;
import com.iohaus.asuka.excavation.DatedSample;
import com.iohaus.asuka.excavation.Interpretation;
import com.iohaus.asuka.excavation.InterpretationOutcome;
import com.iohaus.asuka.excavation.InterpretationStatus;
import com.iohaus.asuka.excavation.RelationClaim;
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
        Objects.requireNonNull(interpretations, "interpretations must not be null");

        List<Interpretation> sorted = interpretations.stream()
                .sorted(Comparator.comparing(Interpretation::id))
                .toList();

        List<InterpretationOutcome> outcomes = new ArrayList<>(sorted.size());
        for (Interpretation interpretation : sorted) {
            outcomes.add(evaluateOne(
                    contexts, relationClaims, associationClaims, datedSamples, interpretation, protocol));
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
        Objects.requireNonNull(interpretation, "interpretation must not be null");

        Set<String> assumedRelations = new HashSet<>(interpretation.assumedRelationIds());
        Set<String> assumedAssociations = new HashSet<>(interpretation.assumedAssociationIds());

        List<RelationClaim> effectiveRelations = relationClaims.stream()
                .map(c -> assumedRelations.contains(c.id()) ? c.withStatus(ClaimStatus.ACCEPTED) : c)
                .toList();

        List<AssociationClaim> effectiveAssociations = associationClaims.stream()
                .map(c -> assumedAssociations.contains(c.id()) ? c.withStatus(ClaimStatus.ACCEPTED) : c)
                .toList();

        StnGraph graph = graphBuilder.build(
                contexts, effectiveRelations, effectiveAssociations, datedSamples, protocol);
        FeasibilityResult result = solver.solve(graph);

        if (result instanceof FeasibilityResult.Consistent consistent) {
            ImpliedBoundsResult bounds = boundsComputer.compute(graph, consistent.potentials());
            return new InterpretationOutcome(
                    interpretation.id(),
                    InterpretationStatus.CONSISTENT_WITH_EVIDENCE,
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
}
