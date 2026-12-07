package com.iohaus.asuka.io;

import com.iohaus.asuka.engine.BoundsComputer;
import com.iohaus.asuka.excavation.ClaimProvenanceValidator;
import com.iohaus.asuka.excavation.ClaimStatus;
import com.iohaus.asuka.excavation.ConfidenceLevel;
import com.iohaus.asuka.excavation.Context;
import com.iohaus.asuka.excavation.FieldNote;
import com.iohaus.asuka.excavation.RelationClaim;
import com.iohaus.asuka.excavation.RelationType;
import com.iohaus.asuka.excavation.UseLifecycleMode;
import com.iohaus.asuka.store.ExcavationRecord;
import com.iohaus.asuka.store.ExcavationSnapshot;
import com.iohaus.asuka.store.ExcavationStore;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

public final class HmdpImporter {

    public static final long MAX_FILE_BYTES = 10L * 1024L * 1024L;
    public static final int MAX_RECORDS = 10_000;
    public static final int MAX_JSON_DEPTH = 32;
    public static final int MAX_ZIP_ENTRIES = 64;

    private final JsonMapper jsonMapper;
    private final long maxFileBytes;
    private final int maxRecords;
    private final int maxJsonDepth;

    public HmdpImporter(JsonMapper jsonMapper) {
        this(jsonMapper, MAX_FILE_BYTES, MAX_RECORDS, MAX_JSON_DEPTH);
    }

    public HmdpImporter(JsonMapper jsonMapper, long maxFileBytes, int maxRecords, int maxJsonDepth) {
        this.jsonMapper = Objects.requireNonNull(jsonMapper, "jsonMapper must not be null");
        if (maxFileBytes <= 0 || maxRecords <= 0 || maxJsonDepth <= 0) {
            throw new IllegalArgumentException("Import limits must be positive");
        }
        this.maxFileBytes = maxFileBytes;
        this.maxRecords = maxRecords;
        this.maxJsonDepth = maxJsonDepth;
    }

    public ExcavationSnapshot importPackage(Path packageDir, ExcavationStore store) {
        Objects.requireNonNull(store, "store must not be null");
        ExcavationSnapshot snapshot = parsePackage(packageDir);
        store.saveExcavation(snapshot);
        return snapshot;
    }

    public ExcavationSnapshot parseZipBytes(byte[] zipBytes) {
        Objects.requireNonNull(zipBytes, "zipBytes must not be null");
        if (zipBytes.length == 0) {
            throw new ImportException("HMDP ZIP payload must not be empty");
        }
        if (zipBytes.length > maxFileBytes) {
            throw new ImportException("HMDP ZIP payload exceeds size limit: " + zipBytes.length + " > " + maxFileBytes);
        }
        Path tempDir = null;
        try {
            tempDir = Files.createTempDirectory("asuka-hmdp-");
            Path rootReal = tempDir.toRealPath();
            int entryCount = 0;
            long totalDecompressed = 0L;
            byte[] buffer = new byte[8192];

            try (ZipInputStream zis = new ZipInputStream(new ByteArrayInputStream(zipBytes), StandardCharsets.UTF_8)) {
                ZipEntry entry;
                while ((entry = zis.getNextEntry()) != null) {
                    entryCount++;
                    if (entryCount > MAX_ZIP_ENTRIES) {
                        throw new ImportException("HMDP ZIP entry count exceeds limit of " + MAX_ZIP_ENTRIES);
                    }
                    String entryName = entry.getName();
                    if (entryName == null || entryName.isBlank()) {
                        throw new ImportException("HMDP ZIP contains blank entry name");
                    }
                    Path entryPath = Path.of(entryName);
                    if (entryPath.isAbsolute()) {
                        throw new ImportException("Path traversal detected in HMDP ZIP: " + entryName);
                    }
                    Path target = rootReal.resolve(entryPath).normalize();
                    if (!target.startsWith(rootReal)) {
                        throw new ImportException("Path traversal detected in HMDP ZIP: " + entryName);
                    }
                    if (entry.isDirectory()) {
                        Files.createDirectories(target);
                        continue;
                    }
                    Files.createDirectories(target.getParent());
                    try (OutputStream out = Files.newOutputStream(target)) {
                        int read;
                        while ((read = zis.read(buffer)) != -1) {
                            totalDecompressed += read;
                            if (totalDecompressed > maxFileBytes) {
                                throw new ImportException(
                                        "HMDP ZIP decompressed size exceeds limit of " + maxFileBytes);
                            }
                            out.write(buffer, 0, read);
                        }
                    }
                }
            }
            return parsePackage(rootReal);
        } catch (IOException e) {
            throw new ImportException("Failed to extract HMDP ZIP package: " + e.getMessage(), e);
        } finally {
            if (tempDir != null) {
                deleteRecursively(tempDir);
            }
        }
    }

