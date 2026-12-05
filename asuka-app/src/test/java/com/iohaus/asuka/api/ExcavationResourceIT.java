package com.iohaus.asuka.api;

import com.iohaus.asuka.agent.AgentResponse;
import com.iohaus.asuka.excavation.CalibratedInterval;
import com.iohaus.asuka.excavation.InterpretationStatus;
import com.iohaus.asuka.store.AnalysisRunResult;
import com.iohaus.asuka.store.BoundDiffRow;
import com.iohaus.asuka.store.ConflictNoteHit;
import com.iohaus.asuka.store.QueryResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.web.client.RestClient;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class ExcavationResourceIT {

    @TempDir
    static Path tempDir;

    @DynamicPropertySource
    static void configureStore(DynamicPropertyRegistry registry) {
        registry.add("asuka.store.path", () -> tempDir.resolve("http-api-store").toString());
        registry.add("spring.ai.model.chat", () -> "none");
    }

    @LocalServerPort
    int port;

    @Test
    void supportsFullEndToEndInvestigativeWorkflowOverHttp() throws Exception {
        RestClient client = RestClient.builder()
                .baseUrl("http://localhost:" + port)
                .build();

        byte[] fixtureBytes = Files.readAllBytes(
                Path.of("..", "fixtures", "alder-ridge", "excavation.json").normalize());

        AnalysisRunResult imported = client.post()
                .uri("/api/imports/phaser")
                .contentType(MediaType.APPLICATION_JSON)
                .body(fixtureBytes)
                .retrieve()
                .body(AnalysisRunResult.class);
        assertThat(imported).isNotNull();
        assertThat(imported.run().isFeasible()).isTrue();

        ApiPayloads.ExcavationWorkspaceResponse workspace = client.get()
                .uri("/api/excavations/exc-alder-ridge")
                .retrieve()
                .body(ApiPayloads.ExcavationWorkspaceResponse.class);
        assertThat(workspace).isNotNull();
        assertThat(workspace.contexts()).hasSize(8);
        assertThat(workspace.reducedMatrixEdges()).isNotEmpty();
        assertThat(workspace.agentOnline()).isFalse();

        AnalysisRunResult conflictRun = client.patch()
                .uri("/api/claims/associations/assoc-04")
                .contentType(MediaType.APPLICATION_JSON)
                .body(new ApiPayloads.UpdateAssociationClaimRequest("ACCEPTED", "USE_PHASE_DEPOSIT"))
                .retrieve()
                .body(AnalysisRunResult.class);
        assertThat(conflictRun).isNotNull();
        assertThat(conflictRun.run().isFeasible()).isFalse();
        assertThat(conflictRun.conflictSet()).isPresent();

        List<ConflictNoteHit> notes = client.get()
                .uri("/api/conflicts/{id}/notes", conflictRun.conflictSet().get().id())
                .retrieve()
                .body(new ParameterizedTypeReference<>() {
                });
        assertThat(notes).extracting(ConflictNoteHit::noteId).contains("note-02");

        AnalysisRunResult counterfactual = client.post()
                .uri("/api/excavations/exc-alder-ridge/counterfactual")
                .contentType(MediaType.APPLICATION_JSON)
                .body(new ApiPayloads.CounterfactualRequest("assoc-04", "ACCEPTED", "SUSPECTED_INTRUSIVE"))
                .retrieve()
                .body(AnalysisRunResult.class);
        assertThat(counterfactual).isNotNull();
        assertThat(counterfactual.run().isFeasible()).isTrue();

        AnalysisRunResult resolvedRun = client.patch()
                .uri("/api/claims/associations/assoc-04")
                .contentType(MediaType.APPLICATION_JSON)
                .body(new ApiPayloads.UpdateAssociationClaimRequest("ACCEPTED", "SUSPECTED_INTRUSIVE"))
                .retrieve()
                .body(AnalysisRunResult.class);
        assertThat(resolvedRun).isNotNull();
        assertThat(resolvedRun.run().isFeasible()).isTrue();

        AnalysisRunResult discriminatedRun = client.post()
                .uri("/api/finds/find-09/samples")
                .contentType(MediaType.APPLICATION_JSON)
                .body(new ApiPayloads.AddSampleDateRequest(
                        "smp-09",
                        "OxA-41209",
                        "905 +/- 18 BP",
                        "IntCal20",
                        "OxCal 4.4",
                        0.954,
                        List.of(new CalibratedInterval(1080, 1140, 0.954)),
                        1080,
                        1140,
                        true,
                        "ctx-202",
                        "FORMATION",
                        "PRIMARY_DEPOSITION",
                        "CONTAINED_WITHIN",
                        "note-04",
                        "Charred grain cluster F-09 recovered in situ",
                        "E. Lindholm"))
                .retrieve()
                .body(AnalysisRunResult.class);
        assertThat(discriminatedRun).isNotNull();
        assertThat(discriminatedRun.interpretationOutcomes())
                .extracting(o -> o.status())
                .containsExactly(
                        InterpretationStatus.CONSISTENT_WITH_EVIDENCE,
                        InterpretationStatus.INCONSISTENT_WITH_EVIDENCE);

        List<BoundDiffRow> diffs = client.get()
                .uri("/api/runs/{runId}/diff", discriminatedRun.run().id())
                .retrieve()
                .body(new ParameterizedTypeReference<>() {
                });
        assertThat(diffs).isNotEmpty();

        String oxcal = client.get()
                .uri("/api/excavations/exc-alder-ridge/export/oxcal")
                .retrieve()
                .body(String.class);
        assertThat(oxcal).contains("R_Date(\"OxA-41201\", 945, 22);");
        assertThat(oxcal).doesNotContain("R_Date(\"smp-04\"");

        QueryResult inspectorRead = client.post()
                .uri("/api/inspector/cypher")
                .contentType(MediaType.APPLICATION_JSON)
                .body(new ApiPayloads.CypherQueryRequest("MATCH (c:Context) RETURN count(c)", Map.of(), 10))
                .retrieve()
                .body(QueryResult.class);
        assertThat(inspectorRead).isNotNull();
        assertThat(inspectorRead.rows()).hasSize(1);

        ResponseEntity<String> blockedWrite = client.post()
                .uri("/api/inspector/cypher")
                .contentType(MediaType.APPLICATION_JSON)
                .body(new ApiPayloads.CypherQueryRequest("CREATE (:Hack {id: 'x'})", Map.of(), 10))
                .exchange((req, res) -> ResponseEntity.status(res.getStatusCode()).body(""));
        assertThat(blockedWrite.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);

        AgentResponse agentReply = client.post()
                .uri("/api/excavations/exc-alder-ridge/agent/ask")
                .contentType(MediaType.APPLICATION_JSON)
                .body(new ApiPayloads.AgentAskRequest("Summarize surviving interpretations"))
                .retrieve()
                .body(AgentResponse.class);
        assertThat(agentReply).isNotNull();
        assertThat(agentReply.online()).isFalse();
        assertThat(agentReply.answer()).contains("interp-a");
    }
}
