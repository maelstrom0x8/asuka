package com.iohaus.asuka.agent;

import com.iohaus.asuka.ExcavationAnalysis;
import com.iohaus.asuka.engine.StnProtocol;
import com.iohaus.asuka.engine.BoundsComputer;
import com.iohaus.asuka.engine.BellmanFordSolver;
import com.iohaus.asuka.engine.FeasibilityResult;
import com.iohaus.asuka.engine.StnGraph;
import com.iohaus.asuka.engine.StnGraphBuilder;
import com.iohaus.asuka.engine.TimePoint;
import com.iohaus.asuka.engine.EndpointKind;
import com.iohaus.asuka.excavation.AssociationClaim;
import com.iohaus.asuka.excavation.ClaimStatus;
import com.iohaus.asuka.excavation.ConfidenceLevel;
import com.iohaus.asuka.excavation.ConflictSet;
import com.iohaus.asuka.excavation.Context;
import com.iohaus.asuka.excavation.DatedSample;
import com.iohaus.asuka.excavation.FieldNote;
import com.iohaus.asuka.excavation.Find;
import com.iohaus.asuka.excavation.ImpliedBound;
import com.iohaus.asuka.excavation.TemporalArithmetic;
import com.iohaus.asuka.excavation.Interpretation;
import com.iohaus.asuka.excavation.InterpretationOutcome;
import com.iohaus.asuka.excavation.InvestigationCandidate;
import com.iohaus.asuka.excavation.LifecycleStage;
import com.iohaus.asuka.excavation.ProvenanceRef;
import com.iohaus.asuka.excavation.RelationClaim;
import com.iohaus.asuka.excavation.RelationType;
import com.iohaus.asuka.excavation.SourceKind;
import com.iohaus.asuka.excavation.UseLifecycleMode;
import com.iohaus.asuka.store.AnalysisRunResult;
import com.iohaus.asuka.store.AnalysisRunStore;
import com.iohaus.asuka.store.ExcavationSnapshot;
import com.iohaus.asuka.store.ExcavationStore;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Queue;
import java.util.Set;

public final class RelateContextService {

    private static final int MAX_TRAVERSAL_HOPS = 2;
    private static final int MAX_CONTEXT_ITEMS = 8;
    private static final int MAX_RELATION_ITEMS = 10;
    private static final int MAX_ASSOCIATION_ITEMS = 8;
    private static final int MAX_SAMPLE_ITEMS = 6;
    private static final int MAX_NOTE_ITEMS = 8;
    private static final int MAX_FIND_ITEMS = 6;

    private final ExcavationStore excavationStore;
    private final AnalysisRunStore analysisRunStore;
    private final ExcavationAnalysis excavationAnalysis;
    private final StnGraphBuilder graphBuilder = new StnGraphBuilder();
    private final BellmanFordSolver solver = new BellmanFordSolver();
    private final BoundsComputer boundsComputer = new BoundsComputer();

    public RelateContextService(
            ExcavationStore excavationStore,
            AnalysisRunStore analysisRunStore,
            ExcavationAnalysis excavationAnalysis) {
        this.excavationStore = Objects.requireNonNull(excavationStore, "excavationStore must not be null");
        this.analysisRunStore = Objects.requireNonNull(analysisRunStore, "analysisRunStore must not be null");
        this.excavationAnalysis = Objects.requireNonNull(excavationAnalysis, "excavationAnalysis must not be null");
    }

    public ContextBundles.GraphSchemaBundle inspectGraphSchema() {
        Map<String, String> statusSemantics = new LinkedHashMap<>();
        statusSemantics.put("ACCEPTED", "Enters deterministic STN solver if admissible and non-detached");
        statusSemantics.put("PROPOSED", "Draft awaiting human review; never enters STN solver");
        statusSemantics.put("DISPUTED", "Contested assertion excluded from base STN; ranked for re-verification");
        statusSemantics.put("REJECTED", "Explicitly rejected; cannot be reactivated by interpretation assumptions");
        return new ContextBundles.GraphSchemaBundle(
                List.of(
                        "Excavation", "Context", "LifecycleEvent", "FieldNote", "Find", "DatedSample",
                        "RelationClaim", "AssociationClaim", "Interpretation",
                        "AnalysisRun", "ImpliedBound", "ConflictSet", "InvestigationCandidate"),
                List.of(
                        "HAS_CONTEXT", "HAS_EVENT", "HAS_NOTE", "CONTAINS_FIND", "HAS_SAMPLE",
                        "FROM_CONTEXT", "TO_CONTEXT", "CITES_NOTE", "HAS_ASSOCIATION", "CONSTRAINS_EVENT",
                        "HAS_INTERPRETATION", "ASSUMES_RELATION", "ASSUMES_ASSOCIATION",
                        "HAS_ANALYSIS_RUN", "SUPERSEDES", "COMPUTED_BOUND", "FOR_EVENT",
                        "FOUND_CONFLICT", "INVOLVES_RELATION", "INVOLVES_ASSOCIATION",
                        "EVALUATED", "RANKED_NEXT", "TARGETS"),
                Map.copyOf(statusSemantics),
                List.of("SUSPECTED_INTRUSIVE", "SUSPECTED_RESIDUAL", "REJECTED"));
    }

