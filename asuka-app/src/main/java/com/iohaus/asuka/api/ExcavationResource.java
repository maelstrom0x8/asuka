package com.iohaus.asuka.api;

import com.iohaus.asuka.ExcavationAnalysis;
import com.iohaus.asuka.agent.AgentResponse;
import com.iohaus.asuka.agent.AgentTools;
import com.iohaus.asuka.agent.ContextBundles;
import com.iohaus.asuka.agent.InvestigativeAgent;
import com.iohaus.asuka.agent.RelateContextService;
import com.iohaus.asuka.engine.PrecedenceEdge;
import com.iohaus.asuka.engine.StnProtocol;
import com.iohaus.asuka.engine.TransitiveReducer;
import com.iohaus.asuka.excavation.AssociationClaim;
import com.iohaus.asuka.excavation.AssociationRole;
import com.iohaus.asuka.excavation.ClaimStatus;
import com.iohaus.asuka.excavation.ConfidenceLevel;
import com.iohaus.asuka.excavation.ConstraintType;
import com.iohaus.asuka.excavation.Context;
import com.iohaus.asuka.excavation.DatedSample;
import com.iohaus.asuka.excavation.FieldNote;
import com.iohaus.asuka.excavation.LifecycleStage;
import com.iohaus.asuka.excavation.RelationClaim;
import com.iohaus.asuka.excavation.RelationType;
import com.iohaus.asuka.io.HmdpImporter;
import com.iohaus.asuka.io.OxCalCqlExporter;
import com.iohaus.asuka.io.PhaserJsonImporter;
import com.iohaus.asuka.store.AnalysisRunResult;
import com.iohaus.asuka.store.AnalysisRunStore;
import com.iohaus.asuka.store.AnalysisRunSummary;
import com.iohaus.asuka.store.BoundDiffRow;
import com.iohaus.asuka.store.ConflictNoteHit;
import com.iohaus.asuka.store.ExcavationRecord;
import com.iohaus.asuka.store.ExcavationSnapshot;
import com.iohaus.asuka.store.ExcavationStore;
import com.iohaus.asuka.store.QueryResult;
import com.iohaus.asuka.store.StoreException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
public final class ExcavationResource {

    private static final int DEFAULT_INSPECTOR_LIMIT = 100;

    private final ExcavationStore excavationStore;
    private final AnalysisRunStore analysisRunStore;
    private final ExcavationAnalysis excavationAnalysis;
    private final TransitiveReducer transitiveReducer;
    private final PhaserJsonImporter phaserJsonImporter;
    private final HmdpImporter hmdpImporter;
    private final OxCalCqlExporter oxCalCqlExporter;
    private final AgentTools agentTools;
    private final RelateContextService relateContextService;
    private final InvestigativeAgent investigativeAgent;

    public ExcavationResource(
            ExcavationStore excavationStore,
            AnalysisRunStore analysisRunStore,
            ExcavationAnalysis excavationAnalysis,
            TransitiveReducer transitiveReducer,
            PhaserJsonImporter phaserJsonImporter,
            HmdpImporter hmdpImporter,
            OxCalCqlExporter oxCalCqlExporter,
            AgentTools agentTools,
            RelateContextService relateContextService,
            InvestigativeAgent investigativeAgent) {
        this.excavationStore = Objects.requireNonNull(excavationStore, "excavationStore must not be null");
        this.analysisRunStore = Objects.requireNonNull(analysisRunStore, "analysisRunStore must not be null");
        this.excavationAnalysis = Objects.requireNonNull(excavationAnalysis, "excavationAnalysis must not be null");
        this.transitiveReducer = Objects.requireNonNull(transitiveReducer, "transitiveReducer must not be null");
        this.phaserJsonImporter = Objects.requireNonNull(phaserJsonImporter, "phaserJsonImporter must not be null");
        this.hmdpImporter = Objects.requireNonNull(hmdpImporter, "hmdpImporter must not be null");
        this.oxCalCqlExporter = Objects.requireNonNull(oxCalCqlExporter, "oxCalCqlExporter must not be null");
        this.agentTools = Objects.requireNonNull(agentTools, "agentTools must not be null");
        this.relateContextService = Objects.requireNonNull(
                relateContextService, "relateContextService must not be null");
        this.investigativeAgent = Objects.requireNonNull(investigativeAgent, "investigativeAgent must not be null");
    }

    @GetMapping("/excavations")
    public List<ExcavationRecord> listExcavations() {
        return excavationStore.listExcavations();
    }

