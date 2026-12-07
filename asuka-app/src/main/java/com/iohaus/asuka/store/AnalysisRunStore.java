package com.iohaus.asuka.store;

import ai.relatedb.Database;
import com.iohaus.asuka.excavation.ConflictKind;
import com.iohaus.asuka.excavation.ConflictMinimality;
import com.iohaus.asuka.excavation.ConflictSet;
import com.iohaus.asuka.excavation.ConflictWitnessEdge;
import com.iohaus.asuka.excavation.ImpliedBound;
import com.iohaus.asuka.excavation.InterpretationOutcome;
import com.iohaus.asuka.excavation.InterpretationStatus;
import com.iohaus.asuka.excavation.InvestigationActionType;
import com.iohaus.asuka.excavation.InvestigationCandidate;
import com.iohaus.asuka.excavation.LifecycleStage;
import com.iohaus.asuka.excavation.OutcomeBranch;
import com.iohaus.asuka.excavation.ProvenanceRef;
import com.iohaus.asuka.excavation.SourceKind;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

public final class AnalysisRunStore {

    private static final TypeReference<List<ProvenanceRef>> PROVENANCE_LIST_TYPE = new TypeReference<>() {
    };
    private static final TypeReference<List<ConflictWitnessEdge>> WITNESS_LIST_TYPE = new TypeReference<>() {
    };
    private static final TypeReference<List<OutcomeBranch>> BRANCH_LIST_TYPE = new TypeReference<>() {
    };
    private static final TypeReference<List<ImpliedBound>> BOUND_LIST_TYPE = new TypeReference<>() {
    };

    private final RelateStore relateStore;
    private final JsonMapper jsonMapper;

    public AnalysisRunStore(RelateStore relateStore, JsonMapper jsonMapper) {
        this.relateStore = Objects.requireNonNull(relateStore, "relateStore must not be null");
        this.jsonMapper = Objects.requireNonNull(jsonMapper, "jsonMapper must not be null");
    }

    public AnalysisRunResult persistRun(AnalysisRunResult result) {
        return persistRun(result, null);
    }

