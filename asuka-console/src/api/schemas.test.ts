import fc from 'fast-check';
import { describe, expect, it } from 'vitest';
import { ApiError, parseExcavationList, parseProblemDetail } from './schemas';
import { DEFAULT_PREFERENCES, parseStoredPreferences } from '../preferences';

describe('API boundary validators and preferences', () => {
  it('parses valid excavation lists and rejects malformed inputs', () => {
    const valid = [
      { id: 'exc-1', name: 'Alder Ridge', siteCode: 'AR', sourceFormat: 'PHASER_JSON', license: 'CC0-1.0' },
    ];
    expect(parseExcavationList(valid)).toEqual(valid);
    expect(() => parseExcavationList({})).toThrow();
    expect(() => parseExcavationList([{ id: 123 }])).toThrow();
  });

  it('maps RFC 9457 ProblemDetail responses into ApiError', () => {
    const err = parseProblemDetail(403, {
      title: 'Guardrail Violation',
      detail: 'Write or schema clauses are forbidden in read-only mode',
    });
    expect(err).toBeInstanceOf(ApiError);
    expect(err.status).toBe(403);
    expect(err.title).toBe('Guardrail Violation');
  });

  it('never crashes when parsing arbitrary hostile preference payloads', () => {
    fc.assert(
      fc.property(fc.anything(), (arbitrary) => {
        const parsed = parseStoredPreferences(arbitrary);
        expect(['bce_ce', 'bc_ad', 'iso']).toContain(parsed.dateNotation);
        expect(['reduced', 'raw']).toContain(parsed.defaultMatrixMode);
        expect(typeof parsed.reduceMotion).toBe('boolean');
        expect(typeof parsed.developerQueryDrawer).toBe('boolean');
      }),
    );
    expect(parseStoredPreferences(null)).toEqual(DEFAULT_PREFERENCES);
  });
});