    private static void deleteRecursively(Path dir) {
        try (Stream<Path> walk = Files.walk(dir)) {
            walk.sorted(Comparator.reverseOrder()).forEach(path -> {
                try {
                    Files.deleteIfExists(path);
                } catch (IOException ignored) {
                }
            });
        } catch (IOException ignored) {
        }
    }

    public ExcavationSnapshot parsePackage(Path packageDir) {
        Objects.requireNonNull(packageDir, "packageDir must not be null");
        if (!Files.isDirectory(packageDir)) {
            throw new ImportException("HMDP package directory does not exist: " + packageDir);
        }

        Path rootReal;
        try {
            rootReal = packageDir.toRealPath();
        } catch (IOException e) {
            throw new ImportException("Failed to resolve HMDP package directory: " + packageDir, e);
        }

        Path descriptorPath = resolveSafeChild(rootReal, "datapackage.json");
        JsonNode descriptor = readJsonFile(descriptorPath);
        verifyDepth(descriptor, 0);

        String name = requiredString(descriptor, "name");
        String title = optionalString(descriptor, "title", name);
        String license = extractLicense(descriptor);

        JsonNode resources = descriptor.get("resources");
        if (resources == null || !resources.isArray()) {
            throw new ImportException("HMDP datapackage.json must contain a resources array");
        }

        Map<String, Path> resourcePaths = new HashMap<>();
        for (JsonNode res : resources) {
            String resName = requiredString(res, "name");
            String relPath = requiredString(res, "path");
            resourcePaths.put(resName, resolveSafeChild(rootReal, relPath));
        }

        if (!resourcePaths.containsKey("contexts")) {
            throw new ImportException("HMDP package missing required 'contexts' resource");
        }

        int totalRecords = 0;
        List<Context> contexts = new ArrayList<>();
        Set<String> contextIds = new HashSet<>();
        for (Map<String, String> row : readCsv(resourcePaths.get("contexts"))) {
            totalRecords = checkRecordCount(totalRecords + 1);
            Context ctx = new Context(
                    requiredColumn(row, "id"),
                    requiredColumn(row, "code"),
                    requiredColumn(row, "trench"),
                    row.getOrDefault("contextType", "DEPOSIT"),
                    row.getOrDefault("description", ""),
                    parseEnum(UseLifecycleMode.class, row.getOrDefault("useLifecycleMode", "INTERVAL"), "useLifecycleMode"));
            if (!contextIds.add(ctx.id())) {
                throw new ImportException("Duplicate HMDP context id: " + ctx.id());
            }
            if (contexts.size() >= BoundsComputer.MAX_CONTEXT_COUNT) {
                throw new ImportException(
                        "Excavation context count exceeds analytical limit of " + BoundsComputer.MAX_CONTEXT_COUNT);
            }
            contexts.add(ctx);
        }

        List<FieldNote> notes = new ArrayList<>();
        Set<String> noteIds = new HashSet<>();
        if (resourcePaths.containsKey("notes")) {
            for (Map<String, String> row : readCsv(resourcePaths.get("notes"))) {
                totalRecords = checkRecordCount(totalRecords + 1);
                String ctxId = requiredColumn(row, "contextId");
                if (!contextIds.contains(ctxId)) {
                    throw new ImportException("HMDP note references unknown context: " + ctxId);
                }
                FieldNote note = new FieldNote(
                        requiredColumn(row, "id"),
                        ctxId,
                        row.getOrDefault("author", ""),
                        row.getOrDefault("recordedAt", ""),
                        requiredColumn(row, "text"));
                if (!noteIds.add(note.id())) {
                    throw new ImportException("Duplicate HMDP note id: " + note.id());
                }
                notes.add(note);
            }
        }

        List<RelationClaim> relations = new ArrayList<>();
        Set<String> relationIds = new HashSet<>();
        if (resourcePaths.containsKey("relations")) {
            for (Map<String, String> row : readCsv(resourcePaths.get("relations"))) {
                totalRecords = checkRecordCount(totalRecords + 1);
                String fromId = requiredColumn(row, "fromContextId");
                String toId = requiredColumn(row, "toContextId");
                if (!contextIds.contains(fromId) || !contextIds.contains(toId)) {
                    throw new ImportException("HMDP relation references unknown context: " + fromId + " -> " + toId);
                }
                String rawNoteId = row.getOrDefault("noteId", "");
                Optional<String> noteId = rawNoteId.isBlank() ? Optional.empty() : Optional.of(rawNoteId);
                if (noteId.isPresent() && !noteIds.contains(noteId.get())) {
                    throw new ImportException("HMDP relation references unknown note: " + noteId.get());
                }
                RelationClaim claim = new RelationClaim(
                        requiredColumn(row, "id"),
                        fromId,
                        toId,
                        parseEnum(RelationType.class, requiredColumn(row, "relationType"), "relationType"),
                        parseEnum(ClaimStatus.class, row.getOrDefault("status", "ACCEPTED"), "status"),
                        parseEnum(ConfidenceLevel.class, row.getOrDefault("confidence", "MEDIUM"), "confidence"),
                        noteId,
                        row.getOrDefault("sourceQuote", ""),
                        row.getOrDefault("recordedBy", ""));
                if (!relationIds.add(claim.id())) {
                    throw new ImportException("Duplicate HMDP relation id: " + claim.id());
                }
                relations.add(claim);
            }
        }

        try {
            ClaimProvenanceValidator.validateSnapshot(notes, List.of(), relations, List.of());
        } catch (IllegalArgumentException e) {
            throw new ImportException(e.getMessage(), e);
        }

        ExcavationRecord excavation = new ExcavationRecord(name, title, name.toUpperCase(), "HMDP", license);
        return new ExcavationSnapshot(
                excavation, contexts, notes, List.of(), List.of(), relations, List.of(), List.of());
    }

