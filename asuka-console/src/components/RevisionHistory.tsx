import { useState } from 'react';
import { motion } from 'motion/react';
import { AlertTriangle, CheckCircle2, Play, Terminal } from 'lucide-react';
import type { ExcavationWorkspace } from '../api/types';
import { useInspectorCypher, useRunDiff } from '../api/queries';
import { usePreferences } from '../preferences';
import { formatYearBound } from './matrixLayout';
import { formatLifecycleStage } from './domainLabels';

export default function RevisionHistory({ workspace }: { workspace: ExcavationWorkspace }) {
  const { preferences } = usePreferences();
  const notation = preferences.dateNotation;
  const [selectedRunId, setSelectedRunId] = useState<string | undefined>(workspace.runHistory[0]?.id);
  const { data: diffs } = useRunDiff(selectedRunId);

  const [queryText, setQueryText] = useState<string>(
    'MATCH (c:Context) RETURN c.code AS code, c.trench AS trench, c.contextType AS type ORDER BY c.code',
  );
  const queryMutation = useInspectorCypher();

  return (
    <div className="ak-inspector-stage">
      <div className="ak-card">
        <div className="ak-panel-head">
          <h2 className="ak-section-title">Chronology Revisions ({workspace.runHistory.length})</h2>
          <span className="ak-muted-sm">Select a revision to inspect how context date windows changed</span>
        </div>

        {workspace.runHistory.length === 0 ? (
          <p className="ak-muted">No chronological revisions recorded yet.</p>
        ) : (
          <div className="ak-run-grid">
            {workspace.runHistory.map((run, idx) => {
              const active = run.id === selectedRunId;
              const revNumber = workspace.runHistory.length - idx;
              return (
                <motion.button
                  key={run.id}
                  type="button"
                  className={
                    active
                      ? 'ak-run-card ak-run-card-selected'
                      : !run.isFeasible
                        ? 'ak-run-card ak-run-card-conflict'
                        : 'ak-run-card'
                  }
                  initial={{ opacity: 0, y: 10 }}
                  animate={{ opacity: 1, y: 0 }}
                  transition={{ delay: idx * 0.04, type: 'spring', stiffness: 320, damping: 28 }}
                  onClick={() => setSelectedRunId(run.id)}
                >
                  <div className="ak-panel-head">
                    <span className="mono">Revision #{revNumber}</span>
                    <span className={run.isFeasible ? 'ak-status-ok' : 'ak-status-bad'}>
                      {run.isFeasible ? <CheckCircle2 size={12} /> : <AlertTriangle size={12} />}
                      {run.isFeasible ? 'Consistent' : 'Conflict'}
                    </span>
                  </div>
                  <div className="ak-run-trigger">{run.triggerDescription}</div>
                </motion.button>
              );
            })}
          </div>
        )}

        {diffs && diffs.length > 0 && (
          <div className="ak-table-wrap">
            <div className="ak-subtle-label" style={{ marginBottom: 8 }}>
              Date window shifts compared to previous revision
            </div>
            <table className="ak-table mono">
              <thead>
                <tr>
                  <th>Context</th>
                  <th>Trench</th>
                  <th>Phase</th>
                  <th>Previous range</th>
                  <th>Updated range</th>
                  <th>Change</th>
                </tr>
              </thead>
              <tbody>
                {diffs.map((d) => (
                  <tr key={`${d.contextCode}-${d.stage}`}>
                    <td>{d.contextCode}</td>
                    <td>{d.trench}</td>
                    <td>{formatLifecycleStage(d.stage)}</td>
                    <td>
                      {formatYearBound(d.beforeEarliestStart, notation)} to{' '}
                      {formatYearBound(d.beforeLatestEnd, notation)}
                    </td>
                    <td>
                      {formatYearBound(d.afterEarliestStart, notation)} to{' '}
                      {formatYearBound(d.afterLatestEnd, notation)}
                    </td>
                    <td style={{ color: d.yearsTightened > 0 ? '#5bb561' : '#a8bdd6' }}>
                      {d.yearsTightened > 0
                        ? `${d.yearsTightened} yrs narrower`
                        : `${Math.abs(d.yearsTightened)} yrs wider`}
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
      </div>

      {preferences.developerQueryDrawer && (
        <div className="ak-card">
          <div className="ak-panel-head">
            <span className="ak-subtle-label">
              <Terminal size={13} style={{ verticalAlign: 'middle', marginRight: 6 }} />
              Advanced Read-Only Query Drawer
            </span>
            <button
              type="button"
              className="ak-btn ak-btn-primary"
              disabled={queryMutation.isPending}
              onClick={() => queryMutation.mutate({ cypher: queryText, limit: 100 })}
            >
              <Play size={12} />
              Run query
            </button>
          </div>
          <textarea
            className="ak-textarea mono"
            rows={4}
            value={queryText}
            onChange={(e) => setQueryText(e.target.value)}
          />
          {queryMutation.error && (
            <div className="ak-alert ak-alert-conflict">{queryMutation.error.message}</div>
          )}
          {queryMutation.data && (
            <div className="ak-table-wrap">
              <table className="ak-table mono">
                <thead>
                  <tr>
                    {queryMutation.data.columns.map((col) => (
                      <th key={col}>{col}</th>
                    ))}
                  </tr>
                </thead>
                <tbody>
                  {queryMutation.data.rows.map((row, rIdx) => (
                    <tr key={rIdx}>
                      {row.map((cell, cIdx) => (
                        <td key={cIdx}>{cell === null || cell === undefined ? 'null' : String(cell)}</td>
                      ))}
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          )}
        </div>
      )}
    </div>
  );
}
