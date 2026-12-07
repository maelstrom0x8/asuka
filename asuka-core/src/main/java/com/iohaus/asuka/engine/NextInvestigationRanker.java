package com.iohaus.asuka.engine;

import com.iohaus.asuka.excavation.AssociationClaim;
import com.iohaus.asuka.excavation.AssociationRole;
import com.iohaus.asuka.excavation.CalibratedInterval;
import com.iohaus.asuka.excavation.ClaimStatus;
import com.iohaus.asuka.excavation.ConfidenceLevel;
import com.iohaus.asuka.excavation.ConstraintType;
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
import java.util.TreeMap;
import java.util.TreeSet;

public final class NextInvestigationRanker {

    private static final String HYPOTHETICAL_SAMPLE_PREFIX = "hyp-smp-";
    private static final String HYPOTHETICAL_ASSOC_PREFIX = "hyp-assoc-";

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

        Map<String, InterpretationOutcome> outcomeById = new HashMap<>();
        for (InterpretationOutcome outcome : currentOutcomes) {
            outcomeById.put(outcome.interpretationId(), outcome);
        }

        Map<String, List<Interpretation>> groups = new TreeMap<>();
        for (Interpretation interpretation : interpretations) {
            InterpretationOutcome outcome = outcomeById.get(interpretation.id());
            if (outcome != null && isLive(outcome.status())) {
                groups.computeIfAbsent(interpretation.hypothesisGroup(), k -> new ArrayList<>()).add(interpretation);
            }
        }

        List<List<Interpretation>> activeGroups = new ArrayList<>();
        for (List<Interpretation> group : groups.values()) {
            if (group.size() >= 2) {
                group.sort(Comparator.comparing(Interpretation::id));
                activeGroups.add(List.copyOf(group));
            }
        }

        if (activeGroups.isEmpty()) {
            return List.of();
        }

        Set<String> datedFindIds = new HashSet<>();
        for (DatedSample sample : datedSamples) {
            datedFindIds.add(sample.findId());
        }

        Set<String> directlyDatedContexts = new HashSet<>();
        for (AssociationClaim claim : associationClaims) {
            if (claim.isActiveConstraint() && claim.stage() == LifecycleStage.FORMATION) {
                directlyDatedContexts.add(claim.contextId());
            }
        }

        List<InvestigationCandidate> candidates = new ArrayList<>();

        List<Find> datableFinds = finds.stream()
                .filter(Find::isDatable)
                .filter(f -> !datedFindIds.contains(f.id()))
                .filter(f -> !directlyDatedContexts.contains(f.contextId()))
                .sorted(Comparator.comparing(Find::id))
                .toList();

        for (Find find : datableFinds) {
            InvestigationCandidate best = null;
            for (List<Interpretation> group : activeGroups) {
                List<InterpretationOutcome> groupOutcomes = group.stream()
                        .map(h -> outcomeById.get(h.id()))
                        .toList();
                InvestigationCandidate candidate = evaluateDatableFind(
                        find,
                        contexts,
                        relationClaims,
                        associationClaims,
                        datedSamples,
                        group,
                        groupOutcomes,
                        protocol,
                        explicitOutcomeWeights.get(find.id()));
                if (best == null || compareCandidates(candidate, best) < 0) {
                    best = candidate;
                }
            }
            if (best != null) {
                candidates.add(best);
            }
        }

        List<RelationClaim> contestedClaims = relationClaims.stream()
                .filter(c -> c.status() == ClaimStatus.DISPUTED || c.confidence() == ConfidenceLevel.LOW)
                .sorted(Comparator.comparing(RelationClaim::id))
                .toList();

        for (RelationClaim claim : contestedClaims) {
            InvestigationCandidate best = null;
            for (List<Interpretation> group : activeGroups) {
                InvestigationCandidate candidate = evaluateContestedClaim(
                        claim,
                        contexts,
                        relationClaims,
                        associationClaims,
                        datedSamples,
                        group,
                        protocol,
                        explicitOutcomeWeights.get(claim.id()));
                if (best == null || compareCandidates(candidate, best) < 0) {
                    best = candidate;
                }
            }
            if (best != null) {
                candidates.add(best);
            }
        }