    public ContextBundles.ChronologyExplanationBundle explainChronology(String excavationId, String contextId) {
        ExcavationSnapshot snapshot = loadSnapshot(excavationId);
        Context target = snapshot.contexts().stream()
                .filter(c -> c.id().equals(contextId))
                .findFirst()
                .orElseThrow(() -> new AgentGuardrailException(
                        "Context " + contextId + " not found in excavation " + excavationId));

        AnalysisRunResult latest = resolveLatestAnalysis(snapshot);
        Map<String, Context> ctxById = indexContexts(snapshot);
        Map<String, FieldNote> notesById = indexNotes(snapshot);
        Map<String, DatedSample> samplesById = indexSamples(snapshot);

        List<ImpliedBound> bounds = latest.impliedBounds().stream()
                .filter(b -> b.contextId().equals(contextId))
                .toList();

        List<ContextBundles.EvidenceItem> constraining = new ArrayList<>();
        List<ContextBundles.BoundPath> boundPaths = buildBoundPaths(snapshot, latest, contextId);
        Set<String> citedNoteIds = new LinkedHashSet<>();
        Set<String> directlyCitedNoteIds = new LinkedHashSet<>();
        Set<String> citedSampleIds = new LinkedHashSet<>();
        List<String> uncertainties = new ArrayList<>();

        for (RelationClaim rel : snapshot.relationClaims()) {
            if (!rel.fromContextId().equals(contextId) && !rel.toContextId().equals(contextId)) {
                continue;
            }
            String fromCode = codeOf(ctxById, rel.fromContextId());
            String toCode = codeOf(ctxById, rel.toContextId());
            if (emitsStnConstraint(rel, StnProtocol.DEFAULT)) {
                constraining.add(new ContextBundles.EvidenceItem(
                        rel.id(),
                        "RelationClaim",
                        ContextBundles.EpistemicLayer.ACCEPTED_ASSERTION,
                        fromCode + " -[" + rel.relationType().name() + "]-> " + toCode,
                        rel.status().name(),
                        rel.confidence().name(),
                        fromCode + " " + rel.relationType().name() + " " + toCode,
                        rel.sourceQuote(),
                        rel.noteId().orElse("")));
                rel.noteId().ifPresent(id -> { citedNoteIds.add(id); directlyCitedNoteIds.add(id); });
            } else if (rel.status() == ClaimStatus.ACCEPTED) {
                uncertainties.add(rel.id() + " (ACCEPTED, non-constraining under default STN protocol): "
                        + fromCode + " " + rel.relationType().name() + " " + toCode);
                rel.noteId().ifPresent(id -> { citedNoteIds.add(id); directlyCitedNoteIds.add(id); });
            } else {
                uncertainties.add(rel.id() + " (" + rel.status().name() + "): "
                        + fromCode + " " + rel.relationType().name() + " " + toCode);
            }
        }

        for (AssociationClaim assoc : snapshot.associationClaims()) {
            if (!assoc.contextId().equals(contextId)) {
                continue;
            }
            DatedSample sample = samplesById.get(assoc.sampleId());
            if (emitsStnConstraint(assoc, sample)) {
                constraining.add(new ContextBundles.EvidenceItem(
                        assoc.id(),
                        "AssociationClaim",
                        ContextBundles.EpistemicLayer.ACCEPTED_ASSERTION,
                        assoc.sampleId() + " -[" + assoc.constraintType().name() + "]-> "
                                + target.code() + "::" + assoc.stage().name(),
                        assoc.status().name(),
                        assoc.confidence().name(),
                        assoc.associationRole().name() + " (" + assoc.constraintType().name() + ")",
                        assoc.sourceQuote(),
                        assoc.noteId().orElse("")));
                assoc.noteId().ifPresent(id -> { citedNoteIds.add(id); directlyCitedNoteIds.add(id); });
                citedSampleIds.add(assoc.sampleId());
            } else if (assoc.isActiveConstraint()) {
                uncertainties.add(assoc.id() + " (ACCEPTED, non-constraining: sample " + assoc.sampleId()
                        + " has no admissible conservative hull)");
                assoc.noteId().ifPresent(id -> { citedNoteIds.add(id); directlyCitedNoteIds.add(id); });
                citedSampleIds.add(assoc.sampleId());
            } else {
                uncertainties.add(assoc.id() + " (" + assoc.status().name() + "/" + assoc.associationRole().name()
                        + ") is detached or not accepted");
            }
        }

        for (FieldNote note : snapshot.fieldNotes()) {
            if (note.contextId().equals(contextId)) {
                citedNoteIds.add(note.id());
            }
        }

        List<ContextBundles.EvidenceItem> observations = new ArrayList<>();
        for (String noteId : citedNoteIds) {
            FieldNote note = notesById.get(noteId);
            if (note != null) {
                observations.add(new ContextBundles.EvidenceItem(
                        note.id(),
                        "FieldNote",
                        directlyCitedNoteIds.contains(note.id())
                                ? ContextBundles.EpistemicLayer.OBSERVATION
                                : ContextBundles.EpistemicLayer.CONTEXTUAL_OBSERVATION,
                        codeOf(ctxById, note.contextId()) + (directlyCitedNoteIds.contains(note.id())
                                ? " -[:CITES_NOTE]-> " : " -[:HAS_NOTE]-> ") + note.id(),
                        directlyCitedNoteIds.contains(note.id()) ? "DIRECTLY_CITED" : "CONTEXT_ONLY",
                        "PRIMARY",
                        note.author() + " (" + note.recordedAt() + ")",
                        note.text(),
                        note.id()));
            }
        }

        List<ContextBundles.EvidenceItem> labRecords = new ArrayList<>();
        for (String sampleId : citedSampleIds) {
            DatedSample smp = samplesById.get(sampleId);
            if (smp != null) {
                String summary = smp.labCode().orElse(smp.calibrationMethod())
                        + " [" + smp.hullEarliest() + ", " + smp.hullLatest() + "]"
                        + (smp.isConservativeHull() ? " (conservative hull)" : " (non-hull)");
                labRecords.add(new ContextBundles.EvidenceItem(
                        smp.id(),
                        "DatedSample",
                        ContextBundles.EpistemicLayer.LAB_RECORD,
                        smp.findId() + " -[:HAS_SAMPLE]-> " + smp.id(),
                        smp.isConservativeHull() ? "ADMISSIBLE" : "RECORD_ONLY",
                        String.format("%.3f", smp.confidenceLevel()),
                        summary,
                        smp.rawMeasurement().orElse(""),
                        ""));
            }
        }

        if (!latest.run().isFeasible() && latest.conflictSet().isPresent()) {
            uncertainties.add("Active conflict in run " + latest.run().id() + ": " + latest.conflictSet().get().summary());
        }

        return new ContextBundles.ChronologyExplanationBundle(
                excavationId,
                target.id(),
                target.code(),
                latest.run().id(),
                latest.run().algorithmVersion(),
                latest.run().isFeasible(),
                bounds,
                boundPaths,
                List.copyOf(constraining),
                List.copyOf(observations),
                List.copyOf(labRecords),
                List.copyOf(uncertainties));
    }

