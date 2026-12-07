package com.iohaus.asuka.store;

import ai.relatedb.Database;
import com.iohaus.asuka.excavation.AssociationClaim;
import com.iohaus.asuka.excavation.AssociationRole;
import com.iohaus.asuka.excavation.CalibratedInterval;
import com.iohaus.asuka.excavation.ClaimStatus;
import com.iohaus.asuka.excavation.ConfidenceLevel;
import com.iohaus.asuka.excavation.ConstraintType;
import com.iohaus.asuka.excavation.Context;
import com.iohaus.asuka.excavation.DatedSample;
import com.iohaus.asuka.excavation.FieldNote;
import com.iohaus.asuka.excavation.Find;
import com.iohaus.asuka.excavation.Interpretation;
import com.iohaus.asuka.excavation.LifecycleStage;
import com.iohaus.asuka.excavation.RelationClaim;
import com.iohaus.asuka.excavation.RelationType;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

public final class ExcavationStore {

    private static final TypeReference<List<CalibratedInterval>> INTERVAL_LIST_TYPE = new TypeReference<>() {
    };

    private final RelateStore relateStore;
    private final JsonMapper jsonMapper;

    public ExcavationStore(RelateStore relateStore, JsonMapper jsonMapper) {
        this.relateStore = Objects.requireNonNull(relateStore, "relateStore must not be null");
        this.jsonMapper = Objects.requireNonNull(jsonMapper, "jsonMapper must not be null");
    }

    public void saveExcavation(ExcavationSnapshot snapshot) {
        Objects.requireNonNull(snapshot, "snapshot must not be null");
        relateStore.writeTransaction(conn -> {
            ExcavationRecord exc = snapshot.excavation();
            conn.query(
                    """
                    CREATE (:Excavation {
                        id: $id, name: $name, siteCode: $siteCode,
                        sourceFormat: $sourceFormat, license: $license
                    })
                    """,
                    Map.of(
                            "id", exc.id(),
                            "name", exc.name(),
                            "siteCode", exc.siteCode(),
                            "sourceFormat", exc.sourceFormat(),
                            "license", exc.license()));

            for (Context ctx : snapshot.contexts()) {
                conn.query(
                        """
                        MATCH (e:Excavation {id: $excId})
                        CREATE (c:Context {
                            id: $id, code: $code, trench: $trench,
                            contextType: $contextType, description: $description
                        })
                        CREATE (e)-[:HAS_CONTEXT]->(c)
                        """,
                        Map.of(
                                "excId", exc.id(),
                                "id", ctx.id(),
                                "code", ctx.code(),
                                "trench", ctx.trench(),
                                "contextType", ctx.contextType(),
                                "description", ctx.description()));

                for (LifecycleStage stage : LifecycleStage.values()) {
                    conn.query(
                            """
                            MATCH (c:Context {id: $contextId})
                            CREATE (ev:LifecycleEvent {id: $eventId, contextId: $contextId, stage: $stage})
                            CREATE (c)-[:HAS_EVENT]->(ev)
                            """,
                            Map.of(
                                    "contextId", ctx.id(),
                                    "eventId", eventId(ctx.id(), stage),
                                    "stage", stage.name()));
                }
            }

            for (FieldNote note : snapshot.fieldNotes()) {
                conn.query(
                        """
                        MATCH (c:Context {id: $contextId})
                        CREATE (n:FieldNote {id: $id, author: $author, recordedAt: $recordedAt, text: $text})
                        CREATE (c)-[:HAS_NOTE]->(n)
                        """,
                        Map.of(
                                "contextId", note.contextId(),
                                "id", note.id(),
                                "author", note.author(),
                                "recordedAt", note.recordedAt(),
                                "text", note.text()));
            }

            for (Find find : snapshot.finds()) {
                conn.query(
                        """
                        MATCH (c:Context {id: $contextId})
                        CREATE (f:Find {
                            id: $id, code: $code, material: $material,
                            isDatable: $isDatable, notes: $notes
                        })
                        CREATE (c)-[:CONTAINS_FIND]->(f)
                        """,
                        Map.of(
                                "contextId", find.contextId(),
                                "id", find.id(),
                                "code", find.code(),
                                "material", find.material(),
                                "isDatable", find.isDatable(),
                                "notes", find.notes()));
            }

            for (DatedSample sample : snapshot.datedSamples()) {
                insertDatedSample(conn, sample);
            }

            for (RelationClaim claim : snapshot.relationClaims()) {
                insertRelationClaim(conn, claim);
            }

            for (AssociationClaim claim : snapshot.associationClaims()) {
                insertAssociationClaim(conn, claim);
            }

            for (Interpretation interp : snapshot.interpretations()) {
                conn.query(
                        """
                        MATCH (e:Excavation {id: $excId})
                        CREATE (i:Interpretation {
                            id: $id, name: $name, summary: $summary, hypothesisGroup: $hypothesisGroup
                        })
                        CREATE (e)-[:HAS_INTERPRETATION]->(i)
                        """,
                        Map.of(
                                "excId", exc.id(),
                                "id", interp.id(),
                                "name", interp.name(),
                                "summary", interp.summary(),
                                "hypothesisGroup", interp.hypothesisGroup()));

                for (String relId : interp.assumedRelationIds()) {
                    conn.query(
                            """
                            MATCH (i:Interpretation {id: $interpId}), (r:RelationClaim {id: $relId})
                            CREATE (i)-[:ASSUMES_RELATION]->(r)
                            """,
                            Map.of("interpId", interp.id(), "relId", relId));
                }

                for (String assocId : interp.assumedAssociationIds()) {
                    conn.query(
                            """
                            MATCH (i:Interpretation {id: $interpId}), (a:AssociationClaim {id: $assocId})
                            CREATE (i)-[:ASSUMES_ASSOCIATION]->(a)
                            """,
                            Map.of("interpId", interp.id(), "assocId", assocId));
                }
            }
            return null;
        });
    }