        candidates.sort(NextInvestigationRanker::compareCandidates);
        return List.copyOf(candidates);
    }

    private InvestigationCandidate evaluateDatableFind(
            Find find,
            List<Context> contexts,
            List<RelationClaim> relationClaims,
            List<AssociationClaim> associationClaims,
            List<DatedSample> datedSamples,
            List<Interpretation> groupInterpretations,
            List<InterpretationOutcome> groupOutcomes,
            StnProtocol protocol,
            List<Double> weights) {
        TreeSet<Long> breakpoints = new TreeSet<>();

        for (InterpretationOutcome outcome : groupOutcomes) {
            ImpliedBound bound = outcome.impliedBounds().stream()
                    .filter(b -> b.contextId().equals(find.contextId()) && b.stage() == LifecycleStage.FORMATION)
                    .findFirst()
                    .orElseThrow(() -> new IllegalStateException(
                            "Missing formation bound for context " + find.contextId()));
            addFiniteBreakpoint(breakpoints, bound.earliestStart());
            addFiniteBreakpoint(breakpoints, bound.latestStart());
            addFiniteBreakpoint(breakpoints, bound.earliestEnd());
            addFiniteBreakpoint(breakpoints, bound.latestEnd());
        }

        List<Long> sortedPoints = new ArrayList<>(breakpoints);
        List<OutcomeBranch> rawBranches = new ArrayList<>();

        if (sortedPoints.isEmpty()) {
            rawBranches.add(buildCounterfactualDateBranch(
                    Optional.empty(),
                    Optional.empty(),
                    0L,
                    find,
                    contexts,
                    relationClaims,
                    associationClaims,
                    datedSamples,
                    groupInterpretations,
                    protocol));
        } else {
            long first = sortedPoints.getFirst();
            long belowFirst = TemporalArithmetic.subtract(first, 1L);
            rawBranches.add(buildCounterfactualDateBranch(
                    Optional.empty(),
                    Optional.of(belowFirst),
                    belowFirst,
                    find,
                    contexts,
                    relationClaims,
                    associationClaims,
                    datedSamples,
                    groupInterpretations,
                    protocol));

            for (int i = 0; i < sortedPoints.size(); i++) {
                long pt = sortedPoints.get(i);
                rawBranches.add(buildCounterfactualDateBranch(
                        Optional.of(pt),
                        Optional.of(pt),
                        pt,
                        find,
                        contexts,
                        relationClaims,
                        associationClaims,
                        datedSamples,
                        groupInterpretations,
                        protocol));

                if (i + 1 < sortedPoints.size()) {
                    long next = sortedPoints.get(i + 1);
                    if (TemporalArithmetic.subtract(next, pt) > 1L) {
                        long innerStart = TemporalArithmetic.add(pt, 1L);
                        long innerEnd = TemporalArithmetic.subtract(next, 1L);
                        long mid = innerStart + (innerEnd - innerStart) / 2L;
                        rawBranches.add(buildCounterfactualDateBranch(
                                Optional.of(innerStart),
                                Optional.of(innerEnd),
                                mid,
                                find,
                                contexts,
                                relationClaims,
                                associationClaims,
                                datedSamples,
                                groupInterpretations,
                                protocol));
                    }
                }
            }

            long last = sortedPoints.getLast();
            long aboveLast = TemporalArithmetic.add(last, 1L);
            rawBranches.add(buildCounterfactualDateBranch(
                    Optional.of(aboveLast),
                    Optional.empty(),
                    aboveLast,
                    find,
                    contexts,
                    relationClaims,
                    associationClaims,
                    datedSamples,
                    groupInterpretations,
                    protocol));
        }

        List<OutcomeBranch> mergedBranches = mergeAdjacentIdenticalBranches(rawBranches);

        return scoreCandidate(
                find.id(),
                "Date " + find.code() + " (" + find.contextId() + ")",
                InvestigationActionType.DATE_UNDATED_FIND,
                groupInterpretations.size(),
                mergedBranches,
                weights);
    }

    private OutcomeBranch buildCounterfactualDateBranch(
            Optional<Long> start,
            Optional<Long> end,
            long probeYear,
            Find find,
            List<Context> contexts,
            List<RelationClaim> relationClaims,
            List<AssociationClaim> associationClaims,
            List<DatedSample> datedSamples,
            List<Interpretation> groupInterpretations,
            StnProtocol protocol) {
        String sampleId = HYPOTHETICAL_SAMPLE_PREFIX + find.id();
        DatedSample hypotheticalSample = new DatedSample(
                sampleId,
                find.id(),
                Optional.empty(),
                Optional.empty(),
                Optional.empty(),
                "COUNTERFACTUAL_PROBE",
                1.0,
                List.of(new CalibratedInterval(probeYear, probeYear, 1.0)),
                probeYear,
                probeYear,
                true);
        AssociationClaim hypotheticalAssoc = new AssociationClaim(
                HYPOTHETICAL_ASSOC_PREFIX + find.id(),
                sampleId,
                find.contextId(),
                LifecycleStage.FORMATION,
                AssociationRole.PRIMARY_DEPOSITION,
                ConstraintType.CONTAINED_WITHIN,
                ClaimStatus.ACCEPTED,
                ConfidenceLevel.HIGH,
                Optional.empty(),
                "",
                "");

        List<DatedSample> extendedSamples = new ArrayList<>(datedSamples.size() + 1);
        extendedSamples.addAll(datedSamples);
        extendedSamples.add(hypotheticalSample);

        List<AssociationClaim> extendedAssocs = new ArrayList<>(associationClaims.size() + 1);
        extendedAssocs.addAll(associationClaims);
        extendedAssocs.add(hypotheticalAssoc);

        List<String> kept = new ArrayList<>();
        List<String> eliminated = new ArrayList<>();
        for (Interpretation interpretation : groupInterpretations) {
            boolean feasible = evaluator.isFeasible(
                    contexts,
                    relationClaims,
                    extendedAssocs,
                    extendedSamples,
                    interpretation,
                    protocol,
                    ClaimOverrides.NONE);
            if (feasible) {
                kept.add(interpretation.id());
            } else {
                eliminated.add(interpretation.id());
            }
        }
        return new OutcomeBranch(formatRange(start, end), start, end, eliminated, kept);
    }

    private InvestigationCandidate evaluateContestedClaim(
            RelationClaim claim,
            List<Context> contexts,
            List<RelationClaim> relationClaims,
            List<AssociationClaim> associationClaims,
            List<DatedSample> datedSamples,
            List<Interpretation> groupInterpretations,
            StnProtocol protocol,
            List<Double> weights) {
        OutcomeBranch confirmBranch = buildClaimOutcomeBranch(
                "CONFIRM",
                contexts,
                relationClaims,
                associationClaims,
                datedSamples,
                groupInterpretations,
                protocol,
                ClaimOverrides.confirmRelation(claim.id()));
        OutcomeBranch rejectBranch = buildClaimOutcomeBranch(
                "REJECT",
                contexts,
                relationClaims,
                associationClaims,
                datedSamples,
                groupInterpretations,
                protocol,
                ClaimOverrides.rejectRelation(claim.id()));

        return scoreCandidate(
                claim.id(),
                "Re-verify " + claim.id() + " (" + claim.fromContextId() + " " + claim.relationType() + " "
                        + claim.toContextId() + ")",
                InvestigationActionType.REVERIFY_CONTESTED_CLAIM,
                groupInterpretations.size(),
                List.of(confirmBranch, rejectBranch),
                weights);
    }

    private OutcomeBranch buildClaimOutcomeBranch(
            String label,
            List<Context> contexts,
            List<RelationClaim> relationClaims,
            List<AssociationClaim> associationClaims,
            List<DatedSample> datedSamples,
            List<Interpretation> groupInterpretations,
            StnProtocol protocol,
            ClaimOverrides overrides) {
        List<String> survivingIds = new ArrayList<>();
        List<String> eliminatedIds = new ArrayList<>();
        for (Interpretation interpretation : groupInterpretations) {
            boolean feasible = evaluator.isFeasible(
                    contexts, relationClaims, associationClaims, datedSamples, interpretation, protocol, overrides);
            if (feasible) {
                survivingIds.add(interpretation.id());
            } else {
                eliminatedIds.add(interpretation.id());
            }
        }
        return new OutcomeBranch(label, Optional.empty(), Optional.empty(), eliminatedIds, survivingIds);
    }

    private static void addFiniteBreakpoint(TreeSet<Long> breakpoints, long value) {
        if (value != Long.MIN_VALUE && value != ImpliedBoundsResult.UNREACHABLE) {
            breakpoints.add(value);
        }
    }

    private static boolean isLive(InterpretationStatus status) {
        return status == InterpretationStatus.CONSISTENT_WITH_EVIDENCE
                || status == InterpretationStatus.ENTAILED_BY_ACCEPTED_CONSTRAINTS;
    }

    private static int compareCandidates(InvestigationCandidate a, InvestigationCandidate b) {
        int cmp = Integer.compare(b.minEliminated(), a.minEliminated());
        if (cmp != 0) {
            return cmp;
        }
        cmp = Double.compare(b.avgEliminated(), a.avgEliminated());
        if (cmp != 0) {
            return cmp;
        }
        return a.targetId().compareTo(b.targetId());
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
