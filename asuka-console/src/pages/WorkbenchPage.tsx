import { lazy, Suspense, useState, type FormEvent } from 'react';
import { Link, useNavigate, useParams } from 'react-router-dom';
import { AnimatePresence, motion } from 'motion/react';
import {
  AlertTriangle,
  Bot,
  CheckCircle2,
  Clock,
  Download,
  FilePlus,
  GitBranch,
  History,
  Link2,
  Plus,
  Settings,
  X,
} from 'lucide-react';
import type { RelationType } from '../api/types';
import {
  useAddContext,
  useAddFieldNote,
  useAddRelation,
  useExcavations,
  useWorkspace,
} from '../api/queries';
import { exportOxCalCql } from '../api/client';
import { usePreferences } from '../preferences';
import ConflictSpotlight from '../components/ConflictSpotlight';
import EvidenceChainPanel from '../components/EvidenceChainPanel';
import InterpretationsPanel from '../components/InterpretationsPanel';
import RadiocarbonDensity from '../components/RadiocarbonDensity';
import RevisionHistory from '../components/RevisionHistory';
import AgentDrawer from '../components/AgentDrawer';
import { formatBoundWindow } from '../components/matrixLayout';

const StratigraphicMatrix = lazy(() => import('../components/StratigraphicMatrix'));

type StageTab = 'matrix' | 'chronology' | 'history';
type ActiveModal = null | 'context' | 'relation' | 'note' | 'export';

const STAGE_TABS: readonly { id: StageTab; label: string }[] = [
  { id: 'matrix', label: 'Matrix' },
  { id: 'chronology', label: 'Chronology' },
  { id: 'history', label: 'History' },
];

const RELATION_OPTIONS: readonly { value: RelationType; label: string }[] = [
  { value: 'ABOVE', label: 'Above (later than)' },
  { value: 'CUTS', label: 'Cuts' },
  { value: 'FILLS', label: 'Fills' },
  { value: 'SEALS', label: 'Seals' },
  { value: 'ABUTS', label: 'Abuts' },
  { value: 'CONTEMPORARY_WITH', label: 'Contemporary with' },
  { value: 'EQUIVALENT_INTERVAL', label: 'Equivalent to' },
  { value: 'CORRELATES_WITH', label: 'Correlates with' },
];

