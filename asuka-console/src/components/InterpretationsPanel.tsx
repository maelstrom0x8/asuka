import { useState, type FormEvent } from 'react';
import { CheckCircle2, Compass, FlaskConical, Plus, Trash2, XCircle } from 'lucide-react';
import type { AssociationRole, ConstraintType, ExcavationWorkspace, LifecycleStage } from '../api/types';
import { useAddSampleDate } from '../api/queries';
import { usePreferences } from '../preferences';
import { formatYearBound } from './matrixLayout';
import {
  formatAssociationRole,
  formatClaimStatus,
  formatInterpretationStatus,
  formatRelationType,
} from './domainLabels';
import {
  createEmptySampleDraft,
  validateSampleFormDraft,
  type SampleEvidenceSource,
  type SampleFormDraft,
} from './sampleFormValidation';

export default function InterpretationsPanel({ workspace }: { workspace: ExcavationWorkspace }) {
  const { preferences } = usePreferences();
  const notation = preferences.dateNotation;
  const addSample = useAddSampleDate(workspace.excavation.id);
  const [showDateForm, setShowDateForm] = useState<boolean>(false);
  const [draft, setDraft] = useState<SampleFormDraft>(() => createEmptySampleDraft());
  const [validationErrors, setValidationErrors] = useState<string[]>([]);

  const topCandidate = workspace.latestAnalysis.rankedInvestigations[0];
  const isClaimReverification = topCandidate?.actionType === 'REVERIFY_CONTESTED_CLAIM';
  const targetFind =
    topCandidate && topCandidate.actionType === 'DATE_UNDATED_FIND'
      ? workspace.finds.find((f) => f.id === topCandidate.targetId)
      : undefined;
  const targetContext = targetFind
    ? workspace.contexts.find((c) => c.id === targetFind.contextId)
    : undefined;
  const targetUseAbsent = targetContext?.useLifecycleMode === 'ABSENT';
  const targetRelationClaim = isClaimReverification
    ? workspace.relationClaims.find((r) => r.id === topCandidate.targetId)
    : undefined;
  const targetAssociationClaim = isClaimReverification
    ? workspace.associationClaims.find((a) => a.id === topCandidate.targetId)
    : undefined;

  const updateInterval = (index: number, field: 'earliest' | 'latest' | 'probability', value: string) => {
    setDraft((prev) => ({
      ...prev,
      intervals: prev.intervals.map((row, i) => (i === index ? { ...row, [field]: value } : row)),
    }));
  };

  const addIntervalRow = () => {
    setDraft((prev) => ({
      ...prev,
      intervals: [...prev.intervals, { earliest: '', latest: '', probability: '' }],
    }));
  };

  const removeIntervalRow = (index: number) => {
    setDraft((prev) => ({
      ...prev,
      intervals: prev.intervals.filter((_, i) => i !== index),
    }));
  };

  const handleSubmitDate = (e: FormEvent) => {
    e.preventDefault();
    if (!targetFind) return;

    const validated = validateSampleFormDraft(
      draft,
      targetFind.contextId,
      workspace.fieldNotes,
      targetContext?.useLifecycleMode ?? 'INTERVAL',
    );
    if (!validated.ok) {
      setValidationErrors(validated.errors);
      return;
    }
    setValidationErrors([]);

    addSample.mutate(
      {
        findId: targetFind.id,
        payload: validated.payload,
      },
      {
        onSuccess: () => {
          setDraft(createEmptySampleDraft());
          setValidationErrors([]);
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
              {isClaimReverification ? 'Recommended claim re-verification' : 'Recommended next sample'}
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

          {isClaimReverification && (
            <div className="ak-muted-sm" style={{ marginTop: 8 }}>
              Re-verify contested{' '}
              {targetRelationClaim
                ? `relation (${formatRelationType(targetRelationClaim.relationType).toLowerCase()}, ${formatClaimStatus(targetRelationClaim.status).toLowerCase()})`
                : targetAssociationClaim
                  ? `sample association (${formatAssociationRole(targetAssociationClaim.associationRole).toLowerCase()}, ${formatClaimStatus(targetAssociationClaim.status).toLowerCase()})`
                  : 'claim'}
              {' '}using field documentation before updating its status.
            </div>
          )}

          {targetFind && !showDateForm && (
            <button
              type="button"
              className="ak-btn ak-btn-signal"
              onClick={() => {
                setDraft(createEmptySampleDraft());
                setValidationErrors([]);
                setShowDateForm(true);
              }}
            >
              <FlaskConical size={13} />
              Record date for {targetFind.code}
            </button>
          )}

          {showDateForm && targetFind && (
            <form className="ak-date-form" onSubmit={handleSubmitDate} noValidate>
              <label className="ak-field">
                <span>Evidence source</span>
                <select
                  value={draft.evidenceSource}
                  onChange={(e) =>
                    setDraft((prev) => ({ ...prev, evidenceSource: e.target.value as SampleEvidenceSource }))
                  }
                >
                  <option value="LAB_REPORT">Laboratory report (raw BP + calibrated intervals)</option>
                  <option value="CALIBRATED_ESTIMATE">Calibrated or typological range (with field note)</option>
                </select>
              </label>

              {draft.evidenceSource === 'LAB_REPORT' && (
                <div className="ak-form-row">
                  <label className="ak-field">
                    <span>Lab code</span>
                    <input
                      placeholder="e.g. OxA-41209"
                      value={draft.labCode}
                      onChange={(e) => setDraft((prev) => ({ ...prev, labCode: e.target.value }))}
                    />
                  </label>
                  <label className="ak-field">
                    <span>Raw measurement</span>
                    <input
                      placeholder="e.g. 905 +/- 18 BP"
                      value={draft.rawMeasurement}
                      onChange={(e) => setDraft((prev) => ({ ...prev, rawMeasurement: e.target.value }))}
                    />
                  </label>
                </div>
              )}

              <div className="ak-form-row">
                <label className="ak-field">
                  <span>Calibration method</span>
                  <input
                    placeholder="e.g. OxCal 4.4"
                    value={draft.calibrationMethod}
                    onChange={(e) => setDraft((prev) => ({ ...prev, calibrationMethod: e.target.value }))}
                  />
                </label>
                <label className="ak-field">
                  <span>Curve (optional)</span>
                  <input
                    placeholder="e.g. IntCal20"
                    value={draft.calibrationCurve}
                    onChange={(e) => setDraft((prev) => ({ ...prev, calibrationCurve: e.target.value }))}
                  />
                </label>
              </div>

              <div className="ak-form-row">
                <label className="ak-field">
                  <span>Confidence level</span>
                  <input
                    type="number"
                    step="0.001"
                    placeholder="e.g. 0.954"
                    value={draft.confidenceLevel}
                    onChange={(e) => setDraft((prev) => ({ ...prev, confidenceLevel: e.target.value }))}
                  />
                </label>
                <label className="ak-field">
                  <span>Constraint type</span>
                  <select
                    value={draft.constraintType}
                    onChange={(e) =>
                      setDraft((prev) => ({ ...prev, constraintType: e.target.value as ConstraintType }))
                    }
                  >
                    <option value="CONTAINED_WITHIN">Contained within</option>
                    <option value="TPQ">Terminus post quem (TPQ)</option>
                    <option value="TAQ">Terminus ante quem (TAQ)</option>
                  </select>
                </label>
              </div>

              <div className="ak-form-row">
                <label className="ak-field">
                  <span>Lifecycle stage</span>
                  <select
                    value={targetUseAbsent && draft.stage === 'USE' ? 'FORMATION' : draft.stage}
                    onChange={(e) => setDraft((prev) => ({ ...prev, stage: e.target.value as LifecycleStage }))}
                  >
                    <option value="FORMATION">Formation</option>
                    {!targetUseAbsent && <option value="USE">Use</option>}
                    <option value="CLOSURE">Closure</option>
                  </select>
                </label>
                <label className="ak-field">
                  <span>Association role</span>
                  <select
                    value={draft.associationRole}
                    onChange={(e) =>
                      setDraft((prev) => ({ ...prev, associationRole: e.target.value as AssociationRole }))
                    }
                  >
                    <option value="PRIMARY_DEPOSITION">Primary deposition</option>
                    <option value="CONSTRUCTION_MATERIAL">Construction material</option>
                    <option value="USE_PHASE_DEPOSIT">Use-phase deposit</option>
                    <option value="SEALING_HORIZON">Sealing horizon</option>
                  </select>
                </label>
              </div>

              <div className="ak-field">
                <div className="ak-panel-head">
                  <span>Calibrated intervals (ordered, disjoint)</span>
                  <button type="button" className="ak-btn" onClick={addIntervalRow}>
                    <Plus size={12} />
                    Add interval
                  </button>
                </div>
                {draft.intervals.map((row, idx) => (
                  <div key={idx} className="ak-form-row" style={{ alignItems: 'flex-end' }}>
                    <label className="ak-field">
                      <span>Earliest</span>
                      <input
                        type="number"
                        placeholder="Year"
                        value={row.earliest}
                        onChange={(e) => updateInterval(idx, 'earliest', e.target.value)}
                      />
                    </label>
                    <label className="ak-field">
                      <span>Latest</span>
                      <input
                        type="number"
                        placeholder="Year"
                        value={row.latest}
                        onChange={(e) => updateInterval(idx, 'latest', e.target.value)}
                      />
                    </label>
                    <label className="ak-field">
                      <span>Prob.</span>
                      <input
                        type="number"
                        step="0.001"
                        placeholder="0.954"
                        value={row.probability}
                        onChange={(e) => updateInterval(idx, 'probability', e.target.value)}
                      />
                    </label>
                    {draft.intervals.length > 1 && (
                      <button
                        type="button"
                        className="ak-btn"
                        aria-label={`Remove interval ${idx + 1}`}
                        onClick={() => removeIntervalRow(idx)}
                      >
                        <Trash2 size={12} />
                      </button>
                    )}
                  </div>
                ))}
              </div>

              <label className="ak-field" style={{ flexDirection: 'row', alignItems: 'center', gap: 8 }}>
                <input
                  type="checkbox"
                  checked={draft.isConservativeHull}
                  onChange={(e) => setDraft((prev) => ({ ...prev, isConservativeHull: e.target.checked }))}
                />
                <span>Use full calibrated span to constrain site chronology</span>
              </label>

              <label className="ak-field">
                <span>
                  Supporting field note ({draft.evidenceSource === 'LAB_REPORT' ? 'optional' : 'required'})
                </span>
                <select
                  value={draft.noteId}
                  onChange={(e) => setDraft((prev) => ({ ...prev, noteId: e.target.value }))}
                >
                  <option value="">
                    {draft.evidenceSource === 'LAB_REPORT' ? 'Laboratory measurement only' : 'Select field note'}
                  </option>
                  {workspace.fieldNotes.map((n) => {
                    const ctx = workspace.contexts.find((c) => c.id === n.contextId);
                    const snippet = n.text.length > 48 ? `${n.text.slice(0, 48)}...` : n.text;
                    return (
                      <option key={n.id} value={n.id}>
                        {ctx ? `[${ctx.code}] ` : ''}
                        {n.author}: {snippet}
                      </option>
                    );
                  })}
                </select>
              </label>

              {draft.noteId && (
                <label className="ak-field">
                  <span>Verbatim quote from selected note</span>
                  <input
                    placeholder="Exact substring from the cited field note"
                    value={draft.noteQuote}
                    onChange={(e) => setDraft((prev) => ({ ...prev, noteQuote: e.target.value }))}
                  />
                </label>
              )}

              {validationErrors.length > 0 && (
                <div className="ak-alert ak-alert-conflict">
                  {validationErrors.map((err, i) => (
                    <div key={i}>{err}</div>
                  ))}
                </div>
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
