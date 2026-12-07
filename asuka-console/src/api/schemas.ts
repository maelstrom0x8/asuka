import type {
  AgentResponse,
  AnalysisRunResult,
  AnalysisRunSummary,
  AssociationClaimRecord,
  AssociationRole,
  BoundDiffRow,
  BoundPath,
  BoundPathStep,
  CalibratedInterval,
  ChronologyExplanationBundle,
  ClaimStatus,
  ConfidenceLevel,
  ConflictKind,
  ConflictMinimality,
  ConflictNoteHit,
  ConflictSet,
  ConflictWitnessEdge,
  ConstraintType,
  ContextRecord,
  DatedSampleRecord,
  EpistemicLayer,
  EvidenceItem,
  ExcavationRecord,
  ExcavationWorkspace,
  FieldNoteRecord,
  FindRecord,
  ImpliedBound,
  InterpretationOutcome,
  InterpretationRecord,
  InterpretationStatus,
  InvestigationActionType,
  InvestigationCandidate,
  LifecycleStage,
  OutcomeBranch,
  PrecedenceEdge,
  ProvenanceRef,
  QueryResult,
  RelationClaimRecord,
  RelationType,
  SourceKind,
  UseLifecycleMode,
} from './types';

export class ApiError extends Error {
  readonly status: number;
  readonly title: string;
  readonly detail: string;

  constructor(status: number, title: string, detail: string) {
    super(detail || title);
    this.name = 'ApiError';
    this.status = status;
    this.title = title;
    this.detail = detail;
  }
}

function asObject(value: unknown, label: string): Record<string, unknown> {
  if (typeof value !== 'object' || value === null || Array.isArray(value)) {
    throw new ApiError(500, 'Malformed Response', `Expected object for ${label}`);
  }
  return value as Record<string, unknown>;
}

function asArray(value: unknown, label: string): unknown[] {
  if (!Array.isArray(value)) {
    throw new ApiError(500, 'Malformed Response', `Expected array for ${label}`);
  }
  return value;
}

function asString(value: unknown, label: string): string {
  if (typeof value !== 'string') {
    throw new ApiError(500, 'Malformed Response', `Expected string for ${label}`);
  }
  return value;
}

function asOptionalString(value: unknown): string | null {
  if (value === null || value === undefined) return null;
  if (typeof value === 'string') return value;
  throw new ApiError(500, 'Malformed Response', 'Expected optional string');
}

function asNumber(value: unknown, label: string): number {
  if (typeof value !== 'number' || !Number.isFinite(value)) {
    throw new ApiError(500, 'Malformed Response', `Expected number for ${label}`);
  }
  return value;
}

function asOptionalNumber(value: unknown): number | null {
  if (value === null || value === undefined) return null;
  if (typeof value === 'number' && Number.isFinite(value)) return value;
  throw new ApiError(500, 'Malformed Response', 'Expected optional number');
}

function asBoolean(value: unknown, label: string): boolean {
  if (typeof value !== 'boolean') {
    throw new ApiError(500, 'Malformed Response', `Expected boolean for ${label}`);
  }
  return value;
}

function asEnum<T extends string>(value: unknown, allowed: readonly T[], label: string): T {
  const s = asString(value, label);
  if ((allowed as readonly string[]).includes(s)) {
    return s as T;
  }
  throw new ApiError(500, 'Malformed Response', `Unexpected enum value '${s}' for ${label}`);
}

