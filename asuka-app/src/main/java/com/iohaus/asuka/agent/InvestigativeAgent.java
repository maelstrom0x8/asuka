package com.iohaus.asuka.agent;

import com.iohaus.asuka.ExcavationAnalysis;
import com.iohaus.asuka.engine.StnProtocol;
import com.iohaus.asuka.excavation.InterpretationOutcome;
import com.iohaus.asuka.excavation.InvestigationCandidate;
import com.iohaus.asuka.store.AnalysisRunResult;
import com.iohaus.asuka.store.ConflictNoteHit;
import com.iohaus.asuka.store.ExcavationSnapshot;
import com.iohaus.asuka.store.ExcavationStore;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.client.ChatClient;

public final class InvestigativeAgent {

    private static final Logger LOG = LoggerFactory.getLogger(InvestigativeAgent.class);

    private static final String SYSTEM_PROMPT = """
            You are Asuka's non-authoritative archaeological investigative assistant.
            Use the typed context tools (inspect_graph_schema, explain_chronology, trace_evidence, find_related_evidence, compare_interpretations, identify_missing_evidence) and evaluate_counterfactual before answering.
            Cite exact entity IDs (Context, FieldNote, DatedSample, RelationClaim, AssociationClaim, Interpretation, AnalysisRun) returned by tools.
            Clearly separate: (1) primary field observations and lab records, (2) human-accepted assertions, (3) deterministic engine derivations, and (4) uncertainties or proposed drafts.
            Never invent dates, lab codes, links, or field observations.
            If proposing a new stratigraphic relation, use draft_evidence_proposal with an exact verbatim FieldNote quote; human review is required before it enters the temporal model.
            """;

    private final Optional<ChatClient> chatClient;
    private final AgentTools agentTools;
    private final ExcavationStore excavationStore;
    private final ExcavationAnalysis excavationAnalysis;

    public InvestigativeAgent(
            Optional<ChatClient> chatClient,
            AgentTools agentTools,
            ExcavationStore excavationStore,
            ExcavationAnalysis excavationAnalysis) {
        this.chatClient = Objects.requireNonNull(chatClient, "chatClient must not be null");
        this.agentTools = Objects.requireNonNull(agentTools, "agentTools must not be null");
        this.excavationStore = Objects.requireNonNull(excavationStore, "excavationStore must not be null");
        this.excavationAnalysis = Objects.requireNonNull(excavationAnalysis, "excavationAnalysis must not be null");
    }

    public boolean isOnline() {
        return chatClient.isPresent();
    }

    public AgentResponse investigate(String excavationId, String question) {
        if (excavationId == null || excavationId.isBlank()) {
            throw new IllegalArgumentException("excavationId must not be blank");
        }
        if (question == null || question.isBlank()) {
            throw new IllegalArgumentException("question must not be blank");
        }

        if (chatClient.isPresent()) {
            agentTools.resetInvokedTools();
            try {
                String content = chatClient.get()
                        .prompt()
                        .system(SYSTEM_PROMPT)
                        .user("Excavation ID: " + excavationId + "\nQuestion: " + question)
                        .tools(agentTools)
                        .call()
                        .content();
                List<String> usedTools = agentTools.drainInvokedTools();
                List<ConflictNoteHit> notes = agentTools.searchFieldNotes(excavationId, null, "");
                agentTools.drainInvokedTools();
                return new AgentResponse(
                        true,
                        "SPRING_AI",
                        content == null ? "" : content,
                        usedTools,
                        notes);
            } catch (RuntimeException ex) {
                LOG.warn("LLM investigation failed for excavation '{}'; degrading to offline summary", excavationId, ex);
                agentTools.drainInvokedTools();
                return offlineSummary(excavationId, question, "OFFLINE_FALLBACK");
            }
        }
        return offlineSummary(excavationId, question, "OFFLINE");
    }

    private AgentResponse offlineSummary(String excavationId, String question, String mode) {
        ExcavationSnapshot snapshot = excavationStore.loadExcavation(excavationId)
                .orElseThrow(() -> new AgentGuardrailException("Unknown excavation: " + excavationId));
        AnalysisRunResult eval = excavationAnalysis.evaluateInMemory(snapshot, "Offline agent inspection", StnProtocol.DEFAULT);
        List<ConflictNoteHit> notes = agentTools.searchFieldNotes(excavationId, null, "");

        StringBuilder summary = new StringBuilder();
        summary.append("Offline investigative summary for ").append(snapshot.excavation().name()).append(".\n");
        if (eval.run().isFeasible()) {
            summary.append("Accepted stratigraphy and dating constraints are consistent.\n");
        } else {
            summary.append("Conflict detected: ").append(eval.conflictSet().map(c -> c.summary()).orElse("inconsistent")).append(".\n");
        }

        List<String> interpLines = new ArrayList<>();
        for (InterpretationOutcome outcome : eval.interpretationOutcomes()) {
            interpLines.add(outcome.interpretationId() + ": " + outcome.status());
        }
        if (!interpLines.isEmpty()) {
            summary.append("Interpretations: ").append(String.join("; ", interpLines)).append(".\n");
        }
        if (!eval.rankedInvestigations().isEmpty()) {
            InvestigationCandidate top = eval.rankedInvestigations().getFirst();
            summary.append("Top next investigation: ").append(top.targetLabel())
                    .append(" (minEliminated=").append(top.minEliminated())
                    .append(", avgEliminated=").append(String.format("%.2f", top.avgEliminated())).append(").");
        }

        return new AgentResponse(
                false,
                mode,
                summary.toString(),
                List.of("search_field_notes", "evaluate_counterfactual"),
                notes);
    }
}
