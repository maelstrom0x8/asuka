package com.iohaus.asuka.agent;

import com.iohaus.asuka.ExcavationAnalysis;
import com.iohaus.asuka.engine.StnProtocol;
import com.iohaus.asuka.excavation.AssociationClaim;
import com.iohaus.asuka.excavation.ClaimStatus;
import com.iohaus.asuka.excavation.ConfidenceLevel;
import com.iohaus.asuka.excavation.Context;
import com.iohaus.asuka.excavation.DatedSample;
import com.iohaus.asuka.excavation.FieldNote;
import com.iohaus.asuka.excavation.Find;
import com.iohaus.asuka.excavation.ImpliedBound;
import com.iohaus.asuka.excavation.Interpretation;
import com.iohaus.asuka.excavation.InterpretationOutcome;
import com.iohaus.asuka.excavation.RelationClaim;
import com.iohaus.asuka.excavation.RelationType;
import com.iohaus.asuka.store.AnalysisRunResult;
import com.iohaus.asuka.store.AnalysisRunStore;
import com.iohaus.asuka.store.ExcavationSnapshot;
import com.iohaus.asuka.store.ExcavationStore;
import java.util.ArrayDeque;
import java.util.ArrayList;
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
    private static final int MAX_RELATED_ITEMS = 40;

    private final ExcavationStore excavationStore;
    private final AnalysisRunStore analysisRunStore;
    private final ExcavationAnalysis excavationAnalysis;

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
        Set<String> citedNoteIds = new LinkedHashSet<>();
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
                rel.noteId().ifPresent(citedNoteIds::add);
            } else if (rel.status() == ClaimStatus.ACCEPTED) {
                uncertainties.add(rel.id() + " (ACCEPTED, non-constraining under default STN protocol): "
                        + fromCode + " " + rel.relationType().name() + " " + toCode);
                rel.noteId().ifPresent(citedNoteIds::add);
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
                assoc.noteId().ifPresent(citedNoteIds::add);
                citedSampleIds.add(assoc.sampleId());
            } else if (assoc.isActiveConstraint()) {
                uncertainties.add(assoc.id() + " (ACCEPTED, non-constraining: sample " + assoc.sampleId()
                        + " has no admissible conservative hull)");
                assoc.noteId().ifPresent(citedNoteIds::add);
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
                        ContextBundles.EpistemicLayer.OBSERVATION,
                        codeOf(ctxById, note.contextId()) + " -[:HAS_NOTE]-> " + note.id(),
                        "RECORDED",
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

        List<ContextBundles.EvidenceItem> items = new ArrayList<>();
        for (String ctxId : visited) {
            if (items.size() >= MAX_RELATED_ITEMS) {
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
            }
        }
        for (FieldNote note : snapshot.fieldNotes()) {
            if (visited.contains(note.contextId()) && items.size() < MAX_RELATED_ITEMS) {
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
            }
        }
        Set<String> visitedFindIds = new LinkedHashSet<>();
        for (Find find : snapshot.finds()) {
            if (visited.contains(find.contextId()) && items.size() < MAX_RELATED_ITEMS) {
                visitedFindIds.add(find.id());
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
            }
        }
        for (DatedSample smp : snapshot.datedSamples()) {
            if (visitedFindIds.contains(smp.findId()) && items.size() < MAX_RELATED_ITEMS) {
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
            }
        }
        for (RelationClaim rel : snapshot.relationClaims()) {
            if (rel.status() == ClaimStatus.ACCEPTED
                    && visited.contains(rel.fromContextId())
                    && visited.contains(rel.toContextId())
                    && items.size() < MAX_RELATED_ITEMS) {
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
            }
        }
        for (AssociationClaim assoc : snapshot.associationClaims()) {
            if (visited.contains(assoc.contextId()) && items.size() < MAX_RELATED_ITEMS) {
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
            }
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
        Map<String, Context> ctxById = indexContexts(snapshot);
        Set<String> datedFindIds = new HashSet<>();
        for (DatedSample s : snapshot.datedSamples()) {
            datedFindIds.add(s.findId());
        }

        List<ContextBundles.EvidenceItem> undatedFinds = new ArrayList<>();
        for (Find find : snapshot.finds()) {
            if (find.isDatable() && !datedFindIds.contains(find.id())) {
                undatedFinds.add(new ContextBundles.EvidenceItem(
                        find.id(),
                        "Find",
                        ContextBundles.EpistemicLayer.OBSERVATION,
                        codeOf(ctxById, find.contextId()) + " -[:CONTAINS_FIND]-> " + find.code(),
                        "UNDATED",
                        "DATABLE",
                        find.code() + " (" + find.material() + ")",
                        find.notes(),
                        ""));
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