    public void createExcavation(ExcavationRecord record) {
        Objects.requireNonNull(record, "record must not be null");
        relateStore.writeTransaction(conn -> {
            conn.query(
                    """
                    CREATE (:Excavation {
                        id: $id, name: $name, siteCode: $siteCode,
                        sourceFormat: $sourceFormat, license: $license
                    })
                    """,
                    Map.of(
                            "id", record.id(),
                            "name", record.name(),
                            "siteCode", record.siteCode(),
                            "sourceFormat", record.sourceFormat(),
                            "license", record.license()));
            return null;
        });
    }

    public void addContext(String excavationId, Context ctx) {
        Objects.requireNonNull(excavationId, "excavationId must not be null");
        Objects.requireNonNull(ctx, "ctx must not be null");
        relateStore.writeTransaction(conn -> {
            assertExcavationExists(conn, excavationId);
            conn.query(
                    """
                    MATCH (e:Excavation {id: $excId})
                    CREATE (c:Context {
                        id: $id, code: $code, trench: $trench,
                        contextType: $contextType, description: $description
                    })
                    CREATE (e)-[:HAS_CONTEXT]->(c)
                    """,
                    Map.of(
                            "excId", excavationId,
                            "id", ctx.id(),
                            "code", ctx.code(),
                            "trench", ctx.trench(),
                            "contextType", ctx.contextType(),
                            "description", ctx.description()));
            for (LifecycleStage stage : LifecycleStage.values()) {
                conn.query(
                        """
                        MATCH (c:Context {id: $contextId})
                        CREATE (ev:LifecycleEvent {id: $eventId, contextId: $contextId, stage: $stage})
                        CREATE (c)-[:HAS_EVENT]->(ev)
                        """,
                        Map.of(
                                "contextId", ctx.id(),
                                "eventId", eventId(ctx.id(), stage),
                                "stage", stage.name()));
            }
            return null;
        });
    }

    public void addRelationClaim(String excavationId, RelationClaim claim) {
        Objects.requireNonNull(excavationId, "excavationId must not be null");
        Objects.requireNonNull(claim, "claim must not be null");
        relateStore.writeTransaction(conn -> {
            assertContextInExcavation(conn, excavationId, claim.fromContextId());
            assertContextInExcavation(conn, excavationId, claim.toContextId());
            if (claim.noteId().isPresent()) {
                assertNoteInExcavation(conn, excavationId, claim.noteId().get());
            }
            insertRelationClaim(conn, claim);
            return null;
        });
    }

