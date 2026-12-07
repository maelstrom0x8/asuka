# ASUKA
![Asuka](./asuka.svg)

Local-first archaeological stratigraphy and chronological reasoning engine built on embedded Relate, Java 25, and React.

## Use case

Archaeological excavations combine two kinds of evidence that are recorded separately and often contradict each other: stratigraphic relationships observed in the trench (such as one deposit sealing or cutting another) and absolute dating measurements (such as calibrated radiocarbon ranges or numismatic typology).

When a new lab date or stratigraphic observation creates a chronological contradiction, archaeologists need to know three things:

1. Which minimal set of claims actually causes the contradiction, and what the original field notes say about those contexts.
2. Which competing site interpretations remain consistent with the accepted evidence, which are ruled out, and which are already entailed.
3. Which undated find or contested claim will eliminate the most competing interpretations next.

Asuka models excavation contexts, lifecycle events (`FORMATION`, `USE`, `CLOSURE`), field notes, finds, dated samples, stratigraphic and association claims, and competing interpretations in a connected graph. It translates accepted constraints into a Simple Temporal Network (STN), computes tightest implied date windows via all-pairs shortest paths, extracts inclusion-minimal conflicts (QuickXplain with bounded global-minimum certification and Bellman-Ford negative-cycle witnesses), evaluates competing interpretations, and ranks next investigations using counterfactual STN feasibility.

Immutable source records (`FieldNote`, `Find`, `DatedSample`) stay strictly separated from reviewable assertions (`RelationClaim`, `AssociationClaim`) and derived analysis outputs (`AnalysisRun`, `ImpliedBound`, `ConflictSet`, `InvestigationCandidate`). Marking a sample association as `SUSPECTED_INTRUSIVE` or `SUSPECTED_RESIDUAL` detaches its temporal constraint from the solver without deleting the find, the measurement, or its provenance.

## How it uses Relate

- **Mode:** directory (`./data/excavation-store`, configurable via `ASUKA_STORE_PATH`)
- **Why this mode:** Archaeological excavations are edited incrementally over long sessions and require ACID transactions, crash-safe write-ahead logging, checkpointing, and append-only revision history. Directory mode runs embedded inside the single Java process via `ai.relatedb:relate:1.5.0` with no external database server, supports crash-safe persistence across restarts, and enforces single-writer transaction discipline.
- **What the graph models:**
  - **Primary evidence and stratigraphy:** `Excavation`, `Context`, `LifecycleEvent`, `FieldNote`, `Find`, and `DatedSample`, connected by `HAS_CONTEXT`, `HAS_EVENT`, `HAS_NOTE`, `CONTAINS_FIND`, and `HAS_SAMPLE`.
  - **Reviewable assertions with provenance:** `RelationClaim` (`FROM_CONTEXT`, `TO_CONTEXT`, `CITES_NOTE`) and `AssociationClaim` (`HAS_ASSOCIATION`, `CONSTRAINS_EVENT`, `CITES_NOTE`), plus `Interpretation` nodes (`ASSUMES_RELATION`, `ASSUMES_ASSOCIATION`).
  - **Append-only analysis history:** Each recomputation persists a new immutable `AnalysisRun` node (`SUPERSEDES` the prior run) with a SHA-256 input fingerprint, `ImpliedBound` nodes (`COMPUTED_BOUND`, `FOR_EVENT`), `ConflictSet` nodes (`FOUND_CONFLICT`, `INVOLVES_RELATION`, `INVOLVES_ASSOCIATION`, with stored negative-cycle witnesses), `EVALUATED` interpretation outcomes, and `InvestigationCandidate` rankings (`RANKED_NEXT`, `TARGETS`).
  - **Connected queries in practice:** Cross-run bound diffs compare `ImpliedBound` nodes across `SUPERSEDES` edges; 2-hop conflict neighborhood traversal expands from a `ConflictSet` through its involved claims and contexts to surface relevant `FieldNote` observations (such as bioturbation or root disturbance near an intrusive find); and `GET /api/excavations/{id}/contexts/{contextId}/trace` traces any context's latest derived bounds backward through accepted claims to exact `FieldNote` quotes and `DatedSample` lab records.

