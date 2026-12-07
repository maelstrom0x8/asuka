package com.iohaus.asuka.engine;

import java.util.Objects;
import java.util.Set;

public record ClaimOverrides(
        Set<String> forcedAcceptedRelations,
        Set<String> forcedRejectedRelations,
        Set<String> forcedAcceptedAssociations,
        Set<String> forcedRejectedAssociations) {

    public static final ClaimOverrides NONE = new ClaimOverrides(Set.of(), Set.of(), Set.of(), Set.of());

    public ClaimOverrides {
        forcedAcceptedRelations = Set.copyOf(Objects.requireNonNull(forcedAcceptedRelations));
        forcedRejectedRelations = Set.copyOf(Objects.requireNonNull(forcedRejectedRelations));
        forcedAcceptedAssociations = Set.copyOf(Objects.requireNonNull(forcedAcceptedAssociations));
        forcedRejectedAssociations = Set.copyOf(Objects.requireNonNull(forcedRejectedAssociations));
    }

    public static ClaimOverrides confirmRelation(String claimId) {
        return new ClaimOverrides(Set.of(claimId), Set.of(), Set.of(), Set.of());
    }

    public static ClaimOverrides rejectRelation(String claimId) {
        return new ClaimOverrides(Set.of(), Set.of(claimId), Set.of(), Set.of());
    }
}