    public void addFieldNote(String excavationId, FieldNote note) {
        Objects.requireNonNull(excavationId, "excavationId must not be null");
        Objects.requireNonNull(note, "note must not be null");
        relateStore.writeTransaction(conn -> {
            assertContextInExcavation(conn, excavationId, note.contextId());
            conn.query(
                    """
                    MATCH (c:Context {id: $contextId})
                    CREATE (n:FieldNote {id: $id, author: $author, recordedAt: $recordedAt, text: $text})
                    CREATE (c)-[:HAS_NOTE]->(n)
                    """,
                    Map.of(
                            "contextId", note.contextId(),
                            "id", note.id(),
                            "author", note.author(),
                            "recordedAt", note.recordedAt(),
                            "text", note.text()));
            return null;
        });
    }

    public List<ExcavationRecord> listExcavations() {
        return relateStore.read(conn -> {
            Database.Result res = conn.query(
                    """
                    MATCH (e:Excavation)
                    RETURN e.id, e.name, e.siteCode, e.sourceFormat, e.license
                    ORDER BY e.id
                    """);
            List<ExcavationRecord> list = new ArrayList<>(res.rows().size());
            for (List<Object> row : res.rows()) {
                list.add(new ExcavationRecord(
                        asString(row.get(0)),
                        asString(row.get(1)),
                        asString(row.get(2)),
                        asString(row.get(3)),
                        asString(row.get(4))));
            }
            return List.copyOf(list);
        });
    }

    public Optional<String> findExcavationIdByRelationClaim(String claimId) {
        return relateStore.read(conn -> {
            Database.Result res = conn.query(
                    """
                    MATCH (e:Excavation)-[:HAS_CONTEXT]->(:Context)<-[:FROM_CONTEXT]-(r:RelationClaim {id: $id})
                    RETURN e.id LIMIT 1
                    """,
                    Map.of("id", claimId));
            return res.rows().isEmpty()
                    ? Optional.empty()
                    : Optional.of(asString(res.rows().getFirst().getFirst()));
        });
    }

    public Optional<String> findExcavationIdByAssociationClaim(String claimId) {
        return relateStore.read(conn -> {
            Database.Result res = conn.query(
                    """
                    MATCH (e:Excavation)-[:HAS_CONTEXT]->(:Context)-[:HAS_EVENT]->(:LifecycleEvent)<-[:CONSTRAINS_EVENT]-(a:AssociationClaim {id: $id})
                    RETURN e.id LIMIT 1
                    """,
                    Map.of("id", claimId));
            return res.rows().isEmpty()
                    ? Optional.empty()
                    : Optional.of(asString(res.rows().getFirst().getFirst()));
        });
    }

    public Optional<String> findExcavationIdByFind(String findId) {
        return relateStore.read(conn -> {
            Database.Result res = conn.query(
                    """
                    MATCH (e:Excavation)-[:HAS_CONTEXT]->(:Context)-[:CONTAINS_FIND]->(f:Find {id: $id})
                    RETURN e.id LIMIT 1
                    """,
                    Map.of("id", findId));
            return res.rows().isEmpty()
                    ? Optional.empty()
                    : Optional.of(asString(res.rows().getFirst().getFirst()));
        });
    }

    public void createProposedRelationClaim(String excavationId, RelationClaim claim) {
        Objects.requireNonNull(excavationId, "excavationId must not be null");
        Objects.requireNonNull(claim, "claim must not be null");
        if (claim.status() != ClaimStatus.PROPOSED) {
            throw new IllegalArgumentException("Proposed claim helper only accepts status = PROPOSED");
        }
        if (claim.noteId().isEmpty()) {
            throw new IllegalArgumentException("Proposed claim must cite an existing FieldNote");
        }
        relateStore.writeTransaction(conn -> {
            assertContextInExcavation(conn, excavationId, claim.fromContextId());
            assertContextInExcavation(conn, excavationId, claim.toContextId());
            assertNoteInExcavation(conn, excavationId, claim.noteId().get());
            insertRelationClaim(conn, claim);
            return null;
        });
    }

