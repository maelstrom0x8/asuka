import { Link } from 'react-router-dom';
import { ArrowRight } from 'lucide-react';
import { PublicFooter, PublicHeader } from '../components/PublicChrome';
import './LandingPage.css';

export function MethodologyPage() {
  return (
    <div className="lp-doc-page">
      <PublicHeader />
      <main className="lp-doc-main">
        <span className="lp-z-eyebrow">Methodology</span>
        <h1 className="lp-doc-title">How Asuka reasons about excavation chronology</h1>
        <p className="lp-doc-lead">
          Archaeological chronology breaks when stratigraphic records, radiocarbon dates, and trench notes live in
          disconnected files. Asuka keeps source records immutable and derives every date window and conflict directly
          from accepted evidence.
        </p>

        <div className="lp-doc-grid">
          <section className="lp-doc-card">
            <h2 className="lp-doc-card-title">1. Immutable evidence, reviewable claims</h2>
            <p className="lp-doc-card-body">
              Field notes, finds, and laboratory measurements are never overwritten. Stratigraphic relationships and
              find associations are reviewable claims: reclassifying a coin as suspected intrusive removes its temporal
              constraint without erasing the find or its provenance.
            </p>
          </section>

          <section className="lp-doc-card">
            <h2 className="lp-doc-card-title">2. Minimal conflict isolation</h2>
            <p className="lp-doc-card-body">
              Whenever the sequence cannot be satisfied simultaneously, Asuka extracts the smallest set of
              contradictory claims and links them directly to the trench notes recorded during excavation.
            </p>
          </section>

          <section className="lp-doc-card">
            <h2 className="lp-doc-card-title">3. Rival interpretations and next sample</h2>
            <p className="lp-doc-card-body">
              Multiple site chronologies remain active side by side until evidence rules one out. Undated finds are
              ranked by how decisively a new laboratory date will separate surviving interpretations.
            </p>
          </section>
        </div>

        <div className="lp-doc-cta">
          <Link to="/excavations" className="lp-hero-cta">
            Get started <ArrowRight size={15} />
          </Link>
        </div>
      </main>
      <PublicFooter />
    </div>
  );
}

export function FieldGuidePage() {
  return (
    <div className="lp-doc-page">
      <PublicHeader />
      <main className="lp-doc-main">
        <span className="lp-z-eyebrow">Field Guide</span>
        <h1 className="lp-doc-title">Working through an excavation in Asuka</h1>
        <p className="lp-doc-lead">
          Start a site from scratch or bring in an existing excavation record, then work iteratively from stratigraphic
          matrix to resolved chronology.
        </p>

        <div className="lp-doc-grid">
          <section className="lp-doc-card">
            <h2 className="lp-doc-card-title">Start or import a site</h2>
            <p className="lp-doc-card-body">
              Open the workspace to create a new excavation and record contexts, stratigraphic relations, and field
              notes directly, or import an existing site package.
            </p>
          </section>

          <section className="lp-doc-card">
            <h2 className="lp-doc-card-title">Inspect conflicts and simulate changes</h2>
            <p className="lp-doc-card-body">
              Select any highlighted conflict in the matrix to inspect its linked field notes. Preview reclassifying a
              find before committing any change to the excavation history.
            </p>
          </section>

          <section className="lp-doc-card">
            <h2 className="lp-doc-card-title">Record new dates and review revisions</h2>
            <p className="lp-doc-card-body">
              Enter new radiocarbon results directly in the Chronology view. Every change records an immutable revision
              so you can see exactly how many years each context window tightened.
            </p>
          </section>
        </div>

        <div className="lp-doc-cta">
          <Link to="/excavations" className="lp-hero-cta">
            Get started <ArrowRight size={15} />
          </Link>
        </div>
      </main>
      <PublicFooter />
    </div>
  );
}

export function ChangelogPage() {
  return (
    <div className="lp-doc-page">
      <PublicHeader />
      <main className="lp-doc-main">
        <span className="lp-z-eyebrow">Changelog</span>
        <h1 className="lp-doc-title">Product releases</h1>
        <p className="lp-doc-lead">
          Notable milestones across the Asuka stratigraphic workbench and reasoning engine.
        </p>

        <section className="lp-doc-card">
          <div className="lp-doc-card-head">
            <h2 className="lp-doc-card-title">v0.1.0</h2>
            <span className="mono lp-muted-sm">Initial release</span>
          </div>
          <ul className="lp-doc-list">
            <li>Interactive Harris Matrix across trenches with conflict path highlighting and stratigraphic cones.</li>
            <li>Chronology workspace with calibrated radiocarbon ranges, competing interpretations, and next-sample ranking.</li>
            <li>Immutable revision history with before/after context date-window diffs.</li>
            <li>Goal-directed investigative Agent with before/after simulation sandbox and proposal review queue.</li>
          </ul>
        </section>
      </main>
      <PublicFooter />
    </div>
  );
}
