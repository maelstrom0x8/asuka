import type { ExcavationWorkspace, ImpliedBound } from '../api/types';
import type { DateNotation } from '../preferences';
import type { MatrixEdgeData, MatrixNodeData } from './graphs';

const NEG_INF_THRESHOLD = -1e15;
const POS_INF_THRESHOLD = 1e15;

export function formatYearBound(value: number, notation: DateNotation = 'iso'): string {
  if (value <= NEG_INF_THRESHOLD) return '-inf';
  if (value >= POS_INF_THRESHOLD) return '+inf';
  const rounded = Math.round(value);
  if (notation === 'iso') {
    return String(rounded);
  }
  if (rounded < 0) {
    return notation === 'bc_ad' ? `${Math.abs(rounded)} BC` : `${Math.abs(rounded)} BCE`;
  }
  if (rounded === 0) {
    return '0';
  }
  return notation === 'bc_ad' ? `${rounded} AD` : `${rounded} CE`;
}

export function formatBoundWindow(
  bound: ImpliedBound | undefined,
  notation: DateNotation = 'iso',
): string {
  if (!bound) return 'Unbounded';
  return `[${formatYearBound(bound.earliestStart, notation)}, ${formatYearBound(bound.latestEnd, notation)}]`;
}

export function buildMatrixModel(
  workspace: ExcavationWorkspace,
  notation: DateNotation = 'bce_ce',
): { nodes: MatrixNodeData[]; edges: MatrixEdgeData[] } {
  const formationBounds = new Map<string, ImpliedBound>();
  for (const b of workspace.latestAnalysis.impliedBounds) {
    if (b.stage === 'FORMATION') {
      formationBounds.set(b.contextId, b);
    }
  }

  const conflictClaimIds = new Set<string>(
    workspace.latestAnalysis.conflictSet?.involvedClaims.map((c) => c.sourceNodeId) ?? [],
  );

  const conflictContextIds = new Set<string>();
  for (const rel of workspace.relationClaims) {
    if (conflictClaimIds.has(rel.id)) {
      conflictContextIds.add(rel.fromContextId);
      conflictContextIds.add(rel.toContextId);
    }
  }
  for (const assoc of workspace.associationClaims) {
    if (conflictClaimIds.has(assoc.id)) {
      conflictContextIds.add(assoc.contextId);
    }
  }

  const hullSampleIds = new Set(
    workspace.datedSamples.filter((s) => s.isConservativeHull).map((s) => s.id),
  );
  const hullContextIds = new Set(
    workspace.associationClaims
      .filter((a) => a.status === 'ACCEPTED' && hullSampleIds.has(a.sampleId))
      .map((a) => a.contextId),
  );

  const nodes: MatrixNodeData[] = workspace.contexts.map((ctx) => ({
    id: ctx.id,
    code: ctx.code,
    trench: ctx.trench,
    label: ctx.description || ctx.contextType,
    windowText: formatBoundWindow(formationBounds.get(ctx.id), notation),
    hull: hullContextIds.has(ctx.id),
    conflict: conflictContextIds.has(ctx.id),
  }));

  const reducedKeys = new Set(
    workspace.reducedMatrixEdges.map((e) => `${e.fromContextId}->${e.toContextId}`),
  );

  const edges: MatrixEdgeData[] = workspace.relationClaims
    .filter((rel) => rel.status === 'ACCEPTED')
    .map((rel) => {
      const key = `${rel.fromContextId}->${rel.toContextId}`;
      const isStrict =
        rel.relationType === 'ABOVE' ||
        rel.relationType === 'CUTS' ||
        rel.relationType === 'FILLS' ||
        rel.relationType === 'SEALS';
      const transitive = isStrict && reducedKeys.size > 0 && !reducedKeys.has(key);
      return {
        id: rel.id,
        from: rel.fromContextId,
        to: rel.toContextId,
        label: rel.relationType,
        transitive,
        conflict: conflictClaimIds.has(rel.id),
      };
    });

  return { nodes, edges };
}

export function collectStratigraphicCone(
  startId: string,
  edges: readonly MatrixEdgeData[],
  direction: 'up' | 'down',
): Set<string> {
  const visited = new Set<string>();
  const queue = [startId];
  while (queue.length > 0) {
    const curr = queue.shift();
    if (!curr) continue;
    for (const e of edges) {
      if (e.transitive) continue;
      const next =
        direction === 'down'
          ? e.from === curr
            ? e.to
            : null
          : e.to === curr
            ? e.from
            : null;
      if (next && !visited.has(next)) {
        visited.add(next);
        queue.push(next);
      }
    }
  }
  return visited;
}
