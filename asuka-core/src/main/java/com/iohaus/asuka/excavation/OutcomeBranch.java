package com.iohaus.asuka.excavation;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

public record OutcomeBranch(
        String label,
        Optional<Long> rangeStart,
        Optional<Long> rangeEnd,
        List<String> eliminatedInterpretationIds,
        List<String> survivingInterpretationIds) {

    public OutcomeBranch {
        if (label == null || label.isBlank()) {
            throw new IllegalArgumentException("label must not be blank");
        }
        Objects.requireNonNull(rangeStart, "rangeStart must not be null");
        Objects.requireNonNull(rangeEnd, "rangeEnd must not be null");
        Objects.requireNonNull(eliminatedInterpretationIds, "eliminatedInterpretationIds must not be null");
        Objects.requireNonNull(survivingInterpretationIds, "survivingInterpretationIds must not be null");
        eliminatedInterpretationIds = List.copyOf(eliminatedInterpretationIds);
        survivingInterpretationIds = List.copyOf(survivingInterpretationIds);
    }
}