    @PostMapping("/excavations")
    public ExcavationRecord createExcavation(@RequestBody ApiPayloads.CreateExcavationRequest request) {
        if (request == null || request.name() == null || request.name().isBlank()) {
            throw new IllegalArgumentException("name is required");
        }
        String slug = request.name().trim().toLowerCase().replaceAll("[^a-z0-9]+", "-").replaceAll("^-|-$", "");
        String suffix = UUID.randomUUID().toString().substring(0, 6);
        String id = (slug.isEmpty() ? "site" : slug) + "-" + suffix;
        String siteCode = (request.siteCode() == null || request.siteCode().isBlank())
                ? id.toUpperCase()
                : request.siteCode().trim();
        String license = (request.license() == null || request.license().isBlank())
                ? "CC-BY-4.0"
                : request.license().trim();
        ExcavationRecord record = new ExcavationRecord(id, request.name().trim(), siteCode, "NATIVE", license);
        excavationStore.createExcavation(record);
        excavationAnalysis.run(id, "Created excavation", StnProtocol.DEFAULT);
        return record;
    }

    @PostMapping("/excavations/{id}/contexts")
    public AnalysisRunResult addContext(
            @PathVariable String id,
            @RequestBody ApiPayloads.AddContextRequest request) {
        if (request == null || request.code() == null || request.code().isBlank()) {
            throw new IllegalArgumentException("code is required");
        }
        excavationStore.loadExcavation(id)
                .orElseThrow(() -> new StoreException("Excavation not found: " + id));
        String contextId = "ctx-" + UUID.randomUUID().toString().substring(0, 8);
        String trench = (request.trench() == null || request.trench().isBlank()) ? "Trench A" : request.trench().trim();
        String contextType = (request.contextType() == null || request.contextType().isBlank())
                ? "DEPOSIT"
                : request.contextType().trim();
        String description = request.description() == null ? "" : request.description().trim();
        excavationStore.addContext(id, new Context(contextId, request.code().trim(), trench, contextType, description));
        return excavationAnalysis.run(id, "Added context " + request.code().trim(), StnProtocol.DEFAULT);
    }

    @PostMapping("/excavations/{id}/relations")
    public AnalysisRunResult addRelation(
            @PathVariable String id,
            @RequestBody ApiPayloads.AddRelationRequest request) {
        if (request == null
                || request.fromContextId() == null
                || request.toContextId() == null
                || request.relationType() == null) {
            throw new IllegalArgumentException("fromContextId, toContextId, and relationType are required");
        }
        if (request.fromContextId().equals(request.toContextId())) {
            throw new IllegalArgumentException("A context cannot relate to itself");
        }
        excavationStore.loadExcavation(id)
                .orElseThrow(() -> new StoreException("Excavation not found: " + id));
        RelationType type = RelationType.valueOf(request.relationType().trim());
        String claimId = "rel-" + UUID.randomUUID().toString().substring(0, 8);
        RelationClaim claim = new RelationClaim(
                claimId,
                request.fromContextId(),
                request.toContextId(),
                type,
                ClaimStatus.ACCEPTED,
                ConfidenceLevel.HIGH,
                optionalNonBlank(request.noteId()),
                request.sourceQuote() == null ? "" : request.sourceQuote().trim(),
                request.recordedBy() == null ? "" : request.recordedBy().trim());
        excavationStore.addRelationClaim(id, claim);
        return excavationAnalysis.run(id, "Added relation " + type.name(), StnProtocol.DEFAULT);
    }

    @PostMapping("/excavations/{id}/notes")
    public FieldNote addFieldNote(
            @PathVariable String id,
            @RequestBody ApiPayloads.AddFieldNoteRequest request) {
        if (request == null || request.contextId() == null || request.text() == null || request.text().isBlank()) {
            throw new IllegalArgumentException("contextId and text are required");
        }
        excavationStore.loadExcavation(id)
                .orElseThrow(() -> new StoreException("Excavation not found: " + id));
        String noteId = "note-" + UUID.randomUUID().toString().substring(0, 8);
        String author = (request.author() == null || request.author().isBlank()) ? "Field Archaeologist" : request.author().trim();
        FieldNote note = new FieldNote(noteId, request.contextId(), author, Instant.now().toString(), request.text().trim());
        excavationStore.addFieldNote(id, note);
        return note;
    }

