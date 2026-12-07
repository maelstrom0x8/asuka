import type {
  AddSampleDatePayload,
  AssociationRole,
  CalibratedInterval,
  ConstraintType,
  FieldNoteRecord,
  LifecycleStage,
  UseLifecycleMode,
} from '../api/types';

export type SampleEvidenceSource = 'LAB_REPORT' | 'CALIBRATED_ESTIMATE';

export interface IntervalDraft {
  earliest: string;
  latest: string;
  probability: string;
}

export interface SampleFormDraft {
  evidenceSource: SampleEvidenceSource;
  labCode: string;
  rawMeasurement: string;
  calibrationCurve: string;
  calibrationMethod: string;
  confidenceLevel: string;
  intervals: IntervalDraft[];
  isConservativeHull: boolean;
  stage: LifecycleStage;
  associationRole: AssociationRole;
  constraintType: ConstraintType;
  noteId: string;
  noteQuote: string;
  recordedBy: string;
}

export type SampleValidationResult =
  | { ok: true; payload: AddSampleDatePayload }
  | { ok: false; errors: string[] };

const PROBABILITY_TOLERANCE = 0.01;

export function createEmptySampleDraft(): SampleFormDraft {
  return {
    evidenceSource: 'LAB_REPORT',
    labCode: '',
    rawMeasurement: '',
    calibrationCurve: '',
    calibrationMethod: '',
    confidenceLevel: '',
    intervals: [{ earliest: '', latest: '', probability: '' }],
    isConservativeHull: false,
    stage: 'FORMATION',
    associationRole: 'PRIMARY_DEPOSITION',
    constraintType: 'CONTAINED_WITHIN',
    noteId: '',
    noteQuote: '',
    recordedBy: '',
  };
}

export function validateSampleFormDraft(
  draft: SampleFormDraft,
  contextId: string,
  fieldNotes: readonly FieldNoteRecord[],
  useLifecycleMode: UseLifecycleMode = 'INTERVAL',
): SampleValidationResult {
  const errors: string[] = [];

  if (useLifecycleMode === 'ABSENT' && draft.stage === 'USE') {
    errors.push('Lifecycle stage USE is absent for this context; choose FORMATION or CLOSURE.');
  }

  const labCode = draft.labCode.trim();
  const rawMeasurement = draft.rawMeasurement.trim();
  const calibrationCurve = draft.calibrationCurve.trim();
  const calibrationMethod = draft.calibrationMethod.trim();
  const noteId = draft.noteId.trim();
  const noteQuote = draft.noteQuote.trim();
  const recordedBy = draft.recordedBy.trim();

  if (!calibrationMethod) {
    errors.push('Calibration method is required.');
  }

  const confidenceLevel = Number(draft.confidenceLevel);
  if (!draft.confidenceLevel.trim() || !Number.isFinite(confidenceLevel) || confidenceLevel <= 0 || confidenceLevel > 1) {
    errors.push('Confidence level must be a number in (0, 1].');
  }

  if (draft.evidenceSource === 'LAB_REPORT') {
    if (!labCode) {
      errors.push('Lab code is required for a laboratory report.');
    }
    if (!rawMeasurement) {
      errors.push('Raw laboratory measurement is required for a laboratory report.');
    }
  } else {
    if (!noteId) {
      errors.push('A supporting field note is required when no raw laboratory measurement is entered.');
    }
  }

  if (noteId) {
    const citedNote = fieldNotes.find((n) => n.id === noteId);
    if (!citedNote) {
      errors.push('Selected field note was not found in this excavation.');
    } else if (!noteQuote) {
      errors.push('Verbatim quote from the selected field note is required.');
    } else if (!citedNote.text.includes(noteQuote)) {
      errors.push('Quote must be an exact verbatim substring of the selected field note.');
    }
  }

  if (draft.intervals.length === 0) {
    errors.push('At least one calibrated interval is required.');
  }

  const parsedIntervals: CalibratedInterval[] = [];
  for (let i = 0; i < draft.intervals.length; i++) {
    const row = draft.intervals[i];
    const earliest = Number(row.earliest);
    const latest = Number(row.latest);
    const probability = Number(row.probability);
    const rowLabel = `Interval ${i + 1}`;

    if (!row.earliest.trim() || !Number.isInteger(earliest)) {
      errors.push(`${rowLabel}: earliest year must be an integer.`);
      continue;
    }
    if (!row.latest.trim() || !Number.isInteger(latest)) {
      errors.push(`${rowLabel}: latest year must be an integer.`);
      continue;
    }
    if (earliest > latest) {
      errors.push(`${rowLabel}: earliest year must not exceed latest year.`);
      continue;
    }
    if (!row.probability.trim() || !Number.isFinite(probability) || probability <= 0 || probability > 1) {
      errors.push(`${rowLabel}: probability must be in (0, 1].`);
      continue;
    }
    parsedIntervals.push({ earliest, latest, probability });
  }

  if (parsedIntervals.length === draft.intervals.length && parsedIntervals.length > 0) {
    for (let i = 1; i < parsedIntervals.length; i++) {
      if (parsedIntervals[i - 1].latest >= parsedIntervals[i].earliest) {
        errors.push(`Interval ${i + 1}: calibrated intervals must be strictly ordered and disjoint.`);
      }
    }
    if (Number.isFinite(confidenceLevel) && confidenceLevel > 0 && confidenceLevel <= 1) {
      const probSum = parsedIntervals.reduce((acc, item) => acc + item.probability, 0);
      if (Math.abs(probSum - confidenceLevel) > PROBABILITY_TOLERANCE) {
        errors.push(
          `Calibrated interval probabilities sum to ${probSum.toFixed(3)}, which differs from confidence level ${confidenceLevel.toFixed(3)}.`,
        );
      }
    }
  }

  if (errors.length > 0) {
    return { ok: false, errors };
  }

  const hullEarliest = parsedIntervals[0].earliest;
  const hullLatest = parsedIntervals[parsedIntervals.length - 1].latest;

  return {
    ok: true,
    payload: {
      labCode: labCode || null,
      rawMeasurement: rawMeasurement || null,
      calibrationCurve: calibrationCurve || null,
      calibrationMethod,
      confidenceLevel,
      calibratedIntervals: parsedIntervals,
      hullEarliest,
      hullLatest,
      isConservativeHull: draft.isConservativeHull,
      contextId,
      stage: draft.stage,
      associationRole: draft.associationRole,
      constraintType: draft.constraintType,
      noteId: noteId || null,
      sourceQuote: noteId ? noteQuote : '',
      recordedBy: recordedBy || 'Field Archaeologist',
    },
  };
}
