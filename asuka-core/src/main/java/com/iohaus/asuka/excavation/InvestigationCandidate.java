package com.iohaus.asuka.excavation;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

public record InvestigationCandidate(
        String targetId,
        String targetLabel,
        InvestigationActionType actionType,
        int minEliminated,
        double avgEliminated,
        Optional<Double> weightedInfoGain,
        List<OutcomeBranch> decisionTree) {

    public InvestigationCandidate {
        if (targetId == null || targetId.isBlank()) {
            throw new IllegalArgumentException("targetId must not be blank");
        }
        if (targetLabel == null || targetLabel.isBlank()) {
            throw new IllegalArgumentException("targetLabel must not be blank");
        }
        Objects.requireNonNull(actionType, "actionType must not be null");
        if (minEliminated < 0) {
            throw new IllegalArgumentException("minEliminated must be non-negative");
        }
        if (!Double.isFinite(avgEliminated) || avgEliminated < 0.0) {
            throw new IllegalArgumentException("avgEliminated must be finite and non-negative");
        }
        Objects.requireNonNull(weightedInfoGain, "weightedInfoGain must not be null");
        Objects.requireNonNull(decisionTree, "decisionTree must not be null");
        decisionTree = List.copyOf(decisionTree);
    }
}
