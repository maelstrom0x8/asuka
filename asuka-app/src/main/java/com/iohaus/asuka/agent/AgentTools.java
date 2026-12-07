package com.iohaus.asuka.agent;

import com.iohaus.asuka.ExcavationAnalysis;
import com.iohaus.asuka.engine.StnProtocol;
import com.iohaus.asuka.excavation.AssociationClaim;
import com.iohaus.asuka.excavation.AssociationRole;
import com.iohaus.asuka.excavation.ClaimStatus;
import com.iohaus.asuka.excavation.ConfidenceLevel;
import com.iohaus.asuka.excavation.Context;
import com.iohaus.asuka.excavation.FieldNote;
import com.iohaus.asuka.excavation.RelationClaim;
import com.iohaus.asuka.excavation.RelationType;
import com.iohaus.asuka.store.AnalysisRunResult;
import com.iohaus.asuka.store.ConflictNoteHit;
import com.iohaus.asuka.store.ExcavationSnapshot;
import com.iohaus.asuka.store.ExcavationStore;
import com.iohaus.asuka.store.QueryResult;
import com.iohaus.asuka.store.ReadOnlyViolationException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;

public final class AgentTools {

    public static final int AGENT_QUERY_ROW_LIMIT = 50;

    private final ExcavationStore excavationStore;
    private final ExcavationAnalysis excavationAnalysis;
    private final RelateContextService contextService;
    private final ThreadLocal<List<String>> invokedTools = ThreadLocal.withInitial(ArrayList::new);

    public AgentTools(
            ExcavationStore excavationStore,
            ExcavationAnalysis excavationAnalysis,
            RelateContextService contextService) {
        this.excavationStore = Objects.requireNonNull(excavationStore, "excavationStore must not be null");
        this.excavationAnalysis = Objects.requireNonNull(excavationAnalysis, "excavationAnalysis must not be null");
        this.contextService = Objects.requireNonNull(contextService, "contextService must not be null");
    }

    public void resetInvokedTools() {
        invokedTools.get().clear();
    }

    public List<String> drainInvokedTools() {
        List<String> snapshot = List.copyOf(invokedTools.get());
        invokedTools.remove();
        return snapshot;
    }

    private void recordTool(String name) {
        List<String> list = invokedTools.get();
        if (!list.contains(name)) {
            list.add(name);
        }
    }

    @Tool(name = "inspect_graph_schema", description = "Return the excavation graph node labels, relationship types, claim status semantics, and detached association roles.")
    public ContextBundles.GraphSchemaBundle inspectGraphSchema() {
        recordTool("inspect_graph_schema");
        return contextService.inspectGraphSchema();
    }

    @Tool(name = "explain_chronology", description = "Return the latest AnalysisRun implied bounds for a context alongside its constraining claims, cited field notes, laboratory records, and uncertainties.")
    public ContextBundles.ChronologyExplanationBundle explainChronology(
            @ToolParam(description = "Excavation id") String excavationId,
            @ToolParam(description = "Context id") String contextId) {
        recordTool("explain_chronology");
        return contextService.explainChronology(excavationId, contextId);
    }

    @Tool(name = "trace_evidence", description = "Trace a CONTEXT, CONFLICT_SET, RELATION_CLAIM, or ASSOCIATION_CLAIM back to its participating claims, DatedSample lab records, and FieldNote observations.")
    public ContextBundles.RelatedEvidenceBundle traceEvidence(
            @ToolParam(description = "Excavation id") String excavationId,
            @ToolParam(description = "Target type: CONTEXT, CONFLICT_SET, RELATION_CLAIM, or ASSOCIATION_CLAIM") String targetType,
            @ToolParam(description = "Target entity id") String targetId) {
        recordTool("trace_evidence");
        return contextService.traceEvidence(excavationId, targetType, targetId);
    }

    @Tool(name = "find_related_evidence", description = "Retrieve prioritized, per-category bounded contexts, accepted claims, associations, samples, finds, and field notes within 1 to 2 stratigraphic hops of a context.")
    public ContextBundles.RelatedEvidenceBundle findRelatedEvidence(
            @ToolParam(description = "Excavation id") String excavationId,
            @ToolParam(description = "Root context id") String contextId,
            @ToolParam(description = "Maximum traversal hops (1 or 2)", required = false) Integer maxHops) {
        recordTool("find_related_evidence");
        return contextService.findRelatedEvidence(excavationId, contextId, maxHops == null ? 2 : maxHops);
    }

