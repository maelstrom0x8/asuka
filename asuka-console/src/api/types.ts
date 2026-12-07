export type LifecycleStage = 'FORMATION' | 'USE' | 'CLOSURE';
export type UseLifecycleMode = 'INTERVAL' | 'INSTANTANEOUS' | 'ABSENT';
export type ClaimStatus = 'PROPOSED' | 'ACCEPTED' | 'DISPUTED' | 'REJECTED';
export type ConfidenceLevel = 'HIGH' | 'MEDIUM' | 'LOW';
export type RelationType =
  | 'ABOVE'
  | 'CUTS'
  | 'FILLS'
  | 'SEALS'
  | 'EQUIVALENT_INTERVAL'
  | 'CONTEMPORARY_WITH'
  | 'CORRELATES_WITH'
  | 'ABUTS';
export type AssociationRole =
  | 'PRIMARY_DEPOSITION'
  | 'CONSTRUCTION_MATERIAL'
  | 'USE_PHASE_DEPOSIT'
  | 'SEALING_HORIZON'
  | 'SUSPECTED_INTRUSIVE'
  | 'SUSPECTED_RESIDUAL'
  | 'REJECTED';
export type ConstraintType = 'TPQ' | 'TAQ' | 'CONTAINED_WITHIN' | 'NONE';
export type SourceKind = 'LIFECYCLE_INVARIANT' | 'RELATION_CLAIM' | 'ASSOCIATION_CLAIM';
export type ConflictMinimality = 'ONE_MINIMAL' | 'GLOBALLY_MINIMUM';
export type ConflictKind = 'STRATIGRAPHIC_ONLY' | 'CHRONOLOGICAL_CONFLICT';
export type InterpretationStatus =
  | 'CONSISTENT_WITH_EVIDENCE'
  | 'INCONSISTENT_WITH_EVIDENCE'
  | 'ENTAILED_BY_ACCEPTED_CONSTRAINTS';
export type InvestigationActionType = 'DATE_UNDATED_FIND' | 'REVERIFY_CONTESTED_CLAIM';

export interface ExcavationRecord {
  id: string;
  name: string;
  siteCode: string;
  sourceFormat: string;
  license: string;
}

export interface ContextRecord {
  id: string;
  code: string;
  trench: string;
  contextType: string;
  description: string;
  useLifecycleMode?: UseLifecycleMode;
}

export interface FieldNoteRecord {
  id: string;
  contextId: string;
  author: string;
  recordedAt: string;
  text: string;
}

export interface FindRecord {
  id: string;
  contextId: string;
  code: string;
  material: string;
  isDatable: boolean;
  notes: string;
}

export interface CalibratedInterval {
  earliest: number;
  latest: number;
  probability: number;
}

export interface DatedSampleRecord {
  id: string;
  findId: string;
  labCode: string | null;
  rawMeasurement: string | null;
  calibrationCurve: string | null;
  calibrationMethod: string;
  confidenceLevel: number;
  calibratedIntervals: CalibratedInterval[];
  hullEarliest: number;
  hullLatest: number;
  isConservativeHull: boolean;
}

export interface RelationClaimRecord {
  id: string;
  fromContextId: string;
  toContextId: string;
  relationType: RelationType;
  status: ClaimStatus;
  confidence: ConfidenceLevel;
  noteId: string | null;
  sourceQuote: string;
  recordedBy: string;
}

export interface AssociationClaimRecord {
  id: string;
  sampleId: string;
  contextId: string;
  stage: LifecycleStage;
  associationRole: AssociationRole;
  constraintType: ConstraintType;
  status: ClaimStatus;
  confidence: ConfidenceLevel;
  noteId: string | null;
  sourceQuote: string;
  recordedBy: string;
  previousActiveRole?: AssociationRole | null;
}

export interface InterpretationRecord {
  id: string;
  name: string;
  summary: string;
  hypothesisGroup: string;
  assumedRelationIds: string[];
  assumedAssociationIds: string[];
}

export interface PrecedenceEdge {
  fromContextId: string;
  toContextId: string;
}

export interface ProvenanceRef {
  sourceNodeId: string;
  sourceKind: SourceKind;
  ruleId: string;
}

export interface ImpliedBound {
  contextId: string;
  stage: LifecycleStage;
  earliestStart: number;
  latestStart: number;
  earliestEnd: number;
  latestEnd: number;
  widthYears: number;
}

export interface ConflictWitnessEdge {
  fromVertex: string;
  toVertex: string;
  weight: number;
  provenance: ProvenanceRef;
}

