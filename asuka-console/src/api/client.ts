import {
  ApiError,
  parseAgentResponse,
  parseAnalysisRunResult,
  parseBoundDiffRows,
  parseChronologyExplanation,
  parseConflictNoteHits,
  parseExcavationList,
  parseExcavationRecord,
  parseFieldNote,
  parseProblemDetail,
  parseQueryResult,
  parseRunHistory,
  parseWorkspace,
} from './schemas';
import type {
  AddSampleDatePayload,
  AgentResponse,
  AnalysisRunResult,
  AnalysisRunSummary,
  AssociationRole,
  BoundDiffRow,
  ChronologyExplanationBundle,
  ClaimStatus,
  ConflictNoteHit,
  ExcavationRecord,
  ExcavationWorkspace,
  FieldNoteRecord,
  QueryResult,
  RelationType,
} from './types';

async function requestJson<T>(url: string, init: RequestInit, parser: (raw: unknown) => T): Promise<T> {
  const response = await fetch(url, init);
  const text = await response.text();
  let parsed: unknown = null;
  if (text.length > 0) {
    try {
      parsed = JSON.parse(text) as unknown;
    } catch {
      if (!response.ok) {
        throw new ApiError(response.status, `HTTP ${response.status}`, text);
      }
      throw new ApiError(500, 'Malformed Response', 'Server returned invalid JSON');
    }
  }
  if (!response.ok) {
    throw parseProblemDetail(response.status, parsed);
  }
  return parser(parsed);
}

export function listExcavations(): Promise<ExcavationRecord[]> {
  return requestJson('/api/excavations', { method: 'GET' }, parseExcavationList);
}

export function createExcavation(payload: {
  name: string;
  siteCode?: string;
  license?: string;
}): Promise<ExcavationRecord> {
  return requestJson(
    '/api/excavations',
    {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify(payload),
    },
    parseExcavationRecord,
  );
}

export function addExcavationContext(
  excavationId: string,
  payload: { code: string; trench: string; contextType: string; description: string },
): Promise<AnalysisRunResult> {
  return requestJson(
    `/api/excavations/${encodeURIComponent(excavationId)}/contexts`,
    {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify(payload),
    },
    parseAnalysisRunResult,
  );
}

export function addExcavationRelation(
  excavationId: string,
  payload: {
    fromContextId: string;
    toContextId: string;
    relationType: RelationType;
    noteId?: string;
    sourceQuote?: string;
    recordedBy?: string;
  },
): Promise<AnalysisRunResult> {
  return requestJson(
    `/api/excavations/${encodeURIComponent(excavationId)}/relations`,
    {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify(payload),
    },
    parseAnalysisRunResult,
  );
}

export function addExcavationFieldNote(
  excavationId: string,
  payload: { contextId: string; author: string; text: string },
): Promise<FieldNoteRecord> {
  return requestJson(
    `/api/excavations/${encodeURIComponent(excavationId)}/notes`,
    {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify(payload),
    },
    parseFieldNote,
  );
}

export function getExcavationWorkspace(id: string): Promise<ExcavationWorkspace> {
  return requestJson(`/api/excavations/${encodeURIComponent(id)}`, { method: 'GET' }, parseWorkspace);
}

export function updateRelationClaim(claimId: string, status: ClaimStatus): Promise<AnalysisRunResult> {
  return requestJson(
    `/api/claims/relations/${encodeURIComponent(claimId)}`,
    {
      method: 'PATCH',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ status }),
    },
    parseAnalysisRunResult,
  );
}

export function updateAssociationClaim(
  claimId: string,
  status: ClaimStatus,
  associationRole: AssociationRole,
): Promise<AnalysisRunResult> {
  return requestJson(
    `/api/claims/associations/${encodeURIComponent(claimId)}`,
    {
      method: 'PATCH',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ status, associationRole }),
    },
    parseAnalysisRunResult,
  );
}

export function addSampleDate(findId: string, payload: AddSampleDatePayload): Promise<AnalysisRunResult> {
  return requestJson(
    `/api/finds/${encodeURIComponent(findId)}/samples`,
    {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify(payload),
    },
    parseAnalysisRunResult,
  );
}

export function evaluateCounterfactual(
  excavationId: string,
  claimId: string,
  newStatus: ClaimStatus,
  newRole?: AssociationRole,
): Promise<AnalysisRunResult> {
  return requestJson(
    `/api/excavations/${encodeURIComponent(excavationId)}/counterfactual`,
    {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ claimId, newStatus, newRole: newRole ?? null }),
    },
    parseAnalysisRunResult,
  );
}

export function listRunHistory(excavationId: string): Promise<AnalysisRunSummary[]> {
  return requestJson(`/api/excavations/${encodeURIComponent(excavationId)}/runs`, { method: 'GET' }, parseRunHistory);
}

export function getRunDiff(runId: string): Promise<BoundDiffRow[]> {
  return requestJson(`/api/runs/${encodeURIComponent(runId)}/diff`, { method: 'GET' }, parseBoundDiffRows);
}

export function getConflictNotes(conflictSetId: string): Promise<ConflictNoteHit[]> {
  return requestJson(
    `/api/conflicts/${encodeURIComponent(conflictSetId)}/notes`,
    { method: 'GET' },
    parseConflictNoteHits,
  );
}

export function runInspectorCypher(cypher: string, limit: number): Promise<QueryResult> {
  return requestJson(
    '/api/inspector/cypher',
    {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ cypher, params: {}, limit }),
    },
    parseQueryResult,
  );
}

export function importPhaserJson(rawJson: string): Promise<AnalysisRunResult> {
  return requestJson(
    '/api/imports/phaser',
    {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: rawJson,
    },
    parseAnalysisRunResult,
  );
}

export function importHmdpZip(file: File): Promise<AnalysisRunResult> {
  return requestJson(
    '/api/imports/hmdp',
    {
      method: 'POST',
      headers: { 'Content-Type': 'application/zip' },
      body: file,
    },
    parseAnalysisRunResult,
  );
}

export async function exportOxCalCql(excavationId: string): Promise<string> {
  const response = await fetch(`/api/excavations/${encodeURIComponent(excavationId)}/export/oxcal`);
  const text = await response.text();
  if (!response.ok) {
    let parsed: unknown = null;
    try {
      parsed = JSON.parse(text) as unknown;
    } catch {
      throw new ApiError(response.status, `HTTP ${response.status}`, text);
    }
    throw parseProblemDetail(response.status, parsed);
  }
  return text;
}

export function askInvestigativeAgent(excavationId: string, question: string): Promise<AgentResponse> {
  return requestJson(
    `/api/excavations/${encodeURIComponent(excavationId)}/agent/ask`,
    {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ question }),
    },
    parseAgentResponse,
  );
}

export function getContextEvidenceChain(
  excavationId: string,
  contextId: string,
): Promise<ChronologyExplanationBundle> {
  return requestJson(
    `/api/excavations/${encodeURIComponent(excavationId)}/contexts/${encodeURIComponent(contextId)}/trace`,
    { method: 'GET' },
    parseChronologyExplanation,
  );
}
