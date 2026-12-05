package com.iohaus.asuka.store;

import com.iohaus.asuka.excavation.LifecycleStage;
import java.util.Objects;

public record BoundDiffRow(
        String contextCode,
        String trench,
        LifecycleStage stage,
        long beforeEarliestStart,
        long beforeLatestEnd,
        long afterEarliestStart,
        long afterLatestEnd,
        long yearsTightened) {

    public BoundDiffRow {
        Objects.requireNonNull(contextCode, "contextCode must not be null");
        Objects.requireNonNull(trench, "trench must not be null");
        Objects.requireNonNull(stage, "stage must not be null");
    }
}
