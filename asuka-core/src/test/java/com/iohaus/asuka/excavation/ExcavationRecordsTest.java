package com.iohaus.asuka.excavation;

import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ExcavationRecordsTest {

    @Test
    void rejectsOverflowInTemporalArithmetic() {
        assertThatThrownBy(() -> TemporalArithmetic.add(Long.MAX_VALUE, 1L))
                .isInstanceOf(TemporalArithmeticException.class);
        assertThatThrownBy(() -> TemporalArithmetic.subtract(Long.MIN_VALUE, 1L))
                .isInstanceOf(TemporalArithmeticException.class);
        assertThatThrownBy(() -> TemporalArithmetic.negate(Long.MIN_VALUE))
                .isInstanceOf(TemporalArithmeticException.class);
    }

    @Test
    void enforcesCalibratedIntervalWithinConservativeHull() {
        CalibratedInterval interval = new CalibratedInterval(1030, 1155, 0.954);
        DatedSample valid = new DatedSample(
                "smp-1",
                "find-1",
                Optional.of("OxA-1"),
                Optional.of("945 +/- 22 BP"),
                Optional.of("IntCal20"),
                "OxCal 4.4",
                0.954,
                List.of(interval),
                1030,
                1155,
                true);
        assertThat(valid.supportsRawOxCalDate()).isTrue();

        DatedSample calibratedOnly = new DatedSample(
                "smp-2",
                "find-2",
                Optional.empty(),
                Optional.empty(),
                Optional.empty(),
                "TYPOLOGY",
                1.0,
                List.of(new CalibratedInterval(1265, 1290, 1.0)),
                1265,
                1290,
                true);
        assertThat(calibratedOnly.supportsRawOxCalDate()).isFalse();

        assertThatThrownBy(() -> new DatedSample(
                "smp-bad",
                "find-1",
                Optional.empty(),
                Optional.empty(),
                Optional.empty(),
                "OxCal 4.4",
                0.954,
                List.of(new CalibratedInterval(1000, 1200, 0.954)),
                1050,
                1150,
                true)).isInstanceOf(IllegalArgumentException.class);

        assertThatThrownBy(() -> new DatedSample(
                "smp-unordered",
                "find-1",
                Optional.empty(),
                Optional.empty(),
                Optional.empty(),
                "OxCal 4.4",
                0.954,
                List.of(
                        new CalibratedInterval(1100, 1150, 0.454),
                        new CalibratedInterval(1020, 1080, 0.500)),
                1020,
                1150,
                true)).isInstanceOf(IllegalArgumentException.class);

        assertThatThrownBy(() -> new DatedSample(
                "smp-overlap",
                "find-1",
                Optional.empty(),
                Optional.empty(),
                Optional.empty(),
                "OxCal 4.4",
                0.954,
                List.of(
                        new CalibratedInterval(1020, 1100, 0.454),
                        new CalibratedInterval(1090, 1150, 0.500)),
                1020,
                1150,
                true)).isInstanceOf(IllegalArgumentException.class);

        assertThatThrownBy(() -> new DatedSample(
                "smp-prob-mismatch",
                "find-1",
                Optional.empty(),
                Optional.empty(),
                Optional.empty(),
                "OxCal 4.4",
                0.954,
                List.of(new CalibratedInterval(1020, 1150, 0.50)),
                1020,
                1150,
                true)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void detachesIntrusiveResidualAndRejectedAssociations() {
        AssociationClaim active = new AssociationClaim(
                "assoc-1",
                "smp-1",
                "ctx-1",
                LifecycleStage.FORMATION,
                AssociationRole.PRIMARY_DEPOSITION,
                ConstraintType.CONTAINED_WITHIN,
                ClaimStatus.ACCEPTED,
                ConfidenceLevel.HIGH,
                Optional.empty(),
                "quote",
                "recorder");

        assertThat(active.isActiveConstraint()).isTrue();
        assertThat(active.withRole(AssociationRole.SUSPECTED_INTRUSIVE).isActiveConstraint()).isFalse();
        assertThat(active.withRole(AssociationRole.SUSPECTED_RESIDUAL).isActiveConstraint()).isFalse();
        assertThat(active.withRole(AssociationRole.REJECTED).isActiveConstraint()).isFalse();
        assertThat(active.withStatus(ClaimStatus.PROPOSED).isActiveConstraint()).isFalse();
    }

    @Test
    void rejectsSelfReferencingRelationClaim() {
        assertThatThrownBy(() -> new RelationClaim(
                "rel-self",
                "ctx-1",
                "ctx-1",
                RelationType.ABOVE,
                ClaimStatus.ACCEPTED,
                ConfidenceLevel.HIGH,
                Optional.empty(),
                "quote",
                "recorder")).isInstanceOf(IllegalArgumentException.class);
    }
}
