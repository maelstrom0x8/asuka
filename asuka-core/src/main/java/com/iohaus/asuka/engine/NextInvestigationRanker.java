package com.iohaus.asuka.engine;

import com.iohaus.asuka.excavation.AssociationClaim;
import com.iohaus.asuka.excavation.ClaimStatus;
import com.iohaus.asuka.excavation.ConfidenceLevel;
import com.iohaus.asuka.excavation.Context;
import com.iohaus.asuka.excavation.DatedSample;
import com.iohaus.asuka.excavation.Find;
import com.iohaus.asuka.excavation.ImpliedBound;
import com.iohaus.asuka.excavation.Interpretation;
import com.iohaus.asuka.excavation.InterpretationOutcome;
import com.iohaus.asuka.excavation.InterpretationStatus;
import com.iohaus.asuka.excavation.InvestigationActionType;
import com.iohaus.asuka.excavation.InvestigationCandidate;
import com.iohaus.asuka.excavation.LifecycleStage;
import com.iohaus.asuka.excavation.OutcomeBranch;
import com.iohaus.asuka.excavation.RelationClaim;
import com.iohaus.asuka.excavation.TemporalArithmetic;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;

public final class NextInvestigationRanker {

    private final InterpretationEvaluator evaluator;

    public NextInvestigationRanker(InterpretationEvaluator evaluator) {
        this.evaluator = Objects.requireNonNull(evaluator, "evaluator must not be null");
    }

    public List<InvestigationCandidate> rank(
            List<Context> contexts,
            List<Find> finds,
            List<RelationClaim> relationClaims,
            List<AssociationClaim> associationClaims,
            List<DatedSample> datedSamples,
            List<Interpretation> interpretations,
            List<InterpretationOutcome> currentOutcomes,
            StnProtocol protocol,
            Map<String, List<Double>> explicitOutcomeWeights) {
        Objects.requireNonNull(contexts, "contexts must not be null");
        Objects.requireNonNull(finds, "finds must not be null");
        Objects.requireNonNull(relationClaims, "relationClaims must not be null");
        Objects.requireNonNull(associationClaims, "associationClaims must not be null");
        Objects.requireNonNull(datedSamples, "datedSamples must not be null");
        Objects.requireNonNull(interpretations, "interpretations must not be null");
        Objects.requireNonNull(currentOutcomes, "currentOutcomes must not be null");
        Objects.requireNonNull(protocol, "protocol must not be null");
        Objects.requireNonNull(explicitOutcomeWeights, "explicitOutcomeWeights must not be null");

        List<InterpretationOutcome> surviving = currentOutcomes.stream()
                .filter(o -> o.status() == InterpretationStatus.CONSISTENT_WITH_EVIDENCE)
                .sorted(Comparator.comparing(InterpretationOutcome::interpretationId))
                .toList();

        if (surviving.size() < 2) {
            return List.of();
        }

        Set<String> survivingIds = new HashSet<>();
        for (InterpretationOutcome outcome : surviving) {
            survivingIds.add(outcome.interpretationId());
        }
        List<Interpretation> liveInterpretations = interpretations.stream()
                .filter(h -> survivingIds.contains(h.id()))
                .sorted(Comparator.comparing(Interpretation::id))
                .toList();

        Set<String> directlyDatedContexts = new HashSet<>();
        for (AssociationClaim claim : associationClaims) {
            if (claim.isActiveConstraint() && claim.stage() == LifecycleStage.FORMATION) {
                directlyDatedContexts.add(claim.contextId());
            }
        }

        List<InvestigationCandidate> candidates = new ArrayList<>();

        List<Find> datableFinds = finds.stream()
                .filter(Find::isDatable)
                .filter(f -> !directlyDatedContexts.contains(f.contextId()))
                .sorted(Comparator.comparing(Find::id))
                .toList();

        for (Find find : datableFinds) {
            candidates.add(evaluateDatableFind(find, surviving, explicitOutcomeWeights.get(find.id())));
        }

        List<RelationClaim> contestedClaims = relationClaims.stream()
                .filter(c -> c.status() == ClaimStatus.DISPUTED || c.confidence() == ConfidenceLevel.LOW)
                .sorted(Comparator.comparing(RelationClaim::id))
                .toList();

        for (RelationClaim claim : contestedClaims) {
            candidates.add(evaluateContestedClaim(
                    claim,
                    contexts,
                    relationClaims,
                    associationClaims,
                    datedSamples,
                    liveInterpretations,
                    protocol,
                    explicitOutcomeWeights.get(claim.id())));
        }

        candidates.sort(Comparator.comparingInt(InvestigationCandidate::minEliminated).reversed()
                .thenComparing(Comparator.comparingDouble(InvestigationCandidate::avgEliminated).reversed())
                .thenComparing(InvestigationCandidate::targetId));

        return List.copyOf(candidates);
    }

