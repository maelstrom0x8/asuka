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

            AgentTools tools = new AgentTools(excavationStore, analysis);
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
        }
    }
}
