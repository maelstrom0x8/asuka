package com.iohaus.asuka.io;

import com.iohaus.asuka.engine.BoundsComputer;
import com.iohaus.asuka.excavation.AssociationClaim;
import com.iohaus.asuka.excavation.AssociationRole;
import com.iohaus.asuka.excavation.CalibratedInterval;
import com.iohaus.asuka.excavation.ClaimProvenanceValidator;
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
import com.iohaus.asuka.excavation.UseLifecycleMode;
import com.iohaus.asuka.store.ExcavationRecord;
import com.iohaus.asuka.store.ExcavationSnapshot;
import com.iohaus.asuka.store.ExcavationStore;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

public final class PhaserJsonImporter {

    public static final long MAX_FILE_BYTES = 10L * 1024L * 1024L;
    public static final int MAX_RECORDS = 10_000;
    public static final int MAX_JSON_DEPTH = 32;

    private final JsonMapper jsonMapper;
    private final long maxFileBytes;
    private final int maxRecords;
    private final int maxJsonDepth;

    public PhaserJsonImporter(JsonMapper jsonMapper) {
        this(jsonMapper, MAX_FILE_BYTES, MAX_RECORDS, MAX_JSON_DEPTH);
    }

    public PhaserJsonImporter(JsonMapper jsonMapper, long maxFileBytes, int maxRecords, int maxJsonDepth) {
        this.jsonMapper = Objects.requireNonNull(jsonMapper, "jsonMapper must not be null");
        if (maxFileBytes <= 0 || maxRecords <= 0 || maxJsonDepth <= 0) {
            throw new IllegalArgumentException("Import limits must be positive");
        }
        this.maxFileBytes = maxFileBytes;
        this.maxRecords = maxRecords;
        this.maxJsonDepth = maxJsonDepth;
    }

    public ExcavationSnapshot importFile(Path file, ExcavationStore store) {
        Objects.requireNonNull(store, "store must not be null");
        ExcavationSnapshot snapshot = parseFile(file);
        store.saveExcavation(snapshot);
        return snapshot;
    }

    public ExcavationSnapshot parseFile(Path file) {
        Objects.requireNonNull(file, "file must not be null");
        if (!Files.isRegularFile(file)) {
            throw new ImportException("Phaser JSON file does not exist: " + file);
        }
        try {
            long size = Files.size(file);
            if (size > maxFileBytes) {
                throw new ImportException("Phaser JSON file exceeds size limit: " + size + " > " + maxFileBytes);
            }
            return parseBytes(Files.readAllBytes(file));
        } catch (IOException e) {
            throw new ImportException("Failed to read Phaser JSON file: " + file, e);
        }
    }

