package com.iohaus.asuka.store;

import com.iohaus.asuka.excavation.ConflictSet;
import com.iohaus.asuka.excavation.ImpliedBound;
import com.iohaus.asuka.excavation.InterpretationOutcome;
import com.iohaus.asuka.excavation.InvestigationCandidate;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

public record AnalysisRunResult(
        AnalysisRunSummary run,
        List<ImpliedBound> impliedBounds,
        Optional<ConflictSet> conflictSet,
        List<InterpretationOutcome> interpretationOutcomes,
        List<InvestigationCandidate> rankedInvestigations) {

    public AnalysisRunResult {
        Objects.requireNonNull(run, "run must not be null");
        impliedBounds = List.copyOf(Objects.requireNonNull(impliedBounds, "impliedBounds must not be null"));
        Objects.requireNonNull(conflictSet, "conflictSet must not be null");
        interpretationOutcomes = List.copyOf(
                Objects.requireNonNull(interpretationOutcomes, "interpretationOutcomes must not be null"));
        rankedInvestigations = List.copyOf(
                Objects.requireNonNull(rankedInvestigations, "rankedInvestigations must not be null"));
    }
}