    public AnalysisRunResult persistRun(AnalysisRunResult result, ExcavationSnapshot inputSnapshot) {
        Objects.requireNonNull(result, "result must not be null");
        String inputSnapshotJson = inputSnapshot == null ? "" : jsonMapper.writeValueAsString(inputSnapshot);
        return relateStore.writeTransaction(conn -> {
            AnalysisRunSummary run = result.run();
            String excId = run.excavationId();
            Optional<String> previousRunId = findLatestRunId(conn, excId);

            conn.query(
                    """
                    MATCH (e:Excavation {id: $excId})
                    CREATE (r:AnalysisRun {
                        id: $id, excavationId: $excId, createdAt: $createdAt, triggerDescription: $trigger,
                        isFeasible: $isFeasible, algorithmVersion: $algoVersion,
                        inputFingerprint: $inputFingerprint, inputSnapshotJson: $inputSnapshotJson
                    })
                    CREATE (e)-[:HAS_ANALYSIS_RUN]->(r)
                    """,
                    Map.of(
                            "excId", excId,
                            "id", run.id(),
                            "createdAt", run.createdAt(),
                            "trigger", run.triggerDescription(),
                            "isFeasible", run.isFeasible(),
                            "algoVersion", run.algorithmVersion(),
                            "inputFingerprint", run.inputFingerprint(),
                            "inputSnapshotJson", inputSnapshotJson));

            if (previousRunId.isPresent()) {
                conn.query(
                        """
                        MATCH (curr:AnalysisRun {id: $currId}), (prev:AnalysisRun {id: $prevId})
                        CREATE (curr)-[:SUPERSEDES]->(prev)
                        """,
                        Map.of("currId", run.id(), "prevId", previousRunId.get()));
            }

            for (ImpliedBound bound : result.impliedBounds()) {
                String boundId = run.id() + "::" + bound.contextId() + "::" + bound.stage().name();
                conn.query(
                        """
                        MATCH (r:AnalysisRun {id: $runId}), (ev:LifecycleEvent {id: $eventId, excavationId: $excId})
                        CREATE (b:ImpliedBound {
                            id: $boundId,
                            earliestStart: $earliestStart,
                            latestStart: $latestStart,
                            earliestEnd: $earliestEnd,
                            latestEnd: $latestEnd,
                            widthYears: $widthYears
                        })
                        CREATE (r)-[:COMPUTED_BOUND]->(b)
                        CREATE (b)-[:FOR_EVENT]->(ev)
                        """,
                        Map.of(
                                "excId", excId,
                                "runId", run.id(),
                                "eventId", ExcavationStore.eventId(excId, bound.contextId(), bound.stage()),
                                "boundId", boundId,
                                "earliestStart", bound.earliestStart(),
                                "latestStart", bound.latestStart(),
                                "earliestEnd", bound.earliestEnd(),
                                "latestEnd", bound.latestEnd(),
                                "widthYears", bound.widthYears()));
            }

            Optional<ConflictSet> persistedBaseConflict = result.conflictSet()
                    .map(cs -> persistConflictSet(conn, excId, run.id(), cs, true));

            List<InterpretationOutcome> persistedOutcomes = new ArrayList<>(result.interpretationOutcomes().size());
            for (InterpretationOutcome outcome : result.interpretationOutcomes()) {
                Optional<ConflictSet> persistedInterpConflict = outcome.conflictSet()
                        .map(cs -> persistConflictSet(conn, excId, run.id() + "::" + outcome.interpretationId(), cs, false));
                String conflictId = persistedInterpConflict.map(ConflictSet::id).orElse("");
                String boundsJson = jsonMapper.writeValueAsString(outcome.impliedBounds());
                conn.query(
                        """
                        MATCH (r:AnalysisRun {id: $runId}), (i:Interpretation {id: $interpId, excavationId: $excId})
                        CREATE (r)-[:EVALUATED {status: $status, conflictSetId: $conflictSetId, impliedBoundsJson: $impliedBoundsJson}]->(i)
                        """,
                        Map.of(
                                "excId", excId,
                                "runId", run.id(),
                                "interpId", outcome.interpretationId(),
                                "status", outcome.status().name(),
                                "conflictSetId", conflictId,
                                "impliedBoundsJson", boundsJson));
                persistedOutcomes.add(new InterpretationOutcome(
                        outcome.interpretationId(),
                        outcome.status(),
                        persistedInterpConflict,
                        outcome.impliedBounds()));
            }

            for (InvestigationCandidate candidate : result.rankedInvestigations()) {
                String candId = run.id() + "::cand::" + candidate.targetId();
                String decisionTreeJson = jsonMapper.writeValueAsString(candidate.decisionTree());
                String targetMatch = candidate.actionType() == InvestigationActionType.DATE_UNDATED_FIND
                        ? "MATCH (r:AnalysisRun {id: $runId}), (t:Find {id: $targetId, excavationId: $excId})"
                        : "MATCH (r:AnalysisRun {id: $runId}), (t:RelationClaim {id: $targetId, excavationId: $excId})";
                Map<String, Object> candParams = new LinkedHashMap<>();
                candParams.put("excId", excId);
                candParams.put("runId", run.id());
                candParams.put("targetId", candidate.targetId());
                candParams.put("candId", candId);
                candParams.put("targetLabel", candidate.targetLabel());
                candParams.put("actionType", candidate.actionType().name());
                candParams.put("minEliminated", candidate.minEliminated());
                candParams.put("avgEliminated", candidate.avgEliminated());
                candParams.put("decisionTreeJson", decisionTreeJson);
                conn.query(
                        targetMatch + """
                                CREATE (c:InvestigationCandidate {
                                    id: $candId,
                                    targetLabel: $targetLabel,
                                    actionType: $actionType,
                                    minEliminated: $minEliminated,
                                    avgEliminated: $avgEliminated,
                                    decisionTreeJson: $decisionTreeJson
                                })
                                CREATE (r)-[:RANKED_NEXT]->(c)
                                CREATE (c)-[:TARGETS]->(t)
                                """,
                        candParams);
            }

            AnalysisRunSummary savedSummary = new AnalysisRunSummary(
                    run.id(),
                    run.excavationId(),
                    run.createdAt(),
                    run.triggerDescription(),
                    run.isFeasible(),
                    run.algorithmVersion(),
                    previousRunId,
                    run.inputFingerprint());
            return new AnalysisRunResult(
                    savedSummary,
                    result.impliedBounds(),
                    persistedBaseConflict,
                    persistedOutcomes,
                    result.rankedInvestigations());
        });
    }

