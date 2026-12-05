package com.iohaus.asuka.excavation;

import java.util.Objects;

public record ImpliedBound(
        String contextId,
        LifecycleStage stage,
        long earliestStart,
        long latestStart,
        long earliestEnd,
        long latestEnd,
        long widthYears) {

    public ImpliedBound {
        if (contextId == null || contextId.isBlank()) {
            throw new IllegalArgumentException("contextId must not be blank");
        }
        Objects.requireNonNull(stage, "stage must not be null");
        if (earliestStart > latestStart) {
            throw new IllegalArgumentException("earliestStart must not exceed latestStart");
        }
        if (earliestEnd > latestEnd) {
            throw new IllegalArgumentException("earliestEnd must not exceed latestEnd");
        }
        if (widthYears < 0) {
            throw new IllegalArgumentException("widthYears must be non-negative");
        }
    }
}