    public ContextBundles.RelatedEvidenceBundle traceEvidence(
            String excavationId,
            String targetType,
            String targetId) {
        ExcavationSnapshot snapshot = loadSnapshot(excavationId);
        String normalizedType = targetType == null ? "" : targetType.trim().toUpperCase();
        if ("CONTEXT".equals(normalizedType)) {
            ContextBundles.ChronologyExplanationBundle exp = explainChronology(excavationId, targetId);
            List<ContextBundles.EvidenceItem> merged = new ArrayList<>();
            merged.addAll(exp.constrainingClaims());
            merged.addAll(exp.supportingObservations());
            merged.addAll(exp.laboratoryRecords());
            return new ContextBundles.RelatedEvidenceBundle(excavationId, targetId, 1, List.copyOf(merged));
        }

        if ("CONFLICT".equals(normalizedType) || "CONFLICT_SET".equals(normalizedType)) {
            return traceConflictSet(snapshot, targetId);
        }

        Map<String, FieldNote> notesById = indexNotes(snapshot);
        Map<String, DatedSample> samplesById = indexSamples(snapshot);
        List<ContextBundles.EvidenceItem> items = new ArrayList<>();

        for (RelationClaim rel : snapshot.relationClaims()) {
            if (rel.id().equals(targetId)) {
                items.add(new ContextBundles.EvidenceItem(
                        rel.id(),
                        "RelationClaim",
                        epistemicLayerFor(rel.status()),
                        rel.fromContextId() + " -[" + rel.relationType().name() + "]-> " + rel.toContextId(),
                        rel.status().name(),
                        rel.confidence().name(),
                        rel.relationType().name(),
                        rel.sourceQuote(),
                        rel.noteId().orElse("")));
                rel.noteId().map(notesById::get).ifPresent(note -> items.add(new ContextBundles.EvidenceItem(
                        note.id(),
                        "FieldNote",
                        ContextBundles.EpistemicLayer.OBSERVATION,
                        rel.id() + " -[:CITES_NOTE]-> " + note.id(),
                        "RECORDED",
                        "PRIMARY",
                        note.author(),
                        note.text(),
                        note.id())));
                return new ContextBundles.RelatedEvidenceBundle(excavationId, rel.fromContextId(), 1, List.copyOf(items));
            }
        }

        for (AssociationClaim assoc : snapshot.associationClaims()) {
            if (assoc.id().equals(targetId)) {
                items.add(new ContextBundles.EvidenceItem(
                        assoc.id(),
                        "AssociationClaim",
                        epistemicLayerFor(assoc.status()),
                        assoc.sampleId() + " -[" + assoc.constraintType().name() + "]-> " + assoc.contextId(),
                        assoc.status().name(),
                        assoc.confidence().name(),
                        assoc.associationRole().name(),
                        assoc.sourceQuote(),
                        assoc.noteId().orElse("")));
                DatedSample smp = samplesById.get(assoc.sampleId());
                if (smp != null) {
                    items.add(new ContextBundles.EvidenceItem(
                            smp.id(),
                            "DatedSample",
                            ContextBundles.EpistemicLayer.LAB_RECORD,
                            smp.id() + " -[:HAS_ASSOCIATION]-> " + assoc.id(),
                            smp.isConservativeHull() ? "ADMISSIBLE" : "RECORD_ONLY",
                            String.format("%.3f", smp.confidenceLevel()),
                            smp.labCode().orElse(smp.calibrationMethod()) + " [" + smp.hullEarliest() + ", " + smp.hullLatest() + "]",
                            smp.rawMeasurement().orElse(""),
                            ""));
                }
                assoc.noteId().map(notesById::get).ifPresent(note -> items.add(new ContextBundles.EvidenceItem(
                        note.id(),
                        "FieldNote",
                        ContextBundles.EpistemicLayer.OBSERVATION,
                        assoc.id() + " -[:CITES_NOTE]-> " + note.id(),
                        "RECORDED",
                        "PRIMARY",
                        note.author(),
                        note.text(),
                        note.id())));
                return new ContextBundles.RelatedEvidenceBundle(excavationId, assoc.contextId(), 1, List.copyOf(items));
            }
        }

        throw new AgentGuardrailException("Trace target not found in excavation " + excavationId + ": " + targetId);
    }

