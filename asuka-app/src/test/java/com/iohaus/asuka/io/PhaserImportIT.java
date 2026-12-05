package com.iohaus.asuka.io;

import com.iohaus.asuka.ExcavationAnalysis;
import com.iohaus.asuka.engine.BellmanFordSolver;
import com.iohaus.asuka.engine.BoundsComputer;
import com.iohaus.asuka.engine.InterpretationEvaluator;
import com.iohaus.asuka.engine.NextInvestigationRanker;
import com.iohaus.asuka.engine.QuickXplainConflictFinder;
import com.iohaus.asuka.engine.StnGraphBuilder;
import com.iohaus.asuka.engine.StnProtocol;
import com.iohaus.asuka.store.AnalysisRunResult;
import com.iohaus.asuka.store.AnalysisRunStore;
import com.iohaus.asuka.store.ExcavationSnapshot;
import com.iohaus.asuka.store.ExcavationStore;
import com.iohaus.asuka.store.RelateStore;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;

class PhaserImportIT {

    @TempDir
    Path tempDir;

    @Test
    void importsPhaserJsonFixtureAndRunsBaselineAnalysis() {
        Path fixture = Path.of("..", "fixtures", "alder-ridge", "excavation.json").normalize();
        Path storeDir = tempDir.resolve("imported-store");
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

            PhaserJsonImporter importer = new PhaserJsonImporter(jsonMapper);
            ExcavationSnapshot imported = importer.importFile(fixture, excavationStore);
            AnalysisRunResult run = analysis.run(
                    imported.excavation().id(), "Phaser JSON import", StnProtocol.DEFAULT);

            assertThat(run.run().isFeasible()).isTrue();
            assertThat(run.rankedInvestigations()).isNotEmpty();
            assertThat(run.rankedInvestigations().getFirst().targetId()).isEqualTo("find-09");
            assertThat(runStore.listRuns(imported.excavation().id())).hasSize(1);
        }
    }
}