    @GetMapping("/excavations/{id}")
    public ApiPayloads.ExcavationWorkspaceResponse getExcavation(@PathVariable String id) {
        ExcavationSnapshot snapshot = excavationStore.loadExcavation(id)
                .orElseThrow(() -> new StoreException("Excavation not found: " + id));
        String currentFingerprint = excavationAnalysis.computeInputFingerprint(snapshot, StnProtocol.DEFAULT);
        Optional<AnalysisRunResult> persisted = analysisRunStore.loadLatestRun(id);
        AnalysisRunResult latest = persisted
                .filter(r -> currentFingerprint.equals(r.run().inputFingerprint()))
                .orElseGet(() -> excavationAnalysis.evaluateInMemory(snapshot, "Workspace view", StnProtocol.DEFAULT));
        List<AnalysisRunSummary> runs = analysisRunStore.listRuns(id);
        List<PrecedenceEdge> reducedEdges = computeReducedMatrix(snapshot);

        return new ApiPayloads.ExcavationWorkspaceResponse(
                snapshot.excavation(),
                snapshot.contexts(),
                snapshot.fieldNotes(),
                snapshot.finds(),
                snapshot.datedSamples(),
                snapshot.relationClaims(),
                snapshot.associationClaims(),
                snapshot.interpretations(),
                reducedEdges,
                latest,
                runs,
                investigativeAgent.isOnline());
    }

    @PatchMapping("/claims/relations/{id}")
    public AnalysisRunResult updateRelationClaim(
            @PathVariable String id,
            @RequestBody ApiPayloads.UpdateRelationClaimRequest request) {
        if (request == null || request.status() == null || request.status().isBlank()) {
            throw new IllegalArgumentException("status is required");
        }
        ClaimStatus status = ClaimStatus.valueOf(request.status().trim());
        String excavationId = excavationStore.findExcavationIdByRelationClaim(id)
                .orElseThrow(() -> new StoreException("RelationClaim not found: " + id));
        excavationStore.updateRelationClaimStatus(excavationId, id, status);
        return excavationAnalysis.run(excavationId, "Update relation " + id + " -> " + status, StnProtocol.DEFAULT);
    }

    @PatchMapping("/claims/associations/{id}")
    public AnalysisRunResult updateAssociationClaim(
            @PathVariable String id,
            @RequestBody ApiPayloads.UpdateAssociationClaimRequest request) {
        if (request == null || request.status() == null || request.associationRole() == null) {
            throw new IllegalArgumentException("status and associationRole are required");
        }
        ClaimStatus status = ClaimStatus.valueOf(request.status().trim());
        AssociationRole role = AssociationRole.valueOf(request.associationRole().trim());
        String excavationId = excavationStore.findExcavationIdByAssociationClaim(id)
                .orElseThrow(() -> new StoreException("AssociationClaim not found: " + id));
        excavationStore.updateAssociationClaim(excavationId, id, status, role);
        return excavationAnalysis.run(
                excavationId, "Update association " + id + " -> " + status + "/" + role, StnProtocol.DEFAULT);
    }

    @PostMapping("/finds/{findId}/samples")
    public AnalysisRunResult addSampleDate(
            @PathVariable String findId,
            @RequestBody ApiPayloads.AddSampleDateRequest request) {
        if (request == null) {
            throw new IllegalArgumentException("request body is required");
        }
        String excavationId = excavationStore.findExcavationIdByFind(findId)
                .orElseThrow(() -> new StoreException("Find not found: " + findId));
        String sampleId = (request.sampleId() == null || request.sampleId().isBlank())
                ? "smp-" + UUID.randomUUID().toString().substring(0, 8)
                : request.sampleId();
        DatedSample sample = new DatedSample(
                sampleId,
                findId,
                optionalNonBlank(request.labCode()),
                optionalNonBlank(request.rawMeasurement()),
                optionalNonBlank(request.calibrationCurve()),
                request.calibrationMethod(),
                request.confidenceLevel(),
                request.calibratedIntervals() == null ? List.of() : request.calibratedIntervals(),
                request.hullEarliest(),
                request.hullLatest(),
                request.isConservativeHull());
        AssociationClaim association = new AssociationClaim(
                "assoc-" + UUID.randomUUID().toString().substring(0, 8),
                sampleId,
                request.contextId(),
                LifecycleStage.valueOf(request.stage()),
                AssociationRole.valueOf(request.associationRole()),
                ConstraintType.valueOf(request.constraintType()),
                ClaimStatus.ACCEPTED,
                ConfidenceLevel.HIGH,
                optionalNonBlank(request.noteId()),
                request.sourceQuote() == null ? "" : request.sourceQuote(),
                request.recordedBy() == null ? "" : request.recordedBy());
        excavationStore.addDatedSample(excavationId, sample, association);
        return excavationAnalysis.run(excavationId, "Add dated sample " + sampleId, StnProtocol.DEFAULT);
    }

