package com.iohaus.asuka.agent;

import com.iohaus.asuka.excavation.ImpliedBound;
import java.util.List;
import java.util.Map;

public final class ContextBundles {

    private ContextBundles() {
    }

    public enum EpistemicLayer {
        OBSERVATION,
        CONTEXTUAL_OBSERVATION,
        ACCEPTED_ASSERTION,
        PROPOSED_ASSERTION,
        DISPUTED_ASSERTION,
        REJECTED_ASSERTION,
        LAB_RECORD,
        INTERPRETATION,
        DERIVED_COMPUTATION
    }

    public record EvidenceItem(
            String entityId,
            String entityType,
            EpistemicLayer layer,
            String relationshipPath,
            String status,
            String confidence,
            String summary,
            String sourceQuote,
            String noteId) {
    }

    public record GraphSchemaBundle(
            List<String> nodeLabels,
            List<String> relationshipTypes,
            Map<String, String> claimStatusSemantics,
            List<String> detachedAssociationRoles) {
    }

    public record BoundPathStep(
            String fromTimePoint,
            String toTimePoint,
            long edgeWeight,
            EvidenceItem source) {
    }

    public record BoundPath(
            String boundName,
            String fromTimePoint,
            String toTimePoint,
            long pathWeight,
            List<BoundPathStep> steps) {
    }

    public record ChronologyExplanationBundle(
            String excavationId,
            String contextId,
            String contextCode,
            String runId,
            String algorithmVersion,
            boolean isFeasible,
            List<ImpliedBound> bounds,
            List<BoundPath> boundPaths,
            List<EvidenceItem> constrainingClaims,
            List<EvidenceItem> supportingObservations,
            List<EvidenceItem> laboratoryRecords,
            List<String> uncertainties) {
    }

    public record RelatedEvidenceBundle(
            String excavationId,
            String rootContextId,
            int maxHops,
            List<EvidenceItem> items) {
    }

    public record InterpretationComparisonBundle(
            String excavationId,
            String runId,
            String interpretationIdA,
            String statusA,
            String interpretationIdB,
            String statusB,
            List<EvidenceItem> sharedAssumptions,
            List<EvidenceItem> onlyInA,
            List<EvidenceItem> onlyInB,
            List<String> conflictSummaries) {
    }

    public record MissingEvidenceBundle(
            String excavationId,
            List<EvidenceItem> rankedInvestigations,
            List<EvidenceItem> undatedDatableFinds,
            List<EvidenceItem> contestedOrProposedClaims,
            List<EvidenceItem> detachedAssociations) {
    }
}
