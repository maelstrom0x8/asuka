import { describe, expect, it } from 'vitest';
import { collectStratigraphicCone, formatBoundWindow, formatYearBound } from './matrixLayout';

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
});
