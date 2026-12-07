package com.iohaus.asuka.excavation;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

public final class ClaimProvenanceValidator {

    private ClaimProvenanceValidator() {
    }

    public static void validateRelation(RelationClaim claim, Map<String, FieldNote> notesById) {
        Objects.requireNonNull(claim, "claim must not be null");
        Objects.requireNonNull(notesById, "notesById must not be null");

        if (claim.status() == ClaimStatus.ACCEPTED) {
            if (claim.noteId().isEmpty()) {
                throw new IllegalArgumentException(
                        "Accepted relation claim " + claim.id() + " requires a supporting FieldNote");
            }
            String noteId = claim.noteId().get();
            FieldNote note = notesById.get(noteId);
            if (note == null) {
                throw new IllegalArgumentException(
                        "Relation claim " + claim.id() + " references unknown FieldNote " + noteId);
            }
            requireVerbatimQuote(claim.id(), noteId, note.text(), claim.sourceQuote());
            return;
        }

        if (claim.noteId().isPresent()) {
            String noteId = claim.noteId().get();
            if (!notesById.containsKey(noteId)) {
                throw new IllegalArgumentException(
                        "Relation claim " + claim.id() + " references unknown FieldNote " + noteId);
            }
        }
    }

    public static void validateAssociation(
            AssociationClaim claim,
            DatedSample sample,
            Map<String, FieldNote> notesById) {
        Objects.requireNonNull(claim, "claim must not be null");
        Objects.requireNonNull(notesById, "notesById must not be null");
        if (sample == null) {
            throw new IllegalArgumentException(
                    "Association claim " + claim.id() + " references unknown DatedSample " + claim.sampleId());
        }

        if (claim.noteId().isPresent()) {
            String noteId = claim.noteId().get();
            FieldNote note = notesById.get(noteId);
            if (note == null) {
                throw new IllegalArgumentException(
                        "Association claim " + claim.id() + " references unknown FieldNote " + noteId);
            }
            if (claim.status() == ClaimStatus.ACCEPTED && claim.isActiveConstraint()) {
                requireVerbatimQuote(claim.id(), noteId, note.text(), claim.sourceQuote());
            }
            return;
        }

        if (claim.status() == ClaimStatus.ACCEPTED && claim.isActiveConstraint() && !sample.supportsRawOxCalDate()) {
            throw new IllegalArgumentException(
                    "Accepted association claim " + claim.id()
                            + " requires either a laboratory measurement (labCode + rawMeasurement) or a cited FieldNote with verbatim quote");
        }
    }

    public static void validateSnapshot(
            List<FieldNote> fieldNotes,
            List<DatedSample> datedSamples,
            List<RelationClaim> relationClaims,
            List<AssociationClaim> associationClaims) {
        Objects.requireNonNull(fieldNotes, "fieldNotes must not be null");
        Objects.requireNonNull(datedSamples, "datedSamples must not be null");
        Objects.requireNonNull(relationClaims, "relationClaims must not be null");
        Objects.requireNonNull(associationClaims, "associationClaims must not be null");

        Map<String, FieldNote> notesById = new HashMap<>(fieldNotes.size() * 2);
        for (FieldNote note : fieldNotes) {
            notesById.put(note.id(), note);
        }

        Map<String, DatedSample> samplesById = new HashMap<>(datedSamples.size() * 2);
        for (DatedSample sample : datedSamples) {
            samplesById.put(sample.id(), sample);
        }

        for (RelationClaim claim : relationClaims) {
            validateRelation(claim, notesById);
        }
        for (AssociationClaim claim : associationClaims) {
            validateAssociation(claim, samplesById.get(claim.sampleId()), notesById);
        }
    }

    private static void requireVerbatimQuote(String claimId, String noteId, String noteText, String sourceQuote) {
        if (sourceQuote == null || sourceQuote.isBlank()) {
            throw new IllegalArgumentException(
                    "Claim " + claimId + " requires a non-blank verbatim sourceQuote from FieldNote " + noteId);
        }
        if (!noteText.contains(sourceQuote)) {
            throw new IllegalArgumentException(
                    "Claim " + claimId + " sourceQuote must be an exact verbatim substring of FieldNote " + noteId);
        }
    }
}
