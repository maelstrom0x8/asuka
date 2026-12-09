import { GitCommitHorizontal } from 'lucide-react';
import { useContextEvidenceChain } from '../api/queries';
import { usePreferences } from '../preferences';
import { formatBoundWindow } from './matrixLayout';
import {
  formatLifecycleStage,
  formatObservationStatus,
  formatSampleAdmissibility,
} from './domainLabels';

function formatConstraintHeadline(summary: string): string {
  return summary
    .replaceAll('PRIMARY_DEPOSITION', 'Primary deposition')
    .replaceAll('CONSTRUCTION_MATERIAL', 'Construction material')
    .replaceAll('USE_PHASE_DEPOSIT', 'In-situ deposit')
    .replaceAll('SEALING_HORIZON', 'Sealing horizon')
    .replaceAll('CONTAINED_WITHIN', 'contained within')
    .replaceAll('EQUIVALENT_INTERVAL', 'equivalent to')
    .replaceAll('CONTEMPORARY_WITH', 'contemporary with')
    .replaceAll('CORRELATES_WITH', 'correlates with')
    .replaceAll(' ABOVE ', ' above ')
    .replaceAll(' CUTS ', ' cuts ')
    .replaceAll(' FILLS ', ' fills ')
    .replaceAll(' SEALS ', ' seals ')
    .replaceAll(' ABUTS ', ' abuts ');
}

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
          Dating evidence · Context {trace.contextCode}
        </span>
        <span className="ak-muted-sm">{trace.isFeasible ? 'Consistent' : 'Conflict'}</span>
      </div>

      {trace.bounds.length > 0 && (
        <div className="ak-outcomes">
          {trace.bounds.map((b) => (
            <div key={b.stage} className="ak-outcome-row mono">
              <span>{formatLifecycleStage(b.stage)}</span>
              <span>{formatBoundWindow(b, preferences.dateNotation)}</span>
            </div>
          ))}
        </div>
      )}

      {trace.constrainingClaims.length > 0 && (
        <div className="ak-claim-actions" style={{ marginTop: 8 }}>
          <div className="ak-subtle-label">Supporting relations & dates ({trace.constrainingClaims.length})</div>
          {trace.constrainingClaims.map((item) => (
            <div key={item.entityId} className="ak-claim-row">
              <div>
                <div className="ak-claim-title">{formatConstraintHeadline(item.summary)}</div>
                {item.sourceQuote && <div className="ak-muted-sm">"{item.sourceQuote}"</div>}
              </div>
            </div>
          ))}
        </div>
      )}

      {trace.supportingObservations.length > 0 && (
        <div className="ak-claim-actions" style={{ marginTop: 8 }}>
          <div className="ak-subtle-label">Field notes ({trace.supportingObservations.length})</div>
          {trace.supportingObservations.map((note) => (
            <div key={note.entityId} className="ak-claim-row">
              <div>
                <div className="ak-claim-title">{note.summary}</div>
                <div className="ak-muted-sm">"{note.sourceQuote}"</div>
              </div>
              <span className="ak-muted-sm">{formatObservationStatus(note.status)}</span>
            </div>
          ))}
        </div>
      )}

      {trace.laboratoryRecords.length > 0 && (
        <div className="ak-claim-actions" style={{ marginTop: 8 }}>
          <div className="ak-subtle-label">Laboratory dates ({trace.laboratoryRecords.length})</div>
          {trace.laboratoryRecords.map((rec) => (
            <div key={rec.entityId} className="ak-claim-row">
              <div>
                <div className="ak-claim-title mono">{rec.summary}</div>
                {rec.sourceQuote && <div className="ak-muted-sm mono">{rec.sourceQuote}</div>}
              </div>
              <span className="ak-muted-sm">{formatSampleAdmissibility(rec.status)}</span>
            </div>
          ))}
        </div>
      )}
    </div>
  );
}