    public ContextBundles.RelatedEvidenceBundle findRelatedEvidence(
            String excavationId,
            String contextId,
            int requestedHops) {
        ExcavationSnapshot snapshot = loadSnapshot(excavationId);
        Map<String, Context> ctxById = indexContexts(snapshot);
        if (!ctxById.containsKey(contextId)) {
            throw new AgentGuardrailException("Context " + contextId + " not found in excavation " + excavationId);
        }
        int maxHops = Math.max(1, Math.min(requestedHops <= 0 ? 1 : requestedHops, MAX_TRAVERSAL_HOPS));

        Map<String, Set<String>> neighbors = new HashMap<>();
        for (RelationClaim rel : snapshot.relationClaims()) {
            if (rel.status() != ClaimStatus.ACCEPTED) {
                continue;
            }
            neighbors.computeIfAbsent(rel.fromContextId(), k -> new LinkedHashSet<>()).add(rel.toContextId());
            neighbors.computeIfAbsent(rel.toContextId(), k -> new LinkedHashSet<>()).add(rel.fromContextId());
        }

        Set<String> visited = new LinkedHashSet<>();
        Map<String, Integer> depth = new HashMap<>();
        Queue<String> queue = new ArrayDeque<>();
        visited.add(contextId);
        depth.put(contextId, 0);
        queue.add(contextId);

        while (!queue.isEmpty()) {
            String curr = queue.poll();
            int d = depth.get(curr);
            if (d >= maxHops) {
                continue;
            }
            for (String next : neighbors.getOrDefault(curr, Set.of())) {
                if (visited.add(next)) {
                    depth.put(next, d + 1);
                    queue.add(next);
                }
            }
        }

        List<String> orderedVisited = visited.stream()
                .sorted(Comparator.comparingInt((String id) -> depth.getOrDefault(id, Integer.MAX_VALUE))
                        .thenComparing(Comparator.naturalOrder()))
                .toList();

        List<ContextBundles.EvidenceItem> items = new ArrayList<>();

        int addedContexts = 0;
        for (String ctxId : orderedVisited) {
            if (addedContexts >= MAX_CONTEXT_ITEMS) {
                break;
            }
            Context ctx = ctxById.get(ctxId);
            if (ctx != null) {
                items.add(new ContextBundles.EvidenceItem(
                        ctx.id(),
                        "Context",
                        ContextBundles.EpistemicLayer.OBSERVATION,
                        ctx.code() + " (hop " + depth.get(ctxId) + ")",
                        ctx.useLifecycleMode().name(),
                        ctx.trench(),
                        ctx.code() + " [" + ctx.contextType() + "]: " + ctx.description(),
                        "",
                        ""));
                addedContexts++;
            }
        }

        List<RelationClaim> relatedRelations = snapshot.relationClaims().stream()
                .filter(rel -> visited.contains(rel.fromContextId())
                        && visited.contains(rel.toContextId()))
                .sorted(Comparator
                        .comparingInt((RelationClaim rel) -> Math.min(
                                depth.getOrDefault(rel.fromContextId(), Integer.MAX_VALUE),
                                depth.getOrDefault(rel.toContextId(), Integer.MAX_VALUE)))
                        .thenComparingInt(RelateContextService::relationEvidencePriority)
                        .thenComparing(RelationClaim::id))
                .toList();
        int addedRelations = 0;
        for (RelationClaim rel : relatedRelations) {
            if (addedRelations >= MAX_RELATION_ITEMS) {
                break;
            }
            items.add(new ContextBundles.EvidenceItem(
                    rel.id(),
                    "RelationClaim",
                    epistemicLayerFor(rel.status()),
                    codeOf(ctxById, rel.fromContextId()) + " -[" + rel.relationType().name() + "]-> "
                            + codeOf(ctxById, rel.toContextId()),
                    rel.status().name(),
                    rel.confidence().name(),
                    rel.relationType().name(),
                    rel.sourceQuote(),
                    rel.noteId().orElse("")));
            addedRelations++;
        }

        Map<String, DatedSample> samplesById = indexSamples(snapshot);
        List<AssociationClaim> visitedAssocs = snapshot.associationClaims().stream()
                .filter(assoc -> visited.contains(assoc.contextId()))
                .sorted(Comparator
                        .comparingInt((AssociationClaim a) -> depth.getOrDefault(a.contextId(), Integer.MAX_VALUE))
                        .thenComparingInt(a -> associationEvidencePriority(a, samplesById.get(a.sampleId())))
                        .thenComparing(AssociationClaim::id))
                .toList();
        int addedAssocs = 0;
        for (AssociationClaim assoc : visitedAssocs) {
            if (addedAssocs >= MAX_ASSOCIATION_ITEMS) {
                break;
            }
            items.add(new ContextBundles.EvidenceItem(
                    assoc.id(),
                    "AssociationClaim",
                    epistemicLayerFor(assoc.status()),
                    assoc.sampleId() + " -[" + assoc.constraintType().name() + "]-> "
                            + codeOf(ctxById, assoc.contextId()) + "::" + assoc.stage().name(),
                    assoc.status().name(),
                    assoc.confidence().name(),
                    assoc.associationRole().name(),
                    assoc.sourceQuote(),
                    assoc.noteId().orElse("")));
            addedAssocs++;
        }

        Map<String, Find> findsById = new HashMap<>();
        for (Find f : snapshot.finds()) {
            findsById.put(f.id(), f);
        }
        List<DatedSample> visitedSamples = snapshot.datedSamples().stream()
                .filter(smp -> {
                    Find f = findsById.get(smp.findId());
                    return f != null && visited.contains(f.contextId());
                })
                .sorted(Comparator.comparingInt((DatedSample smp) -> {
                            Find f = findsById.get(smp.findId());
                            return f == null ? Integer.MAX_VALUE : depth.getOrDefault(f.contextId(), Integer.MAX_VALUE);
                        })
                        .thenComparing(DatedSample::id))
                .toList();
        int addedSamples = 0;
        for (DatedSample smp : visitedSamples) {
            if (addedSamples >= MAX_SAMPLE_ITEMS) {
                break;
            }
            items.add(new ContextBundles.EvidenceItem(
                    smp.id(),
                    "DatedSample",
                    ContextBundles.EpistemicLayer.LAB_RECORD,
                    smp.findId() + " -[:HAS_SAMPLE]-> " + smp.id(),
                    smp.isConservativeHull() ? "ADMISSIBLE" : "RECORD_ONLY",
                    String.format("%.3f", smp.confidenceLevel()),
                    smp.labCode().orElse(smp.calibrationMethod())
                            + " [" + smp.hullEarliest() + ", " + smp.hullLatest() + "]",
                    smp.rawMeasurement().orElse(""),
                    ""));
            addedSamples++;
        }

        List<FieldNote> visitedNotes = snapshot.fieldNotes().stream()
                .filter(note -> visited.contains(note.contextId()))
                .sorted(Comparator.comparingInt((FieldNote n) -> depth.getOrDefault(n.contextId(), Integer.MAX_VALUE))
                        .thenComparing(FieldNote::id))
                .toList();
        int addedNotes = 0;
        for (FieldNote note : visitedNotes) {
            if (addedNotes >= MAX_NOTE_ITEMS) {
                break;
            }
            items.add(new ContextBundles.EvidenceItem(
                    note.id(),
                    "FieldNote",
                    ContextBundles.EpistemicLayer.OBSERVATION,
                    codeOf(ctxById, note.contextId()) + " (hop " + depth.get(note.contextId()) + ")",
                    "RECORDED",
                    "PRIMARY",
                    note.author(),
                    note.text(),
                    note.id()));
            addedNotes++;
        }

        List<Find> visitedFinds = snapshot.finds().stream()
                .filter(find -> visited.contains(find.contextId()))
                .sorted(Comparator.comparingInt((Find f) -> depth.getOrDefault(f.contextId(), Integer.MAX_VALUE))
                        .thenComparing(Find::id))
                .toList();
        int addedFinds = 0;
        for (Find find : visitedFinds) {
            if (addedFinds >= MAX_FIND_ITEMS) {
                break;
            }
            items.add(new ContextBundles.EvidenceItem(
                    find.id(),
                    "Find",
                    ContextBundles.EpistemicLayer.OBSERVATION,
                    codeOf(ctxById, find.contextId()) + " -[:CONTAINS_FIND]-> " + find.code(),
                    find.isDatable() ? "DATABLE" : "NON_DATABLE",
                    find.material(),
                    find.code() + " (" + find.material() + ")",
                    find.notes(),
                    ""));
            addedFinds++;
        }
        return new ContextBundles.RelatedEvidenceBundle(excavationId, contextId, maxHops, List.copyOf(items));
    }

