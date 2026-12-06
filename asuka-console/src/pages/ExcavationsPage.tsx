import { useState, type FormEvent } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { AnimatePresence, motion } from 'motion/react';
import { ArrowRight, Compass, FolderPlus, Plus, Settings, Upload, X } from 'lucide-react';
import { useCreateExcavation, useExcavations } from '../api/queries';

function EmptyStrataIllustration() {
  return (
    <svg viewBox="0 0 680 210" className="ak-empty-strata-svg" aria-hidden="true">
      <defs>
        <linearGradient id="strata-fill-1" x1="0" y1="0" x2="0" y2="1">
          <stop offset="0%" stopColor="rgba(221, 241, 62, 0.14)" />
          <stop offset="100%" stopColor="rgba(8, 27, 51, 0)" />
        </linearGradient>
        <linearGradient id="strata-fill-2" x1="0" y1="0" x2="0" y2="1">
          <stop offset="0%" stopColor="rgba(91, 181, 97, 0.14)" />
          <stop offset="100%" stopColor="rgba(8, 27, 51, 0)" />
        </linearGradient>
      </defs>
      <path
        d="M 0 74 C 110 52, 190 96, 320 78 C 440 62, 540 96, 680 68 L 680 210 L 0 210 Z"
        fill="url(#strata-fill-1)"
      />
      <path
        d="M 0 118 C 130 100, 230 136, 360 120 C 480 104, 570 132, 680 112 L 680 210 L 0 210 Z"
        fill="url(#strata-fill-2)"
      />
      <path
        d="M 0 74 C 110 52, 190 96, 320 78 C 440 62, 540 96, 680 68"
        fill="none"
        stroke="rgba(221, 241, 62, 0.52)"
        strokeWidth="1.2"
      />
      <path
        d="M 0 118 C 130 100, 230 136, 360 120 C 480 104, 570 132, 680 112"
        fill="none"
        stroke="rgba(91, 181, 97, 0.48)"
        strokeWidth="1.2"
      />
      <path
        d="M 0 162 C 150 152, 260 174, 390 160 C 510 148, 590 170, 680 158"
        fill="none"
        stroke="rgba(76, 132, 194, 0.42)"
        strokeWidth="1.2"
        strokeDasharray="4 5"
      />
      <g stroke="rgba(168, 189, 214, 0.2)" strokeWidth="1">
        <line x1="170" y1="24" x2="170" y2="194" />
        <line x1="340" y1="24" x2="340" y2="194" />
        <line x1="510" y1="24" x2="510" y2="194" />
      </g>
      <circle cx="170" cy="77" r="3.5" fill="#ddf13e" />
      <circle cx="340" cy="121" r="3.5" fill="#5bb561" />
      <circle cx="510" cy="156" r="3.5" fill="#4c84c2" />
    </svg>
  );
}