const STAGES: readonly LifecycleStage[] = ['FORMATION', 'USE', 'CLOSURE'];
const USE_LIFECYCLE_MODES: readonly UseLifecycleMode[] = ['INTERVAL', 'INSTANTANEOUS', 'ABSENT'];
const STATUSES: readonly ClaimStatus[] = ['PROPOSED', 'ACCEPTED', 'DISPUTED', 'REJECTED'];
const CONFIDENCES: readonly ConfidenceLevel[] = ['HIGH', 'MEDIUM', 'LOW'];
const RELATIONS: readonly RelationType[] = [
  'ABOVE',
  'CUTS',
  'FILLS',
  'SEALS',
  'EQUIVALENT_INTERVAL',
  'CONTEMPORARY_WITH',
  'CORRELATES_WITH',
  'ABUTS',
];
const ROLES: readonly AssociationRole[] = [
  'PRIMARY_DEPOSITION',
  'CONSTRUCTION_MATERIAL',
  'USE_PHASE_DEPOSIT',
  'SEALING_HORIZON',
  'SUSPECTED_INTRUSIVE',
  'SUSPECTED_RESIDUAL',
  'REJECTED',
];
const CONSTRAINTS: readonly ConstraintType[] = ['TPQ', 'TAQ', 'CONTAINED_WITHIN', 'NONE'];
const SOURCE_KINDS: readonly SourceKind[] = ['LIFECYCLE_INVARIANT', 'RELATION_CLAIM', 'ASSOCIATION_CLAIM'];
const MINIMALITIES: readonly ConflictMinimality[] = ['ONE_MINIMAL', 'GLOBALLY_MINIMUM'];
const CONFLICT_KINDS: readonly ConflictKind[] = ['STRATIGRAPHIC_ONLY', 'CHRONOLOGICAL_CONFLICT'];
const INTERP_STATUSES: readonly InterpretationStatus[] = [
  'CONSISTENT_WITH_EVIDENCE',
  'INCONSISTENT_WITH_EVIDENCE',
  'ENTAILED_BY_ACCEPTED_CONSTRAINTS',
];
const ACTION_TYPES: readonly InvestigationActionType[] = ['DATE_UNDATED_FIND', 'REVERIFY_CONTESTED_CLAIM'];
const EPISTEMIC_LAYERS: readonly EpistemicLayer[] = [
  'OBSERVATION',
  'CONTEXTUAL_OBSERVATION',
  'ACCEPTED_ASSERTION',
  'PROPOSED_ASSERTION',
  'DISPUTED_ASSERTION',
  'REJECTED_ASSERTION',
  'LAB_RECORD',
  'INTERPRETATION',
  'DERIVED_COMPUTATION',
];

export function parseProblemDetail(status: number, body: unknown): ApiError {
  if (typeof body === 'object' && body !== null && !Array.isArray(body)) {
    const o = body as Record<string, unknown>;
    const title = typeof o.title === 'string' ? o.title : `HTTP ${status}`;
    const detail = typeof o.detail === 'string' ? o.detail : title;
    return new ApiError(status, title, detail);
  }
  return new ApiError(status, `HTTP ${status}`, `Request failed with status ${status}`);
}

export function parseExcavationRecord(raw: unknown): ExcavationRecord {
  const o = asObject(raw, 'ExcavationRecord');
  return {
    id: asString(o.id, 'excavation.id'),
    name: asString(o.name, 'excavation.name'),
    siteCode: asString(o.siteCode, 'excavation.siteCode'),
    sourceFormat: asString(o.sourceFormat, 'excavation.sourceFormat'),
    license: asString(o.license, 'excavation.license'),
  };
}

export function parseExcavationList(raw: unknown): ExcavationRecord[] {
  return asArray(raw, 'excavations').map(parseExcavationRecord);
}

function parseContext(raw: unknown): ContextRecord {
  const o = asObject(raw, 'Context');
  const rawMode = asOptionalString(o.useLifecycleMode);
  return {
    id: asString(o.id, 'context.id'),
    code: asString(o.code, 'context.code'),
    trench: asString(o.trench, 'context.trench'),
    contextType: asString(o.contextType, 'context.contextType'),
    description: asString(o.description, 'context.description'),
    useLifecycleMode: rawMode ? asEnum(rawMode, USE_LIFECYCLE_MODES, 'context.useLifecycleMode') : 'INTERVAL',
  };
}

export function parseFieldNote(raw: unknown): FieldNoteRecord {
  const o = asObject(raw, 'FieldNote');
  return {
    id: asString(o.id, 'note.id'),
    contextId: asString(o.contextId, 'note.contextId'),
    author: asString(o.author, 'note.author'),
    recordedAt: asString(o.recordedAt, 'note.recordedAt'),
    text: asString(o.text, 'note.text'),
  };
}

function parseFind(raw: unknown): FindRecord {
  const o = asObject(raw, 'Find');
  return {
    id: asString(o.id, 'find.id'),
    contextId: asString(o.contextId, 'find.contextId'),
    code: asString(o.code, 'find.code'),
    material: asString(o.material, 'find.material'),
    isDatable: asBoolean(o.isDatable, 'find.isDatable'),
    notes: asString(o.notes, 'find.notes'),
  };
}

