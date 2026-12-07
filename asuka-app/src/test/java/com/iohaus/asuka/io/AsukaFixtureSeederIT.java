package com.iohaus.asuka.io;

import com.iohaus.asuka.ExcavationAnalysis;
import com.iohaus.asuka.engine.BellmanFordSolver;
import com.iohaus.asuka.engine.BoundsComputer;
import com.iohaus.asuka.engine.InterpretationEvaluator;
import com.iohaus.asuka.engine.NextInvestigationRanker;
import com.iohaus.asuka.engine.QuickXplainConflictFinder;
import com.iohaus.asuka.engine.StnGraphBuilder;
import com.iohaus.asuka.excavation.InterpretationOutcome;
import com.iohaus.asuka.excavation.InterpretationStatus;
import com.iohaus.asuka.store.AnalysisRunResult;
import com.iohaus.asuka.store.AnalysisRunStore;
import com.iohaus.asuka.store.ExcavationStore;
import com.iohaus.asuka.store.RelateStore;
import java.nio.file.Path;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;

class AsukaFixtureSeederIT {

    @TempDir
    Path tempDir;

    @Test
    void seedsBaselineAlderRidgeFixtureIdempotentlyFromCleanStore() {
        Path storeDir = tempDir.resolve("seeded-store");
        Path fixture = Path.of("..", "fixtures", "alder-ridge", "excavation.json").normalize();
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

            AsukaFixtureSeeder seeder = new AsukaFixtureSeeder(
                    importer, excavationStore, runStore, analysis, null, fixture.toString(), false);

            Optional<AnalysisRunResult> firstRun = seeder.seedIfAbsent(fixture);
            assertThat(firstRun).isPresent();
            assertThat(firstRun.get().run().isFeasible()).isTrue();
            assertThat(firstRun.get().interpretationOutcomes())
                    .extracting(InterpretationOutcome::status)
                    .containsExactly(
                            InterpretationStatus.CONSISTENT_WITH_EVIDENCE,
                            InterpretationStatus.CONSISTENT_WITH_EVIDENCE);
            assertThat(firstRun.get().rankedInvestigations()).hasSize(1);
            assertThat(firstRun.get().rankedInvestigations().getFirst().targetId()).isEqualTo("find-09");

            Optional<AnalysisRunResult> secondRun = seeder.seedIfAbsent(fixture);
            assertThat(secondRun).isEmpty();
            assertThat(runStore.listRuns("exc-alder-ridge")).hasSize(1);
            assertThat(excavationStore.listExcavations()).hasSize(1);
        }
    }

    @Test
    void repairsBaselineAnalysisWhenExcavationExistsWithoutRun() {
        Path storeDir = tempDir.resolve("repair-store");
        Path fixture = Path.of("..", "fixtures", "alder-ridge", "excavation.json").normalize();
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

            excavationStore.saveExcavation(importer.parseFile(fixture));
            assertThat(runStore.listRuns("exc-alder-ridge")).isEmpty();

            AsukaFixtureSeeder seeder = new AsukaFixtureSeeder(
                    importer, excavationStore, runStore, analysis, null, fixture.toString(), false);
            Optional<AnalysisRunResult> repaired = seeder.seedIfAbsent(fixture);
            assertThat(repaired).isPresent();
            assertThat(runStore.listRuns("exc-alder-ridge")).hasSize(1);
            assertThat(seeder.seedIfAbsent(fixture)).isEmpty();
        }
    }
}