    public List<AnalysisRunSummary> listRuns(String excavationId) {
        if (excavationId == null || excavationId.isBlank()) {
            throw new IllegalArgumentException("excavationId must not be blank");
        }
        return relateStore.read(conn -> {
            Database.Result res = conn.query(
                    """
                    MATCH (e:Excavation {id: $excId})-[:HAS_ANALYSIS_RUN]->(r:AnalysisRun)
                    OPTIONAL MATCH (r)-[:SUPERSEDES]->(prev:AnalysisRun)
                    RETURN r.id, r.createdAt, r.triggerDescription, r.isFeasible, r.algorithmVersion, prev.id, r.inputFingerprint
                    ORDER BY r.createdAt DESC, r.id DESC
                    """,
                    Map.of("excId", excavationId));
            List<AnalysisRunSummary> runs = new ArrayList<>(res.rows().size());
            for (List<Object> row : res.rows()) {
                runs.add(new AnalysisRunSummary(
                        ExcavationStore.asString(row.get(0)),
                        excavationId,
                        ExcavationStore.asString(row.get(1)),
                        ExcavationStore.asString(row.get(2)),
                        ExcavationStore.asBoolean(row.get(3)),
                        ExcavationStore.asString(row.get(4)),
                        ExcavationStore.optionalNonBlank(row.get(5)),
                        ExcavationStore.asString(row.get(6))));
            }
            return List.copyOf(runs);
        });
    }

    public Optional<AnalysisRunResult> loadLatestRun(String excavationId) {
        if (excavationId == null || excavationId.isBlank()) {
            throw new IllegalArgumentException("excavationId must not be blank");
        }
        return relateStore.read(conn -> findLatestRunId(conn, excavationId)
                .flatMap(runId -> loadRun(conn, runId)));
    }

    public Optional<AnalysisRunResult> loadRun(String runId) {
        if (runId == null || runId.isBlank()) {
            throw new IllegalArgumentException("runId must not be blank");
        }
        return relateStore.read(conn -> loadRun(conn, runId));
    }

    public Optional<AnalysisRunResult> loadRunContainingConflict(String excavationId, String conflictSetId) {
        if (excavationId == null || excavationId.isBlank()) {
            throw new IllegalArgumentException("excavationId must not be blank");
        }
        if (conflictSetId == null || conflictSetId.isBlank()) {
            throw new IllegalArgumentException("conflictSetId must not be blank");
        }
        return relateStore.read(conn -> {
            Database.Result base = conn.query(
                    """
                    MATCH (:Excavation {id: $excId})-[:HAS_ANALYSIS_RUN]->(r:AnalysisRun)
                          -[:FOUND_CONFLICT]->(cs:ConflictSet {id: $conflictSetId})
                    RETURN r.id
                    LIMIT 1
                    """,
                    Map.of("excId", excavationId, "conflictSetId", conflictSetId));
            if (!base.rows().isEmpty()) {
                return loadRun(conn, ExcavationStore.asString(base.rows().getFirst().getFirst()));
            }
            Database.Result interpreted = conn.query(
                    """
                    MATCH (:Excavation {id: $excId})-[:HAS_ANALYSIS_RUN]->(r:AnalysisRun)
                          -[evaluation:EVALUATED]->(:Interpretation)
                    WHERE evaluation.conflictSetId = $conflictSetId
                    RETURN r.id
                    ORDER BY r.createdAt DESC, r.id DESC
                    LIMIT 1
                    """,
                    Map.of("excId", excavationId, "conflictSetId", conflictSetId));
            if (interpreted.rows().isEmpty()) {
                return Optional.empty();
            }
            return loadRun(conn, ExcavationStore.asString(interpreted.rows().getFirst().getFirst()));
        });
    }