    @Tool(name = "compare_interpretations", description = "Compare shared and diverging assumptions, statuses, and conflicts between two competing interpretations.")
    public ContextBundles.InterpretationComparisonBundle compareInterpretations(
            @ToolParam(description = "Excavation id") String excavationId,
            @ToolParam(description = "First interpretation id") String interpretationIdA,
            @ToolParam(description = "Second interpretation id") String interpretationIdB) {
        recordTool("compare_interpretations");
        return contextService.compareInterpretations(excavationId, interpretationIdA, interpretationIdB);
    }

    @Tool(name = "identify_missing_evidence", description = "Return ranked next-investigation candidates from the latest AnalysisRun alongside undated datable finds (with context IDs and field note citations), proposed or disputed claims, and detached associations.")
    public ContextBundles.MissingEvidenceBundle identifyMissingEvidence(
            @ToolParam(description = "Excavation id") String excavationId) {
        recordTool("identify_missing_evidence");
        return contextService.identifyMissingEvidence(excavationId);
    }

    @Tool(name = "query_excavation_graph", description = "Run a strictly read-only Cypher query against the Relate excavation graph (max 50 rows).")
    public QueryResult queryExcavationGraph(
            @ToolParam(description = "Read-only Cypher MATCH/RETURN query") String cypher) {
        recordTool("query_excavation_graph");
        try {
            return excavationStore.queryReadOnly(cypher, Map.of(), AGENT_QUERY_ROW_LIMIT);
        } catch (ReadOnlyViolationException e) {
            throw new AgentGuardrailException("Read-only guardrail violation: " + e.getMessage(), e);
        }
    }

    @Tool(name = "search_field_notes", description = "Retrieve field notes around a conflict set (2-hop neighborhood) or matching a keyword in an excavation.")
    public List<ConflictNoteHit> searchFieldNotes(
            @ToolParam(description = "Excavation id") String excavationId,
            @ToolParam(description = "Optional ConflictSet id for 2-hop expansion", required = false) String conflictSetId,
            @ToolParam(description = "Optional keyword filter", required = false) String keyword) {
        recordTool("search_field_notes");
        if (conflictSetId != null && !conflictSetId.isBlank()) {
            return excavationStore.findConflictNeighborhoodNotes(conflictSetId);
        }
        ExcavationSnapshot snapshot = excavationStore.loadExcavation(excavationId)
                .orElseThrow(() -> new AgentGuardrailException("Unknown excavation: " + excavationId));
        Map<String, Context> ctxById = new HashMap<>();
        for (Context c : snapshot.contexts()) {
            ctxById.put(c.id(), c);
        }
        String needle = keyword == null ? "" : keyword.toLowerCase(Locale.ROOT).trim();
        List<ConflictNoteHit> hits = new ArrayList<>();
        for (FieldNote note : snapshot.fieldNotes()) {
            if (needle.isEmpty() || note.text().toLowerCase(Locale.ROOT).contains(needle)) {
                Context ctx = ctxById.get(note.contextId());
                if (ctx != null) {
                    hits.add(new ConflictNoteHit(ctx.code(), ctx.trench(), note.id(), note.text()));
                }
            }
        }
        return List.copyOf(hits);
    }