    public ContextBundles.InterpretationComparisonBundle compareInterpretations(
            String excavationId,
            String interpretationIdA,
            String interpretationIdB) {
        ExcavationSnapshot snapshot = loadSnapshot(excavationId);
        Interpretation interpA = findInterpretation(snapshot, interpretationIdA);
        Interpretation interpB = findInterpretation(snapshot, interpretationIdB);
        AnalysisRunResult latest = resolveLatestAnalysis(snapshot);

        Map<String, InterpretationOutcome> outcomesById = new HashMap<>();
        for (InterpretationOutcome o : latest.interpretationOutcomes()) {
            outcomesById.put(o.interpretationId(), o);
        }
        Map<String, RelationClaim> relById = new HashMap<>();
        for (RelationClaim r : snapshot.relationClaims()) {
            relById.put(r.id(), r);
        }
        Map<String, AssociationClaim> assocById = new HashMap<>();
        for (AssociationClaim a : snapshot.associationClaims()) {
            assocById.put(a.id(), a);
        }

        Set<String> setA = new LinkedHashSet<>(interpA.assumedRelationIds());
        setA.addAll(interpA.assumedAssociationIds());
        Set<String> setB = new LinkedHashSet<>(interpB.assumedRelationIds());
        setB.addAll(interpB.assumedAssociationIds());

        List<ContextBundles.EvidenceItem> shared = new ArrayList<>();
        List<ContextBundles.EvidenceItem> onlyA = new ArrayList<>();
        List<ContextBundles.EvidenceItem> onlyB = new ArrayList<>();

        for (String id : setA) {
            ContextBundles.EvidenceItem item = describeAssumption(id, relById, assocById);
            if (setB.contains(id)) {
                shared.add(item);
            } else {
                onlyA.add(item);
            }
        }
        for (String id : setB) {
            if (!setA.contains(id)) {
                onlyB.add(describeAssumption(id, relById, assocById));
            }
        }

        List<String> conflicts = new ArrayList<>();
        InterpretationOutcome outA = outcomesById.get(interpretationIdA);
        InterpretationOutcome outB = outcomesById.get(interpretationIdB);
        if (outA != null && outA.conflictSet().isPresent()) {
            conflicts.add(interpretationIdA + ": " + outA.conflictSet().get().summary());
        }
        if (outB != null && outB.conflictSet().isPresent()) {
            conflicts.add(interpretationIdB + ": " + outB.conflictSet().get().summary());
        }

        return new ContextBundles.InterpretationComparisonBundle(
                excavationId,
                latest.run().id(),
                interpretationIdA,
                outA == null ? "UNKNOWN" : outA.status().name(),
                interpretationIdB,
                outB == null ? "UNKNOWN" : outB.status().name(),
                List.copyOf(shared),
                List.copyOf(onlyA),
                List.copyOf(onlyB),
                List.copyOf(conflicts));
    }