    private Optional<AnalysisRunResult> loadRun(Database.Connection conn, String runId) {
        Database.Result runRes = conn.query(
                """
                MATCH (e:Excavation)-[:HAS_ANALYSIS_RUN]->(r:AnalysisRun {id: $runId})
                OPTIONAL MATCH (r)-[:SUPERSEDES]->(prev:AnalysisRun)
                RETURN e.id, r.id, r.createdAt, r.triggerDescription, r.isFeasible,
                       r.algorithmVersion, prev.id, r.inputFingerprint
                LIMIT 1
                """,
                Map.of("runId", runId));
        if (runRes.rows().isEmpty()) {
            return Optional.empty();
        }
        List<Object> runRow = runRes.rows().getFirst();
        String excavationId = ExcavationStore.asString(runRow.get(0));
        AnalysisRunSummary summary = new AnalysisRunSummary(
                ExcavationStore.asString(runRow.get(1)),
                excavationId,
                ExcavationStore.asString(runRow.get(2)),
                ExcavationStore.asString(runRow.get(3)),
                ExcavationStore.asBoolean(runRow.get(4)),
                ExcavationStore.asString(runRow.get(5)),
                ExcavationStore.optionalNonBlank(runRow.get(6)),
                ExcavationStore.asString(runRow.get(7)));

        List<ImpliedBound> bounds = loadImpliedBounds(conn, runId);
        Optional<ConflictSet> baseConflict = loadRunBaseConflict(conn, runId);
        List<InterpretationOutcome> outcomes = loadInterpretationOutcomes(conn, runId);
        List<InvestigationCandidate> candidates = loadInvestigationCandidates(conn, runId);
        return Optional.of(new AnalysisRunResult(summary, bounds, baseConflict, outcomes, candidates));
    }

    public List<BoundDiffRow> diffBoundsAgainstPrevious(String runId) {
        if (runId == null || runId.isBlank()) {
            throw new IllegalArgumentException("runId must not be blank");
        }
        return relateStore.read(conn -> {
            Database.Result res = conn.query(
                    """
                    MATCH (curr:AnalysisRun {id: $runId})-[:SUPERSEDES]->(prev:AnalysisRun)
                    MATCH (curr)-[:COMPUTED_BOUND]->(cb:ImpliedBound)-[:FOR_EVENT]->(ev:LifecycleEvent)<-[:HAS_EVENT]-(c:Context)
                    MATCH (prev)-[:COMPUTED_BOUND]->(pb:ImpliedBound)-[:FOR_EVENT]->(ev)
                    WHERE cb.earliestStart <> pb.earliestStart OR cb.latestEnd <> pb.latestEnd
                    RETURN c.code, c.trench, ev.stage,
                           pb.earliestStart, pb.latestEnd,
                           cb.earliestStart, cb.latestEnd,
                           pb.widthYears, cb.widthYears
                    ORDER BY c.code, ev.stage
                    """,
                    Map.of("runId", runId));
            List<BoundDiffRow> diffs = new ArrayList<>(res.rows().size());
            for (List<Object> row : res.rows()) {
                long beforeWidth = ExcavationStore.asLong(row.get(7));
                long afterWidth = ExcavationStore.asLong(row.get(8));
                long yearsTightened = (beforeWidth == Long.MAX_VALUE || afterWidth == Long.MAX_VALUE)
                        ? 0L
                        : beforeWidth - afterWidth;
                diffs.add(new BoundDiffRow(
                        ExcavationStore.asString(row.get(0)),
                        ExcavationStore.asString(row.get(1)),
                        LifecycleStage.valueOf(ExcavationStore.asString(row.get(2))),
                        ExcavationStore.asLong(row.get(3)),
                        ExcavationStore.asLong(row.get(4)),
                        ExcavationStore.asLong(row.get(5)),
                        ExcavationStore.asLong(row.get(6)),
                        yearsTightened));
            }
            diffs.sort((a, b) -> Long.compare(Math.abs(b.yearsTightened()), Math.abs(a.yearsTightened())));
            return List.copyOf(diffs);
        });
    }

