# ASUKA
![Asuka](./asuka.svg)

Local-first archaeological stratigraphy and chronological reasoning engine built on Relate.

## Use case

Archaeological excavations record two separate kinds of evidence that often contradict each other: stratigraphic relationships observed in the trench (such as one deposit sealing or cutting another) and absolute dating measurements (such as calibrated radiocarbon ranges or coin typology).

Asuka connects primary field observations (`FieldNote`, `Find`, `DatedSample`), human-reviewed assertions (`RelationClaim`, `AssociationClaim`), competing site theories (`Interpretation`), and saved analysis results (`AnalysisRun`, `ImpliedBound`, `ConflictSet`, `InvestigationCandidate`) in one graph. When a new date or stratigraphic observation creates a contradiction, Asuka helps archaeologists answer three questions:

1. Which minimal set of claims causes the contradiction, and what do the original field notes say about those contexts?
2. Which competing site interpretations remain consistent with the accepted evidence, and which are ruled out?
3. Which undated find or contested claim will separate the surviving interpretations best?

Accepted constraints are solved with a Simple Temporal Network (STN) to compute tightest implied date windows, isolate minimal conflicts (QuickXplain + Bellman-Ford negative-cycle witnesses), trace bounds back to source quotes and lab records, and rank next investigations by counterfactual feasibility. Marking a sample association as intrusive or residual detaches its constraint from the solver without deleting the find or its measurement.

## How it uses Relate

- **Mode:** directory
- **Why this mode:** Excavation records evolve incrementally across long sessions and need ACID transactions, crash-safe write-ahead logging, checkpointing, and append-only revision history. Directory mode runs embedded in-process (`ai.relatedb:relate:1.5.0`) with no external database server and enforces single-writer transaction discipline.
- **What the graph models:**
  - **Field evidence:** `Excavation`, `Context`, `LifecycleEvent`, `FieldNote`, `Find`, and `DatedSample` (`HAS_CONTEXT`, `HAS_EVENT`, `HAS_NOTE`, `CONTAINS_FIND`, `HAS_SAMPLE`).
  - **Assertions and interpretations:** `RelationClaim` (`FROM_CONTEXT`, `TO_CONTEXT`, `CITES_NOTE`), `AssociationClaim` (`HAS_ASSOCIATION`, `CONSTRAINS_EVENT`, `CITES_NOTE`), and `Interpretation` (`ASSUMES_RELATION`, `ASSUMES_ASSOCIATION`).
  - **Analysis history:** Append-only `AnalysisRun` nodes (`SUPERSEDES` prior runs) storing `ImpliedBound`, `ConflictSet`, `EVALUATED` interpretation outcomes, and `InvestigationCandidate` rankings.
  - **Connected queries:** Cross-run bound diffs across `SUPERSEDES` edges, 2-hop conflict neighborhood note expansion, and full evidence-chain tracing (`GET /api/excavations/{id}/contexts/{contextId}/trace`) backing both the UI and the AI agent's read-only graph tools.

## Setup and run

### Prerequisites

- JDK 25
- Node.js 20.12+ and npm
- An OpenAI API key for the AI agent (core temporal reasoning and UI also work offline without one)

### 1. Start the backend

The repository includes a pre-seeded store at `data/excavation-store/` containing the Alder Ridge excavation and its baseline analysis run. Configure the AI agent and start the API:

```bash
export ASUKA_AI_PROVIDER=openai
export OPENAI_API_KEY=your-key
export OPENAI_BASE_URL=https://api.openai.com/v1
./mvnw -pl asuka-app spring-boot:run
```

The API listens on `127.0.0.1:8080` by default (`SERVER_ADDRESS`, `PORT`, and `ASUKA_STORE_PATH` are configurable). The AI agent reads the graph through bounded read-only tools, evaluates counterfactuals in memory, and writes claim drafts strictly as `PROPOSED` for human review.

To reset and re-seed the store from the Alder Ridge fixture:

```bash
rm -rf data/excavation-store
ASUKA_SEED_FIXTURE=fixtures/alder-ridge/excavation.json ./mvnw -pl asuka-app spring-boot:run
```

Prebuilt Linux native binaries (`linux-amd64`, `linux-arm64`) are published under GitHub Releases, and a multi-arch container image is available at `ghcr.io/maelstrom0x8/asuka:latest`.

### 2. Start the web console

In a second terminal:

```bash
cd asuka-console
npm install
npm run dev
```

Open `http://localhost:5173/excavations/exc-alder-ridge`.

### 3. Run tests

```bash
./mvnw verify
cd asuka-console && npm run lint && npm run test && npm run build
```

## Where the data lives

- **Persistent store (committed in this repo):** `data/excavation-store/` (seeded with `exc-alder-ridge`: 8 contexts, 4 field notes, 4 finds, 3 dated samples, 8 relation claims, 3 association claims, 2 competing interpretations, and the baseline `AnalysisRun`).
- **Source fixture:** `fixtures/alder-ridge/excavation.json` (CC0-1.0).
- **Import and export:** Create excavations in `/excavations`, import Phaser JSON (`POST /api/imports/phaser`) or HMDP ZIP (`POST /api/imports/hmdp`) in `/imports`, and export conflict-free chronologies to OxCal CQL (`GET /api/excavations/{id}/export/oxcal`).
