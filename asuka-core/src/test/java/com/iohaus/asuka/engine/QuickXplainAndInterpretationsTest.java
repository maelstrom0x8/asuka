package com.iohaus.asuka.engine;

import com.iohaus.asuka.excavation.AssociationClaim;
import com.iohaus.asuka.excavation.AssociationRole;
import com.iohaus.asuka.excavation.CalibratedInterval;
import com.iohaus.asuka.excavation.ClaimStatus;
import com.iohaus.asuka.excavation.ConfidenceLevel;
import com.iohaus.asuka.excavation.ConflictKind;
import com.iohaus.asuka.excavation.ConflictMinimality;
import com.iohaus.asuka.excavation.ConflictSet;
import com.iohaus.asuka.excavation.ConstraintType;
import com.iohaus.asuka.excavation.Context;
import com.iohaus.asuka.excavation.DatedSample;
import com.iohaus.asuka.excavation.Find;
import com.iohaus.asuka.excavation.Interpretation;
import com.iohaus.asuka.excavation.InterpretationOutcome;
import com.iohaus.asuka.excavation.InterpretationStatus;
import com.iohaus.asuka.excavation.InvestigationActionType;
import com.iohaus.asuka.excavation.InvestigationCandidate;
import com.iohaus.asuka.excavation.LifecycleStage;
import com.iohaus.asuka.excavation.ProvenanceRef;
import com.iohaus.asuka.excavation.RelationClaim;
import com.iohaus.asuka.excavation.RelationType;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class QuickXplainAndInterpretationsTest {

    private final StnGraphBuilder graphBuilder = new StnGraphBuilder();
    private final BellmanFordSolver solver = new BellmanFordSolver();
    private final BoundsComputer boundsComputer = new BoundsComputer();
    private final QuickXplainConflictFinder conflictFinder = new QuickXplainConflictFinder(solver);
    private final InterpretationEvaluator evaluator = new InterpretationEvaluator(
            graphBuilder, solver, boundsComputer, conflictFinder);
    private final NextInvestigationRanker ranker = new NextInvestigationRanker(evaluator);

    @Test
    void extractsInclusionMinimalConflictForIntrusiveCoinAndRestoresConsistencyWhenDetached() {
        List<Context> contexts = alderRidgeContexts();
        List<DatedSample> samples = alderRidgeSamples();
        List<RelationClaim> relations = alderRidgeRelations();

        AssociationClaim acceptedCoin = new AssociationClaim(
                "assoc-04",
                "smp-04",
                "ctx-103",
                LifecycleStage.USE,
                AssociationRole.USE_PHASE_DEPOSIT,
                ConstraintType.TPQ,
                ClaimStatus.ACCEPTED,
                ConfidenceLevel.LOW,
                Optional.of("note-02"),
                "coin near root channel",
                "M. Okafor");

        List<AssociationClaim> associationsWithConflict = List.of(
                alderRidgeAssoc01(),
                acceptedCoin,
                alderRidgeAssoc05());

        StnGraph conflictGraph = graphBuilder.build(
                contexts, relations, associationsWithConflict, samples, StnProtocol.DEFAULT);

        ConflictSet conflict = conflictFinder.findMinimalConflict(conflictGraph).orElseThrow();
        assertThat(conflict.kind()).isEqualTo(ConflictKind.CHRONOLOGICAL_CONFLICT);
        assertThat(conflict.minimality()).isEqualTo(ConflictMinimality.GLOBALLY_MINIMUM);
        assertThat(conflict.involvedClaims())
                .extracting(ProvenanceRef::sourceNodeId)
                .containsExactlyInAnyOrder("rel-03", "assoc-04", "assoc-05");

        Set<String> conflictIds = conflict.involvedClaims().stream()
                .map(ProvenanceRef::sourceNodeId)
                .collect(Collectors.toSet());
        List<ConstraintBundle> conflictBundles = conflictGraph.claimBundles().stream()
                .filter(b -> conflictIds.contains(b.bundleId()))
                .toList();
        for (ConstraintBundle dropped : conflictBundles) {
            List<ConstraintBundle> reduced = conflictBundles.stream()
                    .filter(b -> !b.bundleId().equals(dropped.bundleId()))
                    .toList();
            assertThat(solver.solve(conflictGraph.withBundles(reduced)))
                    .isInstanceOf(FeasibilityResult.Consistent.class);
        }

        List<AssociationClaim> detachedAssociations = List.of(
                alderRidgeAssoc01(),
                acceptedCoin.withRole(AssociationRole.SUSPECTED_INTRUSIVE),
                alderRidgeAssoc05());

        StnGraph resolvedGraph = graphBuilder.build(
                contexts, relations, detachedAssociations, samples, StnProtocol.DEFAULT);
        assertThat(conflictFinder.findMinimalConflict(resolvedGraph)).isEmpty();
    }

    @Test
    void ranksSampleS09AndEliminatesTheoryBWhenDateFallsInCriticalInterval() {
        List<Context> contexts = alderRidgeContexts();
        List<DatedSample> samples = alderRidgeSamples();
        List<RelationClaim> relations = alderRidgeRelations();
        List<AssociationClaim> baselineAssociations = List.of(alderRidgeAssoc01(), alderRidgeAssoc05());
        List<Interpretation> interpretations = alderRidgeInterpretations();

        List<InterpretationOutcome> baselineOutcomes = evaluator.evaluateAll(
                contexts, relations, baselineAssociations, samples, interpretations, StnProtocol.DEFAULT);

        assertThat(baselineOutcomes)
                .extracting(InterpretationOutcome::status)
                .containsExactly(
                        InterpretationStatus.CONSISTENT_WITH_EVIDENCE,
                        InterpretationStatus.CONSISTENT_WITH_EVIDENCE);

        Find sampleS09 = new Find("find-09", "ctx-202", "S-09", "GRAIN", true, "charred barley");
        List<InvestigationCandidate> ranked = ranker.rank(
                contexts,
                List.of(sampleS09),
                relations,
                baselineAssociations,
                samples,
                interpretations,
                baselineOutcomes,
                StnProtocol.DEFAULT,
                Map.of());

        assertThat(ranked).hasSize(1);
        InvestigationCandidate top = ranked.getFirst();
        assertThat(top.targetId()).isEqualTo("find-09");
        assertThat(top.actionType()).isEqualTo(InvestigationActionType.DATE_UNDATED_FIND);
        assertThat(top.avgEliminated()).isGreaterThan(0.0);
        assertThat(top.decisionTree()).hasSizeGreaterThanOrEqualTo(2);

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
                "in situ charred grain",
                "E. Lindholm");

        List<DatedSample> updatedSamples = List.of(samples.get(0), samples.get(1), samples.get(2), datedS09);
        List<AssociationClaim> updatedAssociations = List.of(alderRidgeAssoc01(), alderRidgeAssoc05(), assocS09);

        List<InterpretationOutcome> discriminated = evaluator.evaluateAll(
                contexts, relations, updatedAssociations, updatedSamples, interpretations, StnProtocol.DEFAULT);

        assertThat(discriminated).hasSize(2);
        assertThat(discriminated.get(0).interpretationId()).isEqualTo("interp-a");
        assertThat(discriminated.get(0).status()).isEqualTo(InterpretationStatus.CONSISTENT_WITH_EVIDENCE);
        assertThat(discriminated.get(1).interpretationId()).isEqualTo("interp-b");
        assertThat(discriminated.get(1).status()).isEqualTo(InterpretationStatus.INCONSISTENT_WITH_EVIDENCE);
        assertThat(discriminated.get(1).conflictSet()).isPresent();
    }

    private static List<Context> alderRidgeContexts() {
        return List.of(
                new Context("ctx-101", "C-101", "T1", "DEPOSIT", "hearth"),
                new Context("ctx-102", "C-102", "T1", "STRUCTURE", "wall"),
                new Context("ctx-103", "C-103", "T1", "DEPOSIT", "floor"),
                new Context("ctx-104", "C-104", "T1", "DEPOSIT", "destruction"),
                new Context("ctx-105", "C-105", "T1", "DEPOSIT", "rubble"),
                new Context("ctx-201", "C-201", "T2", "CUT", "ditch cut"),
                new Context("ctx-202", "C-202", "T2", "FILL", "ditch fill"),
                new Context("ctx-203", "C-203", "T2", "DEPOSIT", "yard"));
    }

    private static List<DatedSample> alderRidgeSamples() {
        return List.of(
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
    }

    private static List<RelationClaim> alderRidgeRelations() {
        return List.of(
                new RelationClaim("rel-01", "ctx-102", "ctx-101", RelationType.ABOVE, ClaimStatus.ACCEPTED, ConfidenceLevel.HIGH, Optional.of("note-01"), "", "M"),
                new RelationClaim("rel-02", "ctx-103", "ctx-102", RelationType.ABOVE, ClaimStatus.ACCEPTED, ConfidenceLevel.HIGH, Optional.of("note-02"), "", "M"),
                new RelationClaim("rel-03", "ctx-104", "ctx-103", RelationType.SEALS, ClaimStatus.ACCEPTED, ConfidenceLevel.HIGH, Optional.of("note-03"), "", "E"),
                new RelationClaim("rel-04", "ctx-105", "ctx-104", RelationType.ABOVE, ClaimStatus.ACCEPTED, ConfidenceLevel.HIGH, Optional.of("note-03"), "", "E"),
                new RelationClaim("rel-05", "ctx-202", "ctx-201", RelationType.FILLS, ClaimStatus.ACCEPTED, ConfidenceLevel.HIGH, Optional.of("note-04"), "", "E"),
                new RelationClaim("rel-06", "ctx-203", "ctx-202", RelationType.SEALS, ClaimStatus.ACCEPTED, ConfidenceLevel.HIGH, Optional.of("note-04"), "", "E"),
                new RelationClaim("rel-theory-a", "ctx-104", "ctx-202", RelationType.SEALS, ClaimStatus.PROPOSED, ConfidenceLevel.MEDIUM, Optional.of("note-03"), "", "M"),
                new RelationClaim("rel-theory-b", "ctx-202", "ctx-104", RelationType.ABOVE, ClaimStatus.PROPOSED, ConfidenceLevel.MEDIUM, Optional.of("note-04"), "", "E"));
    }

    private static AssociationClaim alderRidgeAssoc01() {
        return new AssociationClaim(
                "assoc-01", "smp-01", "ctx-101", LifecycleStage.FORMATION,
                AssociationRole.PRIMARY_DEPOSITION, ConstraintType.CONTAINED_WITHIN,
                ClaimStatus.ACCEPTED, ConfidenceLevel.HIGH, Optional.of("note-01"), "", "M");
    }

    private static AssociationClaim alderRidgeAssoc05() {
        return new AssociationClaim(
                "assoc-05", "smp-05", "ctx-104", LifecycleStage.FORMATION,
                AssociationRole.SEALING_HORIZON, ConstraintType.CONTAINED_WITHIN,
                ClaimStatus.ACCEPTED, ConfidenceLevel.HIGH, Optional.of("note-03"), "", "E");
    }

    private static List<Interpretation> alderRidgeInterpretations() {
        return List.of(
                new Interpretation("interp-a", "Theory A", "Pre-destruction ditch", "site-phasing", List.of("rel-theory-a"), List.of()),
                new Interpretation("interp-b", "Theory B", "Post-destruction ditch", "site-phasing", List.of("rel-theory-b"), List.of()));
    }
}
