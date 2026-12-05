package com.iohaus.asuka.store;

import com.iohaus.asuka.excavation.AssociationClaim;
import com.iohaus.asuka.excavation.Context;
import com.iohaus.asuka.excavation.DatedSample;
import com.iohaus.asuka.excavation.FieldNote;
import com.iohaus.asuka.excavation.Find;
import com.iohaus.asuka.excavation.Interpretation;
import com.iohaus.asuka.excavation.RelationClaim;
import java.util.List;
import java.util.Objects;

public record ExcavationSnapshot(
        ExcavationRecord excavation,
        List<Context> contexts,
        List<FieldNote> fieldNotes,
        List<Find> finds,
        List<DatedSample> datedSamples,
        List<RelationClaim> relationClaims,
        List<AssociationClaim> associationClaims,
        List<Interpretation> interpretations) {

    public ExcavationSnapshot {
        Objects.requireNonNull(excavation, "excavation must not be null");
        contexts = List.copyOf(Objects.requireNonNull(contexts, "contexts must not be null"));
        fieldNotes = List.copyOf(Objects.requireNonNull(fieldNotes, "fieldNotes must not be null"));
        finds = List.copyOf(Objects.requireNonNull(finds, "finds must not be null"));
        datedSamples = List.copyOf(Objects.requireNonNull(datedSamples, "datedSamples must not be null"));
        relationClaims = List.copyOf(Objects.requireNonNull(relationClaims, "relationClaims must not be null"));
        associationClaims = List.copyOf(Objects.requireNonNull(associationClaims, "associationClaims must not be null"));
        interpretations = List.copyOf(Objects.requireNonNull(interpretations, "interpretations must not be null"));
    }
}