    @PostMapping("/excavations/{id}/counterfactual")
    public AnalysisRunResult evaluateCounterfactual(
            @PathVariable String id,
            @RequestBody ApiPayloads.CounterfactualRequest request) {
        if (request == null) {
            throw new IllegalArgumentException("request body is required");
        }
        return agentTools.evaluateCounterfactual(id, request.claimId(), request.newStatus(), request.newRole());
    }

    @GetMapping("/excavations/{id}/runs")
    public List<AnalysisRunSummary> listRuns(@PathVariable String id) {
        return analysisRunStore.listRuns(id);
    }

    @GetMapping("/runs/{runId}/diff")
    public List<BoundDiffRow> diffRun(@PathVariable String runId) {
        return analysisRunStore.diffBoundsAgainstPrevious(runId);
    }

    @GetMapping("/conflicts/{conflictSetId}/notes")
    public List<ConflictNoteHit> conflictNotes(@PathVariable String conflictSetId) {
        return excavationStore.findConflictNeighborhoodNotes(conflictSetId);
    }

    @GetMapping("/excavations/{id}/contexts/{contextId}/trace")
    public ContextBundles.ChronologyExplanationBundle traceContextChronology(
            @PathVariable String id,
            @PathVariable String contextId) {
        return relateContextService.explainChronology(id, contextId);
    }

    @PostMapping("/inspector/cypher")
    public QueryResult runReadOnlyCypher(@RequestBody ApiPayloads.CypherQueryRequest request) {
        if (request == null) {
            throw new IllegalArgumentException("request body is required");
        }
        int limit = request.limit() == null ? DEFAULT_INSPECTOR_LIMIT : request.limit();
        Map<String, Object> params = request.params() == null ? Map.of() : request.params();
        return excavationStore.queryReadOnly(request.cypher(), params, limit);
    }

    @PostMapping(path = "/imports/phaser", consumes = MediaType.APPLICATION_JSON_VALUE)
    public AnalysisRunResult importPhaser(@RequestBody byte[] payload) {
        ExcavationSnapshot snapshot = phaserJsonImporter.parseBytes(payload);
        excavationStore.saveExcavation(snapshot);
        return excavationAnalysis.run(snapshot.excavation().id(), "Phaser JSON import", StnProtocol.DEFAULT);
    }

    @PostMapping(path = "/imports/hmdp", consumes = "application/zip")
    public AnalysisRunResult importHmdp(@RequestBody byte[] payload) {
        ExcavationSnapshot snapshot = hmdpImporter.parseZipBytes(payload);
        excavationStore.saveExcavation(snapshot);
        return excavationAnalysis.run(snapshot.excavation().id(), "HMDP ZIP import", StnProtocol.DEFAULT);
    }

    @GetMapping(path = "/excavations/{id}/export/oxcal", produces = MediaType.TEXT_PLAIN_VALUE)
    public String exportOxCal(@PathVariable String id) {
        ExcavationSnapshot snapshot = excavationStore.loadExcavation(id)
                .orElseThrow(() -> new StoreException("Excavation not found: " + id));
        return oxCalCqlExporter.export(snapshot);
    }

    @PostMapping("/excavations/{id}/agent/ask")
    public AgentResponse askAgent(
            @PathVariable String id,
            @RequestBody ApiPayloads.AgentAskRequest request) {
        if (request == null) {
            throw new IllegalArgumentException("request body is required");
        }
        return investigativeAgent.investigate(id, request.question());
    }

    private List<PrecedenceEdge> computeReducedMatrix(ExcavationSnapshot snapshot) {
        List<PrecedenceEdge> raw = new ArrayList<>();
        for (RelationClaim claim : snapshot.relationClaims()) {
            if (claim.status() == ClaimStatus.ACCEPTED && isStrictPrecedence(claim.relationType())) {
                raw.add(new PrecedenceEdge(claim.fromContextId(), claim.toContextId()));
            }
        }
        try {
            return transitiveReducer.reduce(raw);
        } catch (IllegalArgumentException cyclic) {
            return List.copyOf(raw);
        }
    }

    private static boolean isStrictPrecedence(RelationType type) {
        return type == RelationType.ABOVE
                || type == RelationType.CUTS
                || type == RelationType.FILLS
                || type == RelationType.SEALS;
    }

    private static Optional<String> optionalNonBlank(String value) {
        return (value == null || value.isBlank()) ? Optional.empty() : Optional.of(value);
    }
}
