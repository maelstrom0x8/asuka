package com.iohaus.asuka.io;

import com.iohaus.asuka.ExcavationAnalysis;
import com.iohaus.asuka.engine.StnProtocol;
import com.iohaus.asuka.store.AnalysisRunResult;
import com.iohaus.asuka.store.AnalysisRunStore;
import com.iohaus.asuka.store.ExcavationSnapshot;
import com.iohaus.asuka.store.ExcavationStore;
import java.nio.file.Path;
import java.util.Objects;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.context.ConfigurableApplicationContext;

public final class AsukaFixtureSeeder implements ApplicationRunner {

    private static final Logger LOG = LoggerFactory.getLogger(AsukaFixtureSeeder.class);

    private final PhaserJsonImporter phaserJsonImporter;
    private final ExcavationStore excavationStore;
    private final AnalysisRunStore analysisRunStore;
    private final ExcavationAnalysis excavationAnalysis;
    private final ConfigurableApplicationContext applicationContext;
    private final String fixturePath;
    private final boolean exitAfter;

    public AsukaFixtureSeeder(
            PhaserJsonImporter phaserJsonImporter,
            ExcavationStore excavationStore,
            AnalysisRunStore analysisRunStore,
            ExcavationAnalysis excavationAnalysis,
            ConfigurableApplicationContext applicationContext,
            String fixturePath,
            boolean exitAfter) {
        this.phaserJsonImporter = Objects.requireNonNull(phaserJsonImporter, "phaserJsonImporter must not be null");
        this.excavationStore = Objects.requireNonNull(excavationStore, "excavationStore must not be null");
        this.analysisRunStore = Objects.requireNonNull(analysisRunStore, "analysisRunStore must not be null");
        this.excavationAnalysis = Objects.requireNonNull(excavationAnalysis, "excavationAnalysis must not be null");
        this.applicationContext = applicationContext;
        this.fixturePath = fixturePath == null ? "" : fixturePath.trim();
        this.exitAfter = exitAfter;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (fixturePath.isBlank()) {
            return;
        }
        seedIfAbsent(Path.of(fixturePath));
        if (exitAfter && applicationContext != null) {
            int code = SpringApplication.exit(applicationContext, () -> 0);
            if (code != 0) {
                throw new IllegalStateException("Seeder shutdown exited with status " + code);
            }
        }
    }

    public Optional<AnalysisRunResult> seedIfAbsent(Path path) {
        Objects.requireNonNull(path, "path must not be null");
        ExcavationSnapshot snapshot = phaserJsonImporter.parseFile(path);
        String excId = snapshot.excavation().id();
        if (excavationStore.loadExcavation(excId).isPresent()) {
            if (analysisRunStore.loadLatestRun(excId).isPresent()) {
                LOG.info("Fixture excavation '{}' already present with baseline run; skipping seed.", excId);
                return Optional.empty();
            }
            LOG.warn("Fixture excavation '{}' present without baseline analysis run; repairing.", excId);
            AnalysisRunResult repaired = excavationAnalysis.run(
                    excId, "Baseline fixture seed repair", StnProtocol.DEFAULT);
            LOG.info("Repaired fixture excavation '{}' with baseline run '{}'.", excId, repaired.run().id());
            return Optional.of(repaired);
        }
        excavationStore.saveExcavation(snapshot);
        AnalysisRunResult run = excavationAnalysis.run(excId, "Baseline fixture seed", StnProtocol.DEFAULT);
        LOG.info("Seeded fixture excavation '{}' with baseline run '{}'.", excId, run.run().id());
        return Optional.of(run);
    }
}