    public ContextBundles.MissingEvidenceBundle identifyMissingEvidence(String excavationId) {
        ExcavationSnapshot snapshot = loadSnapshot(excavationId);
        AnalysisRunResult latest = resolveLatestAnalysis(snapshot);
        Map<String, Context> ctxById = indexContexts(snapshot);
        Map<String, DatedSample> samplesById = indexSamples(snapshot);
        Map<String, FieldNote> firstNoteByContextId = new HashMap<>();
        for (FieldNote note : snapshot.fieldNotes()) {
            firstNoteByContextId.putIfAbsent(note.contextId(), note);
        }

        List<ContextBundles.EvidenceItem> ranked = new ArrayList<>();
        int rank = 1;
        for (InvestigationCandidate candidate : latest.rankedInvestigations()) {
            ranked.add(new ContextBundles.EvidenceItem(
                    candidate.targetId(),
                    "InvestigationCandidate",
                    ContextBundles.EpistemicLayer.DERIVED_COMPUTATION,
                    "rank #" + rank + " " + candidate.actionType().name() + " -> " + candidate.targetId(),
                    "RANK_" + rank,
                    "MIN_ELIMINATED_" + candidate.minEliminated(),
                    candidate.targetLabel() + " (minEliminated=" + candidate.minEliminated()
                            + ", avgEliminated=" + String.format("%.2f", candidate.avgEliminated()) + ")",
                    "",
                    ""));
            rank++;
        }

        Set<String> anySampleFindIds = new HashSet<>();
        for (DatedSample s : snapshot.datedSamples()) {
            anySampleFindIds.add(s.findId());
        }

        Set<String> admissiblyDatedFindIds = new HashSet<>();
        for (AssociationClaim assoc : snapshot.associationClaims()) {
            DatedSample sample = samplesById.get(assoc.sampleId());
            Context ctx = ctxById.get(assoc.contextId());
            if (emitsStnConstraint(assoc, sample) && isLifecycleStagePresent(ctx, assoc.stage())) {
                admissiblyDatedFindIds.add(sample.findId());
            }
        }

        List<ContextBundles.EvidenceItem> undatedFinds = new ArrayList<>();
        for (Find find : snapshot.finds()) {
            if (find.isDatable() && !admissiblyDatedFindIds.contains(find.id())) {
                String datingStatus = anySampleFindIds.contains(find.id()) ? "RECORD_ONLY_SAMPLE" : "UNDATED";
                FieldNote contextNote = firstNoteByContextId.get(find.contextId());
                String noteId = contextNote == null ? "" : contextNote.id();
                String quote = contextNote == null ? find.notes() : contextNote.text();
                undatedFinds.add(new ContextBundles.EvidenceItem(
                        find.id(),
                        "Find",
                        ContextBundles.EpistemicLayer.OBSERVATION,
                        find.contextId() + " (" + codeOf(ctxById, find.contextId()) + ") -[:CONTAINS_FIND]-> "
                                + find.id() + " (" + find.code() + ")",
                        datingStatus,
                        "DATABLE",
                        find.code() + " (" + find.material() + "): " + find.notes(),
                        quote,
                        noteId));
            }
        }

        List<ContextBundles.EvidenceItem> contested = new ArrayList<>();
        for (RelationClaim rel : snapshot.relationClaims()) {
            if (rel.status() == ClaimStatus.PROPOSED
                    || rel.status() == ClaimStatus.DISPUTED
                    || rel.confidence() == ConfidenceLevel.LOW) {
                contested.add(new ContextBundles.EvidenceItem(
                        rel.id(),
                        "RelationClaim",
                        epistemicLayerFor(rel.status()),
                        codeOf(ctxById, rel.fromContextId()) + " -[" + rel.relationType().name() + "]-> "
                                + codeOf(ctxById, rel.toContextId()),
                        rel.status().name(),
                        rel.confidence().name(),
                        rel.relationType().name(),
                        rel.sourceQuote(),
                        rel.noteId().orElse("")));
            }
        }

        List<ContextBundles.EvidenceItem> detached = new ArrayList<>();
        for (AssociationClaim assoc : snapshot.associationClaims()) {
            if (!assoc.isActiveConstraint()) {
                detached.add(new ContextBundles.EvidenceItem(
                        assoc.id(),
                        "AssociationClaim",
                        epistemicLayerFor(assoc.status()),
                        assoc.sampleId() + " -> " + codeOf(ctxById, assoc.contextId()) + "::" + assoc.stage().name(),
                        assoc.status().name(),
                        assoc.confidence().name(),
                        assoc.associationRole().name(),
                        assoc.sourceQuote(),
                        assoc.noteId().orElse("")));
            }
        }

        return new ContextBundles.MissingEvidenceBundle(
                excavationId,
                List.copyOf(ranked),
                List.copyOf(undatedFinds),
                List.copyOf(contested),
                List.copyOf(detached));
    }

    private ExcavationSnapshot loadSnapshot(String excavationId) {
        return excavationStore.loadExcavation(excavationId)
                .orElseThrow(() -> new AgentGuardrailException("Unknown excavation: " + excavationId));
    }

    private AnalysisRunResult resolveLatestAnalysis(ExcavationSnapshot snapshot) {
        String fingerprint = excavationAnalysis.computeInputFingerprint(snapshot, StnProtocol.DEFAULT);
        Optional<AnalysisRunResult> persisted = analysisRunStore.loadLatestRun(snapshot.excavation().id());
        return persisted
                .filter(r -> fingerprint.equals(r.run().inputFingerprint()))
                .orElseGet(() -> excavationAnalysis.evaluateInMemory(
                        snapshot, "Context trace evaluation", StnProtocol.DEFAULT));
    }

    private static Interpretation findInterpretation(ExcavationSnapshot snapshot, String id) {
        return snapshot.interpretations().stream()
                .filter(i -> i.id().equals(id))
                .findFirst()
                .orElseThrow(() -> new AgentGuardrailException(
                        "Interpretation " + id + " not found in excavation " + snapshot.excavation().id()));
    }

    private static ContextBundles.EvidenceItem describeAssumption(
            String id,
            Map<String, RelationClaim> relById,
            Map<String, AssociationClaim> assocById) {
        RelationClaim rel = relById.get(id);
        if (rel != null) {
            return new ContextBundles.EvidenceItem(
                    rel.id(),
                    "RelationClaim",
                    ContextBundles.EpistemicLayer.INTERPRETATION,
                    rel.fromContextId() + " -[" + rel.relationType().name() + "]-> " + rel.toContextId(),
                    rel.status().name(),
                    rel.confidence().name(),
                    rel.relationType().name(),
                    rel.sourceQuote(),
                    rel.noteId().orElse(""));
        }
        AssociationClaim assoc = assocById.get(id);
        if (assoc != null) {
            return new ContextBundles.EvidenceItem(
                    assoc.id(),
                    "AssociationClaim",
                    ContextBundles.EpistemicLayer.INTERPRETATION,
                    assoc.sampleId() + " -[" + assoc.constraintType().name() + "]-> " + assoc.contextId(),
                    assoc.status().name(),
                    assoc.confidence().name(),
                    assoc.associationRole().name(),
                    assoc.sourceQuote(),
                    assoc.noteId().orElse(""));
        }
        return new ContextBundles.EvidenceItem(
                id,
                "UnknownClaim",
                ContextBundles.EpistemicLayer.INTERPRETATION,
                id,
                "UNKNOWN",
                "UNKNOWN",
                id,
                "",
                "");
    }

    private static Map<String, Context> indexContexts(ExcavationSnapshot snapshot) {
        Map<String, Context> map = new HashMap<>();
        for (Context c : snapshot.contexts()) {
            map.put(c.id(), c);
        }
        return map;
    }

    private static Map<String, FieldNote> indexNotes(ExcavationSnapshot snapshot) {
        Map<String, FieldNote> map = new HashMap<>();
        for (FieldNote n : snapshot.fieldNotes()) {
            map.put(n.id(), n);
        }
        return map;
    }

    private static Map<String, DatedSample> indexSamples(ExcavationSnapshot snapshot) {
        Map<String, DatedSample> map = new HashMap<>();
        for (DatedSample s : snapshot.datedSamples()) {
            map.put(s.id(), s);
        }
        return map;
    }