    private InvestigationCandidate evaluateDatableFind(
            Find find,
            List<InterpretationOutcome> surviving,
            List<Double> weights) {
        Map<String, ImpliedBound> boundByInterp = new HashMap<>();
        TreeSet<Long> breakpoints = new TreeSet<>();

        for (InterpretationOutcome outcome : surviving) {
            ImpliedBound bound = outcome.impliedBounds().stream()
                    .filter(b -> b.contextId().equals(find.contextId()) && b.stage() == LifecycleStage.FORMATION)
                    .findFirst()
                    .orElseThrow(() -> new IllegalStateException(
                            "Missing formation bound for context " + find.contextId()));
            boundByInterp.put(outcome.interpretationId(), bound);
            if (bound.earliestStart() != Long.MIN_VALUE) {
                breakpoints.add(bound.earliestStart());
            }
            if (bound.latestEnd() != ImpliedBoundsResult.UNREACHABLE) {
                breakpoints.add(bound.latestEnd());
            }
        }

        List<Long> sortedPoints = new ArrayList<>(breakpoints);
        List<OutcomeBranch> rawBranches = new ArrayList<>();

        if (sortedPoints.isEmpty()) {
            List<String> allIds = surviving.stream().map(InterpretationOutcome::interpretationId).toList();
            rawBranches.add(new OutcomeBranch("any", Optional.empty(), Optional.empty(), List.of(), allIds));
        } else {
            long first = sortedPoints.getFirst();
            rawBranches.add(buildRegionBranch(
                    Optional.empty(),
                    Optional.of(TemporalArithmetic.subtract(first, 1L)),
                    TemporalArithmetic.subtract(first, 1L),
                    surviving,
                    boundByInterp));

            for (int i = 0; i < sortedPoints.size(); i++) {
                long pt = sortedPoints.get(i);
                rawBranches.add(buildRegionBranch(Optional.of(pt), Optional.of(pt), pt, surviving, boundByInterp));

                if (i + 1 < sortedPoints.size()) {
                    long next = sortedPoints.get(i + 1);
                    if (TemporalArithmetic.subtract(next, pt) > 1L) {
                        long innerStart = TemporalArithmetic.add(pt, 1L);
                        long innerEnd = TemporalArithmetic.subtract(next, 1L);
                        rawBranches.add(buildRegionBranch(
                                Optional.of(innerStart),
                                Optional.of(innerEnd),
                                innerStart,
                                surviving,
                                boundByInterp));
                    }
                }
            }

            long last = sortedPoints.getLast();
            rawBranches.add(buildRegionBranch(
                    Optional.of(TemporalArithmetic.add(last, 1L)),
                    Optional.empty(),
                    TemporalArithmetic.add(last, 1L),
                    surviving,
                    boundByInterp));
        }

        List<OutcomeBranch> mergedBranches = mergeAdjacentIdenticalBranches(rawBranches);
        List<OutcomeBranch> feasibleBranches = mergedBranches.stream()
                .filter(b -> !b.survivingInterpretationIds().isEmpty())
                .toList();
        List<OutcomeBranch> scoredBranches = feasibleBranches.isEmpty() ? mergedBranches : feasibleBranches;

        return scoreCandidate(
                find.id(),
                "Date " + find.code() + " (" + find.contextId() + ")",
                InvestigationActionType.DATE_UNDATED_FIND,
                surviving.size(),
                scoredBranches,
                weights);
    }

    private InvestigationCandidate evaluateContestedClaim(
            RelationClaim claim,
            List<Context> contexts,
            List<RelationClaim> relationClaims,
            List<AssociationClaim> associationClaims,
            List<DatedSample> datedSamples,
            List<Interpretation> liveInterpretations,
            StnProtocol protocol,
            List<Double> weights) {
        List<RelationClaim> confirmedRelations = relationClaims.stream()
                .map(c -> c.id().equals(claim.id()) ? c.withStatus(ClaimStatus.ACCEPTED) : c)
                .toList();
        List<RelationClaim> rejectedRelations = relationClaims.stream()
                .map(c -> c.id().equals(claim.id()) ? c.withStatus(ClaimStatus.REJECTED) : c)
                .toList();

        OutcomeBranch confirmBranch = buildClaimOutcomeBranch(
                "CONFIRM", contexts, confirmedRelations, associationClaims, datedSamples, liveInterpretations, protocol);
        OutcomeBranch rejectBranch = buildClaimOutcomeBranch(
                "REJECT", contexts, rejectedRelations, associationClaims, datedSamples, liveInterpretations, protocol);

        return scoreCandidate(
                claim.id(),
                "Re-verify " + claim.id() + " (" + claim.fromContextId() + " " + claim.relationType() + " " + claim.toContextId() + ")",
                InvestigationActionType.REVERIFY_CONTESTED_CLAIM,
                liveInterpretations.size(),
                List.of(confirmBranch, rejectBranch),
                weights);
    }