    private Path resolveSafeChild(Path rootReal, String relativePath) {
        if (relativePath == null || relativePath.isBlank()) {
            throw new ImportException("HMDP resource path must not be blank");
        }
        Path candidate = Path.of(relativePath);
        if (candidate.isAbsolute()) {
            throw new ImportException("Absolute paths are forbidden in HMDP package: " + relativePath);
        }
        Path normalized = rootReal.resolve(candidate).normalize();
        if (!normalized.startsWith(rootReal)) {
            throw new ImportException("Path traversal detected in HMDP package: " + relativePath);
        }
        if (!Files.isRegularFile(normalized)) {
            throw new ImportException("HMDP resource file not found: " + relativePath);
        }
        try {
            Path realFile = normalized.toRealPath();
            if (!realFile.startsWith(rootReal)) {
                throw new ImportException("Symlink escapes HMDP package root: " + relativePath);
            }
            return realFile;
        } catch (IOException e) {
            throw new ImportException("Failed to resolve HMDP resource: " + relativePath, e);
        }
    }

    private JsonNode readJsonFile(Path file) {
        try {
            long size = Files.size(file);
            if (size > maxFileBytes) {
                throw new ImportException("HMDP descriptor exceeds size limit: " + size);
            }
            JsonNode root = jsonMapper.readTree(Files.readAllBytes(file));
            if (root == null || !root.isObject()) {
                throw new ImportException("HMDP datapackage.json must be a JSON object");
            }
            return root;
        } catch (IOException | JacksonException e) {
            throw new ImportException("Failed to parse HMDP datapackage.json: " + e.getMessage(), e);
        }
    }

