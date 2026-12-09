import type {
  AssociationRole,
  ClaimStatus,
  ConflictKind,
  ConflictMinimality,
  InterpretationStatus,
  LifecycleStage,
  RelationType,
} from '../api/types';

export function formatAssociationRole(role: AssociationRole): string {
  switch (role) {
    case 'PRIMARY_DEPOSITION':
      return 'Primary deposition';
    case 'CONSTRUCTION_MATERIAL':
      return 'Construction material';
    case 'USE_PHASE_DEPOSIT':
      return 'In-situ deposit';
    case 'SEALING_HORIZON':
      return 'Sealing horizon';
    case 'SUSPECTED_INTRUSIVE':
      return 'Suspected intrusive';
    case 'SUSPECTED_RESIDUAL':
      return 'Suspected residual';
    case 'REJECTED':
      return 'Rejected';
  }
}

export function formatClaimStatus(status: ClaimStatus): string {
  switch (status) {
    case 'ACCEPTED':
      return 'Accepted';
    case 'PROPOSED':
      return 'Proposed';
    case 'DISPUTED':
      return 'Disputed';
    case 'REJECTED':
      return 'Rejected';
  }
}

export function formatRelationType(type: RelationType): string {
  switch (type) {
    case 'ABOVE':
      return 'Above';
    case 'CUTS':
      return 'Cuts';
    case 'FILLS':
      return 'Fills';
    case 'SEALS':
      return 'Seals';
    case 'ABUTS':
      return 'Abuts';
    case 'CONTEMPORARY_WITH':
      return 'Contemporary with';
    case 'EQUIVALENT_INTERVAL':
      return 'Equivalent to';
    case 'CORRELATES_WITH':
      return 'Correlates with';
  }
}

export function formatInterpretationStatus(status: InterpretationStatus): string {
  switch (status) {
    case 'CONSISTENT_WITH_EVIDENCE':
      return 'Supported';
    case 'INCONSISTENT_WITH_EVIDENCE':
      return 'Ruled out';
    case 'ENTAILED_BY_ACCEPTED_CONSTRAINTS':
      return 'Confirmed by evidence';
  }
}

export function formatConflictMinimality(minimality: ConflictMinimality): string {
  return minimality === 'GLOBALLY_MINIMUM' ? 'Smallest possible conflict' : 'Minimal conflict';
}

export function formatConflictKind(kind: ConflictKind): string {
  return kind === 'STRATIGRAPHIC_ONLY' ? 'Stratigraphic loop' : 'Dating conflict';
}

export function formatLifecycleStage(stage: LifecycleStage): string {
  switch (stage) {
    case 'FORMATION':
      return 'Formation';
    case 'USE':
      return 'Use phase';
    case 'CLOSURE':
      return 'Closure';
  }
}

export function formatObservationStatus(status: string): string {
  switch (status) {
    case 'DIRECTLY_CITED':
      return 'Cited';
    case 'CONTEXT_ONLY':
      return 'Context note';
    default:
      return 'Field note';
  }
}

export function formatSampleAdmissibility(status: string): string {
  return status === 'ADMISSIBLE' ? 'Active date' : 'Reference only';
}

export function formatAgentStep(toolName: string): string {
  switch (toolName) {
    case 'inspect_graph_schema':
      return 'Reviewed site record structure';
    case 'explain_chronology':
      return 'Traced chronological range to supporting evidence';
    case 'trace_evidence':
      return 'Verified supporting field notes and lab records';
    case 'find_related_evidence':
      return 'Checked neighboring stratigraphic contexts';
    case 'compare_interpretations':
      return 'Compared competing site interpretations';
    case 'identify_missing_evidence':
      return 'Checked undated finds and contested relations';
    case 'query_excavation_graph':
      return 'Reviewed stratigraphic sequence and contexts';
    case 'search_field_notes':
      return 'Examined trench field notes';
    case 'evaluate_counterfactual':
      return 'Simulated alternative chronological classification';
    case 'draft_evidence_proposal':
      return 'Drafted proposed stratigraphic relation';
    case 'offline_deterministic_summary':
      return 'Compiled site status from recorded evidence';
    default:
      return 'Inspected excavation evidence';
  }
}

