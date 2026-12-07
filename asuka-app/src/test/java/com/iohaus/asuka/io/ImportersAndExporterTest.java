package com.iohaus.asuka.io;

import com.iohaus.asuka.engine.TransitiveReducer;
import com.iohaus.asuka.excavation.AssociationClaim;
import com.iohaus.asuka.excavation.AssociationRole;
import com.iohaus.asuka.excavation.CalibratedInterval;
import com.iohaus.asuka.excavation.ClaimStatus;
import com.iohaus.asuka.excavation.ConfidenceLevel;
import com.iohaus.asuka.excavation.ConstraintType;
import com.iohaus.asuka.excavation.Context;
import com.iohaus.asuka.excavation.DatedSample;
import com.iohaus.asuka.excavation.LifecycleStage;
import com.iohaus.asuka.excavation.RelationClaim;
import com.iohaus.asuka.excavation.RelationType;
import com.iohaus.asuka.store.ExcavationRecord;
import com.iohaus.asuka.store.ExcavationSnapshot;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ImportersAndExporterTest {

    private final JsonMapper jsonMapper = JsonMapper.builder().build();

    @TempDir
    Path tempDir;

    @Test
    void phaserImporterEnforcesSizeDepthRecordLimitsAndAcceptsCyclicStratigraphy() {
        PhaserJsonImporter strictImporter = new PhaserJsonImporter(jsonMapper, 2048L, 2, 4);

        byte[] oversized = new byte[2049];
        assertThatThrownBy(() -> strictImporter.parseBytes(oversized))
                .isInstanceOf(ImportException.class)
                .hasMessageContaining("size limit");

        byte[] tooDeep = "{\"a\":{\"b\":{\"c\":{\"d\":{\"e\":1}}}}}".getBytes(StandardCharsets.UTF_8);
        assertThatThrownBy(() -> strictImporter.parseBytes(tooDeep))
                .isInstanceOf(ImportException.class)
                .hasMessageContaining("depth");

        String cyclicJson = """
                {
                  "excavation": {"id": "exc-cyc", "name": "Cyclic Site"},
                  "contexts": [
                    {"id": "c1", "code": "C1", "trench": "T1", "contextType": "DEPOSIT"},
                    {"id": "c2", "code": "C2", "trench": "T1", "contextType": "DEPOSIT"}
                  ],
                  "fieldNotes": [
                    {"id": "n1", "contextId": "c1", "author": "E", "recordedAt": "2026-06-15T10:00:00Z", "text": "C1 overlies C2 and C2 overlies C1 in contradictory field sheets"}
                  ],
                  "relationClaims": [
                    {"id": "r1", "fromContextId": "c1", "toContextId": "c2", "relationType": "ABOVE", "status": "ACCEPTED", "confidence": "HIGH", "noteId": "n1", "sourceQuote": "C1 overlies C2"},
                    {"id": "r2", "fromContextId": "c2", "toContextId": "c1", "relationType": "ABOVE", "status": "ACCEPTED", "confidence": "HIGH", "noteId": "n1", "sourceQuote": "C2 overlies C1"}
                  ]
                }
                """;
        PhaserJsonImporter normalImporter = new PhaserJsonImporter(jsonMapper);
        ExcavationSnapshot snapshot = normalImporter.parseBytes(cyclicJson.getBytes(StandardCharsets.UTF_8));
        assertThat(snapshot.contexts()).hasSize(2);
        assertThat(snapshot.relationClaims()).hasSize(2);
    }

    @Test
    void hmdpImporterLoadsValidPackageAndRejectsPathTraversal() throws Exception {
        Path pkg = tempDir.resolve("hmdp-valid");
        Files.createDirectories(pkg);
        Files.writeString(pkg.resolve("datapackage.json"), """
                {
                  "name": "site-hmdp",
                  "title": "Site HMDP",
                  "licenses": [{"name": "CC0-1.0"}],
                  "resources": [
                    {"name": "contexts", "path": "contexts.csv"},
                    {"name": "notes", "path": "notes.csv"},
                    {"name": "relations", "path": "relations.csv"}
                  ]
                }
                """);
        Files.writeString(pkg.resolve("contexts.csv"), """
                id,code,trench,contextType,description
                c1,C-1,T1,DEPOSIT,"Lower clay, clean"
                c2,C-2,T1,DEPOSIT,Upper floor
                """);
        Files.writeString(pkg.resolve("notes.csv"), """
                id,contextId,author,recordedAt,text
                n1,c2,E. Lindholm,2026-06-15T10:00:00Z,"C-2 overlies C-1 cleanly across trench"
                """);
        Files.writeString(pkg.resolve("relations.csv"), """
                id,fromContextId,toContextId,relationType,status,confidence,noteId,sourceQuote,recordedBy
                r1,c2,c1,ABOVE,ACCEPTED,HIGH,n1,"C-2 overlies C-1",E. Lindholm
                """);

        HmdpImporter importer = new HmdpImporter(jsonMapper);
        ExcavationSnapshot snapshot = importer.parsePackage(pkg);
        assertThat(snapshot.excavation().id()).isEqualTo("site-hmdp");
        assertThat(snapshot.excavation().license()).isEqualTo("CC0-1.0");
        assertThat(snapshot.contexts()).hasSize(2);
        assertThat(snapshot.relationClaims()).hasSize(1);

        Path traversalPkg = tempDir.resolve("hmdp-traversal");
        Files.createDirectories(traversalPkg);
        Files.writeString(tempDir.resolve("secret.csv"), "id,code,trench\nx,X,T1\n");
        Files.writeString(traversalPkg.resolve("datapackage.json"), """
                {
                  "name": "evil",
                  "resources": [{"name": "contexts", "path": "../secret.csv"}]
                }
                """);
        assertThatThrownBy(() -> importer.parsePackage(traversalPkg))
                .isInstanceOf(ImportException.class)
                .hasMessageContaining("Path traversal");
    }

    @Test
    void oxCalExporterEmitsRDateOnlyForRawLabMeasurementsAndRejectsCycles() {
        OxCalCqlExporter exporter = new OxCalCqlExporter(new TransitiveReducer());
        ExcavationRecord exc = new ExcavationRecord("exc-1", "Alder Ridge", "AR", "PHASER_JSON", "CC0-1.0");
        Context c1 = new Context("c1", "C-1", "T1", "DEPOSIT", "");
        Context c2 = new Context("c2", "C-2", "T1", "DEPOSIT", "");
        RelationClaim above = new RelationClaim(
                "r1", "c2", "c1", RelationType.ABOVE, ClaimStatus.ACCEPTED, ConfidenceLevel.HIGH,
                Optional.empty(), "", "test");

        DatedSample rawSample = new DatedSample(
                "smp-raw", "f1", Optional.of("OxA-41201"), Optional.of("945 +/- 22 BP"),
                Optional.of("IntCal20"), "OxCal 4.4", 0.954,
                List.of(new CalibratedInterval(1030, 1155, 0.954)), 1030, 1155, true);
        DatedSample calibratedOnly = new DatedSample(
                "smp-cal", "f2", Optional.empty(), Optional.empty(),
                Optional.empty(), "TYPOLOGY", 1.0,
                List.of(new CalibratedInterval(1180, 1220, 1.0)), 1180, 1220, true);

        AssociationClaim assocRaw = new AssociationClaim(
                "a1", "smp-raw", "c1", LifecycleStage.FORMATION, AssociationRole.PRIMARY_DEPOSITION,
                ConstraintType.CONTAINED_WITHIN, ClaimStatus.ACCEPTED, ConfidenceLevel.HIGH,
                Optional.empty(), "", "test");
        AssociationClaim assocCalTpq = new AssociationClaim(
                "a2", "smp-cal", "c2", LifecycleStage.FORMATION, AssociationRole.PRIMARY_DEPOSITION,
                ConstraintType.TPQ, ClaimStatus.ACCEPTED, ConfidenceLevel.HIGH,
                Optional.empty(), "", "test");

        ExcavationSnapshot snapshot = new ExcavationSnapshot(
                exc, List.of(c1, c2), List.of(), List.of(), List.of(rawSample, calibratedOnly),
                List.of(above), List.of(assocRaw, assocCalTpq), List.of());

        String cql = exporter.export(snapshot);
        assertThat(cql).contains("R_Date(\"OxA-41201\", 945, 22);");
        assertThat(cql).contains("After(\"smp-cal\", 1180);");
        assertThat(cql).doesNotContain("R_Date(\"smp-cal\"");

        RelationClaim reverse = new RelationClaim(
                "r2", "c1", "c2", RelationType.ABOVE, ClaimStatus.ACCEPTED, ConfidenceLevel.HIGH,
                Optional.empty(), "", "test");
        ExcavationSnapshot cyclic = new ExcavationSnapshot(
                exc, List.of(c1, c2), List.of(), List.of(), List.of(),
                List.of(above, reverse), List.of(), List.of());
        assertThatThrownBy(() -> exporter.export(cyclic)).isInstanceOf(ExportException.class);
    }

    @Test
    void oxCalExporterPreservesDisconnectedComponentIndependenceAndRejectsInconsistentOrUnsupportedModels() {
        OxCalCqlExporter exporter = new OxCalCqlExporter(new TransitiveReducer());
        ExcavationRecord exc = new ExcavationRecord("exc-2", "Two Trenches", "TT", "PHASER_JSON", "CC0-1.0");
        Context a = new Context("a", "C-A", "T1", "DEPOSIT", "");
        Context b = new Context("b", "C-B", "T1", "DEPOSIT", "");
        Context c = new Context("c", "C-C", "T2", "DEPOSIT", "");

        RelationClaim bAboveA = new RelationClaim(
                "r1", "b", "a", RelationType.ABOVE, ClaimStatus.ACCEPTED, ConfidenceLevel.HIGH,
                Optional.empty(), "", "test");

        DatedSample smpA = new DatedSample(
                "smp-a", "f-a", Optional.of("OxA-100"), Optional.of("950 +/- 20 BP"),
                Optional.of("IntCal20"), "OxCal 4.4", 0.954,
                List.of(new CalibratedInterval(1020, 1150, 0.954)), 1020, 1150, true);
        DatedSample smpB = new DatedSample(
                "smp-b", "f-b", Optional.of("OxA-101"), Optional.of("860 +/- 20 BP"),
                Optional.of("IntCal20"), "OxCal 4.4", 0.954,
                List.of(new CalibratedInterval(1155, 1225, 0.954)), 1155, 1225, true);
        DatedSample smpC = new DatedSample(
                "smp-c", "f-c", Optional.of("OxA-102"), Optional.of("900 +/- 20 BP"),
                Optional.of("IntCal20"), "OxCal 4.4", 0.954,
                List.of(new CalibratedInterval(1050, 1200, 0.954)), 1050, 1200, true);

        AssociationClaim assocA = new AssociationClaim(
                "a-a", "smp-a", "a", LifecycleStage.FORMATION, AssociationRole.PRIMARY_DEPOSITION,
                ConstraintType.CONTAINED_WITHIN, ClaimStatus.ACCEPTED, ConfidenceLevel.HIGH,
                Optional.empty(), "", "test");
        AssociationClaim assocB = new AssociationClaim(
                "a-b", "smp-b", "b", LifecycleStage.FORMATION, AssociationRole.PRIMARY_DEPOSITION,
                ConstraintType.CONTAINED_WITHIN, ClaimStatus.ACCEPTED, ConfidenceLevel.HIGH,
                Optional.empty(), "", "test");
        AssociationClaim assocC = new AssociationClaim(
                "a-c", "smp-c", "c", LifecycleStage.FORMATION, AssociationRole.PRIMARY_DEPOSITION,
                ConstraintType.CONTAINED_WITHIN, ClaimStatus.ACCEPTED, ConfidenceLevel.HIGH,
                Optional.empty(), "", "test");

        ExcavationSnapshot twoComponents = new ExcavationSnapshot(
                exc, List.of(a, b, c), List.of(), List.of(), List.of(smpA, smpB, smpC),
                List.of(bAboveA), List.of(assocA, assocB, assocC), List.of());

        String cql = exporter.export(twoComponents);
        assertThat(cql).contains("Phase(\"Two Trenches\")");
        assertThat(cql).contains("Sequence(\"Component 1\")");
        assertThat(cql).contains("Sequence(\"Component 2\")");

        RelationClaim contemporary = new RelationClaim(
                "r-contemp", "b", "c", RelationType.CONTEMPORARY_WITH, ClaimStatus.ACCEPTED, ConfidenceLevel.HIGH,
                Optional.empty(), "", "test");
        ExcavationSnapshot unsupported = new ExcavationSnapshot(
                exc, List.of(a, b, c), List.of(), List.of(), List.of(smpA, smpB, smpC),
                List.of(bAboveA, contemporary), List.of(assocA, assocB, assocC), List.of());
        assertThatThrownBy(() -> exporter.export(unsupported))
                .isInstanceOf(ExportException.class)
                .hasMessageContaining("CONTEMPORARY_WITH");

        DatedSample reversedDate = new DatedSample(
                "smp-rev", "f-b", Optional.of("OxA-199"), Optional.of("1100 +/- 20 BP"),
                Optional.of("IntCal20"), "OxCal 4.4", 0.954,
                List.of(new CalibratedInterval(890, 990, 0.954)), 890, 990, true);
        AssociationClaim reversedAssoc = new AssociationClaim(
                "a-rev", "smp-rev", "b", LifecycleStage.FORMATION, AssociationRole.PRIMARY_DEPOSITION,
                ConstraintType.CONTAINED_WITHIN, ClaimStatus.ACCEPTED, ConfidenceLevel.HIGH,
                Optional.empty(), "", "test");
        ExcavationSnapshot inconsistent = new ExcavationSnapshot(
                exc, List.of(a, b), List.of(), List.of(), List.of(smpA, reversedDate),
                List.of(bAboveA), List.of(assocA, reversedAssoc), List.of());
        assertThatThrownBy(() -> exporter.export(inconsistent))
                .isInstanceOf(ExportException.class)
                .hasMessageContaining("inconsistent");

        DatedSample calOnly = new DatedSample(
                "smp-cal-contained", "f-c", Optional.empty(), Optional.empty(), Optional.empty(),
                "TYPOLOGY", 1.0, List.of(new CalibratedInterval(1100, 1150, 1.0)), 1100, 1150, true);
        AssociationClaim calContained = new AssociationClaim(
                "a-cal-contained", "smp-cal-contained", "c", LifecycleStage.FORMATION,
                AssociationRole.PRIMARY_DEPOSITION, ConstraintType.CONTAINED_WITHIN,
                ClaimStatus.ACCEPTED, ConfidenceLevel.HIGH, Optional.empty(), "", "test");
        ExcavationSnapshot lossyContained = new ExcavationSnapshot(
                exc, List.of(c), List.of(), List.of(), List.of(calOnly),
                List.of(), List.of(calContained), List.of());
        assertThatThrownBy(() -> exporter.export(lossyContained))
                .isInstanceOf(ExportException.class)
                .hasMessageContaining("a-cal-contained");

        AssociationClaim useOnLower = new AssociationClaim(
                "a-use-lower", "smp-a", "a", LifecycleStage.USE,
                AssociationRole.USE_PHASE_DEPOSIT, ConstraintType.CONTAINED_WITHIN,
                ClaimStatus.ACCEPTED, ConfidenceLevel.HIGH, Optional.empty(), "", "test");
        ExcavationSnapshot stageUnderSuccessor = new ExcavationSnapshot(
                exc, List.of(a, b), List.of(), List.of(), List.of(smpA, smpB),
                List.of(bAboveA), List.of(useOnLower, assocB), List.of());
        assertThatThrownBy(() -> exporter.export(stageUnderSuccessor))
                .isInstanceOf(ExportException.class)
                .hasMessageContaining("a-use-lower");

        AssociationClaim closureOnTerminal = new AssociationClaim(
                "a-close-term", "smp-b", "b", LifecycleStage.CLOSURE,
                AssociationRole.SEALING_HORIZON, ConstraintType.CONTAINED_WITHIN,
                ClaimStatus.ACCEPTED, ConfidenceLevel.HIGH, Optional.empty(), "", "test");
        ExcavationSnapshot terminalLifecycle = new ExcavationSnapshot(
                exc, List.of(a, b), List.of(), List.of(), List.of(smpA, smpB),
                List.of(bAboveA), List.of(assocA, closureOnTerminal), List.of());
        String lifecycleCql = exporter.export(terminalLifecycle);
        assertThat(lifecycleCql).contains("Sequence(\"C-B lifecycle\")");
        assertThat(lifecycleCql).contains("Phase(\"CLOSURE\")");
    }

    @Test
    void phaserImporterRejectsContextCountExceedingAnalyticalCapacityBeforePersistence() {
        PhaserJsonImporter importer = new PhaserJsonImporter(jsonMapper);
        StringBuilder sb = new StringBuilder();
        sb.append("{\"excavation\":{\"id\":\"exc-big\",\"name\":\"Big Site\"},\"contexts\":[");
        for (int i = 0; i < 1001; i++) {
            if (i > 0) {
                sb.append(',');
            }
            sb.append("{\"id\":\"c").append(i).append("\",\"code\":\"C-").append(i)
                    .append("\",\"trench\":\"T1\",\"contextType\":\"DEPOSIT\"}");
        }
        sb.append("]}");
        byte[] payload = sb.toString().getBytes(StandardCharsets.UTF_8);
        assertThatThrownBy(() -> importer.parseBytes(payload))
                .isInstanceOf(ImportException.class)
                .hasMessageContaining("analytical limit");
    }

    @Test
    void importersRejectAcceptedClaimsWithMissingOrNonVerbatimProvenance() throws Exception {
        PhaserJsonImporter phaserImporter = new PhaserJsonImporter(jsonMapper);
        String fabricatedPhaser = """
                {
                  "excavation": {"id": "exc-bad-prov", "name": "Bad Provenance"},
                  "contexts": [
                    {"id": "c1", "code": "C1", "trench": "T1", "contextType": "DEPOSIT"},
                    {"id": "c2", "code": "C2", "trench": "T1", "contextType": "DEPOSIT"}
                  ],
                  "fieldNotes": [
                    {"id": "n1", "contextId": "c1", "author": "E", "recordedAt": "2026-06-15T10:00:00Z", "text": "Clean clay deposit"}
                  ],
                  "relationClaims": [
                    {"id": "r1", "fromContextId": "c2", "toContextId": "c1", "relationType": "ABOVE", "status": "ACCEPTED", "confidence": "HIGH", "noteId": "n1", "sourceQuote": "fabricated quote"}
                  ]
                }
                """;
        assertThatThrownBy(() -> phaserImporter.parseBytes(fabricatedPhaser.getBytes(StandardCharsets.UTF_8)))
                .isInstanceOf(ImportException.class)
                .hasMessageContaining("verbatim substring");

        Path badHmdp = tempDir.resolve("hmdp-bad-prov");
        Files.createDirectories(badHmdp);
        Files.writeString(badHmdp.resolve("datapackage.json"), """
                {
                  "name": "bad-hmdp",
                  "resources": [
                    {"name": "contexts", "path": "contexts.csv"},
                    {"name": "notes", "path": "notes.csv"},
                    {"name": "relations", "path": "relations.csv"}
                  ]
                }
                """);
        Files.writeString(badHmdp.resolve("contexts.csv"), """
                id,code,trench,contextType,description
                c1,C-1,T1,DEPOSIT,lower
                c2,C-2,T1,DEPOSIT,upper
                """);
        Files.writeString(badHmdp.resolve("notes.csv"), """
                id,contextId,author,recordedAt,text
                n1,c2,E,2026-06-15T10:00:00Z,"Clean clay deposit"
                """);
        Files.writeString(badHmdp.resolve("relations.csv"), """
                id,fromContextId,toContextId,relationType,status,confidence,noteId,sourceQuote,recordedBy
                r1,c2,c1,ABOVE,ACCEPTED,HIGH,n1,"not in note",E
                """);
        HmdpImporter hmdpImporter = new HmdpImporter(jsonMapper);
        assertThatThrownBy(() -> hmdpImporter.parsePackage(badHmdp))
                .isInstanceOf(ImportException.class)
                .hasMessageContaining("verbatim substring");
    }

    @Test
    void hmdpZipImporterExtractsValidArchiveAndRejectsZipSlip() throws Exception {
        HmdpImporter importer = new HmdpImporter(jsonMapper);

        ByteArrayOutputStream validBuf = new ByteArrayOutputStream();
        try (ZipOutputStream zos = new ZipOutputStream(validBuf, StandardCharsets.UTF_8)) {
            zos.putNextEntry(new ZipEntry("datapackage.json"));
            zos.write("""
                    {
                      "name": "site-zip",
                      "title": "Zip Site",
                      "licenses": [{"name": "CC0-1.0"}],
                      "resources": [
                        {"name": "contexts", "path": "contexts.csv"},
                        {"name": "notes", "path": "notes.csv"},
                        {"name": "relations", "path": "relations.csv"}
                      ]
                    }
                    """.getBytes(StandardCharsets.UTF_8));
            zos.closeEntry();
            zos.putNextEntry(new ZipEntry("contexts.csv"));
            zos.write("id,code,trench,contextType,description\nc1,C-1,T1,DEPOSIT,lower\nc2,C-2,T1,DEPOSIT,upper\n"
                    .getBytes(StandardCharsets.UTF_8));
            zos.closeEntry();
            zos.putNextEntry(new ZipEntry("notes.csv"));
            zos.write("id,contextId,author,recordedAt,text\nn1,c2,E,2026-06-15T10:00:00Z,\"C-2 overlies C-1\"\n"
                    .getBytes(StandardCharsets.UTF_8));
            zos.closeEntry();
            zos.putNextEntry(new ZipEntry("relations.csv"));
            zos.write("id,fromContextId,toContextId,relationType,status,confidence,noteId,sourceQuote,recordedBy\nr1,c2,c1,ABOVE,ACCEPTED,HIGH,n1,\"C-2 overlies C-1\",E\n"
                    .getBytes(StandardCharsets.UTF_8));
            zos.closeEntry();
        }
        ExcavationSnapshot snapshot = importer.parseZipBytes(validBuf.toByteArray());
        assertThat(snapshot.excavation().id()).isEqualTo("site-zip");
        assertThat(snapshot.contexts()).hasSize(2);
        assertThat(snapshot.relationClaims()).hasSize(1);

        ByteArrayOutputStream evilBuf = new ByteArrayOutputStream();
        try (ZipOutputStream zos = new ZipOutputStream(evilBuf, StandardCharsets.UTF_8)) {
            zos.putNextEntry(new ZipEntry("../escape.txt"));
            zos.write("evil".getBytes(StandardCharsets.UTF_8));
            zos.closeEntry();
        }
        assertThatThrownBy(() -> importer.parseZipBytes(evilBuf.toByteArray()))
                .isInstanceOf(ImportException.class)
                .hasMessageContaining("Path traversal");
    }
}