    private Optional<String> findLatestRunId(Database.Connection conn, String excavationId) {
        Database.Result res = conn.query(
                """
                MATCH (:Excavation {id: $excId})-[:HAS_ANALYSIS_RUN]->(r:AnalysisRun)
                WHERE NOT (:AnalysisRun)-[:SUPERSEDES]->(r)
                RETURN r.id
                ORDER BY r.createdAt DESC, r.id DESC
                LIMIT 1
                """,
                Map.of("excId", excavationId));
        if (res.rows().isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(ExcavationStore.asString(res.rows().getFirst().getFirst()));
    }

    public Optional<ExcavationSnapshot> loadRunInputSnapshot(String runId) {
        if (runId == null || runId.isBlank()) {
            throw new IllegalArgumentException("runId must not be blank");
        }
        return relateStore.read(conn -> {
            Database.Result res = conn.query(
                    """
                    MATCH (r:AnalysisRun {id: $runId})
                    RETURN r.inputSnapshotJson LIMIT 1
                    """,
                    Map.of("runId", runId));
            if (res.rows().isEmpty()) {
                return Optional.empty();
            }
            String json = ExcavationStore.asString(res.rows().getFirst().getFirst());
            if (json.isBlank()) {
                return Optional.empty();
            }
            return Optional.of(jsonMapper.readValue(json, ExcavationSnapshot.class));
        });
    }

    private ConflictSet persistConflictSet(
            Database.Connection conn,
            String excavationId,
            String runPrefix,
            ConflictSet conflictSet,
            boolean linkToRun) {
        String persistedId = runPrefix + "::" + conflictSet.id();
        String involvedClaimsJson = jsonMapper.writeValueAsString(conflictSet.involvedClaims());
        String witnessCycleJson = jsonMapper.writeValueAsString(conflictSet.witnessCycle());
        conn.query(
                """
                CREATE (:ConflictSet {
                    id: $id, excavationId: $excId, minimality: $minimality, kind: $kind, summary: $summary,
                    involvedClaimsJson: $involvedClaimsJson, witnessCycleJson: $witnessCycleJson
                })
                """,
                Map.of(
                        "id", persistedId,
                        "excId", excavationId,
                        "minimality", conflictSet.minimality().name(),
                        "kind", conflictSet.kind().name(),
                        "summary", conflictSet.summary(),
                        "involvedClaimsJson", involvedClaimsJson,
                        "witnessCycleJson", witnessCycleJson));

        if (linkToRun) {
            conn.query(
                    """
                    MATCH (r:AnalysisRun {id: $runId}), (cs:ConflictSet {id: $csId})
                    CREATE (r)-[:FOUND_CONFLICT]->(cs)
                    """,
                    Map.of("runId", runPrefix, "csId", persistedId));
        }

        for (ProvenanceRef ref : conflictSet.involvedClaims()) {
            if (ref.sourceKind() == SourceKind.RELATION_CLAIM) {
                conn.query(
                        """
                        MATCH (cs:ConflictSet {id: $csId}), (r:RelationClaim {id: $claimId, excavationId: $excId})
                        CREATE (cs)-[:INVOLVES_RELATION]->(r)
                        """,
                        Map.of("excId", excavationId, "csId", persistedId, "claimId", ref.sourceNodeId()));
            } else if (ref.sourceKind() == SourceKind.ASSOCIATION_CLAIM) {
                conn.query(
                        """
                        MATCH (cs:ConflictSet {id: $csId}), (a:AssociationClaim {id: $claimId, excavationId: $excId})
                        CREATE (cs)-[:INVOLVES_ASSOCIATION]->(a)
                        """,
                        Map.of("excId", excavationId, "csId", persistedId, "claimId", ref.sourceNodeId()));
            }
        }

        return new ConflictSet(
                persistedId,
                conflictSet.minimality(),
                conflictSet.kind(),
                conflictSet.involvedClaims(),
                conflictSet.summary(),
                conflictSet.witnessCycle());
    }

    private List<ImpliedBound> loadImpliedBounds(Database.Connection conn, String runId) {
        Database.Result res = conn.query(
                """
                MATCH (:AnalysisRun {id: $runId})-[:COMPUTED_BOUND]->(b:ImpliedBound)-[:FOR_EVENT]->(ev:LifecycleEvent)<-[:HAS_EVENT]-(c:Context)
                RETURN c.id, ev.stage, b.earliestStart, b.latestStart, b.earliestEnd, b.latestEnd, b.widthYears
                ORDER BY c.id, ev.stage
                """,
                Map.of("runId", runId));
        List<ImpliedBound> bounds = new ArrayList<>(res.rows().size());
        for (List<Object> row : res.rows()) {
            bounds.add(new ImpliedBound(
                    ExcavationStore.asString(row.get(0)),
                    LifecycleStage.valueOf(ExcavationStore.asString(row.get(1))),
                    ExcavationStore.asLong(row.get(2)),
                    ExcavationStore.asLong(row.get(3)),
                    ExcavationStore.asLong(row.get(4)),
                    ExcavationStore.asLong(row.get(5)),
                    ExcavationStore.asLong(row.get(6))));
        }
        return List.copyOf(bounds);
    }

    private Optional<ConflictSet> loadRunBaseConflict(Database.Connection conn, String runId) {
        Database.Result res = conn.query(
                """
                MATCH (:AnalysisRun {id: $runId})-[:FOUND_CONFLICT]->(cs:ConflictSet)
                RETURN cs.id, cs.minimality, cs.kind, cs.summary, cs.involvedClaimsJson, cs.witnessCycleJson
                LIMIT 1
                """,
                Map.of("runId", runId));
        if (res.rows().isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(parseConflictSetRow(conn, res.rows().getFirst()));
    }

    private Optional<ConflictSet> loadConflictSetById(Database.Connection conn, String conflictSetId) {
        Database.Result res = conn.query(
                """
                MATCH (cs:ConflictSet {id: $csId})
                RETURN cs.id, cs.minimality, cs.kind, cs.summary, cs.involvedClaimsJson, cs.witnessCycleJson
                LIMIT 1
                """,
                Map.of("csId", conflictSetId));
        if (res.rows().isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(parseConflictSetRow(conn, res.rows().getFirst()));
    }

    private ConflictSet parseConflictSetRow(Database.Connection conn, List<Object> row) {
        String conflictSetId = ExcavationStore.asString(row.get(0));
        String involvedJson = ExcavationStore.asString(row.get(4));
        String witnessJson = ExcavationStore.asString(row.get(5));
        List<ProvenanceRef> involved = involvedJson.isBlank()
                ? loadInvolvedClaimsFromEdges(conn, conflictSetId)
                : jsonMapper.readValue(involvedJson, PROVENANCE_LIST_TYPE);
        List<ConflictWitnessEdge> witness = witnessJson.isBlank()
                ? List.of()
                : jsonMapper.readValue(witnessJson, WITNESS_LIST_TYPE);
        return new ConflictSet(
                conflictSetId,
                ConflictMinimality.valueOf(ExcavationStore.asString(row.get(1))),
                ConflictKind.valueOf(ExcavationStore.asString(row.get(2))),
                involved,
                ExcavationStore.asString(row.get(3)),
                witness);
    }

    private static List<ProvenanceRef> loadInvolvedClaimsFromEdges(Database.Connection conn, String conflictSetId) {
        List<ProvenanceRef> refs = new ArrayList<>();
        Database.Result rels = conn.query(
                """
                MATCH (:ConflictSet {id: $csId})-[:INVOLVES_RELATION]->(r:RelationClaim)
                RETURN r.id, r.relationType
                ORDER BY r.id
                """,
                Map.of("csId", conflictSetId));
        for (List<Object> row : rels.rows()) {
            refs.add(new ProvenanceRef(
                    ExcavationStore.asString(row.get(0)),
                    SourceKind.RELATION_CLAIM,
                    ExcavationStore.asString(row.get(1))));
        }
        Database.Result assocs = conn.query(
                """
                MATCH (:ConflictSet {id: $csId})-[:INVOLVES_ASSOCIATION]->(a:AssociationClaim)
                RETURN a.id, a.constraintType
                ORDER BY a.id
                """,
                Map.of("csId", conflictSetId));
        for (List<Object> row : assocs.rows()) {
            refs.add(new ProvenanceRef(
                    ExcavationStore.asString(row.get(0)),
                    SourceKind.ASSOCIATION_CLAIM,
                    ExcavationStore.asString(row.get(1))));
        }
        return List.copyOf(refs);
    }

    private List<InterpretationOutcome> loadInterpretationOutcomes(Database.Connection conn, String runId) {
        Database.Result res = conn.query(
                """
                MATCH (:AnalysisRun {id: $runId})-[ev:EVALUATED]->(i:Interpretation)
                RETURN i.id, ev.status, ev.conflictSetId, ev.impliedBoundsJson
                ORDER BY i.id
                """,
                Map.of("runId", runId));
        List<InterpretationOutcome> outcomes = new ArrayList<>(res.rows().size());
        for (List<Object> row : res.rows()) {
            String conflictId = ExcavationStore.asString(row.get(2));
            Optional<ConflictSet> cs = conflictId.isBlank()
                    ? Optional.empty()
                    : loadConflictSetById(conn, conflictId);
            String boundsJson = ExcavationStore.asString(row.get(3));
            List<ImpliedBound> bounds = boundsJson.isBlank()
                    ? List.of()
                    : jsonMapper.readValue(boundsJson, BOUND_LIST_TYPE);
            outcomes.add(new InterpretationOutcome(
                    ExcavationStore.asString(row.get(0)),
                    InterpretationStatus.valueOf(ExcavationStore.asString(row.get(1))),
                    cs,
                    bounds));
        }
        return List.copyOf(outcomes);
    }

    private List<InvestigationCandidate> loadInvestigationCandidates(Database.Connection conn, String runId) {
        Database.Result res = conn.query(
                """
                MATCH (:AnalysisRun {id: $runId})-[:RANKED_NEXT]->(c:InvestigationCandidate)-[:TARGETS]->(t)
                RETURN t.id, c.targetLabel, c.actionType, c.minEliminated, c.avgEliminated, c.decisionTreeJson
                ORDER BY c.minEliminated DESC, c.avgEliminated DESC, t.id ASC
                """,
                Map.of("runId", runId));
        List<InvestigationCandidate> candidates = new ArrayList<>(res.rows().size());
        for (List<Object> row : res.rows()) {
            String targetId = ExcavationStore.asString(row.get(0));
            String targetLabel = ExcavationStore.asString(row.get(1));
            String treeJson = ExcavationStore.asString(row.get(5));
            List<OutcomeBranch> branches = treeJson.isBlank()
                    ? List.of()
                    : jsonMapper.readValue(treeJson, BRANCH_LIST_TYPE);
            candidates.add(new InvestigationCandidate(
                    targetId,
                    targetLabel.isBlank() ? targetId : targetLabel,
                    InvestigationActionType.valueOf(ExcavationStore.asString(row.get(2))),
                    (int) ExcavationStore.asLong(row.get(3)),
                    ExcavationStore.asDouble(row.get(4)),
                    Optional.empty(),
                    branches));
        }
        return List.copyOf(candidates);
    }
}
