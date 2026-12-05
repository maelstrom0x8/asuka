package com.iohaus.asuka.engine;

import java.util.Arrays;
import java.util.List;
import java.util.Objects;

public sealed interface FeasibilityResult {

    record Consistent(long[] potentials) implements FeasibilityResult {
        public Consistent {
            Objects.requireNonNull(potentials, "potentials must not be null");
            potentials = Arrays.copyOf(potentials, potentials.length);
        }

        @Override
        public long[] potentials() {
            return Arrays.copyOf(potentials, potentials.length);
        }
    }

    record Inconsistent(List<StnEdge> negativeCycleWitness) implements FeasibilityResult {
        public Inconsistent {
            Objects.requireNonNull(negativeCycleWitness, "negativeCycleWitness must not be null");
            negativeCycleWitness = List.copyOf(negativeCycleWitness);
            if (negativeCycleWitness.isEmpty()) {
                throw new IllegalArgumentException("negativeCycleWitness must not be empty");
            }
        }
    }
}