    public Optional<ExcavationSnapshot> loadExcavation(String excavationId) {
        if (excavationId == null || excavationId.isBlank()) {
            throw new IllegalArgumentException("excavationId must not be blank");
        }
        return relateStore.read(conn -> {
            Database.Result excRes = conn.query(
                    """
                    MATCH (e:Excavation {id: $id})
                    RETURN e.id, e.name, e.siteCode, e.sourceFormat, e.license
                    """,
                    Map.of("id", excavationId));
            if (excRes.rows().isEmpty()) {
                return Optional.empty();
            }
            List<Object> excRow = excRes.rows().getFirst();
            ExcavationRecord excavation = new ExcavationRecord(
                    asString(excRow.get(0)),
                    asString(excRow.get(1)),
                    asString(excRow.get(2)),
                    asString(excRow.get(3)),
                    asString(excRow.get(4)));

            List<Context> contexts = loadContexts(conn, excavationId);
            List<FieldNote> fieldNotes = loadFieldNotes(conn, excavationId);
            List<Find> finds = loadFinds(conn, excavationId);
            List<DatedSample> datedSamples = loadDatedSamples(conn, excavationId);
            List<RelationClaim> relationClaims = loadRelationClaims(conn, excavationId);
            List<AssociationClaim> associationClaims = loadAssociationClaims(conn, excavationId);
            List<Interpretation> interpretations = loadInterpretations(conn, excavationId);

            return Optional.of(new ExcavationSnapshot(
                    excavation,
                    contexts,
                    fieldNotes,
                    finds,
                    datedSamples,
                    relationClaims,
                    associationClaims,
                    interpretations));
        });
    }

    public void updateRelationClaimStatus(String claimId, ClaimStatus newStatus) {
        if (claimId == null || claimId.isBlank()) {
            throw new IllegalArgumentException("claimId must not be blank");
        }
        Objects.requireNonNull(newStatus, "newStatus must not be null");
        relateStore.writeTransaction(conn -> {
            Database.Result res = conn.query(
                    """
                    MATCH (r:RelationClaim {id: $id})
                    SET r.status = $status
                    RETURN r.id
                    """,
                    Map.of("id", claimId, "status", newStatus.name()));
            if (res.rows().isEmpty()) {
                throw new StoreException("RelationClaim not found: " + claimId);
            }
            return null;
        });
    }

    public void updateAssociationClaim(String claimId, ClaimStatus newStatus, AssociationRole newRole) {
        if (claimId == null || claimId.isBlank()) {
            throw new IllegalArgumentException("claimId must not be blank");
        }
        Objects.requireNonNull(newStatus, "newStatus must not be null");
        Objects.requireNonNull(newRole, "newRole must not be null");
        relateStore.writeTransaction(conn -> {
            Database.Result res = conn.query(
                    """
                    MATCH (a:AssociationClaim {id: $id})
                    SET a.status = $status, a.associationRole = $role
                    RETURN a.id
                    """,
                    Map.of("id", claimId, "status", newStatus.name(), "role", newRole.name()));
            if (res.rows().isEmpty()) {
                throw new StoreException("AssociationClaim not found: " + claimId);
            }
            return null;
        });
    }

    public void addDatedSample(String excavationId, DatedSample sample, AssociationClaim associationClaim) {
        Objects.requireNonNull(excavationId, "excavationId must not be null");
        Objects.requireNonNull(sample, "sample must not be null");
        Objects.requireNonNull(associationClaim, "associationClaim must not be null");
        if (!associationClaim.sampleId().equals(sample.id())) {
            throw new IllegalArgumentException("AssociationClaim sampleId must match DatedSample id");
        }
        relateStore.writeTransaction(conn -> {
            assertFindInExcavation(conn, excavationId, sample.findId());
            assertContextInExcavation(conn, excavationId, associationClaim.contextId());
            if (associationClaim.noteId().isPresent()) {
                assertNoteInExcavation(conn, excavationId, associationClaim.noteId().get());
            }
            insertDatedSample(conn, sample);
            insertAssociationClaim(conn, associationClaim);
            return null;
        });
    }

