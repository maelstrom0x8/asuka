package com.iohaus.asuka.engine;

import com.iohaus.asuka.excavation.AssociationClaim;
import com.iohaus.asuka.excavation.AssociationRole;
import com.iohaus.asuka.excavation.CalibratedInterval;
import com.iohaus.asuka.excavation.ClaimStatus;
import com.iohaus.asuka.excavation.ConfidenceLevel;
import com.iohaus.asuka.excavation.ConstraintType;
import com.iohaus.asuka.excavation.Context;
import com.iohaus.asuka.excavation.DatedSample;
import com.iohaus.asuka.excavation.LifecycleStage;
import com.iohaus.asuka.excavation.RelationClaim;
import com.iohaus.asuka.excavation.RelationType;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.Random;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class StnGraphBuilderTest {

    private final StnGraphBuilder builder = new StnGraphBuilder();

    @Test
    void translatesOnlyAcceptedActiveClaimsAndRespectsProtocol() {
        Context a = new Context("ctx-a", "A", "T1", "DEPOSIT", "");
        Context b = new Context("ctx-b", "B", "T1", "DEPOSIT", "");

        RelationClaim acceptedAbove = rel("rel-1", "ctx-a", "ctx-b", RelationType.ABOVE, ClaimStatus.ACCEPTED);
        RelationClaim proposedSeals = rel("rel-2", "ctx-a", "ctx-b", RelationType.SEALS, ClaimStatus.PROPOSED);
        RelationClaim correlates = rel("rel-3", "ctx-a", "ctx-b", RelationType.CORRELATES_WITH, ClaimStatus.ACCEPTED);
        RelationClaim abuts = rel("rel-4", "ctx-a", "ctx-b", RelationType.ABUTS, ClaimStatus.ACCEPTED);

        DatedSample sample = new DatedSample(
                "smp-1",
                "find-1",
                Optional.of("Lab-1"),
                Optional.of("900 +/- 20 BP"),
                Optional.of("IntCal20"),
                "OxCal",
                0.954,
                List.of(new CalibratedInterval(1000, 1100, 0.954)),
                1000,
                1100,
                true);

        AssociationClaim activeAssoc = new AssociationClaim(
                "assoc-1",
                "smp-1",
                "ctx-b",
                LifecycleStage.FORMATION,
                AssociationRole.PRIMARY_DEPOSITION,
                ConstraintType.CONTAINED_WITHIN,
                ClaimStatus.ACCEPTED,
                ConfidenceLevel.HIGH,
                Optional.empty(),
                "q",
                "r");
        AssociationClaim intrusiveAssoc = new AssociationClaim(
                "assoc-2",
                "smp-1",
                "ctx-a",
                LifecycleStage.USE,
                AssociationRole.SUSPECTED_INTRUSIVE,
                ConstraintType.TPQ,
                ClaimStatus.ACCEPTED,
                ConfidenceLevel.LOW,
                Optional.empty(),
                "q",
                "r");

        StnGraph defaultGraph = builder.build(
                List.of(a, b),
                List.of(acceptedAbove, proposedSeals, correlates, abuts),
                List.of(activeAssoc, intrusiveAssoc),
                List.of(sample),
                StnProtocol.DEFAULT);

        assertThat(defaultGraph.backgroundEdges()).hasSize(10);
        assertThat(defaultGraph.claimBundles())
                .extracting(ConstraintBundle::bundleId)
                .containsExactly("rel-1", "assoc-1");

        DatedSample nonConservativeSample = new DatedSample(
                "smp-non-hull",
                "find-2",
                Optional.empty(),
                Optional.empty(),
                Optional.empty(),
                "OxCal",
                0.954,
                List.of(new CalibratedInterval(1000, 1100, 0.954)),
                1000,
                1100,
                false);
        AssociationClaim nonConservativeAssoc = new AssociationClaim(
                "assoc-non-hull",
                "smp-non-hull",
                "ctx-b",
                LifecycleStage.FORMATION,
                AssociationRole.PRIMARY_DEPOSITION,
                ConstraintType.CONTAINED_WITHIN,
                ClaimStatus.ACCEPTED,
                ConfidenceLevel.HIGH,
                Optional.empty(),
                "q",
                "r");
        StnGraph nonHullGraph = builder.build(
                List.of(a, b),
                List.of(),
                List.of(nonConservativeAssoc),
                List.of(nonConservativeSample),
                StnProtocol.DEFAULT);
        assertThat(nonHullGraph.claimBundles()).isEmpty();

        StnGraph abutsEnabledGraph = builder.build(
                List.of(a, b),
                List.of(acceptedAbove, proposedSeals, correlates, abuts),
                List.of(activeAssoc, intrusiveAssoc),
                List.of(sample),
                new StnProtocol(1L, true));

        assertThat(abutsEnabledGraph.claimBundles())
                .extracting(ConstraintBundle::bundleId)
                .containsExactly("rel-1", "rel-4", "assoc-1");
        assertThat(abutsEnabledGraph.claimBundles().getFirst().edges().getFirst().weight()).isEqualTo(-1L);
    }

    @Test
    void buildsIdenticalGraphRegardlessOfInputOrder() {
        List<Context> contexts = List.of(
                new Context("ctx-1", "C1", "T1", "DEPOSIT", ""),
                new Context("ctx-2", "C2", "T1", "DEPOSIT", ""),
                new Context("ctx-3", "C3", "T1", "DEPOSIT", ""));
        List<RelationClaim> relations = List.of(
                rel("rel-1", "ctx-2", "ctx-1", RelationType.ABOVE, ClaimStatus.ACCEPTED),
                rel("rel-2", "ctx-3", "ctx-2", RelationType.SEALS, ClaimStatus.ACCEPTED),
                rel("rel-3", "ctx-3", "ctx-1", RelationType.CONTEMPORARY_WITH, ClaimStatus.ACCEPTED));

        StnGraph baseline = builder.build(contexts, relations, List.of(), List.of(), StnProtocol.DEFAULT);

        Random rng = new Random(42L);
        for (int trial = 0; trial < 20; trial++) {
            List<Context> shuffledCtx = new ArrayList<>(contexts);
            List<RelationClaim> shuffledRel = new ArrayList<>(relations);
            Collections.shuffle(shuffledCtx, rng);
            Collections.shuffle(shuffledRel, rng);
            StnGraph built = builder.build(shuffledCtx, shuffledRel, List.of(), List.of(), StnProtocol.DEFAULT);
            assertThat(built).isEqualTo(baseline);
        }
    }

    private static RelationClaim rel(
            String id,
            String from,
            String to,
            RelationType type,
            ClaimStatus status) {
        return new RelationClaim(id, from, to, type, status, ConfidenceLevel.HIGH, Optional.empty(), "", "test");
    }
}
