import { Link } from 'react-router-dom';
import { motion } from 'motion/react';
import { ArrowLeft, RotateCcw } from 'lucide-react';
import { usePreferences, type DateNotation, type MatrixDefaultMode } from '../preferences';

const DATE_OPTIONS: readonly { id: DateNotation; label: string; sample: string }[] = [
  { id: 'bce_ce', label: 'BCE / CE', sample: '450 BCE - 980 CE' },
  { id: 'bc_ad', label: 'BC / AD', sample: '450 BC - 980 AD' },
  { id: 'iso', label: 'ISO Signed', sample: '-450 - 980' },
];

export default function SettingsPage() {
  const { preferences, updatePreferences, resetPreferences } = usePreferences();

  return (
    <div className="ak-page">
      <header className="ak-ws-header">
        <div className="ak-brand">
          <Link to="/excavations" className="ak-brand-link">
            <img src="/favicon.svg" alt="Asuka" className="ak-brand-mark" />
            <span className="ak-wordmark">ASUKA</span>
          </Link>
          <span className="ak-header-divider" />
          <span className="ak-header-context">Preferences</span>
        </div>
        <div className="ak-nav-actions">
          <button type="button" className="ak-btn" onClick={resetPreferences}>
            <RotateCcw size={13} />
            Reset defaults
          </button>
          <Link to="/excavations" className="ak-btn">
            <ArrowLeft size={13} />
            Back to Workspace
          </Link>
        </div>
      </header>

      <main className="ak-narrow-main">
        <motion.section
          className="ak-card"
          initial={{ opacity: 0, y: 10 }}
          animate={{ opacity: 1, y: 0 }}
          transition={{ duration: 0.2 }}
        >
          <h2 className="ak-section-title">Chronology and Stratigraphy</h2>

          <div className="ak-setting-row">
            <div>
              <div className="ak-setting-name">Calendar Date Notation</div>
              <p className="ak-muted">How implied context ranges and radiocarbon windows are formatted across the workbench.</p>
            </div>
            <div className="ak-segmented">
              {DATE_OPTIONS.map((opt) => (
                <button
                  key={opt.id}
                  type="button"
                  title={opt.sample}
                  className={preferences.dateNotation === opt.id ? 'ak-btn ak-btn-signal' : 'ak-btn'}
                  onClick={() => updatePreferences({ dateNotation: opt.id })}
                >
                  {opt.label}
                </button>
              ))}
            </div>
          </div>

          <div className="ak-setting-row">
            <div>
              <div className="ak-setting-name">Default Matrix View</div>
              <p className="ak-muted">Open excavations with the simplified Harris Matrix or show all recorded stratigraphic links.</p>
            </div>
            <div className="ak-segmented">
              {(
                [
                  { id: 'reduced', label: 'Simplified' },
                  { id: 'raw', label: 'All relations' },
                ] as const
              ).map((mode: { id: MatrixDefaultMode; label: string }) => (
                <button
                  key={mode.id}
                  type="button"
                  className={preferences.defaultMatrixMode === mode.id ? 'ak-btn ak-btn-signal' : 'ak-btn'}
                  onClick={() => updatePreferences({ defaultMatrixMode: mode.id })}
                >
                  {mode.label}
                </button>
              ))}
            </div>
          </div>
        </motion.section>

        <motion.section
          className="ak-card"
          initial={{ opacity: 0, y: 10 }}
          animate={{ opacity: 1, y: 0 }}
          transition={{ duration: 0.2, delay: 0.05 }}
        >
          <h2 className="ak-section-title">Interface</h2>

          <div className="ak-setting-row">
            <div>
              <div className="ak-setting-name">Reduce Motion</div>
              <p className="ak-muted">Minimize transitions and spring animations across the workbench.</p>
            </div>
            <button
              type="button"
              className={preferences.reduceMotion ? 'ak-btn ak-btn-primary' : 'ak-btn'}
              onClick={() => updatePreferences({ reduceMotion: !preferences.reduceMotion })}
            >
              {preferences.reduceMotion ? 'On' : 'Off'}
            </button>
          </div>
        </motion.section>

        <motion.section
          className="ak-card"
          initial={{ opacity: 0, y: 10 }}
          animate={{ opacity: 1, y: 0 }}
          transition={{ duration: 0.2, delay: 0.1 }}
        >
          <h2 className="ak-section-title">Advanced</h2>

          <div className="ak-setting-row">
            <div>
              <div className="ak-setting-name">Advanced Query Drawer</div>
              <p className="ak-muted">Expose a read-only direct query drawer inside the excavation workbench for technical inspection.</p>
            </div>
            <button
              type="button"
              className={preferences.developerQueryDrawer ? 'ak-btn ak-btn-primary' : 'ak-btn'}
              onClick={() => updatePreferences({ developerQueryDrawer: !preferences.developerQueryDrawer })}
            >
              {preferences.developerQueryDrawer ? 'Enabled' : 'Hidden'}
            </button>
          </div>
        </motion.section>
      </main>
    </div>
  );
}