export default function ExcavationsPage() {
  const navigate = useNavigate();
  const { data: excavations, isLoading, error } = useExcavations();
  const createMutation = useCreateExcavation();

  const [createOpen, setCreateOpen] = useState<boolean>(false);
  const [name, setName] = useState<string>('');
  const [siteCode, setSiteCode] = useState<string>('');
  const [license, setLicense] = useState<string>('CC-BY-4.0');

  const handleCreate = (e: FormEvent) => {
    e.preventDefault();
    if (!name.trim()) return;
    createMutation.mutate(
      { name: name.trim(), siteCode: siteCode.trim() || undefined, license: license.trim() || undefined },
      {
        onSuccess: (created) => {
          setCreateOpen(false);
          setName('');
          setSiteCode('');
          navigate(`/excavations/${encodeURIComponent(created.id)}`);
        },
      },
    );
  };

  return (
    <div className="ak-page">
      <header className="ak-ws-header">
        <div className="ak-brand">
          <Link to="/" className="ak-brand-link">
            <img src="/favicon.svg" alt="Asuka" className="ak-brand-mark" />
            <span className="ak-wordmark">ASUKA</span>
          </Link>
          <span className="ak-header-divider" />
          <span className="ak-header-context">Excavations</span>
        </div>

        <div className="ak-nav-actions">
          <button type="button" className="ak-btn ak-btn-signal" onClick={() => setCreateOpen(true)}>
            <Plus size={14} />
            New Excavation
          </button>
          <Link to="/imports" className="ak-btn">
            <Upload size={13} />
            Import Site
          </Link>
          <Link to="/settings" className="ak-btn" aria-label="Preferences">
            <Settings size={13} />
          </Link>
        </div>
      </header>

      <main className="ak-ws-main">
        {error && (
          <div className="ak-alert ak-alert-conflict">
            Unable to load excavations. Verify the local Asuka server is running and refresh.
          </div>
        )}

        {isLoading && (
          <div className="ak-ws-empty-canvas">
            <EmptyStrataIllustration />
            <div className="ak-ws-empty-body">
              <p className="ak-muted">Loading excavations...</p>
            </div>
          </div>
        )}

        {!isLoading && !error && excavations && excavations.length === 0 && (
          <motion.section
            className="ak-ws-empty-canvas"
            initial={{ opacity: 0, y: 12 }}
            animate={{ opacity: 1, y: 0 }}
            transition={{ duration: 0.24 }}
          >
            <EmptyStrataIllustration />
            <div className="ak-ws-empty-body">
              <div className="ak-ws-empty-icon">
                <Compass size={18} color="#ddf13e" />
              </div>
              <h1 className="ak-ws-empty-title">Begin a stratigraphic record</h1>
              <p className="ak-ws-empty-copy">
                Create a new excavation to record contexts, field notes, and dating hypotheses from scratch, or bring
                in an existing site package.
              </p>

              <div className="ak-ws-empty-cards">
                <button type="button" className="ak-ws-action-card" onClick={() => setCreateOpen(true)}>
                  <FolderPlus size={18} color="#ddf13e" />
                  <div className="ak-ws-action-title">Start a new excavation</div>
                  <p className="ak-muted">Set up a fresh site record and add trenches, contexts, and notes interactively.</p>
                  <span className="ak-z-link">
                    Create site <ArrowRight size={13} />
                  </span>
                </button>

                <Link to="/imports" className="ak-ws-action-card">
                  <Upload size={18} color="#5bb561" />
                  <div className="ak-ws-action-title">Import an existing site</div>
                  <p className="ak-muted">Upload or paste an existing stratigraphic dataset to open it immediately.</p>
                  <span className="ak-z-link">
                    Import package <ArrowRight size={13} />
                  </span>
                </Link>
              </div>
            </div>
          </motion.section>
        )}

        {!isLoading && !error && excavations && excavations.length > 0 && (
          <section className="ak-ws-directory">
            <div className="ak-ws-dir-head">
              <div>
                <h1 className="ak-ws-dir-title">Your Excavations</h1>
                <p className="ak-muted">Select a site to open its stratigraphic matrix, chronology, and revision history.</p>
              </div>
              <span className="mono ak-muted-sm">
                {excavations.length} {excavations.length === 1 ? 'site' : 'sites'}
              </span>
            </div>

            <div className="ak-site-grid">
              {excavations.map((exc, idx) => (
                <motion.div
                  key={exc.id}
                  initial={{ opacity: 0, y: 12 }}
                  animate={{ opacity: 1, y: 0 }}
                  transition={{ delay: idx * 0.05, type: 'spring', stiffness: 300, damping: 28 }}
                >
                  <Link to={`/excavations/${encodeURIComponent(exc.id)}`} className="ak-site-card">
                    <div className="ak-panel-head">
                      <span className="mono ak-site-code">{exc.siteCode || exc.id}</span>
                      <span className="mono ak-muted-sm">{exc.license || 'Open'}</span>
                    </div>
                    <div className="ak-site-name">{exc.name}</div>
                    <div className="ak-site-footer">
                      <span className="ak-muted-sm">Stratigraphic workbench</span>
                      <span className="ak-site-open">
                        Open <ArrowRight size={13} />
                      </span>
                    </div>
                  </Link>
                </motion.div>
              ))}
            </div>
          </section>
        )}
      </main>

      <AnimatePresence>
        {createOpen && (
          <>
            <motion.div
              className="ak-modal-backdrop"
              initial={{ opacity: 0 }}
              animate={{ opacity: 1 }}
              exit={{ opacity: 0 }}
              onClick={() => setCreateOpen(false)}
            />
            <motion.div
              className="ak-modal"
              role="dialog"
              aria-modal="true"
              aria-label="New Excavation"
              initial={{ opacity: 0, scale: 0.96, y: 10 }}
              animate={{ opacity: 1, scale: 1, y: 0 }}
              exit={{ opacity: 0, scale: 0.96, y: 10 }}
              transition={{ duration: 0.16 }}
            >
              <div className="ak-panel-head">
                <h2 className="ak-section-title">New Excavation</h2>
                <button type="button" className="ak-btn" onClick={() => setCreateOpen(false)} aria-label="Close">
                  <X size={14} />
                </button>
              </div>
              <form className="ak-form-stack" onSubmit={handleCreate}>
                <label className="ak-field">
                  <span>Site name</span>
                  <input
                    type="text"
                    required
                    placeholder="e.g. Alder Ridge Enclosure"
                    value={name}
                    onChange={(e) => setName(e.target.value)}
                    autoFocus
                  />
                </label>
                <div className="ak-form-row">
                  <label className="ak-field">
                    <span>Site code</span>
                    <input
                      type="text"
                      placeholder="e.g. ALR-26"
                      value={siteCode}
                      onChange={(e) => setSiteCode(e.target.value)}
                    />
                  </label>
                  <label className="ak-field">
                    <span>Data license</span>
                    <input
                      type="text"
                      value={license}
                      onChange={(e) => setLicense(e.target.value)}
                    />
                  </label>
                </div>
                {createMutation.error && (
                  <div className="ak-alert ak-alert-conflict">{createMutation.error.message}</div>
                )}
                <div className="ak-modal-actions">
                  <button type="button" className="ak-btn" onClick={() => setCreateOpen(false)}>
                    Cancel
                  </button>
                  <button
                    type="submit"
                    className="ak-btn ak-btn-signal"
                    disabled={createMutation.isPending || !name.trim()}
                  >
                    {createMutation.isPending ? 'Creating...' : 'Create Excavation'}
                  </button>
                </div>
              </form>
            </motion.div>
          </>
        )}
      </AnimatePresence>
    </div>
  );
}

