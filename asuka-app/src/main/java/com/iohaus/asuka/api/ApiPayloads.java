package com.iohaus.asuka.api;

import com.iohaus.asuka.engine.PrecedenceEdge;
import com.iohaus.asuka.excavation.AssociationClaim;
import com.iohaus.asuka.excavation.CalibratedInterval;
import com.iohaus.asuka.excavation.Context;
import com.iohaus.asuka.excavation.DatedSample;
import com.iohaus.asuka.excavation.FieldNote;
import com.iohaus.asuka.excavation.Find;
import com.iohaus.asuka.excavation.Interpretation;
import com.iohaus.asuka.excavation.RelationClaim;
import com.iohaus.asuka.store.AnalysisRunResult;
import com.iohaus.asuka.store.AnalysisRunSummary;
import com.iohaus.asuka.store.ExcavationRecord;
import java.util.List;
import java.util.Map;

public final class ApiPayloads {

    private ApiPayloads() {
    }

    public record ExcavationWorkspaceResponse(
            ExcavationRecord excavation,
            List<Context> contexts,
            List<FieldNote> fieldNotes,
            List<Find> finds,
            List<DatedSample> datedSamples,
            List<RelationClaim> relationClaims,
            List<AssociationClaim> associationClaims,
            List<Interpretation> interpretations,
            List<PrecedenceEdge> reducedMatrixEdges,
            AnalysisRunResult latestAnalysis,
            List<AnalysisRunSummary> runHistory,
            boolean agentOnline) {
    }

    public record UpdateRelationClaimRequest(String status) {
    }

    public record UpdateAssociationClaimRequest(String status, String associationRole) {
    }

    public record AddSampleDateRequest(
            String sampleId,
            String labCode,
            String rawMeasurement,
            String calibrationCurve,
            String calibrationMethod,
            double confidenceLevel,
            List<CalibratedInterval> calibratedIntervals,
            long hullEarliest,
            long hullLatest,
            boolean isConservativeHull,
            String contextId,
            String stage,
            String associationRole,
            String constraintType,
            String noteId,
            String sourceQuote,
            String recordedBy) {
    }

    public record CounterfactualRequest(String claimId, String newStatus, String newRole) {
    }

    public record CypherQueryRequest(String cypher, Map<String, Object> params, Integer limit) {
    }

    public record AgentAskRequest(String question) {
    }

    public record CreateExcavationRequest(String name, String siteCode, String license) {
    }

    public record AddContextRequest(String code, String trench, String contextType, String description) {
    }

    public record AddRelationRequest(
            String fromContextId,
            String toContextId,
            String relationType,
            String noteId,
            String sourceQuote,
            String recordedBy) {
    }

    public record AddFieldNoteRequest(String contextId, String author, String text) {
    }
}