    public ExcavationSnapshot parseBytes(byte[] bytes) {
        Objects.requireNonNull(bytes, "bytes must not be null");
        if (bytes.length > maxFileBytes) {
            throw new ImportException("Phaser JSON payload exceeds size limit: " + bytes.length + " > " + maxFileBytes);
        }

        JsonNode root;
        try {
            root = jsonMapper.readTree(bytes);
        } catch (JacksonException e) {
            throw new ImportException("Malformed Phaser JSON: " + e.getMessage(), e);
        }
        if (root == null || !root.isObject()) {
            throw new ImportException("Phaser JSON root must be an object");
        }
        verifyDepth(root, 0);

        JsonNode excNode = requireObject(root, "excavation");
        ExcavationRecord excavation = new ExcavationRecord(
                requireText(excNode, "id"),
                requireText(excNode, "name"),
                optionalText(excNode, "siteCode", ""),
                optionalText(excNode, "sourceFormat", "PHASER_JSON"),
                optionalText(excNode, "license", ""));

        int totalRecords = 0;

        List<Context> contexts = new ArrayList<>();
        Set<String> contextIds = new HashSet<>();
        for (JsonNode n : arrayField(root, "contexts")) {
            totalRecords = checkRecordCount(totalRecords + 1);
            Context ctx = new Context(
                    requireText(n, "id"),
                    requireText(n, "code"),
                    requireText(n, "trench"),
                    requireText(n, "contextType"),
                    optionalText(n, "description", ""),
                    parseEnum(UseLifecycleMode.class, optionalText(n, "useLifecycleMode", "INTERVAL"), "useLifecycleMode"));
            if (!contextIds.add(ctx.id())) {
                throw new ImportException("Duplicate context id: " + ctx.id());
            }
            if (contexts.size() >= BoundsComputer.MAX_CONTEXT_COUNT) {
                throw new ImportException(
                        "Excavation context count exceeds analytical limit of " + BoundsComputer.MAX_CONTEXT_COUNT);
            }
            contexts.add(ctx);
        }

        List<FieldNote> fieldNotes = new ArrayList<>();
        Set<String> noteIds = new HashSet<>();
        for (JsonNode n : arrayField(root, "fieldNotes")) {
            totalRecords = checkRecordCount(totalRecords + 1);
            String contextId = requireText(n, "contextId");
            if (!contextIds.contains(contextId)) {
                throw new ImportException("FieldNote references unknown context: " + contextId);
            }
            FieldNote note = new FieldNote(
                    requireText(n, "id"),
                    contextId,
                    optionalText(n, "author", ""),
                    optionalText(n, "recordedAt", ""),
                    requireText(n, "text"));
            if (!noteIds.add(note.id())) {
                throw new ImportException("Duplicate fieldNote id: " + note.id());
            }
            fieldNotes.add(note);
        }

        List<Find> finds = new ArrayList<>();
        Set<String> findIds = new HashSet<>();
        for (JsonNode n : arrayField(root, "finds")) {
            totalRecords = checkRecordCount(totalRecords + 1);
            String contextId = requireText(n, "contextId");
            if (!contextIds.contains(contextId)) {
                throw new ImportException("Find references unknown context: " + contextId);
            }
            Find find = new Find(
                    requireText(n, "id"),
                    contextId,
                    requireText(n, "code"),
                    requireText(n, "material"),
                    requireBoolean(n, "isDatable"),
                    optionalText(n, "notes", ""));
            if (!findIds.add(find.id())) {
                throw new ImportException("Duplicate find id: " + find.id());
            }
            finds.add(find);
        }

        List<DatedSample> samples = new ArrayList<>();
        Set<String> sampleIds = new HashSet<>();
        for (JsonNode n : arrayField(root, "datedSamples")) {
            totalRecords = checkRecordCount(totalRecords + 1);
            String findId = requireText(n, "findId");
            if (!findIds.contains(findId)) {
                throw new ImportException("DatedSample references unknown find: " + findId);
            }
            List<CalibratedInterval> intervals = new ArrayList<>();
            for (JsonNode iv : arrayField(n, "calibratedIntervals")) {
                intervals.add(new CalibratedInterval(
                        requireLong(iv, "earliest"),
                        requireLong(iv, "latest"),
                        requireDouble(iv, "probability")));
            }
            DatedSample sample = new DatedSample(
                    requireText(n, "id"),
                    findId,
                    optionalNullableText(n, "labCode"),
                    optionalNullableText(n, "rawMeasurement"),
                    optionalNullableText(n, "calibrationCurve"),
                    requireText(n, "calibrationMethod"),
                    requireDouble(n, "confidenceLevel"),
                    intervals,
                    requireLong(n, "hullEarliest"),
                    requireLong(n, "hullLatest"),
                    requireBoolean(n, "isConservativeHull"));
            if (!sampleIds.add(sample.id())) {
                throw new ImportException("Duplicate datedSample id: " + sample.id());
            }
            samples.add(sample);
        }

        List<RelationClaim> relations = new ArrayList<>();
        Set<String> relationIds = new HashSet<>();
        for (JsonNode n : arrayField(root, "relationClaims")) {
            totalRecords = checkRecordCount(totalRecords + 1);
            String fromId = requireText(n, "fromContextId");
            String toId = requireText(n, "toContextId");
            if (!contextIds.contains(fromId) || !contextIds.contains(toId)) {
                throw new ImportException("RelationClaim references unknown context: " + fromId + " -> " + toId);
            }
            Optional<String> noteId = optionalNullableText(n, "noteId");
            if (noteId.isPresent() && !noteIds.contains(noteId.get())) {
                throw new ImportException("RelationClaim references unknown note: " + noteId.get());
            }
            RelationClaim claim = new RelationClaim(
                    requireText(n, "id"),
                    fromId,
                    toId,
                    parseEnum(RelationType.class, requireText(n, "relationType"), "relationType"),
                    parseEnum(ClaimStatus.class, requireText(n, "status"), "status"),
                    parseEnum(ConfidenceLevel.class, requireText(n, "confidence"), "confidence"),
                    noteId,
                    optionalText(n, "sourceQuote", ""),
                    optionalText(n, "recordedBy", ""));
            if (!relationIds.add(claim.id())) {
                throw new ImportException("Duplicate relationClaim id: " + claim.id());
            }
            relations.add(claim);
        }

        List<AssociationClaim> associations = new ArrayList<>();
        Set<String> associationIds = new HashSet<>();
        for (JsonNode n : arrayField(root, "associationClaims")) {
            totalRecords = checkRecordCount(totalRecords + 1);
            String sampleId = requireText(n, "sampleId");
            String contextId = requireText(n, "contextId");
            if (!sampleIds.contains(sampleId)) {
                throw new ImportException("AssociationClaim references unknown sample: " + sampleId);
            }
            if (!contextIds.contains(contextId)) {
                throw new ImportException("AssociationClaim references unknown context: " + contextId);
            }
            Optional<String> noteId = optionalNullableText(n, "noteId");
            if (noteId.isPresent() && !noteIds.contains(noteId.get())) {
                throw new ImportException("AssociationClaim references unknown note: " + noteId.get());
            }
            AssociationClaim claim = new AssociationClaim(
                    requireText(n, "id"),
                    sampleId,
                    contextId,
                    parseEnum(LifecycleStage.class, requireText(n, "stage"), "stage"),
                    parseEnum(AssociationRole.class, requireText(n, "associationRole"), "associationRole"),
                    parseEnum(ConstraintType.class, requireText(n, "constraintType"), "constraintType"),
                    parseEnum(ClaimStatus.class, requireText(n, "status"), "status"),
                    parseEnum(ConfidenceLevel.class, requireText(n, "confidence"), "confidence"),
                    noteId,
                    optionalText(n, "sourceQuote", ""),
                    optionalText(n, "recordedBy", ""));
            if (!associationIds.add(claim.id())) {
                throw new ImportException("Duplicate associationClaim id: " + claim.id());
            }
            associations.add(claim);
        }

        List<Interpretation> interpretations = new ArrayList<>();
        for (JsonNode n : arrayField(root, "interpretations")) {
            totalRecords = checkRecordCount(totalRecords + 1);
            List<String> assumedRels = stringArray(n, "assumedRelationIds");
            for (String relId : assumedRels) {
                if (!relationIds.contains(relId)) {
                    throw new ImportException("Interpretation references unknown relationClaim: " + relId);
                }
            }
            List<String> assumedAssocs = stringArray(n, "assumedAssociationIds");
            for (String assocId : assumedAssocs) {
                if (!associationIds.contains(assocId)) {
                    throw new ImportException("Interpretation references unknown associationClaim: " + assocId);
                }
            }
            interpretations.add(new Interpretation(
                    requireText(n, "id"),
                    requireText(n, "name"),
                    optionalText(n, "summary", ""),
                    optionalText(n, "hypothesisGroup", "default"),
                    assumedRels,
                    assumedAssocs));
        }

        try {
            ClaimProvenanceValidator.validateSnapshot(fieldNotes, samples, relations, associations);
        } catch (IllegalArgumentException e) {
            throw new ImportException(e.getMessage(), e);
        }

        return new ExcavationSnapshot(
                excavation, contexts, fieldNotes, finds, samples, relations, associations, interpretations);
    }

