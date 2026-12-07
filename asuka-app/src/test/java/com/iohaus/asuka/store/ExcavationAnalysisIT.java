package com.iohaus.asuka.store;

import com.iohaus.asuka.ExcavationAnalysis;
import com.iohaus.asuka.engine.BellmanFordSolver;
import com.iohaus.asuka.engine.BoundsComputer;
import com.iohaus.asuka.engine.InterpretationEvaluator;
import com.iohaus.asuka.engine.NextInvestigationRanker;
import com.iohaus.asuka.engine.QuickXplainConflictFinder;
import com.iohaus.asuka.engine.StnGraphBuilder;
import com.iohaus.asuka.engine.StnProtocol;
import com.iohaus.asuka.excavation.AssociationClaim;
import com.iohaus.asuka.excavation.AssociationRole;
import com.iohaus.asuka.excavation.CalibratedInterval;
import com.iohaus.asuka.excavation.ClaimStatus;
import com.iohaus.asuka.excavation.ConfidenceLevel;
import com.iohaus.asuka.excavation.ConflictKind;
import com.iohaus.asuka.excavation.ConstraintType;
import com.iohaus.asuka.excavation.Context;
import com.iohaus.asuka.excavation.DatedSample;
import com.iohaus.asuka.excavation.FieldNote;
import com.iohaus.asuka.excavation.Find;
import com.iohaus.asuka.excavation.Interpretation;
import com.iohaus.asuka.excavation.InterpretationOutcome;
import com.iohaus.asuka.excavation.InterpretationStatus;
import com.iohaus.asuka.excavation.LifecycleStage;
import com.iohaus.asuka.excavation.RelationClaim;
import com.iohaus.asuka.excavation.RelationType;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ExcavationAnalysisIT {

    @TempDir
    Path tempDir;

    @Test
    void persistsImmutableAnalysisRunsConflictNeighborhoodAndCrossRunBoundDiffs() {
        Path storeDir = tempDir.resolve("alder-ridge-store");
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
                    excavationStore,
                    runStore,
                    graphBuilder,
                    solver,
                    boundsComputer,
                    conflictFinder,
                    evaluator,
                    ranker);

            ExcavationSnapshot baseline = alderRidgeSnapshot();
            excavationStore.saveExcavation(baseline);

            ExcavationSnapshot loaded = excavationStore.loadExcavation("exc-alder-ridge").orElseThrow();
            assertThat(loaded.contexts()).hasSize(8);
            assertThat(loaded.relationClaims()).hasSize(8);
            assertThat(loaded.associationClaims()).hasSize(3);
            assertThat(loaded.interpretations()).hasSize(2);

            AnalysisRunResult run1 = analysis.run("exc-alder-ridge", "Baseline load", StnProtocol.DEFAULT);
            assertThat(run1.run().isFeasible()).isTrue();
            assertThat(run1.run().supersedesRunId()).isEmpty();
            assertThat(run1.interpretationOutcomes())
                    .extracting(InterpretationOutcome::status)
                    .containsExactly(
                            InterpretationStatus.CONSISTENT_WITH_EVIDENCE,
                            InterpretationStatus.CONSISTENT_WITH_EVIDENCE);
            assertThat(run1.rankedInvestigations()).hasSize(1);
            assertThat(run1.rankedInvestigations().getFirst().targetId()).isEqualTo("find-09");
            assertThat(run1.rankedInvestigations().getFirst().avgEliminated()).isGreaterThan(0.0);

            excavationStore.updateAssociationClaim("assoc-04", ClaimStatus.ACCEPTED, AssociationRole.USE_PHASE_DEPOSIT);
            AnalysisRunResult run2 = analysis.run("exc-alder-ridge", "Accept intrusive coin TPQ", StnProtocol.DEFAULT);
            assertThat(run2.run().isFeasible()).isFalse();
            assertThat(run2.run().supersedesRunId()).contains(run1.run().id());
            assertThat(run2.conflictSet()).isPresent();
            assertThat(run2.conflictSet().get().kind()).isEqualTo(ConflictKind.CHRONOLOGICAL_CONFLICT);

            List<ConflictNoteHit> neighborhoodNotes = excavationStore.findConflictNeighborhoodNotes(
                    run2.conflictSet().get().id());
            assertThat(neighborhoodNotes)
                    .extracting(ConflictNoteHit::noteId)
                    .contains("note-02");

            excavationStore.updateAssociationClaim("assoc-04", ClaimStatus.ACCEPTED, AssociationRole.SUSPECTED_INTRUSIVE);
            AnalysisRunResult run3 = analysis.run("exc-alder-ridge", "Mark coin SUSPECTED_INTRUSIVE", StnProtocol.DEFAULT);
            assertThat(run3.run().isFeasible()).isTrue();
            assertThat(run3.run().supersedesRunId()).contains(run2.run().id());

            DatedSample datedS09 = new DatedSample(
                    "smp-09",
                    "find-09",
                    Optional.of("OxA-41209"),
                    Optional.of("905 +/- 18 BP"),
                    Optional.of("IntCal20"),
                    "OxCal 4.4",
                    0.954,
                    List.of(new CalibratedInterval(1080, 1140, 0.954)),
                    1080,
                    1140,
                    true);
            AssociationClaim assocS09 = new AssociationClaim(
                    "assoc-09",
                    "smp-09",
                    "ctx-202",
                    LifecycleStage.FORMATION,
                    AssociationRole.PRIMARY_DEPOSITION,
                    ConstraintType.CONTAINED_WITHIN,
                    ClaimStatus.ACCEPTED,
                    ConfidenceLevel.HIGH,
                    Optional.of("note-04"),
                    "Charred grain S-09 in situ",
                    "E. Lindholm");
            excavationStore.addDatedSample("exc-alder-ridge", datedS09, assocS09);

            AnalysisRunResult run4 = analysis.run("exc-alder-ridge", "Enter Sample S-09 AMS date", StnProtocol.DEFAULT);
            assertThat(run4.run().isFeasible()).isTrue();
            assertThat(run4.run().supersedesRunId()).contains(run3.run().id());
            assertThat(run4.interpretationOutcomes())
                    .extracting(InterpretationOutcome::status)
                    .containsExactly(
                            InterpretationStatus.CONSISTENT_WITH_EVIDENCE,
                            InterpretationStatus.INCONSISTENT_WITH_EVIDENCE);

            List<BoundDiffRow> diffs = runStore.diffBoundsAgainstPrevious(run4.run().id());
            assertThat(diffs).isNotEmpty();
            assertThat(diffs).anyMatch(d -> d.contextCode().equals("C-202") && d.stage() == LifecycleStage.FORMATION);

            List<AnalysisRunSummary> history = runStore.listRuns("exc-alder-ridge");
            assertThat(history).hasSize(4);
            assertThat(history).allSatisfy(h -> assertThat(h.inputFingerprint()).hasSize(64));

            AnalysisRunResult reloaded = runStore.loadLatestRun("exc-alder-ridge").orElseThrow();
            assertThat(reloaded.run().id()).isEqualTo(run4.run().id());
            assertThat(reloaded.run().inputFingerprint()).isEqualTo(run4.run().inputFingerprint());
            assertThat(reloaded.impliedBounds()).hasSize(run4.impliedBounds().size());
            assertThat(reloaded.interpretationOutcomes()).hasSize(2);

            assertThat(run2.conflictSet().orElseThrow().witnessCycle()).isNotEmpty();

            ExcavationSnapshot run1Snapshot = runStore.loadRunInputSnapshot(run1.run().id()).orElseThrow();
            assertThat(run1Snapshot.datedSamples()).hasSize(3);
            assertThat(run1Snapshot.associationClaims())
                    .filteredOn(a -> a.id().equals("assoc-04"))
                    .singleElement()
                    .extracting(AssociationClaim::status)
                    .isEqualTo(ClaimStatus.PROPOSED);
        }
    }

    @Test
    void isolatesOverlappingLocalIdsAcrossExcavationsRejectsDuplicateImportsAndEnforcesProvenance() {
        Path storeDir = tempDir.resolve("isolation-store");
        JsonMapper jsonMapper = JsonMapper.builder().build();

        try (RelateStore relateStore = RelateStore.open(storeDir)) {
            ExcavationStore store = new ExcavationStore(relateStore, jsonMapper);
            AnalysisRunStore runStore = new AnalysisRunStore(relateStore, jsonMapper);
            StnGraphBuilder graphBuilder = new StnGraphBuilder();
            BellmanFordSolver solver = new BellmanFordSolver();
            BoundsComputer boundsComputer = new BoundsComputer();
            QuickXplainConflictFinder conflictFinder = new QuickXplainConflictFinder(solver);
            InterpretationEvaluator evaluator = new InterpretationEvaluator(
                    graphBuilder, solver, boundsComputer, conflictFinder);
            NextInvestigationRanker ranker = new NextInvestigationRanker(evaluator);
            ExcavationAnalysis analysis = new ExcavationAnalysis(
                    store, runStore, graphBuilder, solver, boundsComputer, conflictFinder, evaluator, ranker);

            ExcavationSnapshot siteA = overlappingSnapshot("exc-site-a", "Site A", "note A text");
            ExcavationSnapshot siteB = overlappingSnapshot("exc-site-b", "Site B", "note B text");
            store.saveExcavation(siteA);
            store.saveExcavation(siteB);

            assertThatThrownBy(() -> store.saveExcavation(siteA))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("already exists");

            RelationClaim extraInB = new RelationClaim(
                    "rel-extra-b",
                    "ctx-102",
                    "ctx-101",
                    RelationType.SEALS,
                    ClaimStatus.ACCEPTED,
                    ConfidenceLevel.HIGH,
                    Optional.of("note-01"),
                    "note B text",
                    "E");
            store.addRelationClaim("exc-site-b", extraInB);

            ExcavationSnapshot loadedA = store.loadExcavation("exc-site-a").orElseThrow();
            ExcavationSnapshot loadedB = store.loadExcavation("exc-site-b").orElseThrow();
            assertThat(loadedA.relationClaims()).hasSize(1);
            assertThat(loadedB.relationClaims()).hasSize(2);
            assertThat(loadedA.fieldNotes()).singleElement().extracting(FieldNote::text).isEqualTo("note A text");
            assertThat(loadedB.fieldNotes()).singleElement().extracting(FieldNote::text).isEqualTo("note B text");

            AnalysisRunResult runA = analysis.run("exc-site-a", "Baseline A", StnProtocol.DEFAULT);
            AnalysisRunResult runB = analysis.run("exc-site-b", "Baseline B", StnProtocol.DEFAULT);
            assertThat(runA.run().isFeasible()).isTrue();
            assertThat(runB.run().isFeasible()).isTrue();

            RelationClaim missingNote = new RelationClaim(
                    "rel-no-note", "ctx-102", "ctx-101", RelationType.ABOVE, ClaimStatus.ACCEPTED,
                    ConfidenceLevel.HIGH, Optional.empty(), "", "E");
            assertThatThrownBy(() -> store.addRelationClaim("exc-site-a", missingNote))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("supporting FieldNote");

            RelationClaim fabricatedQuote = new RelationClaim(
                    "rel-bad-quote", "ctx-102", "ctx-101", RelationType.ABOVE, ClaimStatus.ACCEPTED,
                    ConfidenceLevel.HIGH, Optional.of("note-01"), "fabricated observation", "E");
            assertThatThrownBy(() -> store.addRelationClaim("exc-site-a", fabricatedQuote))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("verbatim substring");

            DatedSample calOnlySample = new DatedSample(
                    "smp-cal-only", "find-01", Optional.empty(), Optional.empty(), Optional.empty(),
                    "TYPOLOGY", 1.0, List.of(new CalibratedInterval(1100, 1200, 1.0)), 1100, 1200, true);
            AssociationClaim unbackedAssoc = new AssociationClaim(
                    "assoc-unbacked", "smp-cal-only", "ctx-101", LifecycleStage.FORMATION,
                    AssociationRole.PRIMARY_DEPOSITION, ConstraintType.TPQ, ClaimStatus.ACCEPTED,
                    ConfidenceLevel.HIGH, Optional.empty(), "", "E");
            assertThatThrownBy(() -> store.addDatedSample("exc-site-a", calOnlySample, unbackedAssoc))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("laboratory measurement");

            QueryResult bounded = relateStore.executeReadOnlyCypher("MATCH (c:Context) RETURN c.id", Map.of(), 2);
            assertThat(bounded.rows()).hasSize(2);
            assertThat(bounded.truncated()).isTrue();

            RelationClaim proposedUnbacked = new RelationClaim(
                    "rel-prop-unbacked", "ctx-102", "ctx-101", RelationType.ABOVE, ClaimStatus.PROPOSED,
                    ConfidenceLevel.LOW, Optional.empty(), "", "E");
            store.addRelationClaim("exc-site-a", proposedUnbacked);
            assertThatThrownBy(() -> store.updateRelationClaimStatus("exc-site-a", "rel-prop-unbacked", ClaimStatus.ACCEPTED))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("supporting FieldNote");

            DatedSample calOnlyForPromote = new DatedSample(
                    "smp-cal-promote", "find-01", Optional.empty(), Optional.empty(), Optional.empty(),
                    "TYPOLOGY", 1.0, List.of(new CalibratedInterval(1100, 1200, 1.0)), 1100, 1200, true);
            AssociationClaim proposedUnbackedAssoc = new AssociationClaim(
                    "assoc-prop-unbacked", "smp-cal-promote", "ctx-101", LifecycleStage.FORMATION,
                    AssociationRole.PRIMARY_DEPOSITION, ConstraintType.TPQ, ClaimStatus.PROPOSED,
                    ConfidenceLevel.LOW, Optional.empty(), "", "E");
            store.addDatedSample("exc-site-a", calOnlyForPromote, proposedUnbackedAssoc);
            assertThatThrownBy(() -> store.updateAssociationClaim(
                    "exc-site-a", "assoc-prop-unbacked", ClaimStatus.ACCEPTED, AssociationRole.PRIMARY_DEPOSITION))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("laboratory measurement");

            store.updateAssociationClaim("exc-site-a", "assoc-01", ClaimStatus.ACCEPTED, AssociationRole.SUSPECTED_INTRUSIVE);
            AssociationClaim detachedAssoc = store.loadExcavation("exc-site-a").orElseThrow().associationClaims().stream()
                    .filter(a -> a.id().equals("assoc-01"))
                    .findFirst()
                    .orElseThrow();
            assertThat(detachedAssoc.associationRole()).isEqualTo(AssociationRole.SUSPECTED_INTRUSIVE);
            assertThat(detachedAssoc.previousActiveRole()).contains(AssociationRole.PRIMARY_DEPOSITION);

            store.updateAssociationClaim("exc-site-a", "assoc-01", ClaimStatus.ACCEPTED, detachedAssoc.previousActiveRole().orElseThrow());
            AssociationClaim restoredAssoc = store.loadExcavation("exc-site-a").orElseThrow().associationClaims().stream()
                    .filter(a -> a.id().equals("assoc-01"))
                    .findFirst()
                    .orElseThrow();
            assertThat(restoredAssoc.associationRole()).isEqualTo(AssociationRole.PRIMARY_DEPOSITION);
            assertThat(restoredAssoc.previousActiveRole()).isEmpty();

            store.addContext("exc-site-a", new Context(
                    "ctx-cut", "C-CUT", "T1", "CUT", "instantaneous pit cut",
                    com.iohaus.asuka.excavation.UseLifecycleMode.ABSENT));
            DatedSample orphanCandidate = new DatedSample(
                    "smp-orphan-check", "find-01", Optional.of("OxA-55555"), Optional.of("920 +/- 20 BP"),
                    Optional.of("IntCal20"), "OxCal 4.4", 0.954,
                    List.of(new CalibratedInterval(1040, 1170, 0.954)), 1040, 1170, true);
            AssociationClaim absentUseAssoc = new AssociationClaim(
                    "assoc-absent-use", "smp-orphan-check", "ctx-cut", LifecycleStage.USE,
                    AssociationRole.USE_PHASE_DEPOSIT, ConstraintType.CONTAINED_WITHIN,
                    ClaimStatus.ACCEPTED, ConfidenceLevel.HIGH, Optional.empty(), "", "E");
            assertThatThrownBy(() -> store.addDatedSample("exc-site-a", orphanCandidate, absentUseAssoc))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("Lifecycle stage USE is not present");
            assertThat(store.loadExcavation("exc-site-a").orElseThrow().datedSamples())
                    .noneMatch(s -> s.id().equals("smp-orphan-check"));
        }
    }

    private static ExcavationSnapshot overlappingSnapshot(String excId, String name, String noteText) {
        return new ExcavationSnapshot(
                new ExcavationRecord(excId, name, excId.toUpperCase(), "PHASER_JSON", "CC0-1.0"),
                List.of(
                        new Context("ctx-101", "C-101", "T1", "DEPOSIT", "lower"),
                        new Context("ctx-102", "C-102", "T1", "DEPOSIT", "upper")),
                List.of(new FieldNote("note-01", "ctx-101", "E", "2026-06-15T10:00:00Z", noteText)),
                List.of(new Find("find-01", "ctx-101", "F-01", "CHARCOAL", true, "twig")),
                List.of(new DatedSample(
                        "smp-01", "find-01", Optional.of("OxA-1"), Optional.of("900 +/- 20 BP"),
                        Optional.of("IntCal20"), "OxCal 4.4", 0.954,
                        List.of(new CalibratedInterval(1050, 1180, 0.954)), 1050, 1180, true)),
                List.of(new RelationClaim(
                        "rel-01", "ctx-102", "ctx-101", RelationType.ABOVE, ClaimStatus.ACCEPTED,
                        ConfidenceLevel.HIGH, Optional.of("note-01"), noteText, "E")),
                List.of(new AssociationClaim(
                        "assoc-01", "smp-01", "ctx-101", LifecycleStage.FORMATION,
                        AssociationRole.PRIMARY_DEPOSITION, ConstraintType.CONTAINED_WITHIN,
                        ClaimStatus.ACCEPTED, ConfidenceLevel.HIGH, Optional.of("note-01"), noteText, "E")),
                List.of());
    }

    @Test
    void rejectsCrossExcavationReferencesInsideWriteTransactions() {
        Path storeDir = tempDir.resolve("ownership-store");
        JsonMapper jsonMapper = JsonMapper.builder().build();

        try (RelateStore relateStore = RelateStore.open(storeDir)) {
            ExcavationStore store = new ExcavationStore(relateStore, jsonMapper);
            store.createExcavation(new ExcavationRecord("exc-a", "Site A", "SA", "NATIVE", "CC0-1.0"));
            store.createExcavation(new ExcavationRecord("exc-b", "Site B", "SB", "NATIVE", "CC0-1.0"));
            store.addContext("exc-a", new Context("ctx-a1", "A-1", "T1", "DEPOSIT", "deposit a1"));
            store.addContext("exc-a", new Context("ctx-a2", "A-2", "T1", "DEPOSIT", "deposit a2"));
            store.addContext("exc-b", new Context("ctx-b1", "B-1", "T1", "DEPOSIT", "deposit b"));
            store.addFieldNote("exc-b", new FieldNote("note-b1", "ctx-b1", "E", "2026-06-15T10:00:00Z", "note in B"));

            RelationClaim crossExcavationRelation = new RelationClaim(
                    "rel-cross",
                    "ctx-a1",
                    "ctx-b1",
                    RelationType.ABOVE,
                    ClaimStatus.ACCEPTED,
                    ConfidenceLevel.HIGH,
                    Optional.empty(),
                    "",
                    "E");
            assertThatThrownBy(() -> store.addRelationClaim("exc-a", crossExcavationRelation))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("does not belong to excavation");

            RelationClaim crossExcavationNote = new RelationClaim(
                    "rel-cross-note",
                    "ctx-a2",
                    "ctx-a1",
                    RelationType.ABOVE,
                    ClaimStatus.ACCEPTED,
                    ConfidenceLevel.HIGH,
                    Optional.of("note-b1"),
                    "",
                    "E");
            assertThatThrownBy(() -> store.addRelationClaim("exc-a", crossExcavationNote))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("does not belong to excavation");

            FieldNote wrongExcavationNote = new FieldNote(
                    "note-wrong", "ctx-b1", "E", "2026-06-15T10:05:00Z", "cross note");
            assertThatThrownBy(() -> store.addFieldNote("exc-a", wrongExcavationNote))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("does not belong to excavation");
        }
    }

    private static ExcavationSnapshot alderRidgeSnapshot() {
        ExcavationRecord exc = new ExcavationRecord(
                "exc-alder-ridge", "Alder Ridge Settlement", "AR-2026", "PHASER_JSON", "CC0-1.0");
        List<Context> contexts = List.of(
                new Context("ctx-101", "C-101", "T1", "DEPOSIT", "hearth"),
                new Context("ctx-102", "C-102", "T1", "STRUCTURE", "wall"),
                new Context("ctx-103", "C-103", "T1", "DEPOSIT", "floor"),
                new Context("ctx-104", "C-104", "T1", "DEPOSIT", "destruction"),
                new Context("ctx-105", "C-105", "T1", "DEPOSIT", "rubble"),
                new Context("ctx-201", "C-201", "T2", "CUT", "ditch cut"),
                new Context("ctx-202", "C-202", "T2", "FILL", "ditch fill"),
                new Context("ctx-203", "C-203", "T2", "DEPOSIT", "yard"));
        List<FieldNote> notes = List.of(
                new FieldNote("note-01", "ctx-102", "M. Okafor", "2026-06-12T09:15:00Z", "Wall rests on hearth"),
                new FieldNote("note-02", "ctx-103", "M. Okafor", "2026-06-13T11:40:00Z", "Root channels near coin F-04"),
                new FieldNote("note-03", "ctx-104", "E. Lindholm", "2026-06-14T15:05:00Z", "Charcoal seals C-103"),
                new FieldNote("note-04", "ctx-202", "E. Lindholm", "2026-06-15T10:20:00Z", "Charred grain S-09 in situ"));
        List<Find> finds = List.of(
                new Find("find-01", "ctx-101", "F-01", "CHARCOAL", true, "hazel twig"),
                new Find("find-04", "ctx-103", "F-04", "COIN", true, "late copper penny"),
                new Find("find-05", "ctx-104", "F-05", "CHARCOAL", true, "burnt reed"),
                new Find("find-09", "ctx-202", "S-09", "GRAIN", true, "undated barley"));
        List<DatedSample> samples = List.of(
                new DatedSample(
                        "smp-01", "find-01", Optional.of("OxA-41201"), Optional.of("945 +/- 22 BP"),
                        Optional.of("IntCal20"), "OxCal 4.4", 0.954,
                        List.of(new CalibratedInterval(1030, 1155, 0.954)), 1030, 1155, true),
                new DatedSample(
                        "smp-04", "find-04", Optional.empty(), Optional.empty(),
                        Optional.empty(), "NUMISMATIC_TYPOLOGY", 1.0,
                        List.of(new CalibratedInterval(1265, 1290, 1.0)), 1265, 1290, true),
                new DatedSample(
                        "smp-05", "find-05", Optional.of("OxA-41205"), Optional.of("860 +/- 20 BP"),
                        Optional.of("IntCal20"), "OxCal 4.4", 0.954,
                        List.of(new CalibratedInterval(1155, 1225, 0.954)), 1155, 1225, true));
        List<RelationClaim> relations = List.of(
                new RelationClaim("rel-01", "ctx-102", "ctx-101", RelationType.ABOVE, ClaimStatus.ACCEPTED, ConfidenceLevel.HIGH, Optional.of("note-01"), "Wall rests on hearth", "M"),
                new RelationClaim("rel-02", "ctx-103", "ctx-102", RelationType.ABOVE, ClaimStatus.ACCEPTED, ConfidenceLevel.HIGH, Optional.of("note-02"), "Root channels near coin F-04", "M"),
                new RelationClaim("rel-03", "ctx-104", "ctx-103", RelationType.SEALS, ClaimStatus.ACCEPTED, ConfidenceLevel.HIGH, Optional.of("note-03"), "Charcoal seals C-103", "E"),
                new RelationClaim("rel-04", "ctx-105", "ctx-104", RelationType.ABOVE, ClaimStatus.ACCEPTED, ConfidenceLevel.HIGH, Optional.of("note-03"), "Charcoal seals C-103", "E"),
                new RelationClaim("rel-05", "ctx-202", "ctx-201", RelationType.FILLS, ClaimStatus.ACCEPTED, ConfidenceLevel.HIGH, Optional.of("note-04"), "Charred grain S-09 in situ", "E"),
                new RelationClaim("rel-06", "ctx-203", "ctx-202", RelationType.SEALS, ClaimStatus.ACCEPTED, ConfidenceLevel.HIGH, Optional.of("note-04"), "Charred grain S-09 in situ", "E"),
                new RelationClaim("rel-theory-a", "ctx-104", "ctx-202", RelationType.SEALS, ClaimStatus.PROPOSED, ConfidenceLevel.MEDIUM, Optional.of("note-03"), "", "M"),
                new RelationClaim("rel-theory-b", "ctx-202", "ctx-104", RelationType.ABOVE, ClaimStatus.PROPOSED, ConfidenceLevel.MEDIUM, Optional.of("note-04"), "", "E"));
        List<AssociationClaim> associations = List.of(
                new AssociationClaim("assoc-01", "smp-01", "ctx-101", LifecycleStage.FORMATION, AssociationRole.PRIMARY_DEPOSITION, ConstraintType.CONTAINED_WITHIN, ClaimStatus.ACCEPTED, ConfidenceLevel.HIGH, Optional.of("note-01"), "Wall rests on hearth", "M"),
                new AssociationClaim("assoc-04", "smp-04", "ctx-103", LifecycleStage.USE, AssociationRole.USE_PHASE_DEPOSIT, ConstraintType.TPQ, ClaimStatus.PROPOSED, ConfidenceLevel.LOW, Optional.of("note-02"), "Root channels near coin F-04", "M"),
                new AssociationClaim("assoc-05", "smp-05", "ctx-104", LifecycleStage.FORMATION, AssociationRole.SEALING_HORIZON, ConstraintType.CONTAINED_WITHIN, ClaimStatus.ACCEPTED, ConfidenceLevel.HIGH, Optional.of("note-03"), "Charcoal seals C-103", "E"));
        List<Interpretation> interpretations = List.of(
                new Interpretation("interp-a", "Theory A", "Pre-destruction ditch", "site-phasing", List.of("rel-theory-a"), List.of()),
                new Interpretation("interp-b", "Theory B", "Post-destruction ditch", "site-phasing", List.of("rel-theory-b"), List.of()));
        return new ExcavationSnapshot(exc, contexts, notes, finds, samples, relations, associations, interpretations);
    }
}