    private static void assertExcavationExists(Database.Connection conn, String excavationId) {
        Database.Result res = conn.query(
                "MATCH (e:Excavation {id: $excId}) RETURN e.id LIMIT 1",
                Map.of("excId", excavationId));
        if (res.rows().isEmpty()) {
            throw new StoreException("Excavation not found: " + excavationId);
        }
    }

    private static void assertContextInExcavation(Database.Connection conn, String excavationId, String contextId) {
        Database.Result res = conn.query(
                """
                MATCH (:Excavation {id: $excId})-[:HAS_CONTEXT]->(c:Context {id: $contextId})
                RETURN c.id LIMIT 1
                """,
                Map.of("excId", excavationId, "contextId", contextId));
        if (res.rows().isEmpty()) {
            throw new IllegalArgumentException(
                    "Context " + contextId + " does not belong to excavation " + excavationId);
        }
    }

    private static void assertFindInExcavation(Database.Connection conn, String excavationId, String findId) {
        Database.Result res = conn.query(
                """
                MATCH (:Excavation {id: $excId})-[:HAS_CONTEXT]->(:Context)-[:CONTAINS_FIND]->(f:Find {id: $findId})
                RETURN f.id LIMIT 1
                """,
                Map.of("excId", excavationId, "findId", findId));
        if (res.rows().isEmpty()) {
            throw new IllegalArgumentException(
                    "Find " + findId + " does not belong to excavation " + excavationId);
        }
    }

    private static void assertNoteInExcavation(Database.Connection conn, String excavationId, String noteId) {
        Database.Result res = conn.query(
                """
                MATCH (:Excavation {id: $excId})-[:HAS_CONTEXT]->(:Context)-[:HAS_NOTE]->(n:FieldNote {id: $noteId})
                RETURN n.id LIMIT 1
                """,
                Map.of("excId", excavationId, "noteId", noteId));
        if (res.rows().isEmpty()) {
            throw new IllegalArgumentException(
                    "FieldNote " + noteId + " does not belong to excavation " + excavationId);
        }
    }

    public List<ConflictNoteHit> findConflictNeighborhoodNotes(String conflictSetId) {
        if (conflictSetId == null || conflictSetId.isBlank()) {
            throw new IllegalArgumentException("conflictSetId must not be blank");
        }
        return relateStore.read(conn -> {
            Database.Result res = conn.query(
                    """
                    MATCH (cs:ConflictSet {id: $conflictSetId})-[:INVOLVES_RELATION|INVOLVES_ASSOCIATION]->(claim)
                    MATCH (claim)-[:FROM_CONTEXT|TO_CONTEXT|CONSTRAINS_EVENT|HAS_EVENT*1..2]-(c:Context)
                    OPTIONAL MATCH (c)-[:HAS_NOTE]->(note:FieldNote)
                    WHERE note IS NOT NULL
                    RETURN DISTINCT c.code, c.trench, note.id, note.text
                    ORDER BY c.code, note.id
                    """,
                    Map.of("conflictSetId", conflictSetId));
            List<ConflictNoteHit> hits = new ArrayList<>(res.rows().size());
            for (List<Object> row : res.rows()) {
                hits.add(new ConflictNoteHit(
                        asString(row.get(0)),
                        asString(row.get(1)),
                        asString(row.get(2)),
                        asString(row.get(3))));
            }
            return List.copyOf(hits);
        });
    }

    public QueryResult queryReadOnly(String cypher, Map<String, Object> params, int rowLimit) {
        return relateStore.executeReadOnlyCypher(cypher, params, rowLimit);
    }

    public static String eventId(String contextId, LifecycleStage stage) {
        return contextId + "::" + stage.name();
    }