function parseInterval(raw: unknown): CalibratedInterval {
  const o = asObject(raw, 'CalibratedInterval');
  return {
    earliest: asNumber(o.earliest, 'interval.earliest'),
    latest: asNumber(o.latest, 'interval.latest'),
    probability: asNumber(o.probability, 'interval.probability'),
  };
}

function parseSample(raw: unknown): DatedSampleRecord {
  const o = asObject(raw, 'DatedSample');
  return {
    id: asString(o.id, 'sample.id'),
    findId: asString(o.findId, 'sample.findId'),
    labCode: asOptionalString(o.labCode),
    rawMeasurement: asOptionalString(o.rawMeasurement),
    calibrationCurve: asOptionalString(o.calibrationCurve),
    calibrationMethod: asString(o.calibrationMethod, 'sample.calibrationMethod'),
    confidenceLevel: asNumber(o.confidenceLevel, 'sample.confidenceLevel'),
    calibratedIntervals: asArray(o.calibratedIntervals, 'sample.calibratedIntervals').map(parseInterval),
    hullEarliest: asNumber(o.hullEarliest, 'sample.hullEarliest'),
    hullLatest: asNumber(o.hullLatest, 'sample.hullLatest'),
    isConservativeHull: asBoolean(o.isConservativeHull, 'sample.isConservativeHull'),
  };
}

function parseRelationClaim(raw: unknown): RelationClaimRecord {
  const o = asObject(raw, 'RelationClaim');
  return {
    id: asString(o.id, 'rel.id'),
    fromContextId: asString(o.fromContextId, 'rel.fromContextId'),
    toContextId: asString(o.toContextId, 'rel.toContextId'),
    relationType: asEnum(o.relationType, RELATIONS, 'rel.relationType'),
    status: asEnum(o.status, STATUSES, 'rel.status'),
    confidence: asEnum(o.confidence, CONFIDENCES, 'rel.confidence'),
    noteId: asOptionalString(o.noteId),
    sourceQuote: asString(o.sourceQuote, 'rel.sourceQuote'),
    recordedBy: asString(o.recordedBy, 'rel.recordedBy'),
  };
}

function parseAssociationClaim(raw: unknown): AssociationClaimRecord {
  const o = asObject(raw, 'AssociationClaim');
  const prevRoleRaw = asOptionalString(o.previousActiveRole);
  return {
    id: asString(o.id, 'assoc.id'),
    sampleId: asString(o.sampleId, 'assoc.sampleId'),
    contextId: asString(o.contextId, 'assoc.contextId'),
    stage: asEnum(o.stage, STAGES, 'assoc.stage'),
    associationRole: asEnum(o.associationRole, ROLES, 'assoc.associationRole'),
    constraintType: asEnum(o.constraintType, CONSTRAINTS, 'assoc.constraintType'),
    status: asEnum(o.status, STATUSES, 'assoc.status'),
    confidence: asEnum(o.confidence, CONFIDENCES, 'assoc.confidence'),
    noteId: asOptionalString(o.noteId),
    sourceQuote: asString(o.sourceQuote, 'assoc.sourceQuote'),
    recordedBy: asString(o.recordedBy, 'assoc.recordedBy'),
    previousActiveRole: prevRoleRaw ? asEnum(prevRoleRaw, ROLES, 'assoc.previousActiveRole') : null,
  };
}

function parseInterpretation(raw: unknown): InterpretationRecord {
  const o = asObject(raw, 'Interpretation');
  return {
    id: asString(o.id, 'interp.id'),
    name: asString(o.name, 'interp.name'),
    summary: asString(o.summary, 'interp.summary'),
    hypothesisGroup: asString(o.hypothesisGroup, 'interp.hypothesisGroup'),
    assumedRelationIds: asArray(o.assumedRelationIds, 'interp.assumedRelationIds').map((v) =>
      asString(v, 'interp.relId'),
    ),
    assumedAssociationIds: asArray(o.assumedAssociationIds, 'interp.assumedAssociationIds').map((v) =>
      asString(v, 'interp.assocId'),
    ),
  };
}

