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
import com.iohaus.asuka.excavation.AssociationClaim;
import com.iohaus.asuka.excavation.ConflictSet;
import com.iohaus.asuka.excavation.Context;
import com.iohaus.asuka.excavation.DatedSample;
import com.iohaus.asuka.excavation.FieldNote;
import com.iohaus.asuka.excavation.Find;
import com.iohaus.asuka.excavation.ImpliedBound;
import com.iohaus.asuka.excavation.Interpretation;
import com.iohaus.asuka.excavation.InterpretationOutcome;
import com.iohaus.asuka.excavation.InvestigationCandidate;
import com.iohaus.asuka.excavation.RelationClaim;
import com.iohaus.asuka.store.AnalysisRunResult;
import com.iohaus.asuka.store.AnalysisRunStore;
import com.iohaus.asuka.store.AnalysisRunSummary;
import com.iohaus.asuka.store.ExcavationSnapshot;
import com.iohaus.asuka.store.ExcavationStore;
import com.iohaus.asuka.store.StoreException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.locks.ReentrantLock;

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
    private final ConcurrentHashMap<String, ReentrantLock> excavationLocks = new ConcurrentHashMap<>();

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
        if (excavationId == null || excavationId.isBlank()) {
            throw new IllegalArgumentException("excavationId must not be blank");
        }
        ReentrantLock lock = excavationLocks.computeIfAbsent(excavationId, ignored -> new ReentrantLock());
        lock.lock();
        try {
            ExcavationSnapshot snapshot = excavationStore.loadExcavation(excavationId)
                    .orElseThrow(() -> new StoreException("Excavation not found: " + excavationId));

            AnalysisRunResult computed = evaluateInMemory(snapshot, triggerDescription, protocol);
            return analysisRunStore.persistRun(computed, snapshot);
        } finally {
            lock.unlock();
        }
    }

    public String computeInputFingerprint(ExcavationSnapshot snapshot, StnProtocol protocol) {
        Objects.requireNonNull(snapshot, "snapshot must not be null");
        Objects.requireNonNull(protocol, "protocol must not be null");
        StringBuilder sb = new StringBuilder(1024);
        sb.append("v=").append(ALGORITHM_VERSION)
                .append("|eps=").append(protocol.precedenceEpsilon())
                .append("|abuts=").append(protocol.abutsConstrains())
                .append("|exc=").append(snapshot.excavation().id());

        snapshot.contexts().stream()
                .sorted(Comparator.comparing(Context::id))
                .forEach(c -> sb.append("|ctx:").append(c.id()).append(':').append(c.code())
                        .append(':').append(c.trench()).append(':').append(c.contextType()));

        snapshot.fieldNotes().stream()
                .sorted(Comparator.comparing(FieldNote::id))
                .forEach(n -> sb.append("|note:").append(n.id()).append(':').append(n.contextId())
                        .append(':').append(n.author()).append(':').append(n.recordedAt())
                        .append(':').append(n.text()));

        snapshot.finds().stream()
                .sorted(Comparator.comparing(Find::id))
                .forEach(f -> sb.append("|find:").append(f.id()).append(':').append(f.contextId())
                        .append(':').append(f.code()).append(':').append(f.isDatable()));

        snapshot.datedSamples().stream()
                .sorted(Comparator.comparing(DatedSample::id))
                .forEach(s -> sb.append("|smp:").append(s.id()).append(':').append(s.findId())
                        .append(':').append(s.labCode().orElse("")).append(':').append(s.rawMeasurement().orElse(""))
                        .append(':').append(s.hullEarliest()).append(':').append(s.hullLatest())
                        .append(':').append(s.isConservativeHull()).append(':').append(s.confidenceLevel()));

        snapshot.relationClaims().stream()
                .sorted(Comparator.comparing(RelationClaim::id))
                .forEach(r -> sb.append("|rel:").append(r.id()).append(':').append(r.fromContextId())
                        .append(':').append(r.toContextId()).append(':').append(r.relationType().name())
                        .append(':').append(r.status().name()).append(':').append(r.confidence().name())
                        .append(':').append(r.noteId().orElse("")).append(':').append(r.sourceQuote()));

        snapshot.associationClaims().stream()
                .sorted(Comparator.comparing(AssociationClaim::id))
                .forEach(a -> sb.append("|assoc:").append(a.id()).append(':').append(a.sampleId())
                        .append(':').append(a.contextId()).append(':').append(a.stage().name())
                        .append(':').append(a.associationRole().name()).append(':').append(a.constraintType().name())
                        .append(':').append(a.status().name()).append(':').append(a.confidence().name())
                        .append(':').append(a.noteId().orElse("")).append(':').append(a.sourceQuote()));

        snapshot.interpretations().stream()
                .sorted(Comparator.comparing(Interpretation::id))
                .forEach(i -> sb.append("|interp:").append(i.id()).append(':').append(i.hypothesisGroup())
                        .append(":r=").append(String.join(",", i.assumedRelationIds()))
                        .append(":a=").append(String.join(",", i.assumedAssociationIds())));

        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] digest = md.digest(sb.toString().getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }

    public AnalysisRunResult evaluateInMemory(
            ExcavationSnapshot snapshot,
            String triggerDescription,
            StnProtocol protocol) {
        Objects.requireNonNull(snapshot, "snapshot must not be null");
        Objects.requireNonNull(triggerDescription, "triggerDescription must not be null");
        Objects.requireNonNull(protocol, "protocol must not be null");

        String inputFingerprint = computeInputFingerprint(snapshot, protocol);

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
                    Optional.empty(),
                    inputFingerprint);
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
                Optional.empty(),
                inputFingerprint);
        return new AnalysisRunResult(summary, List.<ImpliedBound>of(), Optional.of(conflict), outcomes, List.of());
    }
}
