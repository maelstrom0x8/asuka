import { useState, type FormEvent } from 'react';
import { CheckCircle2, Compass, FlaskConical, XCircle } from 'lucide-react';
import type { ExcavationWorkspace } from '../api/types';
import { useAddSampleDate } from '../api/queries';
import { usePreferences } from '../preferences';
import { formatYearBound } from './matrixLayout';
import { formatInterpretationStatus } from './domainLabels';

export default function InterpretationsPanel({ workspace }: { workspace: ExcavationWorkspace }) {
  const { preferences } = usePreferences();
  const notation = preferences.dateNotation;
  const addSample = useAddSampleDate(workspace.excavation.id);
  const [showDateForm, setShowDateForm] = useState<boolean>(false);
  const [labCode, setLabCode] = useState<string>('OxA-49201');
  const [rawMeasurement, setRawMeasurement] = useState<string>('935 +/- 20 BP');
  const [earliest, setEarliest] = useState<string>('1040');
  const [latest, setLatest] = useState<string>('1115');
  const [selectedNoteId, setSelectedNoteId] = useState<string>('');
  const [noteQuote, setNoteQuote] = useState<string>('');

  const topCandidate = workspace.latestAnalysis.rankedInvestigations[0];
  const targetFind = topCandidate
    ? workspace.finds.find((f) => f.id === topCandidate.targetId)
    : workspace.finds.find((f) => f.isDatable);

  const handleSubmitDate = (e: FormEvent) => {
    e.preventDefault();
    if (!targetFind) return;
    const minY = Number(earliest);
    const maxY = Number(latest);
    if (!Number.isFinite(minY) || !Number.isFinite(maxY) || minY > maxY) return;

    const trimmedLabCode = labCode.trim();
    const trimmedRaw = rawMeasurement.trim();
    const trimmedQuote = noteQuote.trim();
    const hasLabMeasurement = trimmedLabCode.length > 0 && trimmedRaw.length > 0;
    if (selectedNoteId && trimmedQuote.length === 0) return;
    if (!selectedNoteId && !hasLabMeasurement) return;

    addSample.mutate(
      {
        findId: targetFind.id,
        payload: {
          labCode: trimmedLabCode || null,
          rawMeasurement: trimmedRaw || null,
          calibrationCurve: 'IntCal20',
          calibrationMethod: 'AMS_RADIOCARBON',
          confidenceLevel: 0.954,
          calibratedIntervals: [{ earliest: minY, latest: maxY, probability: 0.954 }],
          hullEarliest: minY,
          hullLatest: maxY,
          isConservativeHull: true,
          contextId: targetFind.contextId,
          stage: 'FORMATION',
          associationRole: 'PRIMARY_DEPOSITION',
          constraintType: 'CONTAINED_WITHIN',
          noteId: selectedNoteId || null,
          sourceQuote: selectedNoteId ? trimmedQuote : '',
          recordedBy: 'Field Archaeologist',
        },
      },
      {
        onSuccess: () => {
          setNoteQuote('');
          setShowDateForm(false);
        },
      },
    );
  };

  return (
    <div className="ak-inspector-section">
      <div className="ak-panel-head">
        <span className="ak-subtle-label">Site interpretations</span>
        <span className="mono ak-muted-sm">
          {
            workspace.latestAnalysis.interpretationOutcomes.filter(
              (i) => i.status === 'CONSISTENT_WITH_EVIDENCE',
            ).length
          }
          /{workspace.latestAnalysis.interpretationOutcomes.length} supported
        </span>
      </div>

      {workspace.latestAnalysis.interpretationOutcomes.length === 0 ? (
        <p className="ak-muted">No competing site interpretations recorded yet.</p>
      ) : (
        <div className="ak-interp-list">
          {workspace.latestAnalysis.interpretationOutcomes.map((ev) => {
            const meta = workspace.interpretations.find((i) => i.id === ev.interpretationId);
            const ok = ev.status !== 'INCONSISTENT_WITH_EVIDENCE';
            return (
              <div
                key={ev.interpretationId}
                className={ok ? 'ak-interp-card ak-interp-ok' : 'ak-interp-card ak-interp-bad'}
              >
                <div className="ak-panel-head">
                  <span className="ak-interp-name">{meta?.name ?? ev.interpretationId}</span>
                  <span className={ok ? 'ak-status-ok' : 'ak-status-bad'}>
                    {ok ? <CheckCircle2 size={12} /> : <XCircle size={12} />}
                    {formatInterpretationStatus(ev.status)}
                  </span>
                </div>
                {meta?.summary && <p className="ak-muted">{meta.summary}</p>}
                {ev.conflictSet && <p className="ak-conflict-note">{ev.conflictSet.summary}</p>}
              </div>
            );
          })}
        </div>
      )}

      {topCandidate && (
        <div className="ak-next-box">
          <div className="ak-panel-head">
            <span className="ak-subtle-label">
              <Compass size={12} style={{ verticalAlign: 'middle', marginRight: 5 }} />
              Recommended next sample
            </span>
            <span className="mono ak-muted-sm">
              Eliminates at least {topCandidate.minEliminated}
            </span>
          </div>
          <div className="ak-next-title">{topCandidate.targetLabel}</div>

          <div className="ak-outcomes">
            {topCandidate.decisionTree.map((o, idx) => (
              <div key={idx} className="ak-outcome-row mono">
                <span>
                  {o.rangeStart !== null && o.rangeEnd !== null
                    ? `${formatYearBound(o.rangeStart, notation)} to ${formatYearBound(o.rangeEnd, notation)}`
                    : o.label}
                </span>
                <span className="ak-muted-sm">
                  rules out {o.eliminatedInterpretationIds.length}
                </span>
              </div>
            ))}
          </div>

          {targetFind && !showDateForm && (
            <button
              type="button"
              className="ak-btn ak-btn-signal"
              onClick={() => setShowDateForm(true)}
            >
              <FlaskConical size={13} />
              Record date for {targetFind.code}
            </button>
          )}

          {showDateForm && targetFind && (
            <form className="ak-date-form" onSubmit={handleSubmitDate}>
              <div className="ak-form-row">
                <label className="ak-field">
                  <span>Lab code</span>
                  <input value={labCode} onChange={(e) => setLabCode(e.target.value)} />
                </label>
                <label className="ak-field">
                  <span>Raw measurement</span>
                  <input value={rawMeasurement} onChange={(e) => setRawMeasurement(e.target.value)} />
                </label>
              </div>
              <div className="ak-form-row">
                <label className="ak-field">
                  <span>Calibrated earliest</span>
                  <input type="number" value={earliest} onChange={(e) => setEarliest(e.target.value)} />
                </label>
                <label className="ak-field">
                  <span>Calibrated latest</span>
                  <input type="number" value={latest} onChange={(e) => setLatest(e.target.value)} />
                </label>
              </div>
              <label className="ak-field">
                <span>Supporting field note (optional if lab measurement provided)</span>
                <select value={selectedNoteId} onChange={(e) => setSelectedNoteId(e.target.value)}>
                  <option value="">Laboratory measurement only</option>
                  {workspace.fieldNotes.map((n) => {
                    const ctx = workspace.contexts.find((c) => c.id === n.contextId);
                    const snippet = n.text.length > 48 ? `${n.text.slice(0, 48)}...` : n.text;
                    return (
                      <option key={n.id} value={n.id}>
                        {ctx ? `[${ctx.code}] ` : ''}{n.author}: {snippet}
                      </option>
                    );
                  })}
                </select>
              </label>
              {selectedNoteId && (
                <label className="ak-field">
                  <span>Verbatim quote from selected note</span>
                  <input
                    required
                    placeholder="Exact substring from the cited field note"
                    value={noteQuote}
                    onChange={(e) => setNoteQuote(e.target.value)}
                  />
                </label>
              )}
              {addSample.error && <div className="ak-alert ak-alert-conflict">{addSample.error.message}</div>}
              <div className="ak-toolbar-group">
                <button type="submit" className="ak-btn ak-btn-signal" disabled={addSample.isPending}>
                  {addSample.isPending ? 'Saving...' : 'Save date'}
                </button>
                <button type="button" className="ak-btn" onClick={() => setShowDateForm(false)}>
                  Cancel
                </button>
              </div>
            </form>
          )}
        </div>
      )}
    </div>
  );
}