    private void insertDatedSample(Database.Connection conn, DatedSample sample) {
        Map<String, Object> params = new LinkedHashMap<>();
        params.put("findId", sample.findId());
        params.put("id", sample.id());
        params.put("labCode", sample.labCode().orElse(""));
        params.put("rawMeasurement", sample.rawMeasurement().orElse(""));
        params.put("calibrationCurve", sample.calibrationCurve().orElse(""));
        params.put("calibrationMethod", sample.calibrationMethod());
        params.put("confidenceLevel", sample.confidenceLevel());
        params.put("calibratedIntervalsJson", jsonMapper.writeValueAsString(sample.calibratedIntervals()));
        params.put("hullEarliest", sample.hullEarliest());
        params.put("hullLatest", sample.hullLatest());
        params.put("isConservativeHull", sample.isConservativeHull());

        conn.query(
                """
                MATCH (f:Find {id: $findId})
                CREATE (s:DatedSample {
                    id: $id, labCode: $labCode, rawMeasurement: $rawMeasurement,
                    calibrationCurve: $calibrationCurve, calibrationMethod: $calibrationMethod,
                    confidenceLevel: $confidenceLevel, calibratedIntervalsJson: $calibratedIntervalsJson,
                    hullEarliest: $hullEarliest, hullLatest: $hullLatest,
                    isConservativeHull: $isConservativeHull
                })
                CREATE (f)-[:HAS_SAMPLE]->(s)
                """,
                params);
    }

    private void insertRelationClaim(Database.Connection conn, RelationClaim claim) {
        conn.query(
                """
                MATCH (fromCtx:Context {id: $fromId}), (toCtx:Context {id: $toId})
                CREATE (r:RelationClaim {
                    id: $id, relationType: $relationType, status: $status,
                    confidence: $confidence, sourceQuote: $sourceQuote, recordedBy: $recordedBy
                })
                CREATE (r)-[:FROM_CONTEXT]->(fromCtx)
                CREATE (r)-[:TO_CONTEXT]->(toCtx)
                """,
                Map.of(
                        "fromId", claim.fromContextId(),
                        "toId", claim.toContextId(),
                        "id", claim.id(),
                        "relationType", claim.relationType().name(),
                        "status", claim.status().name(),
                        "confidence", claim.confidence().name(),
                        "sourceQuote", claim.sourceQuote(),
                        "recordedBy", claim.recordedBy()));

        if (claim.noteId().isPresent()) {
            conn.query(
                    """
                    MATCH (r:RelationClaim {id: $claimId}), (n:FieldNote {id: $noteId})
                    CREATE (r)-[:CITES_NOTE]->(n)
                    """,
                    Map.of("claimId", claim.id(), "noteId", claim.noteId().get()));
        }
    }

    private void insertAssociationClaim(Database.Connection conn, AssociationClaim claim) {
        conn.query(
                """
                MATCH (s:DatedSample {id: $sampleId}), (ev:LifecycleEvent {id: $eventId})
                CREATE (a:AssociationClaim {
                    id: $id, associationRole: $associationRole, constraintType: $constraintType,
                    status: $status, confidence: $confidence,
                    sourceQuote: $sourceQuote, recordedBy: $recordedBy
                })
                CREATE (s)-[:HAS_ASSOCIATION]->(a)
                CREATE (a)-[:CONSTRAINS_EVENT]->(ev)
                """,
                Map.of(
                        "sampleId", claim.sampleId(),
                        "eventId", eventId(claim.contextId(), claim.stage()),
                        "id", claim.id(),
                        "associationRole", claim.associationRole().name(),
                        "constraintType", claim.constraintType().name(),
                        "status", claim.status().name(),
                        "confidence", claim.confidence().name(),
                        "sourceQuote", claim.sourceQuote(),
                        "recordedBy", claim.recordedBy()));

        if (claim.noteId().isPresent()) {
            conn.query(
                    """
                    MATCH (a:AssociationClaim {id: $claimId}), (n:FieldNote {id: $noteId})
                    CREATE (a)-[:CITES_NOTE]->(n)
                    """,
                    Map.of("claimId", claim.id(), "noteId", claim.noteId().get()));
        }
    }

    private List<Context> loadContexts(Database.Connection conn, String excavationId) {
        Database.Result res = conn.query(
                """
                MATCH (:Excavation {id: $excId})-[:HAS_CONTEXT]->(c:Context)
                RETURN c.id, c.code, c.trench, c.contextType, c.description
                ORDER BY c.id
                """,
                Map.of("excId", excavationId));
        List<Context> list = new ArrayList<>(res.rows().size());
        for (List<Object> row : res.rows()) {
            list.add(new Context(
                    asString(row.get(0)),
                    asString(row.get(1)),
                    asString(row.get(2)),
                    asString(row.get(3)),
                    asString(row.get(4))));
        }
        return list;
    }