## Architecture

| Module | Stack | Responsibility |
| :--- | :--- | :--- |
| `asuka-core` | Java 25, zero runtime dependencies | Immutable domain records, checked temporal arithmetic, STN builder, Bellman-Ford solver, Johnson APSP bounds, transitive reduction, QuickXplain conflict extraction, interpretation evaluator, and counterfactual next-investigation ranker |
| `asuka-app` | Java 25, Spring Boot 4.2.0, embedded Relate 1.5.0 | Relate persistence and run history, HMDP and Phaser JSON importers, OxCal CQL exporter, local HTTP/JSON API, and optional guarded investigative AI agent |
| `asuka-console` | React 19, TypeScript, Vite 8, ELK, D3, Three.js | Interactive excavation workbench with Harris Matrix visualization, Evidence Chain inspector, conflict spotlight, interpretation evaluator, multi-interval sample date entry, revision history, and agent drawer |

## Setup and run

### Prerequisites

- JDK 25
- Node.js 20.12+ and npm

### 1. Verify the backend build and tests

```bash
./mvnw verify
```

### 2. Start the backend API and embedded Relate store

To start with the bundled Alder Ridge demonstration excavation seeded deterministically into `./data/excavation-store` (idempotent if already seeded):

```bash
ASUKA_SEED_FIXTURE=fixtures/alder-ridge/excavation.json ./mvnw -pl asuka-app spring-boot:run
```

To start with an empty store instead, omit `ASUKA_SEED_FIXTURE`:

```bash
./mvnw -pl asuka-app spring-boot:run
```

The API binds to `127.0.0.1:8080` by default (override with `SERVER_ADDRESS` and `PORT`) and opens the Relate directory store at `./data/excavation-store` (override with `ASUKA_STORE_PATH`).

### 3. Start the web console

In a second terminal:

```bash
cd asuka-console
npm install
npm run dev
```

Open `http://localhost:5173`. Vite proxies `/api` requests to `http://localhost:8080`.

### 4. Verify the console

```bash
cd asuka-console
npm run lint
npm run test
npm run build
```

### Optional investigative AI agent

All reasoning, persistence, import/export, and workbench workflows run offline with no API key. When configured, the optional investigative agent drawer uses typed, read-only Relate context tools (`inspect_graph_schema`, `explain_chronology`, `trace_evidence`, `find_related_evidence`, `compare_interpretations`, `identify_missing_evidence`, `query_excavation_graph`), in-memory deterministic counterfactuals (`evaluate_counterfactual`), and `PROPOSED`-only claim drafts anchored to exact `FieldNote` quotes (`draft_evidence_proposal`):

```bash
export ASUKA_AI_PROVIDER=openai
export OPENAI_API_KEY=your-key
export OPENAI_BASE_URL=https://api.openai.com/v1
./mvnw -pl asuka-app spring-boot:run
```

## Where the data lives

- Persistent embedded Relate directory store: `./data/excavation-store` (created automatically on first run, or configured via `ASUKA_STORE_PATH`).
- Canonical demonstration fixture: `fixtures/alder-ridge/excavation.json` (CC0-1.0), seeded deterministically with `ASUKA_SEED_FIXTURE=fixtures/alder-ridge/excavation.json`.
- Excavations can be created directly in the workbench (`/excavations`), imported via the console (`/imports`), or uploaded via `POST /api/imports/phaser` (JSON) and `POST /api/imports/hmdp` (ZIP).
- Valid, feasible excavations can be exported to OxCal CQL via `GET /api/excavations/{id}/export/oxcal` (`R_Date` is emitted only when both `labCode` and `rawMeasurement` are present).
