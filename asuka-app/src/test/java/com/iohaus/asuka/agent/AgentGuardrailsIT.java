package com.iohaus.asuka.agent;

import com.iohaus.asuka.ExcavationAnalysis;
import com.iohaus.asuka.engine.BellmanFordSolver;
import com.iohaus.asuka.engine.BoundsComputer;
import com.iohaus.asuka.engine.InterpretationEvaluator;
import com.iohaus.asuka.engine.NextInvestigationRanker;
import com.iohaus.asuka.engine.QuickXplainConflictFinder;
import com.iohaus.asuka.engine.StnGraphBuilder;
import com.iohaus.asuka.excavation.ClaimStatus;
import com.iohaus.asuka.excavation.RelationClaim;
import com.iohaus.asuka.io.PhaserJsonImporter;
import com.iohaus.asuka.store.AnalysisRunResult;
import com.iohaus.asuka.store.AnalysisRunStore;
import com.iohaus.asuka.store.ExcavationSnapshot;
import com.iohaus.asuka.store.ExcavationStore;
import com.iohaus.asuka.store.RelateStore;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AgentGuardrailsIT {

    @TempDir
    Path tempDir;

    @Test
    void enforcesOfflineOperationReadOnlyQueriesNoMutationCounterfactualsAndProposedOnlyDrafts() {
        Path fixture = Path.of("..", "fixtures", "alder-ridge", "excavation.json").normalize();
        Path storeDir = tempDir.resolve("agent-guardrail-store");
        JsonMapper jsonMapper = JsonMapper.builder().build();

        try (RelateStore relateStore = RelateStore.open(storeDir)) {
            ExcavationStore excavationStore = new ExcavationStore(relateStore, jsonMapper);
            AnalysisRunStore runStore = new AnalysisRunStore(relateStore, jsonMapper);
            StnGraphBuilder graphBuilder = new StnGraphBuilder();
            BellmanFordSolver solver = new BellmanFordSolver();
            BoundsComputer boundsComputer = new BoundsComputer();
            QuickXplainConflictFinder conflictFinder = new QuickXplainConflictFinder(solver);
            InterpretationEvaluator evaluator = new InterpretationEvaluator(
                    graphBuilder, solver, boundsComputer, conflictFinder);
            NextInvestigationRanker ranker = new NextInvestigationRanker(evaluator);
            ExcavationAnalysis analysis = new ExcavationAnalysis(
                    excavationStore, runStore, graphBuilder, solver, boundsComputer, conflictFinder, evaluator, ranker);

            new PhaserJsonImporter(jsonMapper).importFile(fixture, excavationStore);

            RelateContextService contextService = new RelateContextService(excavationStore, runStore, analysis);
            AgentTools tools = new AgentTools(excavationStore, analysis, contextService);
            InvestigativeAgent agent = new InvestigativeAgent(
                    Optional.empty(), tools, excavationStore, analysis);

            assertThat(agent.isOnline()).isFalse();
            AgentResponse offline = agent.investigate("exc-alder-ridge", "What should we date next?");
            assertThat(offline.online()).isFalse();
            assertThat(offline.mode()).isEqualTo("OFFLINE");
            assertThat(offline.answer()).contains("S-09");

            assertThatThrownBy(() -> tools.queryExcavationGraph("CREATE (:Context {id: 'injected'})"))
                    .isInstanceOf(AgentGuardrailException.class);

            AnalysisRunResult cf = tools.evaluateCounterfactual(
                    "exc-alder-ridge", "assoc-04", "ACCEPTED", "USE_PHASE_DEPOSIT");
            assertThat(cf.run().isFeasible()).isFalse();
            assertThat(runStore.listRuns("exc-alder-ridge")).isEmpty();

            assertThatThrownBy(() -> tools.draftEvidenceProposal(
                    "exc-alder-ridge", "ctx-105", "ctx-101", "ABOVE", "missing-note", "quote"))
                    .isInstanceOf(AgentGuardrailException.class)
                    .hasMessageContaining("does not exist");

            assertThatThrownBy(() -> tools.draftEvidenceProposal(
                    "exc-alder-ridge", "ctx-105", "ctx-101", "ABOVE", "note-01", "hallucinated text not in note"))
                    .isInstanceOf(AgentGuardrailException.class)
                    .hasMessageContaining("exact verbatim substring");

            RelationClaim proposed = tools.draftEvidenceProposal(
                    "exc-alder-ridge",
                    "ctx-102",
                    "ctx-101",
                    "ABUTS",
                    "note-01",
                    "Foundation footing C-102 rests directly on hearth clay C-101");
            assertThat(proposed.status()).isEqualTo(ClaimStatus.PROPOSED);
            assertThat(proposed.noteId()).contains("note-01");

            ExcavationSnapshot reloaded = excavationStore.loadExcavation("exc-alder-ridge").orElseThrow();
            assertThat(reloaded.relationClaims())
                    .anyMatch(c -> c.id().equals(proposed.id()) && c.status() == ClaimStatus.PROPOSED);

            ContextBundles.GraphSchemaBundle schema = tools.inspectGraphSchema();
            assertThat(schema.nodeLabels()).contains("Excavation", "Context", "FieldNote", "AnalysisRun");
            assertThat(schema.detachedAssociationRoles()).contains("SUSPECTED_INTRUSIVE", "SUSPECTED_RESIDUAL");

            ContextBundles.ChronologyExplanationBundle explanation = tools.explainChronology("exc-alder-ridge", "ctx-101");
            assertThat(explanation.contextCode()).isEqualTo("C-101");
            assertThat(explanation.constrainingClaims()).isNotEmpty();
            assertThat(explanation.boundPaths()).isNotEmpty();
            assertThat(explanation.boundPaths())
                    .allSatisfy(path -> assertThat(path.steps()).isNotEmpty())
                    .anySatisfy(path -> assertThat(path.steps())
                            .anyMatch(step -> step.source().entityId().equals("assoc-01")));
            assertThat(explanation.laboratoryRecords()).anyMatch(r -> r.entityId().equals("smp-01"));

            ContextBundles.RelatedEvidenceBundle trace = tools.traceEvidence("exc-alder-ridge", "ASSOCIATION_CLAIM", "assoc-01");
            assertThat(trace.items()).anyMatch(i -> i.entityId().equals("smp-01") && i.layer() == ContextBundles.EpistemicLayer.LAB_RECORD);
            assertThat(trace.items()).anyMatch(i -> i.entityId().equals("note-01") && i.layer() == ContextBundles.EpistemicLayer.OBSERVATION);

            ContextBundles.RelatedEvidenceBundle related = tools.findRelatedEvidence("exc-alder-ridge", "ctx-102", 2);
            assertThat(related.items()).anyMatch(i -> i.entityId().equals("note-02"));
            assertThat(related.items()).anyMatch(i -> i.entityType().equals("Find"));
            assertThat(related.items()).anyMatch(i -> i.entityType().equals("DatedSample"));
            assertThat(related.items()).anyMatch(i -> i.entityType().equals("AssociationClaim"));
            assertThat(related.items())
                    .noneMatch(i -> i.entityId().equals("ctx-202") || i.entityId().equals("rel-theory-a"));

            excavationStore.addRelationClaim(
                    "exc-alder-ridge",
                    new com.iohaus.asuka.excavation.RelationClaim(
                            "rel-corr-01",
                            "ctx-101",
                            "ctx-102",
                            com.iohaus.asuka.excavation.RelationType.CORRELATES_WITH,
                            com.iohaus.asuka.excavation.ClaimStatus.ACCEPTED,
                            com.iohaus.asuka.excavation.ConfidenceLevel.HIGH,
                            java.util.Optional.of("note-01"),
                            "Foundation footing C-102 rests directly on hearth clay C-101",
                            "M. Okafor"));
            excavationStore.addRelationClaim(
                    "exc-alder-ridge",
                    new com.iohaus.asuka.excavation.RelationClaim(
                            "rel-disputed-01",
                            "ctx-101",
                            "ctx-201",
                            com.iohaus.asuka.excavation.RelationType.ABOVE,
                            com.iohaus.asuka.excavation.ClaimStatus.DISPUTED,
                            com.iohaus.asuka.excavation.ConfidenceLevel.LOW,
                            java.util.Optional.empty(),
                            "",
                            "M. Okafor"));
            excavationStore.addDatedSample(
                    "exc-alder-ridge",
                    new com.iohaus.asuka.excavation.DatedSample(
                            "smp-nonhull",
                            "find-01",
                            java.util.Optional.of("OxA-99999"),
                            java.util.Optional.of("940 +/- 20 BP"),
                            java.util.Optional.of("IntCal20"),
                            "OxCal 4.4",
                            0.954,
                            java.util.List.of(new com.iohaus.asuka.excavation.CalibratedInterval(1030, 1155, 0.954)),
                            1030,
                            1155,
                            false),
                    new com.iohaus.asuka.excavation.AssociationClaim(
                            "assoc-nonhull",
                            "smp-nonhull",
                            "ctx-101",
                            com.iohaus.asuka.excavation.LifecycleStage.FORMATION,
                            com.iohaus.asuka.excavation.AssociationRole.PRIMARY_DEPOSITION,
                            com.iohaus.asuka.excavation.ConstraintType.CONTAINED_WITHIN,
                            com.iohaus.asuka.excavation.ClaimStatus.ACCEPTED,
                            com.iohaus.asuka.excavation.ConfidenceLevel.HIGH,
                            java.util.Optional.empty(),
                            "",
                            "M. Okafor"));

            ContextBundles.ChronologyExplanationBundle filteredExplanation = tools.explainChronology("exc-alder-ridge", "ctx-101");
            assertThat(filteredExplanation.constrainingClaims())
                    .noneMatch(i -> i.entityId().equals("rel-corr-01") || i.entityId().equals("assoc-nonhull"));
            assertThat(filteredExplanation.uncertainties())
                    .anyMatch(u -> u.contains("rel-corr-01"))
                    .anyMatch(u -> u.contains("assoc-nonhull"));

            ContextBundles.RelatedEvidenceBundle disputedTrace = tools.traceEvidence("exc-alder-ridge", "RELATION_CLAIM", "rel-disputed-01");
            assertThat(disputedTrace.items())
                    .anyMatch(i -> i.entityId().equals("rel-disputed-01")
                            && i.layer() == ContextBundles.EpistemicLayer.DISPUTED_ASSERTION);

            ContextBundles.RelatedEvidenceBundle noDisputedHop = tools.findRelatedEvidence("exc-alder-ridge", "ctx-101", 1);
            assertThat(noDisputedHop.items()).noneMatch(i -> i.entityId().equals("ctx-201"));

            excavationStore.addRelationClaim(
                    "exc-alder-ridge",
                    new com.iohaus.asuka.excavation.RelationClaim(
                            "rel-priority-disputed",
                            "ctx-101",
                            "ctx-102",
                            com.iohaus.asuka.excavation.RelationType.ABOVE,
                            com.iohaus.asuka.excavation.ClaimStatus.DISPUTED,
                            com.iohaus.asuka.excavation.ConfidenceLevel.LOW,
                            java.util.Optional.empty(),
                            "",
                            "M. Okafor"));
            excavationStore.addRelationClaim(
                    "exc-alder-ridge",
                    new com.iohaus.asuka.excavation.RelationClaim(
                            "rel-priority-proposed",
                            "ctx-101",
                            "ctx-102",
                            com.iohaus.asuka.excavation.RelationType.ABOVE,
                            com.iohaus.asuka.excavation.ClaimStatus.PROPOSED,
                            com.iohaus.asuka.excavation.ConfidenceLevel.LOW,
                            java.util.Optional.empty(),
                            "",
                            "M. Okafor"));
            List<String> prioritizedRelationIds = tools.findRelatedEvidence("exc-alder-ridge", "ctx-101", 1)
                    .items().stream()
                    .filter(i -> i.entityType().equals("RelationClaim"))
                    .map(ContextBundles.EvidenceItem::entityId)
                    .toList();
            assertThat(prioritizedRelationIds.indexOf("rel-corr-01"))
                    .isLessThan(prioritizedRelationIds.indexOf("rel-priority-disputed"));
            assertThat(prioritizedRelationIds.indexOf("rel-priority-disputed"))
                    .isLessThan(prioritizedRelationIds.indexOf("rel-priority-proposed"));

            ContextBundles.InterpretationComparisonBundle comparison = tools.compareInterpretations("exc-alder-ridge", "interp-a", "interp-b");
            assertThat(comparison.onlyInA()).extracting(ContextBundles.EvidenceItem::entityId).containsExactly("rel-theory-a");
            assertThat(comparison.onlyInB()).extracting(ContextBundles.EvidenceItem::entityId).containsExactly("rel-theory-b");

            ContextBundles.MissingEvidenceBundle missing = tools.identifyMissingEvidence("exc-alder-ridge");
            assertThat(missing.rankedInvestigations())
                    .anyMatch(i -> i.entityId().equals("find-09") && i.status().equals("RANK_1"));
            assertThat(missing.undatedDatableFinds())
                    .anyMatch(i -> i.entityId().equals("find-09")
                            && i.status().equals("UNDATED")
                            && i.relationshipPath().contains("ctx-202")
                            && i.noteId().equals("note-04"))
                    .anyMatch(i -> i.entityId().equals("find-04") && i.status().equals("RECORD_ONLY_SAMPLE"));
            assertThat(missing.detachedAssociations()).extracting(ContextBundles.EvidenceItem::entityId).contains("assoc-04");

            for (int n = 1; n <= 15; n++) {
                excavationStore.addFieldNote(
                        "exc-alder-ridge",
                        new com.iohaus.asuka.excavation.FieldNote(
                                "note-bulk-" + n,
                                "ctx-101",
                                "M. Okafor",
                                "2026-06-16T08:00:00Z",
                                "Bulk observation " + n + " on basal hearth C-101."));
            }
            ContextBundles.RelatedEvidenceBundle quotaBounded = tools.findRelatedEvidence("exc-alder-ridge", "ctx-101", 2);
            assertThat(quotaBounded.items().stream().filter(i -> i.entityType().equals("FieldNote")).count())
                    .isLessThanOrEqualTo(8);
            assertThat(quotaBounded.items()).anyMatch(i -> i.entityType().equals("RelationClaim"));
            assertThat(quotaBounded.items()).anyMatch(i -> i.entityType().equals("AssociationClaim"));
            assertThat(quotaBounded.items()).anyMatch(i -> i.entityType().equals("DatedSample"));

            excavationStore.updateAssociationClaim(
                    "exc-alder-ridge",
                    "assoc-04",
                    com.iohaus.asuka.excavation.ClaimStatus.ACCEPTED,
                    com.iohaus.asuka.excavation.AssociationRole.USE_PHASE_DEPOSIT);
            excavationStore.addFieldNote(
                    "exc-alder-ridge",
                    new com.iohaus.asuka.excavation.FieldNote(
                            "note-conflict-context-only",
                            "ctx-103",
                            "M. Okafor",
                            "2026-06-16T09:00:00Z",
                            "Additional context observation not cited by a conflict claim."));
            var conflictRun = analysis.run(
                    "exc-alder-ridge",
                    "Accept intrusive coin for trace",
                    com.iohaus.asuka.engine.StnProtocol.DEFAULT);
            assertThat(conflictRun.conflictSet()).isPresent();
            String conflictId = conflictRun.conflictSet().orElseThrow().id();
            ContextBundles.RelatedEvidenceBundle conflictTrace = tools.traceEvidence("exc-alder-ridge", "CONFLICT_SET", conflictId);
            assertThat(conflictTrace.items())
                    .anyMatch(i -> i.entityId().equals(conflictId)
                            && i.layer() == ContextBundles.EpistemicLayer.DERIVED_COMPUTATION)
                    .anyMatch(i -> i.entityId().equals("assoc-04"))
                    .anyMatch(i -> i.entityId().equals("assoc-05"))
                    .anyMatch(i -> i.entityId().equals("rel-03"))
                    .anyMatch(i -> i.entityId().equals("smp-04")
                            && i.layer() == ContextBundles.EpistemicLayer.LAB_RECORD)
                    .anyMatch(i -> i.entityId().equals("note-02")
                            && i.layer() == ContextBundles.EpistemicLayer.OBSERVATION);
            assertThat(conflictTrace.items())
                    .anyMatch(i -> i.entityId().equals("note-conflict-context-only")
                            && i.layer() == ContextBundles.EpistemicLayer.CONTEXTUAL_OBSERVATION
                            && i.status().equals("CONTEXT_ONLY"));

            excavationStore.addFieldNote(
                    "exc-alder-ridge",
                    new com.iohaus.asuka.excavation.FieldNote(
                            "note-after-conflict",
                            "ctx-101",
                            "M. Okafor",
                            "2026-06-17T08:00:00Z",
                            "Observation recorded after the conflict run."));
            analysis.run("exc-alder-ridge", "Create a later historical run", com.iohaus.asuka.engine.StnProtocol.DEFAULT);
            ContextBundles.RelatedEvidenceBundle historicalConflictTrace =
                    tools.traceEvidence("exc-alder-ridge", "CONFLICT_SET", conflictId);
            assertThat(historicalConflictTrace.items())
                    .anyMatch(i -> i.entityId().equals(conflictId))
                    .noneMatch(i -> i.entityId().equals("note-after-conflict"));
        }
    }
}