    private List<Map<String, String>> readCsv(Path file) {
        try {
            long size = Files.size(file);
            if (size > maxFileBytes) {
                throw new ImportException("HMDP CSV exceeds size limit: " + file.getFileName());
            }
            String content = Files.readString(file, StandardCharsets.UTF_8);
            List<List<String>> rows = parseCsvContent(content);
            if (rows.isEmpty()) {
                return List.of();
            }
            List<String> header = rows.getFirst();
            List<Map<String, String>> records = new ArrayList<>(Math.max(0, rows.size() - 1));
            for (int r = 1; r < rows.size(); r++) {
                List<String> values = rows.get(r);
                if (values.size() == 1 && values.getFirst().isEmpty()) {
                    continue;
                }
                if (values.size() != header.size()) {
                    throw new ImportException(
                            "Malformed CSV row " + (r + 1) + " in " + file.getFileName() + ": column count mismatch");
                }
                Map<String, String> map = new HashMap<>(header.size());
                for (int c = 0; c < header.size(); c++) {
                    map.put(header.get(c).trim(), values.get(c).trim());
                }
                records.add(map);
            }
            return records;
        } catch (IOException e) {
            throw new ImportException("Failed to read HMDP CSV: " + file.getFileName(), e);
        }
    }

    private static List<List<String>> parseCsvContent(String content) {
        List<List<String>> rows = new ArrayList<>();
        List<String> currentRow = new ArrayList<>();
        StringBuilder field = new StringBuilder();
        boolean inQuotes = false;

        for (int i = 0; i < content.length(); i++) {
            char ch = content.charAt(i);
            if (inQuotes) {
                if (ch == '"') {
                    if (i + 1 < content.length() && content.charAt(i + 1) == '"') {
                        field.append('"');
                        i++;
                    } else {
                        inQuotes = false;
                    }
                } else {
                    field.append(ch);
                }
            } else {
                if (ch == '"') {
                    inQuotes = true;
                } else if (ch == ',') {
                    currentRow.add(field.toString());
                    field.setLength(0);
                } else if (ch == '\r') {
                    if (i + 1 < content.length() && content.charAt(i + 1) == '\n') {
                        i++;
                    }
                    currentRow.add(field.toString());
                    field.setLength(0);
                    rows.add(currentRow);
                    currentRow = new ArrayList<>();
                } else if (ch == '\n') {
                    currentRow.add(field.toString());
                    field.setLength(0);
                    rows.add(currentRow);
                    currentRow = new ArrayList<>();
                } else {
                    field.append(ch);
                }
            }
        }
        if (inQuotes) {
            throw new ImportException("Unterminated quoted field in CSV");
        }
        if (!field.isEmpty() || !currentRow.isEmpty()) {
            currentRow.add(field.toString());
            rows.add(currentRow);
        }
        return rows;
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
            throw new ImportException("HMDP record count exceeds limit of " + maxRecords);
        }
        return count;
    }

    private static String extractLicense(JsonNode descriptor) {
        JsonNode licenses = descriptor.get("licenses");
        if (licenses != null && licenses.isArray() && !licenses.isEmpty()) {
            JsonNode first = licenses.get(0);
            if (first.isObject() && first.has("name") && first.get("name").isString()) {
                return first.get("name").stringValue();
            }
        }
        return "";
    }

    private static String requiredString(JsonNode node, String field) {
        JsonNode child = node.get(field);
        if (child == null || !child.isString() || child.stringValue().isBlank()) {
            throw new ImportException("Missing required HMDP field: " + field);
        }
        return child.stringValue();
    }

    private static String optionalString(JsonNode node, String field, String fallback) {
        JsonNode child = node.get(field);
        return (child != null && child.isString() && !child.stringValue().isBlank())
                ? child.stringValue()
                : fallback;
    }

    private static String requiredColumn(Map<String, String> row, String column) {
        String val = row.get(column);
        if (val == null || val.isBlank()) {
            throw new ImportException("Missing required CSV column value: " + column);
        }
        return val;
    }

    private static <E extends Enum<E>> E parseEnum(Class<E> enumType, String raw, String field) {
        try {
            return Enum.valueOf(enumType, raw);
        } catch (IllegalArgumentException e) {
            throw new ImportException("Invalid value '" + raw + "' for " + field, e);
        }
    }
}