    private ContextBundles.RelatedEvidenceBundle traceConflictSet(ExcavationSnapshot currentSnapshot, String conflictId) {
        String excavationId = currentSnapshot.excavation().id();
        AnalysisRunResult owningRun = analysisRunStore.loadRunContainingConflict(excavationId, conflictId)
                .orElseThrow(() -> new AgentGuardrailException(
                        "ConflictSet not found in excavation history: " + conflictId));
        ExcavationSnapshot snapshot = analysisRunStore.loadRunInputSnapshot(owningRun.run().id())
                .orElseThrow(() -> new AgentGuardrailException(
                        "Input snapshot unavailable for historical run " + owningRun.run().id()));
        ConflictSet conflict = owningRun.conflictSet().filter(cs -> cs.id().equals(conflictId)).orElse(null);
        if (conflict == null) {
            conflict = owningRun.interpretationOutcomes().stream()
                    .flatMap(outcome -> outcome.conflictSet().stream())
                    .filter(cs -> cs.id().equals(conflictId))
                    .findFirst()
                    .orElseThrow(() -> new AgentGuardrailException("ConflictSet not owned by run " + owningRun.run().id()));
        }

        Map<String, Context> ctxById = indexContexts(snapshot);
        Map<String, FieldNote> notesById = indexNotes(snapshot);
        Map<String, DatedSample> samplesById = indexSamples(snapshot);
        Map<String, RelationClaim> relById = new HashMap<>();
        snapshot.relationClaims().forEach(r -> relById.put(r.id(), r));
        Map<String, AssociationClaim> assocById = new HashMap<>();
        snapshot.associationClaims().forEach(a -> assocById.put(a.id(), a));

        List<ContextBundles.EvidenceItem> items = new ArrayList<>();
        items.add(new ContextBundles.EvidenceItem(
                conflict.id(), "ConflictSet", ContextBundles.EpistemicLayer.DERIVED_COMPUTATION,
                owningRun.run().id() + " -[:FOUND_CONFLICT]-> " + conflict.id(),
                conflict.minimality().name(), conflict.kind().name(), conflict.summary(), "", ""));

        Set<String> involvedContextIds = new LinkedHashSet<>();
        Set<String> emittedNoteIds = new LinkedHashSet<>();
        Set<String> emittedSampleIds = new LinkedHashSet<>();
        Set<String> directlyCitedNoteIds = new LinkedHashSet<>();

        for (ProvenanceRef ref : conflict.involvedClaims()) {
            if (ref.sourceKind() == SourceKind.RELATION_CLAIM) {
                RelationClaim rel = relById.get(ref.sourceNodeId());
                if (rel != null) {
                    involvedContextIds.add(rel.fromContextId());
                    involvedContextIds.add(rel.toContextId());
                    items.add(new ContextBundles.EvidenceItem(
                            rel.id(), "RelationClaim", epistemicLayerFor(rel.status()),
                            codeOf(ctxById, rel.fromContextId()) + " -[" + rel.relationType().name() + "]-> "
                                    + codeOf(ctxById, rel.toContextId()),
                            rel.status().name(), rel.confidence().name(), rel.relationType().name(),
                            rel.sourceQuote(), rel.noteId().orElse("")));
                    rel.noteId().ifPresent(id -> { emittedNoteIds.add(id); directlyCitedNoteIds.add(id); });
                }
            } else if (ref.sourceKind() == SourceKind.ASSOCIATION_CLAIM) {
                AssociationClaim assoc = assocById.get(ref.sourceNodeId());
                if (assoc != null) {
                    involvedContextIds.add(assoc.contextId());
                    items.add(new ContextBundles.EvidenceItem(
                            assoc.id(), "AssociationClaim", epistemicLayerFor(assoc.status()),
                            assoc.sampleId() + " -[" + assoc.constraintType().name() + "]-> "
                                    + codeOf(ctxById, assoc.contextId()) + "::" + assoc.stage().name(),
                            assoc.status().name(), assoc.confidence().name(), assoc.associationRole().name(),
                            assoc.sourceQuote(), assoc.noteId().orElse("")));
                    emittedSampleIds.add(assoc.sampleId());
                    assoc.noteId().ifPresent(id -> { emittedNoteIds.add(id); directlyCitedNoteIds.add(id); });
                }
            }
        }

        for (String sampleId : emittedSampleIds) {
            DatedSample smp = samplesById.get(sampleId);
            if (smp != null) {
                items.add(new ContextBundles.EvidenceItem(
                        smp.id(), "DatedSample", ContextBundles.EpistemicLayer.LAB_RECORD,
                        smp.findId() + " -[:HAS_SAMPLE]-> " + smp.id(),
                        smp.isConservativeHull() ? "ADMISSIBLE" : "RECORD_ONLY",
                        String.format("%.3f", smp.confidenceLevel()),
                        smp.labCode().orElse(smp.calibrationMethod())
                                + " [" + smp.hullEarliest() + ", " + smp.hullLatest() + "]",
                        smp.rawMeasurement().orElse(""), ""));
            }
        }

        for (FieldNote note : snapshot.fieldNotes()) {
            if (involvedContextIds.contains(note.contextId()) && !directlyCitedNoteIds.contains(note.id())) {
                emittedNoteIds.add(note.id());
                items.add(new ContextBundles.EvidenceItem(
                        note.id(), "FieldNote", ContextBundles.EpistemicLayer.CONTEXTUAL_OBSERVATION,
                        codeOf(ctxById, note.contextId()) + " -[:HAS_NOTE]-> " + note.id(),
                        "CONTEXT_ONLY", "UNASSESSED", note.author(), note.text(), note.id()));
            }
        }
        for (String noteId : directlyCitedNoteIds) {
            FieldNote note = notesById.get(noteId);
            if (note != null) {
                items.add(new ContextBundles.EvidenceItem(
                        note.id(), "FieldNote", ContextBundles.EpistemicLayer.OBSERVATION,
                        codeOf(ctxById, note.contextId()) + " -[:CITES_NOTE]-> " + note.id(),
                        "DIRECTLY_CITED", "SOURCE", note.author(), note.text(), note.id()));
            }
        }

        String rootId = involvedContextIds.isEmpty() ? conflict.id() : involvedContextIds.iterator().next();
        return new ContextBundles.RelatedEvidenceBundle(excavationId, rootId, 2, List.copyOf(items));
    }

