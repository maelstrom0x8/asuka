import { describe, expect, it } from 'vitest';
import type { ExcavationWorkspace } from '../api/types';
import { buildMatrixModel, collectStratigraphicCone, formatBoundWindow, formatYearBound } from './matrixLayout';

describe('matrixLayout pure helpers', () => {
  it('formats finite, notation-aware, and sentinel infinite bounds cleanly', () => {
    expect(formatYearBound(1080)).toBe('1080');
    expect(formatYearBound(-9e18)).toBe('-inf');
    expect(formatYearBound(9e18)).toBe('+inf');
    expect(formatYearBound(-450, 'bce_ce')).toBe('450 BCE');
    expect(formatYearBound(980, 'bce_ce')).toBe('980 CE');
    expect(formatYearBound(-450, 'bc_ad')).toBe('450 BC');
    expect(formatYearBound(980, 'bc_ad')).toBe('980 AD');
    expect(formatYearBound(-450, 'iso')).toBe('-450');
    expect(
      formatBoundWindow({
        contextId: 'c1',
        stage: 'FORMATION',
        earliestStart: 1030,
        latestStart: 1155,
        earliestEnd: 1030,
        latestEnd: 1155,
        widthYears: 125,
      }),
    ).toBe('[1030, 1155]');
  });

  it('collects upstream and downstream cones while ignoring transitive shortcuts', () => {
    const edges = [
      { id: 'e1', from: 'c3', to: 'c2', label: 'ABOVE', transitive: false, conflict: false },
      { id: 'e2', from: 'c2', to: 'c1', label: 'ABOVE', transitive: false, conflict: false },
      { id: 'e3', from: 'c3', to: 'c1', label: 'ABOVE', transitive: true, conflict: false },
    ];
    expect([...collectStratigraphicCone('c2', edges, 'up')]).toEqual(['c3']);
    expect([...collectStratigraphicCone('c2', edges, 'down')]).toEqual(['c1']);
  });

  it('restricts directed Harris Matrix edges to strict precedence relations only', () => {
    const workspace: ExcavationWorkspace = {
      excavation: { id: 'e1', name: 'Test', siteCode: 'T', sourceFormat: 'NATIVE', license: 'CC0-1.0' },
      contexts: [
        { id: 'c1', code: 'C-1', trench: 'T1', contextType: 'DEPOSIT', description: 'lower' },
        { id: 'c2', code: 'C-2', trench: 'T1', contextType: 'DEPOSIT', description: 'upper' },
        { id: 'c3', code: 'C-3', trench: 'T2', contextType: 'DEPOSIT', description: 'peer' },
      ],
      fieldNotes: [],
      finds: [],
      datedSamples: [],
      relationClaims: [
        {
          id: 'r1',
          fromContextId: 'c2',
          toContextId: 'c1',
          relationType: 'ABOVE',
          status: 'ACCEPTED',
          confidence: 'HIGH',
          noteId: null,
          sourceQuote: '',
          recordedBy: 'E',
        },
        {
          id: 'r2',
          fromContextId: 'c2',
          toContextId: 'c3',
          relationType: 'CONTEMPORARY_WITH',
          status: 'ACCEPTED',
          confidence: 'HIGH',
          noteId: null,
          sourceQuote: '',
          recordedBy: 'E',
        },
        {
          id: 'r3',
          fromContextId: 'c1',
          toContextId: 'c3',
          relationType: 'EQUIVALENT_INTERVAL',
          status: 'ACCEPTED',
          confidence: 'HIGH',
          noteId: null,
          sourceQuote: '',
          recordedBy: 'E',
        },
      ],
      associationClaims: [],
      interpretations: [],
      reducedMatrixEdges: [{ fromContextId: 'c2', toContextId: 'c1' }],
      latestAnalysis: {
        run: {
          id: 'run-1',
          excavationId: 'e1',
          createdAt: '2026-06-15T00:00:00Z',
          triggerDescription: 'test',
          isFeasible: true,
          algorithmVersion: 'asuka-stn-1.0',
          supersedesRunId: null,
        },
        impliedBounds: [],
        conflictSet: null,
        interpretationOutcomes: [],
        rankedInvestigations: [],
      },
      runHistory: [],
      agentOnline: false,
    };
    const model = buildMatrixModel(workspace);
    expect(model.edges).toHaveLength(1);
    expect(model.edges[0].id).toBe('r1');
  });
});