    private List<FieldNote> loadFieldNotes(Database.Connection conn, String excavationId) {
        Database.Result res = conn.query(
                """
                MATCH (:Excavation {id: $excId})-[:HAS_CONTEXT]->(c:Context)-[:HAS_NOTE]->(n:FieldNote)
                RETURN n.id, c.id, n.author, n.recordedAt, n.text
                ORDER BY n.id
                """,
                Map.of("excId", excavationId));
        List<FieldNote> list = new ArrayList<>(res.rows().size());
        for (List<Object> row : res.rows()) {
            list.add(new FieldNote(
                    asString(row.get(0)),
                    asString(row.get(1)),
                    asString(row.get(2)),
                    asString(row.get(3)),
                    asString(row.get(4))));
        }
        return list;
    }

    private List<Find> loadFinds(Database.Connection conn, String excavationId) {
        Database.Result res = conn.query(
                """
                MATCH (:Excavation {id: $excId})-[:HAS_CONTEXT]->(c:Context)-[:CONTAINS_FIND]->(f:Find)
                RETURN f.id, c.id, f.code, f.material, f.isDatable, f.notes
                ORDER BY f.id
                """,
                Map.of("excId", excavationId));
        List<Find> list = new ArrayList<>(res.rows().size());
        for (List<Object> row : res.rows()) {
            list.add(new Find(
                    asString(row.get(0)),
                    asString(row.get(1)),
                    asString(row.get(2)),
                    asString(row.get(3)),
                    asBoolean(row.get(4)),
                    asString(row.get(5))));
        }
        return list;
    }

    private List<DatedSample> loadDatedSamples(Database.Connection conn, String excavationId) {
        Database.Result res = conn.query(
                """
                MATCH (:Excavation {id: $excId})-[:HAS_CONTEXT]->(:Context)-[:CONTAINS_FIND]->(f:Find)-[:HAS_SAMPLE]->(s:DatedSample)
                RETURN s.id, f.id, s.labCode, s.rawMeasurement, s.calibrationCurve,
                       s.calibrationMethod, s.confidenceLevel, s.calibratedIntervalsJson,
                       s.hullEarliest, s.hullLatest, s.isConservativeHull
                ORDER BY s.id
                """,
                Map.of("excId", excavationId));
        List<DatedSample> list = new ArrayList<>(res.rows().size());
        for (List<Object> row : res.rows()) {
            List<CalibratedInterval> intervals = jsonMapper.readValue(asString(row.get(7)), INTERVAL_LIST_TYPE);
            list.add(new DatedSample(
                    asString(row.get(0)),
                    asString(row.get(1)),
                    optionalNonBlank(row.get(2)),
                    optionalNonBlank(row.get(3)),
                    optionalNonBlank(row.get(4)),
                    asString(row.get(5)),
                    asDouble(row.get(6)),
                    intervals,
                    asLong(row.get(8)),
                    asLong(row.get(9)),
                    asBoolean(row.get(10))));
        }
        return list;
    }

    private List<RelationClaim> loadRelationClaims(Database.Connection conn, String excavationId) {
        Database.Result res = conn.query(
                """
                MATCH (:Excavation {id: $excId})-[:HAS_CONTEXT]->(fromCtx:Context)<-[:FROM_CONTEXT]-(r:RelationClaim)-[:TO_CONTEXT]->(toCtx:Context)
                OPTIONAL MATCH (r)-[:CITES_NOTE]->(n:FieldNote)
                RETURN r.id, fromCtx.id, toCtx.id, r.relationType, r.status, r.confidence, n.id, r.sourceQuote, r.recordedBy
                ORDER BY r.id
                """,
                Map.of("excId", excavationId));
        List<RelationClaim> list = new ArrayList<>(res.rows().size());
        for (List<Object> row : res.rows()) {
            list.add(new RelationClaim(
                    asString(row.get(0)),
                    asString(row.get(1)),
                    asString(row.get(2)),
                    RelationType.valueOf(asString(row.get(3))),
                    ClaimStatus.valueOf(asString(row.get(4))),
                    ConfidenceLevel.valueOf(asString(row.get(5))),
                    optionalNonBlank(row.get(6)),
                    asString(row.get(7)),
                    asString(row.get(8))));
        }
        return list;
    }