function parsePrecedenceEdge(raw: unknown): PrecedenceEdge {
  const o = asObject(raw, 'PrecedenceEdge');
  return {
    fromContextId: asString(o.fromContextId, 'edge.fromContextId'),
    toContextId: asString(o.toContextId, 'edge.toContextId'),
  };
}

function parseProvenanceRef(raw: unknown): ProvenanceRef {
  const o = asObject(raw, 'ProvenanceRef');
  return {
    sourceNodeId: asString(o.sourceNodeId, 'prov.sourceNodeId'),
    sourceKind: asEnum(o.sourceKind, SOURCE_KINDS, 'prov.sourceKind'),
    ruleId: asString(o.ruleId, 'prov.ruleId'),
  };
}

function parseImpliedBound(raw: unknown): ImpliedBound {
  const o = asObject(raw, 'ImpliedBound');
  return {
    contextId: asString(o.contextId, 'bound.contextId'),
    stage: asEnum(o.stage, STAGES, 'bound.stage'),
    earliestStart: asNumber(o.earliestStart, 'bound.earliestStart'),
    latestStart: asNumber(o.latestStart, 'bound.latestStart'),
    earliestEnd: asNumber(o.earliestEnd, 'bound.earliestEnd'),
    latestEnd: asNumber(o.latestEnd, 'bound.latestEnd'),
    widthYears: asNumber(o.widthYears, 'bound.widthYears'),
  };
}

function parseWitnessEdge(raw: unknown): ConflictWitnessEdge {
  const o = asObject(raw, 'ConflictWitnessEdge');
  return {
    fromVertex: asString(o.fromVertex, 'witness.fromVertex'),
    toVertex: asString(o.toVertex, 'witness.toVertex'),
    weight: asNumber(o.weight, 'witness.weight'),
    provenance: parseProvenanceRef(o.provenance),
  };
}

function parseConflictSet(raw: unknown): ConflictSet | null {
  if (raw === null || raw === undefined) return null;
  const o = asObject(raw, 'ConflictSet');
  return {
    id: asString(o.id, 'conflict.id'),
    minimality: asEnum(o.minimality, MINIMALITIES, 'conflict.minimality'),
    kind: asEnum(o.kind, CONFLICT_KINDS, 'conflict.kind'),
    involvedClaims: asArray(o.involvedClaims, 'conflict.involvedClaims').map(parseProvenanceRef),
    summary: asString(o.summary, 'conflict.summary'),
    witnessCycle:
      o.witnessCycle === undefined || o.witnessCycle === null
        ? []
        : asArray(o.witnessCycle, 'conflict.witnessCycle').map(parseWitnessEdge),
  };
}

function parseInterpretationOutcome(raw: unknown): InterpretationOutcome {
  const o = asObject(raw, 'InterpretationOutcome');
  return {
    interpretationId: asString(o.interpretationId, 'outcome.interpretationId'),
    status: asEnum(o.status, INTERP_STATUSES, 'outcome.status'),
    conflictSet: parseConflictSet(o.conflictSet),
    impliedBounds: asArray(o.impliedBounds, 'outcome.impliedBounds').map(parseImpliedBound),
  };
}

function parseOutcomeBranch(raw: unknown): OutcomeBranch {
  const o = asObject(raw, 'OutcomeBranch');
  return {
    label: asString(o.label, 'branch.label'),
    rangeStart: asOptionalNumber(o.rangeStart),
    rangeEnd: asOptionalNumber(o.rangeEnd),
    eliminatedInterpretationIds: asArray(o.eliminatedInterpretationIds, 'branch.elim').map((v) =>
      asString(v, 'branch.elimId'),
    ),
    survivingInterpretationIds: asArray(o.survivingInterpretationIds, 'branch.surv').map((v) =>
      asString(v, 'branch.survId'),
    ),
  };
}

function parseInvestigationCandidate(raw: unknown): InvestigationCandidate {
  const o = asObject(raw, 'InvestigationCandidate');
  return {
    targetId: asString(o.targetId, 'inv.targetId'),
    targetLabel: asString(o.targetLabel, 'inv.targetLabel'),
    actionType: asEnum(o.actionType, ACTION_TYPES, 'inv.actionType'),
    minEliminated: asNumber(o.minEliminated, 'inv.minEliminated'),
    avgEliminated: asNumber(o.avgEliminated, 'inv.avgEliminated'),
    weightedInfoGain: asOptionalNumber(o.weightedInfoGain),
    decisionTree: asArray(o.decisionTree, 'inv.decisionTree').map(parseOutcomeBranch),
  };
}