    @Tool(name = "evaluate_counterfactual", description = "Evaluate a hypothetical claim status or association role toggle in memory without mutating the Relate store.")
    public AnalysisRunResult evaluateCounterfactual(
            @ToolParam(description = "Excavation id") String excavationId,
            @ToolParam(description = "RelationClaim or AssociationClaim id to toggle") String claimId,
            @ToolParam(description = "Hypothetical ClaimStatus (PROPOSED, ACCEPTED, DISPUTED, REJECTED)") String newStatus,
            @ToolParam(description = "Optional hypothetical AssociationRole for AssociationClaim", required = false) String newRole) {
        recordTool("evaluate_counterfactual");
        ExcavationSnapshot snapshot = excavationStore.loadExcavation(excavationId)
                .orElseThrow(() -> new AgentGuardrailException("Unknown excavation: " + excavationId));
        ClaimStatus status = parseEnum(ClaimStatus.class, newStatus, "newStatus");
        Optional<AssociationRole> role = (newRole == null || newRole.isBlank())
                ? Optional.empty()
                : Optional.of(parseEnum(AssociationRole.class, newRole, "newRole"));

        boolean matched = false;
        List<RelationClaim> relations = new ArrayList<>(snapshot.relationClaims().size());
        for (RelationClaim r : snapshot.relationClaims()) {
            if (r.id().equals(claimId)) {
                relations.add(r.withStatus(status));
                matched = true;
            } else {
                relations.add(r);
            }
        }

        List<AssociationClaim> associations = new ArrayList<>(snapshot.associationClaims().size());
        for (AssociationClaim a : snapshot.associationClaims()) {
            if (a.id().equals(claimId)) {
                AssociationClaim updated = a.withStatus(status);
                if (role.isPresent()) {
                    updated = updated.withRole(role.get());
                }
                associations.add(updated);
                matched = true;
            } else {
                associations.add(a);
            }
        }

        if (!matched) {
            throw new AgentGuardrailException("Claim not found in excavation " + excavationId + ": " + claimId);
        }

        ExcavationSnapshot hypothetical = new ExcavationSnapshot(
                snapshot.excavation(),
                snapshot.contexts(),
                snapshot.fieldNotes(),
                snapshot.finds(),
                snapshot.datedSamples(),
                relations,
                associations,
                snapshot.interpretations());
        return excavationAnalysis.evaluateInMemory(hypothetical, "Counterfactual " + claimId, StnProtocol.DEFAULT);
    }

    @Tool(name = "draft_evidence_proposal", description = "Draft a PROPOSED RelationClaim anchored to an exact verbatim quote from an existing FieldNote for human review.")
    public RelationClaim draftEvidenceProposal(
            @ToolParam(description = "Excavation id") String excavationId,
            @ToolParam(description = "Source context id") String fromContextId,
            @ToolParam(description = "Target context id") String toContextId,
            @ToolParam(description = "RelationType (ABOVE, CUTS, FILLS, SEALS, EQUIVALENT_INTERVAL, CONTEMPORARY_WITH, CORRELATES_WITH, ABUTS)") String relationType,
            @ToolParam(description = "Existing FieldNote id supporting this proposal") String noteId,
            @ToolParam(description = "Exact verbatim substring quote from the cited FieldNote") String sourceQuote) {
        recordTool("draft_evidence_proposal");
        if (noteId == null || noteId.isBlank()) {
            throw new AgentGuardrailException("Draft proposal requires an existing FieldNote id");
        }
        if (sourceQuote == null || sourceQuote.isBlank()) {
            throw new AgentGuardrailException("Draft proposal requires a verbatim sourceQuote from the cited FieldNote");
        }
        ExcavationSnapshot snapshot = excavationStore.loadExcavation(excavationId)
                .orElseThrow(() -> new AgentGuardrailException("Unknown excavation: " + excavationId));

        FieldNote citedNote = snapshot.fieldNotes().stream()
                .filter(n -> n.id().equals(noteId))
                .findFirst()
                .orElseThrow(() -> new AgentGuardrailException("Cited FieldNote does not exist: " + noteId));

        if (!citedNote.text().contains(sourceQuote)) {
            throw new AgentGuardrailException("sourceQuote must be an exact verbatim substring of FieldNote " + noteId);
        }

        boolean fromExists = snapshot.contexts().stream().anyMatch(c -> c.id().equals(fromContextId));
        boolean toExists = snapshot.contexts().stream().anyMatch(c -> c.id().equals(toContextId));
        if (!fromExists || !toExists) {
            throw new AgentGuardrailException("Draft proposal references unknown context id");
        }

        RelationType parsedType = parseEnum(RelationType.class, relationType, "relationType");
        RelationClaim draft = new RelationClaim(
                "prop-" + UUID.randomUUID().toString().substring(0, 8),
                fromContextId,
                toContextId,
                parsedType,
                ClaimStatus.PROPOSED,
                ConfidenceLevel.MEDIUM,
                Optional.of(noteId),
                sourceQuote,
                "investigative-agent");

        excavationStore.createProposedRelationClaim(excavationId, draft);
        return draft;
    }

    private static <E extends Enum<E>> E parseEnum(Class<E> enumType, String raw, String field) {
        if (raw == null || raw.isBlank()) {
            throw new AgentGuardrailException("Missing required enum value for " + field);
        }
        try {
            return Enum.valueOf(enumType, raw.trim());
        } catch (IllegalArgumentException e) {
            throw new AgentGuardrailException("Invalid value '" + raw + "' for " + field, e);
        }
    }
}
