package com.iohaus.asuka;

import com.iohaus.asuka.engine.BellmanFordSolver;
import com.iohaus.asuka.engine.BoundsComputer;
import com.iohaus.asuka.engine.FeasibilityResult;
import com.iohaus.asuka.engine.ImpliedBoundsResult;
import com.iohaus.asuka.engine.InterpretationEvaluator;
import com.iohaus.asuka.engine.NextInvestigationRanker;
import com.iohaus.asuka.engine.QuickXplainConflictFinder;
import com.iohaus.asuka.engine.StnGraph;
import com.iohaus.asuka.engine.StnGraphBuilder;
import com.iohaus.asuka.engine.StnProtocol;
import com.iohaus.asuka.excavation.ConflictSet;
import com.iohaus.asuka.excavation.ImpliedBound;
import com.iohaus.asuka.excavation.InterpretationOutcome;
import com.iohaus.asuka.excavation.InvestigationCandidate;
import com.iohaus.asuka.store.AnalysisRunResult;
import com.iohaus.asuka.store.AnalysisRunStore;
import com.iohaus.asuka.store.AnalysisRunSummary;
import com.iohaus.asuka.store.ExcavationSnapshot;
import com.iohaus.asuka.store.ExcavationStore;
import com.iohaus.asuka.store.StoreException;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

public final class ExcavationAnalysis {

    public static final String ALGORITHM_VERSION = "asuka-stn-1.0";

    private final ExcavationStore excavationStore;
    private final AnalysisRunStore analysisRunStore;
    private final StnGraphBuilder graphBuilder;
    private final BellmanFordSolver solver;
    private final BoundsComputer boundsComputer;
    private final QuickXplainConflictFinder conflictFinder;
    private final InterpretationEvaluator interpretationEvaluator;
    private final NextInvestigationRanker investigationRanker;

    public ExcavationAnalysis(
            ExcavationStore excavationStore,
            AnalysisRunStore analysisRunStore,
            StnGraphBuilder graphBuilder,
            BellmanFordSolver solver,
            BoundsComputer boundsComputer,
            QuickXplainConflictFinder conflictFinder,
            InterpretationEvaluator interpretationEvaluator,
            NextInvestigationRanker investigationRanker) {
        this.excavationStore = Objects.requireNonNull(excavationStore, "excavationStore must not be null");
        this.analysisRunStore = Objects.requireNonNull(analysisRunStore, "analysisRunStore must not be null");
        this.graphBuilder = Objects.requireNonNull(graphBuilder, "graphBuilder must not be null");
        this.solver = Objects.requireNonNull(solver, "solver must not be null");
        this.boundsComputer = Objects.requireNonNull(boundsComputer, "boundsComputer must not be null");
        this.conflictFinder = Objects.requireNonNull(conflictFinder, "conflictFinder must not be null");
        this.interpretationEvaluator = Objects.requireNonNull(
                interpretationEvaluator, "interpretationEvaluator must not be null");
        this.investigationRanker = Objects.requireNonNull(investigationRanker, "investigationRanker must not be null");
    }

    public AnalysisRunResult run(String excavationId, String triggerDescription, StnProtocol protocol) {
        ExcavationSnapshot snapshot = excavationStore.loadExcavation(excavationId)
                .orElseThrow(() -> new StoreException("Excavation not found: " + excavationId));

        AnalysisRunResult computed = evaluateInMemory(snapshot, triggerDescription, protocol);
        return analysisRunStore.persistRun(computed);
    }

    public AnalysisRunResult evaluateInMemory(
            ExcavationSnapshot snapshot,
            String triggerDescription,
            StnProtocol protocol) {
        Objects.requireNonNull(snapshot, "snapshot must not be null");
        Objects.requireNonNull(triggerDescription, "triggerDescription must not be null");
        Objects.requireNonNull(protocol, "protocol must not be null");

        StnGraph baseGraph = graphBuilder.build(
                snapshot.contexts(),
                snapshot.relationClaims(),
                snapshot.associationClaims(),
                snapshot.datedSamples(),
                protocol);

        FeasibilityResult feasibility = solver.solve(baseGraph);
        String runId = "run-" + UUID.randomUUID();
        String createdAt = Instant.now().toString();

        if (feasibility instanceof FeasibilityResult.Consistent consistent) {
            ImpliedBoundsResult boundsResult = boundsComputer.compute(baseGraph, consistent.potentials());
            List<InterpretationOutcome> outcomes = interpretationEvaluator.evaluateAll(
                    snapshot.contexts(),
                    snapshot.relationClaims(),
                    snapshot.associationClaims(),
                    snapshot.datedSamples(),
                    snapshot.interpretations(),
                    protocol);
            List<InvestigationCandidate> ranked = investigationRanker.rank(
                    snapshot.contexts(),
                    snapshot.finds(),
                    snapshot.relationClaims(),
                    snapshot.associationClaims(),
                    snapshot.datedSamples(),
                    snapshot.interpretations(),
                    outcomes,
                    protocol,
                    Map.of());
            AnalysisRunSummary summary = new AnalysisRunSummary(
                    runId,
                    snapshot.excavation().id(),
                    createdAt,
                    triggerDescription,
                    true,
                    ALGORITHM_VERSION,
                    Optional.empty());
            return new AnalysisRunResult(summary, boundsResult.bounds(), Optional.empty(), outcomes, ranked);
        }

        ConflictSet conflict = conflictFinder.findMinimalConflict(baseGraph)
                .orElseThrow(() -> new IllegalStateException("Inconsistent STN produced no conflict set"));
        List<InterpretationOutcome> outcomes = interpretationEvaluator.evaluateAll(
                snapshot.contexts(),
                snapshot.relationClaims(),
                snapshot.associationClaims(),
                snapshot.datedSamples(),
                snapshot.interpretations(),
                protocol);
        AnalysisRunSummary summary = new AnalysisRunSummary(
                runId,
                snapshot.excavation().id(),
                createdAt,
                triggerDescription,
                false,
                ALGORITHM_VERSION,
                Optional.empty());
        return new AnalysisRunResult(summary, List.<ImpliedBound>of(), Optional.of(conflict), outcomes, List.of());
    }
}