export function parseAnalysisRunSummary(raw: unknown): AnalysisRunSummary {
  const o = asObject(raw, 'AnalysisRunSummary');
  return {
    id: asString(o.id, 'run.id'),
    excavationId: asString(o.excavationId, 'run.excavationId'),
    createdAt: asString(o.createdAt, 'run.createdAt'),
    triggerDescription: asString(o.triggerDescription, 'run.triggerDescription'),
    isFeasible: asBoolean(o.isFeasible, 'run.isFeasible'),
    algorithmVersion: asString(o.algorithmVersion, 'run.algorithmVersion'),
    supersedesRunId: asOptionalString(o.supersedesRunId),
    inputFingerprint: asOptionalString(o.inputFingerprint) ?? undefined,
  };
}

export function parseAnalysisRunResult(raw: unknown): AnalysisRunResult {
  const o = asObject(raw, 'AnalysisRunResult');
  return {
    run: parseAnalysisRunSummary(o.run),
    impliedBounds: asArray(o.impliedBounds, 'analysis.impliedBounds').map(parseImpliedBound),
    conflictSet: parseConflictSet(o.conflictSet),
    interpretationOutcomes: asArray(o.interpretationOutcomes, 'analysis.interpretationOutcomes').map(
      parseInterpretationOutcome,
    ),
    rankedInvestigations: asArray(o.rankedInvestigations, 'analysis.rankedInvestigations').map(
      parseInvestigationCandidate,
    ),
  };
}

export function parseWorkspace(raw: unknown): ExcavationWorkspace {
  const o = asObject(raw, 'ExcavationWorkspace');
  return {
    excavation: parseExcavationRecord(o.excavation),
    contexts: asArray(o.contexts, 'ws.contexts').map(parseContext),
    fieldNotes: asArray(o.fieldNotes, 'ws.fieldNotes').map(parseFieldNote),
    finds: asArray(o.finds, 'ws.finds').map(parseFind),
    datedSamples: asArray(o.datedSamples, 'ws.datedSamples').map(parseSample),
    relationClaims: asArray(o.relationClaims, 'ws.relationClaims').map(parseRelationClaim),
    associationClaims: asArray(o.associationClaims, 'ws.associationClaims').map(parseAssociationClaim),
    interpretations: asArray(o.interpretations, 'ws.interpretations').map(parseInterpretation),
    reducedMatrixEdges: asArray(o.reducedMatrixEdges, 'ws.reducedMatrixEdges').map(parsePrecedenceEdge),
    latestAnalysis: parseAnalysisRunResult(o.latestAnalysis),
    runHistory: asArray(o.runHistory, 'ws.runHistory').map(parseAnalysisRunSummary),
    agentOnline: asBoolean(o.agentOnline, 'ws.agentOnline'),
  };
}

export function parseRunHistory(raw: unknown): AnalysisRunSummary[] {
  return asArray(raw, 'runHistory').map(parseAnalysisRunSummary);
}

export function parseBoundDiffRows(raw: unknown): BoundDiffRow[] {
  return asArray(raw, 'boundDiffs').map((item) => {
    const o = asObject(item, 'BoundDiffRow');
    return {
      contextCode: asString(o.contextCode, 'diff.contextCode'),
      trench: asString(o.trench, 'diff.trench'),
      stage: asEnum(o.stage, STAGES, 'diff.stage'),
      beforeEarliestStart: asNumber(o.beforeEarliestStart, 'diff.beforeEarliestStart'),
      beforeLatestEnd: asNumber(o.beforeLatestEnd, 'diff.beforeLatestEnd'),
      afterEarliestStart: asNumber(o.afterEarliestStart, 'diff.afterEarliestStart'),
      afterLatestEnd: asNumber(o.afterLatestEnd, 'diff.afterLatestEnd'),
      yearsTightened: asNumber(o.yearsTightened, 'diff.yearsTightened'),
    };
  });
}

