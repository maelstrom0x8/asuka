# ASUKA
![Asuka](./asuka.svg)

Local-first archaeological stratigraphy and chronological reasoning engine built on embedded Relate, Java 25, and React.

## Use case

Archaeological excavations combine two kinds of evidence that are recorded separately and often contradict each other: stratigraphic relationships observed in the trench (such as one deposit sealing or cutting another) and absolute dating measurements (such as calibrated radiocarbon ranges or numismatic typology).

The relationships that matter are the chains linking primary observations (`FieldNote`, `Find`, `DatedSample`) to human-reviewed assertions (`RelationClaim`, `AssociationClaim`), competing site theories (`Interpretation`), and append-only computational derivations (`AnalysisRun`, `ImpliedBound`, `ConflictSet`, `InvestigationCandidate`). When a new lab date or stratigraphic observation creates a chronological contradiction, archaeologists need to know:

1. Which minimal set of claims causes the contradiction, and which original field observations explain those contexts.
2. Which competing site interpretations remain consistent with the accepted evidence, which are ruled out, and which are already entailed.
3. Which undated find or contested claim will eliminate the most competing interpretations next.

Asuka translates accepted constraints into a Simple Temporal Network (STN), computes tightest implied date windows via all-pairs shortest paths, extracts inclusion-minimal conflicts (QuickXplain with bounded global-minimum certification and Bellman-Ford negative-cycle witnesses), traces transitive bound provenance paths back to source records, evaluates competing interpretations, and ranks next investigations using counterfactual STN feasibility. Marking a sample association as `SUSPECTED_INTRUSIVE` or `SUSPECTED_RESIDUAL` detaches its temporal constraint from the solver while preserving the find, measurement, and provenance intact.

## How it uses Relate

- **Mode:** directory
- **Why this mode:** Archaeological excavations are edited incrementally over long sessions and require ACID transactions, crash-safe write-ahead logging, checkpointing, and append-only revision history. Directory mode runs embedded inside the single Java 25 process via `ai.relatedb:relate:1.5.0` with no external database server, supports crash-safe persistence across restarts, and enforces single-writer transaction discipline.
- **What the graph models:**
  - **Primary evidence and stratigraphy:** `Excavation`, `Context`, `LifecycleEvent`, `FieldNote`, `Find`, and `DatedSample`, connected by `HAS_CONTEXT`, `HAS_EVENT`, `HAS_NOTE`, `CONTAINS_FIND`, and `HAS_SAMPLE`.
  - **Reviewable assertions with provenance:** `RelationClaim` (`FROM_CONTEXT`, `TO_CONTEXT`, `CITES_NOTE`) and `AssociationClaim` (`HAS_ASSOCIATION`, `CONSTRAINS_EVENT`, `CITES_NOTE`), plus `Interpretation` nodes (`ASSUMES_RELATION`, `ASSUMES_ASSOCIATION`).
  - **Append-only analysis history:** Each recomputation persists a new immutable `AnalysisRun` node (`SUPERSEDES` the prior run) with a SHA-256 input fingerprint and immutable input snapshot, `ImpliedBound` nodes (`COMPUTED_BOUND`, `FOR_EVENT`), `ConflictSet` nodes (`FOUND_CONFLICT`, `INVOLVES_RELATION`, `INVOLVES_ASSOCIATION`, with negative-cycle witnesses), `EVALUATED` interpretation outcomes, and `InvestigationCandidate` rankings (`RANKED_NEXT`, `TARGETS`).
  - **Connected queries in practice:** Cross-run bound diffs compare `ImpliedBound` nodes across `SUPERSEDES` edges; 2-hop conflict neighborhood traversal expands from a `ConflictSet` through its involved claims and contexts to separate directly cited notes from contextual `FieldNote` observations; and `GET /api/excavations/{id}/contexts/{contextId}/trace` reconstructs transitive bound provenance paths from the latest `AnalysisRun` back to exact `FieldNote` quotes and `DatedSample` lab records.

## Setup and run

### Prerequisites

- JDK 25
- Node.js 20.12+ and npm

### 1. Start the backend against the committed Relate store

Because `data/excavation-store/` is committed in this repository with the seeded Alder Ridge excavation and baseline `AnalysisRun`, starting the backend opens directly to a populated, queryable graph:

```bash
./mvnw -pl asuka-app spring-boot:run
```

To reset and re-seed `data/excavation-store/` deterministically from the canonical fixture at any time:

```bash
rm -rf data/excavation-store
ASUKA_SEED_FIXTURE=fixtures/alder-ridge/excavation.json ./mvnw -pl asuka-app spring-boot:run
```

The API binds to `127.0.0.1:8080` by default (override with `SERVER_ADDRESS` and `PORT`) and opens `./data/excavation-store` (override with `ASUKA_STORE_PATH`).

Prebuilt Linux native binaries (`linux-amd64`, `linux-arm64`) are also published under GitHub Releases, and a multi-arch native container image is published at `ghcr.io/maelstrom0x8/asuka:latest`.

### 2. Start the web console

In a second terminal:

```bash
cd asuka-console
npm install
npm run dev
```

Open `http://localhost:5173/excavations/exc-alder-ridge`. Vite proxies `/api` requests to `http://127.0.0.1:8080`.

### 3. Verify backend and console tests

```bash
./mvnw verify
cd asuka-console && npm run lint && npm run test && npm run build
```

### Optional investigative AI agent

All reasoning, persistence, import/export, and workbench workflows run 100% offline with no API key. When configured, the optional investigative agent drawer uses typed, read-only Relate context tools (`inspect_graph_schema`, `explain_chronology`, `trace_evidence`, `find_related_evidence`, `compare_interpretations`, `identify_missing_evidence`, `query_excavation_graph`), in-memory deterministic counterfactuals (`evaluate_counterfactual`), and `PROPOSED`-only claim drafts anchored to exact `FieldNote` quotes (`draft_evidence_proposal`):

```bash
export ASUKA_AI_PROVIDER=openai
export OPENAI_API_KEY=your-key
export OPENAI_BASE_URL=https://api.openai.com/v1
./mvnw -pl asuka-app spring-boot:run
```

## Where the data lives

- **Committed persistent Relate directory store:** `data/excavation-store/` (contains the seeded Alder Ridge excavation `exc-alder-ridge`, 8 contexts, 4 field notes, 4 finds, 3 dated samples, 8 stratigraphic relation claims, 3 association claims, 2 competing interpretations, and the baseline `AnalysisRun`; configurable via `ASUKA_STORE_PATH`).
- **Canonical demonstration fixture:** `fixtures/alder-ridge/excavation.json` (CC0-1.0), used for deterministic seeding via `ASUKA_SEED_FIXTURE=fixtures/alder-ridge/excavation.json`.
- **Import and export:** Excavations can be created in the workbench (`/excavations`), imported in the console (`/imports`) or via `POST /api/imports/phaser` (JSON) and `POST /api/imports/hmdp` (ZIP), and exported to OxCal CQL via `GET /api/excavations/{id}/export/oxcal` (`R_Date` is emitted only when both `labCode` and `rawMeasurement` are present).