    private List<ContextBundles.BoundPath> buildBoundPaths(
            ExcavationSnapshot snapshot, AnalysisRunResult run, String contextId) {
        if (!run.run().isFeasible()) {
            return List.of();
        }
        StnGraph graph = graphBuilder.build(
                snapshot.contexts(), snapshot.relationClaims(), snapshot.associationClaims(),
                snapshot.datedSamples(), StnProtocol.DEFAULT);
        FeasibilityResult solved = solver.solve(graph);
        if (!(solved instanceof FeasibilityResult.Consistent consistent)) {
            return List.of();
        }
        long[] potentials = consistent.potentials();
        List<ContextBundles.BoundPath> paths = new ArrayList<>();
        for (ImpliedBound bound : run.impliedBounds()) {
            if (!bound.contextId().equals(contextId)) continue;
            addBoundPath(paths, "EARLIEST_START", graph, potentials, bound.contextId(), bound.stage(),
                    EndpointKind.START, new TimePoint.Origin(), true, bound.earliestStart());
            addBoundPath(paths, "LATEST_START", graph, potentials, bound.contextId(), bound.stage(),
                    EndpointKind.START, new TimePoint.Origin(), false, bound.latestStart());
            addBoundPath(paths, "EARLIEST_END", graph, potentials, bound.contextId(), bound.stage(),
                    EndpointKind.END, new TimePoint.Origin(), true, bound.earliestEnd());
            addBoundPath(paths, "LATEST_END", graph, potentials, bound.contextId(), bound.stage(),
                    EndpointKind.END, new TimePoint.Origin(), false, bound.latestEnd());
        }
        return List.copyOf(paths);
    }

    private void addBoundPath(
            List<ContextBundles.BoundPath> paths, String name, StnGraph graph, long[] potentials,
            String contextId, LifecycleStage stage, EndpointKind endpoint,
            TimePoint.Origin origin, boolean earliest, long boundValue) {
        if ((earliest && boundValue == Long.MIN_VALUE) || (!earliest && boundValue == Long.MAX_VALUE)) return;
        TimePoint.EventEndpoint event = new TimePoint.EventEndpoint(contextId, stage, endpoint);
        TimePoint from = earliest ? event : origin;
        TimePoint to = earliest ? origin : event;
        List<com.iohaus.asuka.engine.StnEdge> edges = boundsComputer.shortestPath(graph, potentials, from, to);
        if (edges.isEmpty()) return;
        List<ContextBundles.BoundPathStep> steps = new ArrayList<>();
        long total = 0L;
        for (var edge : edges) {
            total = TemporalArithmetic.add(total, edge.weight());
            var ref = edge.provenance();
            ContextBundles.EvidenceItem source = describeEdgeSource(ref);
            steps.add(new ContextBundles.BoundPathStep(
                    graph.vertices().get(edge.from()).toString(),
                    graph.vertices().get(edge.to()).toString(),
                    edge.weight(),
                    source));
        }
        paths.add(new ContextBundles.BoundPath(
                stage.name() + "::" + name, from.toString(), to.toString(), total, List.copyOf(steps)));
    }

    private ContextBundles.EvidenceItem describeEdgeSource(ProvenanceRef ref) {
        ContextBundles.EpistemicLayer layer = ref.sourceKind() == SourceKind.LIFECYCLE_INVARIANT
                ? ContextBundles.EpistemicLayer.DERIVED_COMPUTATION
                : ContextBundles.EpistemicLayer.ACCEPTED_ASSERTION;
        return new ContextBundles.EvidenceItem(
                ref.sourceNodeId(), ref.sourceKind().name(), layer,
                ref.ruleId(), "ACTIVE_IN_STN", "DETERMINISTIC",
                ref.sourceKind() == SourceKind.LIFECYCLE_INVARIANT ? "Lifecycle invariant" : ref.ruleId(),
                "", "");
    }

    private static int relationEvidencePriority(RelationClaim claim) {
        if (emitsStnConstraint(claim, StnProtocol.DEFAULT)) return 0;
        return switch (claim.status()) {
            case ACCEPTED -> 1;
            case DISPUTED -> 2;
            case PROPOSED -> 3;
            case REJECTED -> 4;
        };
    }

    private static int associationEvidencePriority(AssociationClaim claim, DatedSample sample) {
        if (emitsStnConstraint(claim, sample)) return 0;
        return switch (claim.status()) {
            case ACCEPTED -> claim.isActiveConstraint() ? 1 : 2;
            case DISPUTED -> 3;
            case PROPOSED -> 4;
            case REJECTED -> 5;
        };
    }

    private static boolean isLifecycleStagePresent(Context ctx, LifecycleStage stage) {
        if (ctx == null) {
            return false;
        }
        return !(stage == LifecycleStage.USE && ctx.useLifecycleMode() == UseLifecycleMode.ABSENT);
    }

    private static boolean emitsStnConstraint(RelationClaim claim, StnProtocol protocol) {
        if (claim.status() != ClaimStatus.ACCEPTED) {
            return false;
        }
        if (claim.relationType() == RelationType.CORRELATES_WITH) {
            return false;
        }
        return claim.relationType() != RelationType.ABUTS || protocol.abutsConstrains();
    }

    private static boolean emitsStnConstraint(AssociationClaim claim, DatedSample sample) {
        return claim.isActiveConstraint() && sample != null && sample.isConservativeHull();
    }

    private static ContextBundles.EpistemicLayer epistemicLayerFor(ClaimStatus status) {
        return switch (status) {
            case ACCEPTED -> ContextBundles.EpistemicLayer.ACCEPTED_ASSERTION;
            case PROPOSED -> ContextBundles.EpistemicLayer.PROPOSED_ASSERTION;
            case DISPUTED -> ContextBundles.EpistemicLayer.DISPUTED_ASSERTION;
            case REJECTED -> ContextBundles.EpistemicLayer.REJECTED_ASSERTION;
        };
    }

    private static String codeOf(Map<String, Context> ctxById, String ctxId) {
        Context c = ctxById.get(ctxId);
        return c == null ? ctxId : c.code();
    }
}