    private void verifyDepth(JsonNode node, int depth) {
        if (depth > maxJsonDepth) {
            throw new ImportException("JSON nesting depth exceeds limit of " + maxJsonDepth);
        }
        if (node.isObject() || node.isArray()) {
            for (JsonNode child : node) {
                verifyDepth(child, depth + 1);
            }
        }
    }

    private int checkRecordCount(int count) {
        if (count > maxRecords) {
            throw new ImportException("Import record count exceeds limit of " + maxRecords);
        }
        return count;
    }

    private static JsonNode requireObject(JsonNode parent, String field) {
        JsonNode child = parent.get(field);
        if (child == null || !child.isObject()) {
            throw new ImportException("Missing required object field: " + field);
        }
        return child;
    }

    private static List<JsonNode> arrayField(JsonNode parent, String field) {
        JsonNode child = parent.get(field);
        if (child == null || child.isNull()) {
            return List.of();
        }
        if (!child.isArray()) {
            throw new ImportException("Field must be an array: " + field);
        }
        List<JsonNode> out = new ArrayList<>(child.size());
        for (JsonNode elem : child) {
            out.add(elem);
        }
        return out;
    }

    private static List<String> stringArray(JsonNode parent, String field) {
        List<JsonNode> nodes = arrayField(parent, field);
        List<String> out = new ArrayList<>(nodes.size());
        for (JsonNode n : nodes) {
            if (!n.isString() || n.stringValue().isBlank()) {
                throw new ImportException("Expected non-blank string in array field: " + field);
            }
            out.add(n.stringValue());
        }
        return out;
    }

