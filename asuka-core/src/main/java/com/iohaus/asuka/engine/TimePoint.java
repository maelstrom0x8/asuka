package com.iohaus.asuka.engine;

import com.iohaus.asuka.excavation.LifecycleStage;
import java.util.Objects;

public sealed interface TimePoint extends Comparable<TimePoint> {

    record Origin() implements TimePoint {
        @Override
        public int compareTo(TimePoint other) {
            return other instanceof Origin ? 0 : -1;
        }
    }

    record EventEndpoint(String contextId, LifecycleStage stage, EndpointKind kind) implements TimePoint {

        public EventEndpoint {
            if (contextId == null || contextId.isBlank()) {
                throw new IllegalArgumentException("contextId must not be blank");
            }
            Objects.requireNonNull(stage, "stage must not be null");
            Objects.requireNonNull(kind, "kind must not be null");
        }

        @Override
        public int compareTo(TimePoint other) {
            if (other instanceof Origin) {
                return 1;
            }
            EventEndpoint ep = (EventEndpoint) other;
            int cmp = contextId.compareTo(ep.contextId);
            if (cmp != 0) {
                return cmp;
            }
            cmp = stage.compareTo(ep.stage);
            if (cmp != 0) {
                return cmp;
            }
            return kind.compareTo(ep.kind);
        }
    }
}