    private List<AssociationClaim> loadAssociationClaims(Database.Connection conn, String excavationId) {
        Database.Result res = conn.query(
                """
                MATCH (:Excavation {id: $excId})-[:HAS_CONTEXT]->(c:Context)-[:HAS_EVENT]->(ev:LifecycleEvent)
                      <-[:CONSTRAINS_EVENT]-(a:AssociationClaim)<-[:HAS_ASSOCIATION]-(s:DatedSample)
                OPTIONAL MATCH (a)-[:CITES_NOTE]->(n:FieldNote)
                RETURN a.id, s.id, c.id, ev.stage, a.associationRole, a.constraintType,
                       a.status, a.confidence, n.id, a.sourceQuote, a.recordedBy
                ORDER BY a.id
                """,
                Map.of("excId", excavationId));
        List<AssociationClaim> list = new ArrayList<>(res.rows().size());
        for (List<Object> row : res.rows()) {
            list.add(new AssociationClaim(
                    asString(row.get(0)),
                    asString(row.get(1)),
                    asString(row.get(2)),
                    LifecycleStage.valueOf(asString(row.get(3))),
                    AssociationRole.valueOf(asString(row.get(4))),
                    ConstraintType.valueOf(asString(row.get(5))),
                    ClaimStatus.valueOf(asString(row.get(6))),
                    ConfidenceLevel.valueOf(asString(row.get(7))),
                    optionalNonBlank(row.get(8)),
                    asString(row.get(9)),
                    asString(row.get(10))));
        }
        return list;
    }

    private List<Interpretation> loadInterpretations(Database.Connection conn, String excavationId) {
        Database.Result res = conn.query(
                """
                MATCH (:Excavation {id: $excId})-[:HAS_INTERPRETATION]->(i:Interpretation)
                RETURN i.id, i.name, i.summary, i.hypothesisGroup
                ORDER BY i.id
                """,
                Map.of("excId", excavationId));
        List<Interpretation> list = new ArrayList<>(res.rows().size());
        for (List<Object> row : res.rows()) {
            String interpId = asString(row.get(0));
            List<String> relIds = loadStringColumn(
                    conn,
                    """
                    MATCH (:Interpretation {id: $id})-[:ASSUMES_RELATION]->(r:RelationClaim)
                    RETURN r.id ORDER BY r.id
                    """,
                    interpId);
            List<String> assocIds = loadStringColumn(
                    conn,
                    """
                    MATCH (:Interpretation {id: $id})-[:ASSUMES_ASSOCIATION]->(a:AssociationClaim)
                    RETURN a.id ORDER BY a.id
                    """,
                    interpId);
            list.add(new Interpretation(
                    interpId,
                    asString(row.get(1)),
                    asString(row.get(2)),
                    asString(row.get(3)),
                    relIds,
                    assocIds));
        }
        return list;
    }

    private static List<String> loadStringColumn(Database.Connection conn, String cypher, String id) {
        Database.Result res = conn.query(cypher, Map.of("id", id));
        List<String> out = new ArrayList<>(res.rows().size());
        for (List<Object> row : res.rows()) {
            out.add(asString(row.get(0)));
        }
        return out;
    }

    static String asString(Object value) {
        return value == null ? "" : value.toString();
    }

    static Optional<String> optionalNonBlank(Object value) {
        if (value == null) {
            return Optional.empty();
        }
        String s = value.toString();
        return s.isBlank() ? Optional.empty() : Optional.of(s);
    }

    static long asLong(Object value) {
        if (value instanceof Number n) {
            return n.longValue();
        }
        throw new StoreException("Expected numeric value, got: " + value);
    }

    static double asDouble(Object value) {
        if (value instanceof Number n) {
            return n.doubleValue();
        }
        throw new StoreException("Expected floating-point value, got: " + value);
    }

    static boolean asBoolean(Object value) {
        if (value instanceof Boolean b) {
            return b;
        }
        throw new StoreException("Expected boolean value, got: " + value);
    }
}