    private static String requireText(JsonNode node, String field) {
        JsonNode child = node.get(field);
        if (child == null || !child.isString() || child.stringValue().isBlank()) {
            throw new ImportException("Missing required string field: " + field);
        }
        return child.stringValue();
    }

    private static String optionalText(JsonNode node, String field, String fallback) {
        JsonNode child = node.get(field);
        if (child == null || child.isNull()) {
            return fallback;
        }
        if (!child.isString()) {
            throw new ImportException("Field must be a string: " + field);
        }
        return child.stringValue();
    }

    private static Optional<String> optionalNullableText(JsonNode node, String field) {
        JsonNode child = node.get(field);
        if (child == null || child.isNull()) {
            return Optional.empty();
        }
        if (!child.isString()) {
            throw new ImportException("Field must be a string or null: " + field);
        }
        String value = child.stringValue();
        return value.isBlank() ? Optional.empty() : Optional.of(value);
    }

    private static long requireLong(JsonNode node, String field) {
        JsonNode child = node.get(field);
        if (child == null || !child.isIntegralNumber()) {
            throw new ImportException("Missing required integer field: " + field);
        }
        return child.longValue();
    }

    private static double requireDouble(JsonNode node, String field) {
        JsonNode child = node.get(field);
        if (child == null || !child.isNumber()) {
            throw new ImportException("Missing required numeric field: " + field);
        }
        return child.doubleValue();
    }

    private static boolean requireBoolean(JsonNode node, String field) {
        JsonNode child = node.get(field);
        if (child == null || !child.isBoolean()) {
            throw new ImportException("Missing required boolean field: " + field);
        }
        return child.booleanValue();
    }

    private static <E extends Enum<E>> E parseEnum(Class<E> enumType, String raw, String field) {
        try {
            return Enum.valueOf(enumType, raw);
        } catch (IllegalArgumentException e) {
            throw new ImportException("Invalid value '" + raw + "' for " + field, e);
        }
    }
}