export interface ConflictSet {
  id: string;
  minimality: ConflictMinimality;
  kind: ConflictKind;
  involvedClaims: ProvenanceRef[];
  summary: string;
  witnessCycle?: ConflictWitnessEdge[];
}

export interface InterpretationOutcome {
  interpretationId: string;
  status: InterpretationStatus;
  conflictSet: ConflictSet | null;
  impliedBounds: ImpliedBound[];
}

export interface OutcomeBranch {
  label: string;
  rangeStart: number | null;
  rangeEnd: number | null;
  eliminatedInterpretationIds: string[];
  survivingInterpretationIds: string[];
}

export interface InvestigationCandidate {
  targetId: string;
  targetLabel: string;
  actionType: InvestigationActionType;
  minEliminated: number;
  avgEliminated: number;
  weightedInfoGain: number | null;
  decisionTree: OutcomeBranch[];
}

export interface AnalysisRunSummary {
  id: string;
  excavationId: string;
  createdAt: string;
  triggerDescription: string;
  isFeasible: boolean;
  algorithmVersion: string;
  supersedesRunId: string | null;
  inputFingerprint?: string;
}

export interface AnalysisRunResult {
  run: AnalysisRunSummary;
  impliedBounds: ImpliedBound[];
  conflictSet: ConflictSet | null;
  interpretationOutcomes: InterpretationOutcome[];
  rankedInvestigations: InvestigationCandidate[];
}

export interface ExcavationWorkspace {
  excavation: ExcavationRecord;
  contexts: ContextRecord[];
  fieldNotes: FieldNoteRecord[];
  finds: FindRecord[];
  datedSamples: DatedSampleRecord[];
  relationClaims: RelationClaimRecord[];
  associationClaims: AssociationClaimRecord[];
  interpretations: InterpretationRecord[];
  reducedMatrixEdges: PrecedenceEdge[];
  latestAnalysis: AnalysisRunResult;
  runHistory: AnalysisRunSummary[];
  agentOnline: boolean;
}

export interface BoundDiffRow {
  contextCode: string;
  trench: string;
  stage: LifecycleStage;
  beforeEarliestStart: number;
  beforeLatestEnd: number;
  afterEarliestStart: number;
  afterLatestEnd: number;
  yearsTightened: number;
}

export interface ConflictNoteHit {
  contextCode: string;
  trench: string;
  noteId: string;
  noteText: string;
}

export interface QueryResult {
  columns: string[];
  rows: unknown[][];
  truncated: boolean;
}

export interface AgentResponse {
  online: boolean;
  mode: string;
  answer: string;
  toolsUsed: string[];
  referencedNotes: ConflictNoteHit[];
}

export type EpistemicLayer =
  | 'OBSERVATION'
  | 'CONTEXTUAL_OBSERVATION'
  | 'ACCEPTED_ASSERTION'
  | 'PROPOSED_ASSERTION'
  | 'DISPUTED_ASSERTION'
  | 'REJECTED_ASSERTION'
  | 'LAB_RECORD'
  | 'INTERPRETATION'
  | 'DERIVED_COMPUTATION';

export interface EvidenceItem {
  entityId: string;
  entityType: string;
  layer: EpistemicLayer;
  relationshipPath: string;
  status: string;
  confidence: string;
  summary: string;
  sourceQuote: string;
  noteId: string;
}

export interface BoundPathStep {
  fromTimePoint: string;
  toTimePoint: string;
  edgeWeight: number;
  source: EvidenceItem;
}

export interface BoundPath {
  boundName: string;
  fromTimePoint: string;
  toTimePoint: string;
  pathWeight: number;
  steps: BoundPathStep[];
}

export interface ChronologyExplanationBundle {
  excavationId: string;
  contextId: string;
  contextCode: string;
  runId: string;
  algorithmVersion: string;
  isFeasible: boolean;
  bounds: ImpliedBound[];
  boundPaths: BoundPath[];
  constrainingClaims: EvidenceItem[];
  supportingObservations: EvidenceItem[];
  laboratoryRecords: EvidenceItem[];
  uncertainties: string[];
}

export interface AddSampleDatePayload {
  sampleId?: string;
  labCode: string | null;
  rawMeasurement: string | null;
  calibrationCurve: string | null;
  calibrationMethod: string;
  confidenceLevel: number;
  calibratedIntervals: CalibratedInterval[];
  hullEarliest: number;
  hullLatest: number;
  isConservativeHull: boolean;
  contextId: string;
  stage: LifecycleStage;
  associationRole: AssociationRole;
  constraintType: ConstraintType;
  noteId: string | null;
  sourceQuote: string;
  recordedBy: string;
}