export function parseConflictNoteHits(raw: unknown): ConflictNoteHit[] {
  return asArray(raw, 'conflictNotes').map((item) => {
    const o = asObject(item, 'ConflictNoteHit');
    return {
      contextCode: asString(o.contextCode, 'hit.contextCode'),
      trench: asString(o.trench, 'hit.trench'),
      noteId: asString(o.noteId, 'hit.noteId'),
      noteText: asString(o.noteText, 'hit.noteText'),
    };
  });
}

export function parseQueryResult(raw: unknown): QueryResult {
  const o = asObject(raw, 'QueryResult');
  return {
    columns: asArray(o.columns, 'query.columns').map((c) => asString(c, 'query.col')),
    rows: asArray(o.rows, 'query.rows').map((r) => asArray(r, 'query.row')),
    truncated: asBoolean(o.truncated, 'query.truncated'),
  };
}

export function parseAgentResponse(raw: unknown): AgentResponse {
  const o = asObject(raw, 'AgentResponse');
  return {
    online: asBoolean(o.online, 'agent.online'),
    mode: asString(o.mode, 'agent.mode'),
    answer: asString(o.answer, 'agent.answer'),
    toolsUsed: asArray(o.toolsUsed, 'agent.toolsUsed').map((t) => asString(t, 'agent.tool')),
    referencedNotes: parseConflictNoteHits(o.referencedNotes),
  };
}

function parseEvidenceItem(raw: unknown): EvidenceItem {
  const o = asObject(raw, 'EvidenceItem');
  return {
    entityId: asString(o.entityId, 'ev.entityId'),
    entityType: asString(o.entityType, 'ev.entityType'),
    layer: asEnum(o.layer, EPISTEMIC_LAYERS, 'ev.layer'),
    relationshipPath: asString(o.relationshipPath, 'ev.relationshipPath'),
    status: asString(o.status, 'ev.status'),
    confidence: asString(o.confidence, 'ev.confidence'),
    summary: asString(o.summary, 'ev.summary'),
    sourceQuote: asString(o.sourceQuote, 'ev.sourceQuote'),
    noteId: asString(o.noteId, 'ev.noteId'),
  };
}

function parseBoundPathStep(raw: unknown): BoundPathStep {
  const o = asObject(raw, 'BoundPathStep');
  return {
    fromTimePoint: asString(o.fromTimePoint, 'path.fromTimePoint'),
    toTimePoint: asString(o.toTimePoint, 'path.toTimePoint'),
    edgeWeight: asNumber(o.edgeWeight, 'path.edgeWeight'),
    source: parseEvidenceItem(o.source),
  };
}

function parseBoundPath(raw: unknown): BoundPath {
  const o = asObject(raw, 'BoundPath');
  return {
    boundName: asString(o.boundName, 'path.boundName'),
    fromTimePoint: asString(o.fromTimePoint, 'path.fromTimePoint'),
    toTimePoint: asString(o.toTimePoint, 'path.toTimePoint'),
    pathWeight: asNumber(o.pathWeight, 'path.pathWeight'),
    steps: asArray(o.steps, 'path.steps').map(parseBoundPathStep),
  };
}

export function parseChronologyExplanation(raw: unknown): ChronologyExplanationBundle {
  const o = asObject(raw, 'ChronologyExplanationBundle');
  return {
    excavationId: asString(o.excavationId, 'trace.excavationId'),
    contextId: asString(o.contextId, 'trace.contextId'),
    contextCode: asString(o.contextCode, 'trace.contextCode'),
    runId: asString(o.runId, 'trace.runId'),
    algorithmVersion: asString(o.algorithmVersion, 'trace.algorithmVersion'),
    isFeasible: asBoolean(o.isFeasible, 'trace.isFeasible'),
    bounds: asArray(o.bounds, 'trace.bounds').map(parseImpliedBound),
    boundPaths: asArray(o.boundPaths, 'trace.boundPaths').map(parseBoundPath),
    constrainingClaims: asArray(o.constrainingClaims, 'trace.constrainingClaims').map(parseEvidenceItem),
    supportingObservations: asArray(o.supportingObservations, 'trace.supportingObservations').map(parseEvidenceItem),
    laboratoryRecords: asArray(o.laboratoryRecords, 'trace.laboratoryRecords').map(parseEvidenceItem),
    uncertainties: asArray(o.uncertainties, 'trace.uncertainties').map((u) => asString(u, 'trace.uncertainty')),
  };
}