    private OutcomeBranch buildClaimOutcomeBranch(
            String label,
            List<Context> contexts,
            List<RelationClaim> effectiveRelations,
            List<AssociationClaim> associationClaims,
            List<DatedSample> datedSamples,
            List<Interpretation> liveInterpretations,
            StnProtocol protocol) {
        List<InterpretationOutcome> outcomes = evaluator.evaluateAll(
                contexts, effectiveRelations, associationClaims, datedSamples, liveInterpretations, protocol);
        List<String> survivingIds = new ArrayList<>();
        List<String> eliminatedIds = new ArrayList<>();
        for (InterpretationOutcome outcome : outcomes) {
            if (outcome.status() == InterpretationStatus.CONSISTENT_WITH_EVIDENCE) {
                survivingIds.add(outcome.interpretationId());
            } else {
                eliminatedIds.add(outcome.interpretationId());
            }
        }
        return new OutcomeBranch(label, Optional.empty(), Optional.empty(), eliminatedIds, survivingIds);
    }

    private static OutcomeBranch buildRegionBranch(
            Optional<Long> start,
            Optional<Long> end,
            long probeYear,
            List<InterpretationOutcome> surviving,
            Map<String, ImpliedBound> boundByInterp) {
        List<String> kept = new ArrayList<>();
        List<String> eliminated = new ArrayList<>();
        for (InterpretationOutcome outcome : surviving) {
            ImpliedBound bound = boundByInterp.get(outcome.interpretationId());
            if (probeYear >= bound.earliestStart() && probeYear <= bound.latestEnd()) {
                kept.add(outcome.interpretationId());
            } else {
                eliminated.add(outcome.interpretationId());
            }
        }
        return new OutcomeBranch(formatRange(start, end), start, end, eliminated, kept);
    }

    private static List<OutcomeBranch> mergeAdjacentIdenticalBranches(List<OutcomeBranch> branches) {
        List<OutcomeBranch> merged = new ArrayList<>();
        for (OutcomeBranch branch : branches) {
            if (!merged.isEmpty()) {
                OutcomeBranch prev = merged.getLast();
                if (prev.survivingInterpretationIds().equals(branch.survivingInterpretationIds())) {
                    OutcomeBranch combined = new OutcomeBranch(
                            formatRange(prev.rangeStart(), branch.rangeEnd()),
                            prev.rangeStart(),
                            branch.rangeEnd(),
                            prev.eliminatedInterpretationIds(),
                            prev.survivingInterpretationIds());
                    merged.set(merged.size() - 1, combined);
                    continue;
                }
            }
            merged.add(branch);
        }
        return List.copyOf(merged);
    }

    private static String formatRange(Optional<Long> start, Optional<Long> end) {
        String low = start.map(String::valueOf).orElse("-inf");
        String high = end.map(String::valueOf).orElse("+inf");
        return "[" + low + ", " + high + "]";
    }

    private static InvestigationCandidate scoreCandidate(
            String targetId,
            String targetLabel,
            InvestigationActionType actionType,
            int totalLive,
            List<OutcomeBranch> branches,
            List<Double> explicitWeights) {
        int maxSurviving = 0;
        double sumSurviving = 0.0;
        for (OutcomeBranch branch : branches) {
            int s = branch.survivingInterpretationIds().size();
            if (s > maxSurviving) {
                maxSurviving = s;
            }
            sumSurviving += s;
        }

        int minEliminated = totalLive - maxSurviving;
        double avgEliminated = totalLive - (sumSurviving / branches.size());

        Optional<Double> infoGain = Optional.empty();
        if (explicitWeights != null) {
            if (explicitWeights.size() != branches.size()) {
                throw new IllegalArgumentException("Outcome weight count must match branch count for " + targetId);
            }
            double priorEntropy = log2(totalLive);
            double expectedPosterior = 0.0;
            for (int i = 0; i < branches.size(); i++) {
                double p = explicitWeights.get(i);
                int s = branches.get(i).survivingInterpretationIds().size();
                if (s > 1) {
                    expectedPosterior += p * log2(s);
                }
            }
            infoGain = Optional.of(priorEntropy - expectedPosterior);
        }

        return new InvestigationCandidate(
                targetId, targetLabel, actionType, minEliminated, avgEliminated, infoGain, branches);
    }

    private static double log2(int n) {
        return Math.log(n) / Math.log(2.0);
    }
}
