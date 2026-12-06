import { useMemo, useState } from 'react';
import { AnimatePresence, motion } from 'motion/react';
import {
  AlertTriangle,
  Bot,
  Check,
  CheckCircle2,
  ChevronDown,
  ChevronRight,
  Compass,
  FlaskConical,
  Play,
  Sparkles,
  X,
} from 'lucide-react';
import type { AnalysisRunResult, AssociationRole, ExcavationWorkspace } from '../api/types';
import {
  useAskAgent,
  useCounterfactual,
  useUpdateAssociationClaim,
  useUpdateRelationClaim,
} from '../api/queries';
import {
  formatAgentStep,
  formatAssociationRole,
  formatRelationType,
} from './domainLabels';

interface InvestigationRun {
  id: string;
  objective: string;
  answer: string;
  steps: string[];
  online: boolean;
}

export default function AgentDrawer({
  open,
  onClose,
  workspace,
  onFocusContext,
}: {
  open: boolean;
  onClose: () => void;
  workspace: ExcavationWorkspace;
  onFocusContext: (contextId: string) => void;
}) {
  const askMutation = useAskAgent(workspace.excavation.id);
  const cfMutation = useCounterfactual(workspace.excavation.id);
  const updateRel = useUpdateRelationClaim(workspace.excavation.id);
  const updateAssoc = useUpdateAssociationClaim(workspace.excavation.id);

  const [runs, setRuns] = useState<InvestigationRun[]>([]);
  const [expandedRunId, setExpandedRunId] = useState<string | null>(null);
  const [customObjective, setCustomObjective] = useState<string>('');
  const [selectedAssocId, setSelectedAssocId] = useState<string>(workspace.associationClaims[0]?.id ?? '');
  const [simulation, setSimulation] = useState<{
    claimId: string;
    proposedRole: AssociationRole;
    result: AnalysisRunResult;
  } | null>(null);

  const proposedRelations = workspace.relationClaims.filter((c) => c.status === 'PROPOSED');
  const hasConflict = !workspace.latestAnalysis.run.isFeasible;

  const missions = useMemo(() => {
    const list: { label: string; prompt: string }[] = [];
    if (hasConflict) {
      list.push({
        label: 'Investigate active dating conflict',
        prompt:
          'Trace the active chronological conflict back to the specific finds, contexts, and trench field notes, and explain the most plausible resolution.',
      });
    }
    list.push({
      label: 'Audit potentially intrusive finds',
      prompt:
        'Inspect all dated finds and field notes for signs of disturbance, root action, or intrusive material affecting the site sequence.',
    });
    if (workspace.interpretations.length > 1) {
      list.push({
        label: 'Compare surviving site interpretations',
        prompt:
          'Compare the surviving site interpretations and identify which undated find or disputed relation would settle the chronology.',
      });
    }
    return list;
  }, [hasConflict, workspace.interpretations.length]);

  const launchMission = (objective: string) => {
    if (!objective.trim() || askMutation.isPending) return;
    askMutation.mutate(objective.trim(), {
      onSuccess: (res) => {
        const id = `inv-${Date.now()}`;
        setRuns((prev) => [
          {
            id,
            objective: objective.trim(),
            answer: res.answer,
            steps: res.toolsUsed.map(formatAgentStep),
            online: res.online,
          },
          ...prev,
        ]);
        setExpandedRunId(id);
        setCustomObjective('');
      },
    });
  };

  const effectiveAssoc =
    workspace.associationClaims.find((a) => a.id === selectedAssocId) ?? workspace.associationClaims[0];

  const runSimulation = () => {
    if (!effectiveAssoc) return;
    const nextRole: AssociationRole =
      effectiveAssoc.associationRole === 'SUSPECTED_INTRUSIVE'
        ? 'USE_PHASE_DEPOSIT'
        : 'SUSPECTED_INTRUSIVE';
    cfMutation.mutate(
      { claimId: effectiveAssoc.id, newStatus: 'ACCEPTED', newRole: nextRole },
      {
        onSuccess: (res) => {
          setSimulation({ claimId: effectiveAssoc.id, proposedRole: nextRole, result: res });
        },
      },
    );
  };

  const applySimulation = () => {
    if (!simulation) return;
    updateAssoc.mutate(
      {
        claimId: simulation.claimId,
        status: 'ACCEPTED',
        associationRole: simulation.proposedRole,
      },
      {
        onSuccess: () => setSimulation(null),
      },
    );
  };

  const findCitedContexts = (text: string) =>
    workspace.contexts.filter((c) => text.includes(c.code) || text.includes(c.id));

  const contextCode = (ctxId: string) => workspace.contexts.find((c) => c.id === ctxId)?.code ?? ctxId;

  return (
    <AnimatePresence>
      {open && (
        <>
          <motion.div
            className="ak-drawer-backdrop"
            initial={{ opacity: 0 }}
            animate={{ opacity: 1 }}
            exit={{ opacity: 0 }}
            onClick={onClose}
          />
          <motion.aside
            className="ak-drawer"
            initial={{ x: '100%' }}
            animate={{ x: 0 }}
            exit={{ x: '100%' }}
            transition={{ type: 'spring', stiffness: 360, damping: 34 }}
            aria-label="Investigative Agent"
          >
            <div className="ak-drawer-head">
              <div className="ak-toolbar-group">
                <Bot size={16} color="#ddf13e" />
                <span>Investigative Agent</span>
                <span className={workspace.agentOnline ? 'ak-status-ok' : 'ak-muted-sm'}>
                  {workspace.agentOnline ? 'Active' : 'Offline'}
                </span>
              </div>
              <button type="button" className="ak-btn" onClick={onClose} aria-label="Close Agent">
                <X size={14} />
              </button>
            </div>

            <div className="ak-drawer-body">
              <section className="ak-agent-section">
                <div className="ak-subtle-label">
                  <Sparkles size={12} style={{ verticalAlign: 'middle', marginRight: 5 }} />
                  Investigation objectives
                </div>

                <div className="ak-mission-list">
                  {missions.map((m) => (
                    <button
                      key={m.label}
                      type="button"
                      className="ak-mission-btn"
                      disabled={askMutation.isPending}
                      onClick={() => launchMission(m.prompt)}
                    >
                      <span>{m.label}</span>
                      <Play size={12} />
                    </button>
                  ))}
                </div>

                <form
                  className="ak-objective-form"
                  onSubmit={(e) => {
                    e.preventDefault();
                    launchMission(customObjective);
                  }}
                >
                  <input
                    type="text"
                    className="ak-input"
                    placeholder="Define a custom investigation objective..."
                    value={customObjective}
                    onChange={(e) => setCustomObjective(e.target.value)}
                  />
                  <button
                    type="submit"
                    className="ak-btn ak-btn-signal"
                    disabled={askMutation.isPending || !customObjective.trim()}
                  >
                    {askMutation.isPending ? 'Running...' : 'Run'}
                  </button>
                </form>

                {!workspace.agentOnline && (
                  <p className="ak-muted-sm">
                    Autonomous model is offline; objectives return a deterministic site briefing while simulation and
                    proposal review stay fully active.
                  </p>
                )}

                {askMutation.error && (
                  <div className="ak-alert ak-alert-conflict">{askMutation.error.message}</div>
                )}
              </section>

              {runs.length > 0 && (
                <section className="ak-agent-section">
                  <div className="ak-subtle-label">Findings</div>
                  <div className="ak-findings-stack">
                    {runs.map((run) => {
                      const expanded = expandedRunId === run.id;
                      const cited = findCitedContexts(run.answer);
                      return (
                        <div key={run.id} className="ak-finding-card">
                          <div className="ak-finding-objective">{run.objective}</div>
                          <button
                            type="button"
                            className="ak-steps-toggle"
                            onClick={() => setExpandedRunId(expanded ? null : run.id)}
                          >
                            {expanded ? <ChevronDown size={13} /> : <ChevronRight size={13} />}
                            {run.steps.length} investigation {run.steps.length === 1 ? 'step' : 'steps'}
                          </button>
                          {expanded && (
                            <ul className="ak-steps-list">
                              {run.steps.map((step, i) => (
                                <li key={i}>{step}</li>
                              ))}
                            </ul>
                          )}
                          <div className="ak-finding-body">{run.answer}</div>
                          {cited.length > 0 && (
                            <div className="ak-citation-row">
                              {cited.map((ctx) => (
                                <button
                                  key={ctx.id}
                                  type="button"
                                  className="ak-citation-chip mono"
                                  onClick={() => onFocusContext(ctx.id)}
                                >
                                  <Compass size={11} />
                                  Context {ctx.code}
                                </button>
                              ))}
                            </div>
                          )}
                        </div>
                      );
                    })}
                  </div>
                </section>
              )}

              <section className="ak-agent-section">
                <div className="ak-subtle-label">
                  <FlaskConical size={12} style={{ verticalAlign: 'middle', marginRight: 5 }} />
                  What-if simulation sandbox
                </div>

                {workspace.associationClaims.length === 0 ? (
                  <p className="ak-muted">No dated find associations available to simulate yet.</p>
                ) : (
                  <div className="ak-sim-box">
                    <select
                      className="ak-select"
                      value={effectiveAssoc?.id ?? ''}
                      onChange={(e) => {
                        setSelectedAssocId(e.target.value);
                        setSimulation(null);
                      }}
                    >
                      {workspace.associationClaims.map((a) => (
                        <option key={a.id} value={a.id}>
                          Context {contextCode(a.contextId)} ({formatAssociationRole(a.associationRole)})
                        </option>
                      ))}
                    </select>

                    <button
                      type="button"
                      className="ak-btn"
                      disabled={cfMutation.isPending || !effectiveAssoc}
                      onClick={runSimulation}
                    >
                      {cfMutation.isPending
                        ? 'Simulating...'
                        : effectiveAssoc?.associationRole === 'SUSPECTED_INTRUSIVE'
                          ? 'Preview restoring in-situ'
                          : 'Preview marking intrusive'}
                    </button>

                    {simulation && (
                      <div className="ak-sim-diff">
                        <div className="ak-sim-diff-row">
                          <span className="ak-muted-sm">Current</span>
                          <span className={hasConflict ? 'ak-status-bad' : 'ak-status-ok'}>
                            {hasConflict ? <AlertTriangle size={12} /> : <CheckCircle2 size={12} />}
                            {hasConflict ? 'Conflict' : 'Consistent'}
                          </span>
                        </div>
                        <div className="ak-sim-diff-row">
                          <span className="ak-muted-sm">Simulated</span>
                          <span className={simulation.result.run.isFeasible ? 'ak-status-ok' : 'ak-status-bad'}>
                            {simulation.result.run.isFeasible ? <CheckCircle2 size={12} /> : <AlertTriangle size={12} />}
                            {simulation.result.run.isFeasible ? 'Consistent' : 'Conflict'}
                          </span>
                        </div>
                        <div className="ak-toolbar-group" style={{ marginTop: 8 }}>
                          <button
                            type="button"
                            className="ak-btn ak-btn-signal"
                            disabled={updateAssoc.isPending}
                            onClick={applySimulation}
                          >
                            Apply to site
                          </button>
                          <button type="button" className="ak-btn" onClick={() => setSimulation(null)}>
                            Discard
                          </button>
                        </div>
                      </div>
                    )}
                  </div>
                )}
              </section>

              <section className="ak-agent-section">
                <div className="ak-panel-head">
                  <span className="ak-subtle-label">Drafted proposals</span>
                  <span className="mono ak-muted-sm">{proposedRelations.length} pending</span>
                </div>
                {proposedRelations.length === 0 ? (
                  <p className="ak-muted">No proposed stratigraphic claims awaiting review.</p>
                ) : (
                  <div className="ak-claim-actions">
                    {proposedRelations.map((claim) => (
                      <div key={claim.id} className="ak-proposed-card">
                        <div>
                          Context {contextCode(claim.fromContextId)}{' '}
                          {formatRelationType(claim.relationType).toLowerCase()} Context{' '}
                          {contextCode(claim.toContextId)}
                        </div>
                        {claim.sourceQuote && <blockquote className="ak-quote">"{claim.sourceQuote}"</blockquote>}
                        <div className="ak-toolbar-group">
                          <button
                            type="button"
                            className="ak-btn ak-btn-primary"
                            disabled={updateRel.isPending}
                            onClick={() => updateRel.mutate({ claimId: claim.id, status: 'ACCEPTED' })}
                          >
                            <Check size={12} />
                            Accept
                          </button>
                          <button
                            type="button"
                            className="ak-btn"
                            disabled={updateRel.isPending}
                            onClick={() => updateRel.mutate({ claimId: claim.id, status: 'REJECTED' })}
                          >
                            Reject
                          </button>
                        </div>
                      </div>
                    ))}
                  </div>
                )}
              </section>
            </div>
          </motion.aside>
        </>
      )}
    </AnimatePresence>
  );
}
