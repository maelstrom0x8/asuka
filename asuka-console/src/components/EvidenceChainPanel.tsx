import { GitCommitHorizontal } from 'lucide-react';
import { useContextEvidenceChain } from '../api/queries';
import { usePreferences } from '../preferences';
import { formatBoundWindow } from './matrixLayout';

export default function EvidenceChainPanel({
  excavationId,
  contextId,
}: {
  excavationId: string;
  contextId: string;
}) {
  const { preferences } = usePreferences();
  const { data: trace, isLoading } = useContextEvidenceChain(excavationId, contextId);

  if (isLoading || !trace) {
    return null;
  }

  return (
    <div className="ak-inspector-section">
      <div className="ak-panel-head">
        <span className="ak-subtle-label">
          <GitCommitHorizontal size={12} style={{ verticalAlign: 'middle', marginRight: 5 }} />
          Evidence chain · Context {trace.contextCode}
        </span>
        <span className="mono ak-muted-sm">{trace.runId.slice(0, 12)}</span>
      </div>

      {trace.bounds.length > 0 && (
        <div className="ak-outcomes">
          {trace.bounds.map((b) => (
            <div key={b.stage} className="ak-outcome-row mono">
              <span>{b.stage}</span>
              <span>{formatBoundWindow(b, preferences.dateNotation)}</span>
            </div>
          ))}
        </div>
      )}

      {trace.boundPaths.length > 0 && (
        <div className="ak-claim-actions" style={{ marginTop: 8 }}>
          <div className="ak-subtle-label">Bound provenance paths ({trace.boundPaths.length})</div>
          {trace.boundPaths.map((path) => (
            <div key={path.boundName} className="ak-claim-row">
              <div style={{ minWidth: 0 }}>
                <div className="ak-claim-title mono">{path.boundName}</div>
                <div className="ak-muted-sm mono">{path.fromTimePoint} → {path.toTimePoint}</div>
                {path.steps.map((step, index) => (
                  <div key={`${path.boundName}-${index}`} className="ak-muted-sm">
                    {step.source.entityType === 'LIFECYCLE_INVARIANT'
                      ? 'Lifecycle invariant'
                      : `${step.source.entityType} · ${step.source.entityId}`}
                    {' · '}{step.source.summary} ({step.edgeWeight})
                  </div>
                ))}
              </div>
              <span className="mono ak-muted-sm">{path.pathWeight}</span>
            </div>
          ))}
        </div>
      )}

      {trace.constrainingClaims.length > 0 && (
        <div className="ak-claim-actions" style={{ marginTop: 8 }}>
          <div className="ak-subtle-label">Accepted constraints ({trace.constrainingClaims.length})</div>
          {trace.constrainingClaims.map((item) => (
            <div key={item.entityId} className="ak-claim-row">
              <div>
                <div className="ak-claim-title mono">{item.relationshipPath}</div>
                {item.sourceQuote && <div className="ak-muted-sm">"{item.sourceQuote}"</div>}
              </div>
              <span className="mono ak-muted-sm">{item.entityId}</span>
            </div>
          ))}
        </div>
      )}

      {trace.supportingObservations.length > 0 && (
        <div className="ak-claim-actions" style={{ marginTop: 8 }}>
          <div className="ak-subtle-label">Source observations ({trace.supportingObservations.length})</div>
          {trace.supportingObservations.map((note) => (
            <div key={note.entityId} className="ak-claim-row">
              <div>
                <div className="ak-claim-title mono">{note.entityId}</div>
                <div className="ak-muted-sm">{note.summary}</div>
                <div className="ak-muted-sm">{note.sourceQuote}</div>
              </div>
              <span className="mono ak-muted-sm">{note.status}</span>
            </div>
          ))}
        </div>
      )}

      {trace.laboratoryRecords.length > 0 && (
        <div className="ak-claim-actions" style={{ marginTop: 8 }}>
          <div className="ak-subtle-label">Laboratory records ({trace.laboratoryRecords.length})</div>
          {trace.laboratoryRecords.map((rec) => (
            <div key={rec.entityId} className="ak-claim-row">
              <div>
                <div className="ak-claim-title mono">{rec.summary}</div>
                {rec.sourceQuote && <div className="ak-muted-sm mono">{rec.sourceQuote}</div>}
              </div>
              <span className="mono ak-muted-sm">{rec.status}</span>
            </div>
          ))}
        </div>
      )}

      {trace.uncertainties.length > 0 && (
        <div className="ak-notes-block" style={{ marginTop: 8 }}>
          <div className="ak-subtle-label">Uncertainties ({trace.uncertainties.length})</div>
          {trace.uncertainties.map((u, idx) => (
            <div key={idx} className="ak-muted-sm">
              {u}
            </div>
          ))}
        </div>
      )}
    </div>
  );
}
