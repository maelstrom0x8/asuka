import { describe, expect, it } from 'vitest';
import type { FieldNoteRecord } from '../api/types';
import { createEmptySampleDraft, validateSampleFormDraft } from './sampleFormValidation';

const NOTES: FieldNoteRecord[] = [
  {
    id: 'note-04',
    contextId: 'ctx-202',
    author: 'E. Lindholm',
    recordedAt: '2026-06-15T10:20:00Z',
    text: 'Charred grain cluster F-09 recovered in situ at base of primary fill C-202.',
  },
];

describe('sampleFormValidation', () => {
  it('starts completely empty and rejects incomplete submission with field-specific errors', () => {
    const empty = createEmptySampleDraft();
    expect(empty.labCode).toBe('');
    expect(empty.rawMeasurement).toBe('');
    expect(empty.confidenceLevel).toBe('');
    expect(empty.isConservativeHull).toBe(false);
    expect(empty.intervals).toEqual([{ earliest: '', latest: '', probability: '' }]);

    const res = validateSampleFormDraft(empty, 'ctx-202', NOTES);
    expect(res.ok).toBe(false);
    if (!res.ok) {
      expect(res.errors.some((e) => e.includes('Lab code'))).toBe(true);
      expect(res.errors.some((e) => e.includes('Calibration method'))).toBe(true);
      expect(res.errors.some((e) => e.includes('Confidence level'))).toBe(true);
    }
  });

  it('preserves multiple disjoint calibrated intervals and explicit conservative hull tagging', () => {
    const draft = {
      ...createEmptySampleDraft(),
      evidenceSource: 'LAB_REPORT' as const,
      labCode: 'OxA-41209',
      rawMeasurement: '905 +/- 18 BP',
      calibrationCurve: 'IntCal20',
      calibrationMethod: 'OxCal 4.4',
      confidenceLevel: '0.954',
      intervals: [
        { earliest: '1045', latest: '1085', probability: '0.312' },
        { earliest: '1120', latest: '1180', probability: '0.642' },
      ],
      isConservativeHull: true,
    };

    const res = validateSampleFormDraft(draft, 'ctx-202', NOTES);
    expect(res.ok).toBe(true);
    if (res.ok) {
      expect(res.payload.calibratedIntervals).toHaveLength(2);
      expect(res.payload.hullEarliest).toBe(1045);
      expect(res.payload.hullLatest).toBe(1180);
      expect(res.payload.isConservativeHull).toBe(true);
    }
  });

  it('rejects overlapping intervals and non-verbatim field note quotations', () => {
    const draft = {
      ...createEmptySampleDraft(),
      evidenceSource: 'CALIBRATED_ESTIMATE' as const,
      calibrationMethod: 'NUMISMATIC_TYPOLOGY',
      confidenceLevel: '1.0',
      intervals: [
        { earliest: '1050', latest: '1120', probability: '0.5' },
        { earliest: '1110', latest: '1180', probability: '0.5' },
      ],
      noteId: 'note-04',
      noteQuote: 'fabricated quote not present in note',
    };

    const res = validateSampleFormDraft(draft, 'ctx-202', NOTES);
    expect(res.ok).toBe(false);
    if (!res.ok) {
      expect(res.errors.some((e) => e.includes('disjoint'))).toBe(true);
      expect(res.errors.some((e) => e.includes('verbatim substring'))).toBe(true);
    }
  });

  it('rejects USE lifecycle stage when target context has ABSENT useLifecycleMode', () => {
    const draft = {
      ...createEmptySampleDraft(),
      evidenceSource: 'LAB_REPORT' as const,
      labCode: 'OxA-41209',
      rawMeasurement: '905 +/- 18 BP',
      calibrationMethod: 'OxCal 4.4',
      confidenceLevel: '0.954',
      intervals: [{ earliest: '1045', latest: '1180', probability: '0.954' }],
      isConservativeHull: true,
      stage: 'USE' as const,
    };

    const res = validateSampleFormDraft(draft, 'ctx-cut', NOTES, 'ABSENT');
    expect(res.ok).toBe(false);
    if (!res.ok) {
      expect(res.errors.some((e) => e.includes('Lifecycle stage USE is absent'))).toBe(true);
    }
  });
});