export default function WorkbenchPage() {
  const { id } = useParams<{ id: string }>();
  const navigate = useNavigate();
  const { preferences } = usePreferences();
  const notation = preferences.dateNotation;

  const { data: excavations } = useExcavations();
  const { data: workspace, isLoading, error } = useWorkspace(id);

  const addContext = useAddContext(id ?? '');
  const addRelation = useAddRelation(id ?? '');
  const addNote = useAddFieldNote(id ?? '');

  const [activeTab, setActiveTab] = useState<StageTab>('matrix');
  const [selectedContextId, setSelectedContextId] = useState<string>('');
  const [agentOpen, setAgentOpen] = useState<boolean>(false);
  const [modal, setModal] = useState<ActiveModal>(null);

  const [ctxCode, setCtxCode] = useState<string>('');
  const [ctxTrench, setCtxTrench] = useState<string>('Trench A');
  const [ctxType, setCtxType] = useState<string>('DEPOSIT');
  const [ctxDesc, setCtxDesc] = useState<string>('');

  const [relFrom, setRelFrom] = useState<string>('');
  const [relTo, setRelTo] = useState<string>('');
  const [relType, setRelType] = useState<RelationType>('ABOVE');
  const [relNoteId, setRelNoteId] = useState<string>('');
  const [relQuote, setRelQuote] = useState<string>('');

  const [noteAuthor, setNoteAuthor] = useState<string>('');
  const [noteText, setNoteText] = useState<string>('');

  const [exportText, setExportText] = useState<string | null>(null);
  const [exportError, setExportError] = useState<string | null>(null);
  const [exportLoading, setExportLoading] = useState<boolean>(false);

  if (isLoading) {
    return (
      <div className="ak-page ak-center">
        <span className="ak-muted">Loading excavation...</span>
      </div>
    );
  }

  if (error || !workspace) {
    return (
      <div className="ak-page ak-center">
        <div className="ak-card" style={{ maxWidth: 460 }}>
          <div className="ak-alert ak-alert-conflict">
            {error instanceof Error ? error.message : `Excavation '${id ?? ''}' could not be loaded.`}
          </div>
          <Link to="/excavations" className="ak-btn ak-btn-signal">
            Return to Excavations
          </Link>
        </div>
      </div>
    );
  }

  const effectiveSelectedId = workspace.contexts.some((c) => c.id === selectedContextId)
    ? selectedContextId
    : (workspace.contexts[0]?.id ?? '');

  const selectedContext = workspace.contexts.find((c) => c.id === effectiveSelectedId);
  const selectedBound = workspace.latestAnalysis.impliedBounds.find(
    (b) => b.contextId === effectiveSelectedId && b.stage === 'FORMATION',
  );
  const selectedNotes = workspace.fieldNotes.filter((n) => n.contextId === effectiveSelectedId);
  const isFeasible = workspace.latestAnalysis.run.isFeasible;
  const pendingProposals = workspace.relationClaims.filter((c) => c.status === 'PROPOSED').length;

  const openExportModal = async () => {
    setModal('export');
    setExportError(null);
    setExportLoading(true);
    try {
      const cql = await exportOxCalCql(workspace.excavation.id);
      setExportText(cql);
    } catch (err) {
      setExportError(err instanceof Error ? err.message : 'Unable to prepare chronology export.');
      setExportText(null);
    } finally {
      setExportLoading(false);
    }
  };

  const downloadExport = () => {
    if (!exportText) return;
    const blob = new Blob([exportText], { type: 'text/plain;charset=utf-8' });
    const url = URL.createObjectURL(blob);
    const a = document.createElement('a');
    a.href = url;
    a.download = `${workspace.excavation.siteCode || workspace.excavation.id}.oxcal`;
    a.click();
    URL.revokeObjectURL(url);
  };

  const submitContext = (e: FormEvent) => {
    e.preventDefault();
    if (!ctxCode.trim()) return;
    addContext.mutate(
      { code: ctxCode.trim(), trench: ctxTrench.trim(), contextType: ctxType, description: ctxDesc.trim() },
      {
        onSuccess: () => {
          setCtxCode('');
          setCtxDesc('');
          setModal(null);
        },
      },
    );
  };

  const submitRelation = (e: FormEvent) => {
    e.preventDefault();
    const fromId = relFrom || workspace.contexts[0]?.id || '';
    const toId = relTo || workspace.contexts[1]?.id || '';
    const effectiveNoteId = relNoteId || workspace.fieldNotes[0]?.id || '';
    if (!fromId || !toId || fromId === toId || !effectiveNoteId || !relQuote.trim()) return;
    addRelation.mutate(
      {
        fromContextId: fromId,
        toContextId: toId,
        relationType: relType,
        noteId: effectiveNoteId,
        sourceQuote: relQuote.trim(),
      },
      {
        onSuccess: () => {
          setRelNoteId('');
          setRelQuote('');
          setModal(null);
        },
      },
    );
  };

  const submitNote = (e: FormEvent) => {
    e.preventDefault();
    if (!effectiveSelectedId || !noteText.trim()) return;
    addNote.mutate(
      { contextId: effectiveSelectedId, author: noteAuthor.trim() || 'Field Archaeologist', text: noteText.trim() },
      {
        onSuccess: () => {
          setNoteText('');
          setModal(null);
        },
      },
    );
  };

  return (
    <div className="ak-wb-shell">
      <header className="ak-ws-header">
        <div className="ak-brand">
          <Link to="/excavations" className="ak-brand-link">
            <img src="/favicon.svg" alt="Asuka" className="ak-brand-mark" />
            <span className="ak-wordmark">ASUKA</span>
          </Link>
          <span className="ak-header-divider" />
          <select
            className="ak-site-switcher"
            aria-label="Switch excavation"
            value={workspace.excavation.id}
            onChange={(e) => navigate(`/excavations/${encodeURIComponent(e.target.value)}`)}
          >
            {(excavations ?? [workspace.excavation]).map((site) => (
              <option key={site.id} value={site.id}>
                {site.siteCode ? `${site.siteCode} · ${site.name}` : site.name}
              </option>
            ))}
          </select>
        </div>

        <nav className="ak-stage-tabs" role="tablist" aria-label="Workbench Views">
          {STAGE_TABS.map((tab) => {
            const active = tab.id === activeTab;
            return (
              <button
                key={tab.id}
                type="button"
                role="tab"
                aria-selected={active}
                className={active ? 'ak-stage-tab ak-stage-tab-active' : 'ak-stage-tab'}
                onClick={() => setActiveTab(tab.id)}
              >
                {active && (
                  <motion.span
                    layoutId="ak-workbench-tab-pill"
                    className="ak-stage-tab-pill"
                    transition={{ type: 'spring', stiffness: 420, damping: 32 }}
                  />
                )}
                {tab.id === 'matrix' && <GitBranch size={13} />}
                {tab.id === 'chronology' && <Clock size={13} />}
                {tab.id === 'history' && <History size={13} />}
                {tab.label}
              </button>
            );
          })}
        </nav>

        <div className="ak-nav-actions">
          <button type="button" className="ak-btn" onClick={() => setModal('context')}>
            <Plus size={13} />
            Context
          </button>
          {workspace.contexts.length >= 2 && (
            <button
              type="button"
              className="ak-btn"
              onClick={() => {
                setRelFrom(workspace.contexts[0]?.id ?? '');
                setRelTo(workspace.contexts[1]?.id ?? '');
                setModal('relation');
              }}
            >
              <Link2 size={13} />
              Relation
            </button>
          )}
          <span className={isFeasible ? 'ak-status-ok' : 'ak-status-bad'}>
            {isFeasible ? <CheckCircle2 size={13} /> : <AlertTriangle size={13} />}
            {isFeasible ? 'Consistent' : 'Conflict'}
          </span>
          <button type="button" className="ak-btn" onClick={() => void openExportModal()}>
            <Download size={13} />
            Export
          </button>
          <Link to="/settings" className="ak-btn" aria-label="Preferences">
            <Settings size={13} />
          </Link>
        </div>
      </header>

      <div className="ak-wb-body">
        <main className="ak-wb-stage">
          <AnimatePresence mode="wait">
            <motion.div
              key={activeTab}
              className="ak-stage-motion"
              initial={{ opacity: 0, y: 6 }}
              animate={{ opacity: 1, y: 0 }}
              exit={{ opacity: 0, y: -6 }}
              transition={{ duration: 0.16 }}
            >
              {activeTab === 'matrix' && (
                <Suspense fallback={<div className="ak-center ak-muted">Preparing matrix...</div>}>
                  <StratigraphicMatrix
                    workspace={workspace}
                    selectedContextId={effectiveSelectedId}
                    onSelectContext={setSelectedContextId}
                  />
                </Suspense>
              )}

              {activeTab === 'chronology' && (
                <div className="ak-inspector-stage">
                  <div className="ak-card">
                    <div className="ak-panel-head">
                      <h2 className="ak-section-title">
                        Calibrated Radiocarbon Dates ({workspace.datedSamples.length})
                      </h2>
                    </div>
                    <RadiocarbonDensity samples={workspace.datedSamples} />
                  </div>

                  <div className="ak-card">
                    <h2 className="ak-section-title">Implied Formation Windows</h2>
                    {workspace.contexts.length === 0 ? (
                      <p className="ak-muted">Add stratigraphic contexts to compute formation date windows.</p>
                    ) : (
                      <div className="ak-table-wrap">
                        <table className="ak-table mono">
                          <thead>
                            <tr>
                              <th>Context</th>
                              <th>Trench</th>
                              <th>Type</th>
                              <th>Formation range</th>
                              <th>Description</th>
                            </tr>
                          </thead>
                          <tbody>
                            {workspace.contexts.map((ctx) => {
                              const b = workspace.latestAnalysis.impliedBounds.find(
                                (ib) => ib.contextId === ctx.id && ib.stage === 'FORMATION',
                              );
                              return (
                                <tr
                                  key={ctx.id}
                                  className={ctx.id === effectiveSelectedId ? 'ak-row-selected' : undefined}
                                  onClick={() => setSelectedContextId(ctx.id)}
                                  style={{ cursor: 'pointer' }}
                                >
                                  <td>{ctx.code}</td>
                                  <td>{ctx.trench}</td>
                                  <td>{ctx.contextType}</td>
                                  <td>{formatBoundWindow(b, notation)}</td>
                                  <td>{ctx.description}</td>
                                </tr>
                              );
                            })}
                          </tbody>
                        </table>
                      </div>
                    )}
                  </div>
                </div>
              )}

              {activeTab === 'history' && <RevisionHistory workspace={workspace} />}
            </motion.div>
          </AnimatePresence>
        </main>

        <aside className="ak-wb-inspector">
          {selectedContext ? (
            <div className="ak-inspector-section ak-inspector-signal">
              <div className="ak-panel-head">
                <span className="ak-subtle-label">{selectedContext.trench}</span>
                <span className="mono ak-muted-sm">{formatBoundWindow(selectedBound, notation)}</span>
              </div>
              <div className="ak-panel-head">
                <div className="ak-big-code">Context {selectedContext.code}</div>
                <button type="button" className="ak-btn" onClick={() => setModal('note')}>
                  <FilePlus size={12} />
                  Add note
                </button>
              </div>
              <p className="ak-muted">{selectedContext.description || selectedContext.contextType}</p>
              {selectedNotes.map((note) => (
                <blockquote key={note.id} className="ak-quote-on-signal">
                  <div>"{note.text}"</div>
                  <div className="ak-muted-sm" style={{ marginTop: 4 }}>
                    {note.author}
                  </div>
                </blockquote>
              ))}
            </div>
          ) : (
            <div className="ak-inspector-section">
              <div className="ak-subtle-label">Selected context</div>
              <p className="ak-muted">Create a context to view its date range and trench notes here.</p>
            </div>
          )}

          {selectedContext && (
            <EvidenceChainPanel excavationId={workspace.excavation.id} contextId={selectedContext.id} />
          )}
          <ConflictSpotlight workspace={workspace} />
          <InterpretationsPanel workspace={workspace} />
        </aside>
      </div>

      <footer className="ak-wb-footer">
        <span className="mono">{workspace.excavation.siteCode || workspace.excavation.id}</span>
        <span>
          {workspace.contexts.length} {workspace.contexts.length === 1 ? 'context' : 'contexts'} ·{' '}
          {workspace.runHistory.length} {workspace.runHistory.length === 1 ? 'revision' : 'revisions'}
        </span>
      </footer>

      {!agentOpen && (
        <motion.button
          type="button"
          className="ak-agent-fab"
          disabled={!workspace.agentOnline}
          onClick={() => {
            if (workspace.agentOnline) {
              setAgentOpen(true);
            }
          }}
          initial={{ opacity: 0, y: 12 }}
          animate={{ opacity: 1, y: 0 }}
          whileHover={workspace.agentOnline ? { y: -2 } : undefined}
          aria-label={workspace.agentOnline ? 'Open AI Agent' : 'AI Agent unavailable'}
          title={workspace.agentOnline ? 'Open AI Agent' : 'AI Agent unavailable'}
        >
          <Bot size={16} />
          <span>Agent</span>
          {workspace.agentOnline && (!isFeasible || pendingProposals > 0) && <span className="ak-agent-fab-dot" />}
        </motion.button>
      )}

      <AgentDrawer
        open={agentOpen}
        onClose={() => setAgentOpen(false)}
        workspace={workspace}
        onFocusContext={(ctxId) => {
          setSelectedContextId(ctxId);
          setActiveTab('matrix');
        }}
      />

      <AnimatePresence>
        {modal && (
          <>
            <motion.div
              className="ak-modal-backdrop"
              initial={{ opacity: 0 }}
              animate={{ opacity: 1 }}
              exit={{ opacity: 0 }}
              onClick={() => setModal(null)}
            />
            <motion.div
              className="ak-modal"
              role="dialog"
              aria-modal="true"
              initial={{ opacity: 0, scale: 0.96, y: 10 }}
              animate={{ opacity: 1, scale: 1, y: 0 }}
              exit={{ opacity: 0, scale: 0.96, y: 10 }}
              transition={{ duration: 0.16 }}
            >
              {modal === 'context' && (
                <>
                  <div className="ak-panel-head">
                    <h2 className="ak-section-title">Add Stratigraphic Context</h2>
                    <button type="button" className="ak-btn" onClick={() => setModal(null)}>
                      <X size={14} />
                    </button>
                  </div>
                  <form className="ak-form-stack" onSubmit={submitContext}>
                    <div className="ak-form-row">
                      <label className="ak-field">
                        <span>Context code</span>
                        <input
                          required
                          placeholder="e.g. 105"
                          value={ctxCode}
                          onChange={(e) => setCtxCode(e.target.value)}
                          autoFocus
                        />
                      </label>
                      <label className="ak-field">
                        <span>Trench</span>
                        <input value={ctxTrench} onChange={(e) => setCtxTrench(e.target.value)} />
                      </label>
                    </div>
                    <label className="ak-field">
                      <span>Context type</span>
                      <select value={ctxType} onChange={(e) => setCtxType(e.target.value)}>
                        <option value="DEPOSIT">Deposit</option>
                        <option value="CUT">Cut</option>
                        <option value="FILL">Fill</option>
                        <option value="SURFACE">Surface</option>
                        <option value="STRUCTURE">Structure</option>
                      </select>
                    </label>
                    <label className="ak-field">
                      <span>Description</span>
                      <textarea
                        className="ak-textarea"
                        rows={3}
                        placeholder="Describe soil composition, inclusions, or stratigraphic position..."
                        value={ctxDesc}
                        onChange={(e) => setCtxDesc(e.target.value)}
                      />
                    </label>
                    {addContext.error && <div className="ak-alert ak-alert-conflict">{addContext.error.message}</div>}
                    <div className="ak-modal-actions">
                      <button type="button" className="ak-btn" onClick={() => setModal(null)}>
                        Cancel
                      </button>
                      <button type="submit" className="ak-btn ak-btn-signal" disabled={addContext.isPending}>
                        {addContext.isPending ? 'Saving...' : 'Add Context'}
                      </button>
                    </div>
                  </form>
                </>
              )}

              {modal === 'relation' && (
                <>
                  <div className="ak-panel-head">
                    <h2 className="ak-section-title">Add Stratigraphic Relation</h2>
                    <button type="button" className="ak-btn" onClick={() => setModal(null)}>
                      <X size={14} />
                    </button>
                  </div>
                  <form className="ak-form-stack" onSubmit={submitRelation}>
                    <div className="ak-form-row">
                      <label className="ak-field">
                        <span>From context</span>
                        <select value={relFrom} onChange={(e) => setRelFrom(e.target.value)}>
                          {workspace.contexts.map((c) => (
                            <option key={c.id} value={c.id}>
                              Context {c.code} ({c.trench})
                            </option>
                          ))}
                        </select>
                      </label>
                      <label className="ak-field">
                        <span>Relation</span>
                        <select value={relType} onChange={(e) => setRelType(e.target.value as RelationType)}>
                          {RELATION_OPTIONS.map((opt) => (
                            <option key={opt.value} value={opt.value}>
                              {opt.label}
                            </option>
                          ))}
                        </select>
                      </label>
                    </div>
                    <label className="ak-field">
                      <span>To context</span>
                      <select value={relTo} onChange={(e) => setRelTo(e.target.value)}>
                        {workspace.contexts.map((c) => (
                          <option key={c.id} value={c.id}>
                            Context {c.code} ({c.trench})
                          </option>
                        ))}
                      </select>
                    </label>
                    <label className="ak-field">
                      <span>Supporting field note (required)</span>
                      <select
                        required
                        value={relNoteId || workspace.fieldNotes[0]?.id || ''}
                        onChange={(e) => setRelNoteId(e.target.value)}
                      >
                        {workspace.fieldNotes.length === 0 && (
                          <option value="">Add a field note to a context first</option>
                        )}
                        {workspace.fieldNotes.map((n) => {
                          const ctx = workspace.contexts.find((c) => c.id === n.contextId);
                          const snippet = n.text.length > 52 ? `${n.text.slice(0, 52)}...` : n.text;
                          return (
                            <option key={n.id} value={n.id}>
                              {ctx ? `[${ctx.code}] ` : ''}{n.author}: {snippet}
                            </option>
                          );
                        })}
                      </select>
                    </label>
                    <label className="ak-field">
                      <span>Verbatim quote from selected note (required)</span>
                      <textarea
                        className="ak-textarea"
                        rows={2}
                        required
                        placeholder="Paste an exact verbatim quote from the selected field note..."
                        value={relQuote}
                        onChange={(e) => setRelQuote(e.target.value)}
                      />
                    </label>
                    {addRelation.error && <div className="ak-alert ak-alert-conflict">{addRelation.error.message}</div>}
                    <div className="ak-modal-actions">
                      <button type="button" className="ak-btn" onClick={() => setModal(null)}>
                        Cancel
                      </button>
                      <button
                        type="submit"
                        className="ak-btn ak-btn-signal"
                        disabled={
                          addRelation.isPending ||
                          relFrom === relTo ||
                          workspace.fieldNotes.length === 0 ||
                          !relQuote.trim()
                        }
                      >
                        {addRelation.isPending ? 'Saving...' : 'Add Relation'}
                      </button>
                    </div>
                  </form>
                </>
              )}

              {modal === 'note' && selectedContext && (
                <>
                  <div className="ak-panel-head">
                    <h2 className="ak-section-title">Add Field Note · Context {selectedContext.code}</h2>
                    <button type="button" className="ak-btn" onClick={() => setModal(null)}>
                      <X size={14} />
                    </button>
                  </div>
                  <form className="ak-form-stack" onSubmit={submitNote}>
                    <label className="ak-field">
                      <span>Recorded by</span>
                      <input
                        placeholder="Field Archaeologist"
                        value={noteAuthor}
                        onChange={(e) => setNoteAuthor(e.target.value)}
                      />
                    </label>
                    <label className="ak-field">
                      <span>Observation</span>
                      <textarea
                        className="ak-textarea"
                        rows={4}
                        required
                        placeholder="Record soil boundaries, disturbance, or artifact context..."
                        value={noteText}
                        onChange={(e) => setNoteText(e.target.value)}
                        autoFocus
                      />
                    </label>
                    {addNote.error && <div className="ak-alert ak-alert-conflict">{addNote.error.message}</div>}
                    <div className="ak-modal-actions">
                      <button type="button" className="ak-btn" onClick={() => setModal(null)}>
                        Cancel
                      </button>
                      <button type="submit" className="ak-btn ak-btn-signal" disabled={addNote.isPending}>
                        {addNote.isPending ? 'Saving...' : 'Save Note'}
                      </button>
                    </div>
                  </form>
                </>
              )}

              {modal === 'export' && (
                <>
                  <div className="ak-panel-head">
                    <h2 className="ak-section-title">Export Chronology</h2>
                    <button type="button" className="ak-btn" onClick={() => setModal(null)}>
                      <X size={14} />
                    </button>
                  </div>
                  <p className="ak-muted">
                    Exports the conflict-free sequence and laboratory radiocarbon dates as an OxCal script (
                    <code>.oxcal</code>). Samples without raw laboratory measurements are never synthesized.
                  </p>
                  {exportLoading && <p className="ak-muted">Preparing export...</p>}
                  {exportError && <div className="ak-alert ak-alert-conflict">{exportError}</div>}
                  {exportText && <pre className="ak-code-block mono">{exportText}</pre>}
                  <div className="ak-modal-actions">
                    <button type="button" className="ak-btn" onClick={() => setModal(null)}>
                      Close
                    </button>
                    {exportText && (
                      <button type="button" className="ak-btn ak-btn-signal" onClick={downloadExport}>
                        <Download size={13} />
                        Download .oxcal
                      </button>
                    )}
                  </div>
                </>
              )}
            </motion.div>
          </>
        )}
      </AnimatePresence>
    </div>
  );
}

