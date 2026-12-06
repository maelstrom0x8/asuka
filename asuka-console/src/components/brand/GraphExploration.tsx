import { Link } from 'react-router-dom';
import ElkHarrisMatrixExhibit from '../graphs/ElkHarrisMatrixExhibit';
import ForceRelateGraphExhibit from '../graphs/ForceRelateGraphExhibit';
import RadiocarbonDensityExhibit from '../graphs/RadiocarbonDensityExhibit';
import DecisionTreeSwimlaneExhibit from '../graphs/DecisionTreeSwimlaneExhibit';
import RadialEntailmentExhibit from '../graphs/RadialEntailmentExhibit';
import {
  BRAND_DECISION_BRANCHES,
  BRAND_ENTAILED_PAIRS,
  BRAND_FORCE_EDGES,
  BRAND_FORCE_NODES,
  BRAND_MATRIX_EDGES,
  BRAND_MATRIX_NODES,
  BRAND_RADIOCARBON_SAMPLES,
  BRAND_RING_CONTEXTS,
} from './brandFixtures';
import './DesignExploration.css';
import './MotionExploration.css';
import './GraphExploration.css';

export default function GraphExploration() {
  return (
    <div className="gx-page">
      <header className="dx-topbar">
        <div className="dx-brand">
          <img src="/favicon.svg" alt="Asuka" className="dx-brand-mark" />
          <div>
            <div className="dx-wordmark">ASUKA</div>
            <div className="dx-subtitle">Graphs & Data Visualization Laboratory · ELK · D3 · Force Physics · Chords</div>
          </div>
        </div>
        <nav className="mx-nav-links" aria-label="Exploration Views">
          <Link to="/" className="mx-nav-link">
            01 · Tokens & Matrix
          </Link>
          <Link to="/motions" className="mx-nav-link">
            02 · Motions & Shaders
          </Link>
          <Link to="/3ds" className="mx-nav-link">
            03 · 3D Lab
          </Link>
          <Link to="/graphs" className="mx-nav-link mx-nav-link-active">
            04 · Graphs
          </Link>
        </nav>
      </header>

      <main className="dx-main">
        <section className="dx-section">
          <div className="dx-section-head">
            <h1 className="dx-section-title">01 · ELKjs Orthogonal Harris Matrix + d3-zoom</h1>
            <span className="dx-section-index">Real ELK Layered Routing · Transitive Reduction Toggle · Stratigraphic Cone</span>
          </div>
          <ElkHarrisMatrixExhibit
            nodes={BRAND_MATRIX_NODES}
            edges={BRAND_MATRIX_EDGES}
            initialSelectedId="ctx-104"
          />
        </section>

        <section className="dx-section">
          <div className="dx-section-head">
            <h2 className="dx-section-title">02 · Force-Directed Relate Property Graph</h2>
            <span className="dx-section-index">Live Spring Physics · Draggable Nodes · 2-Hop Conflict FieldNote Expansion</span>
          </div>
          <ForceRelateGraphExhibit
            nodes={BRAND_FORCE_NODES}
            edges={BRAND_FORCE_EDGES}
            initialSelectedId="cs1"
          />
        </section>

        <section className="dx-section">
          <div className="dx-section-head">
            <h2 className="dx-section-title">03 · Calibrated Radiocarbon Probability Density & Conservative Hulls</h2>
            <span className="dx-section-index">d3-scale Calendar Axis · Multi-Modal 14C Curves · Critical Overlap Zone</span>
          </div>
          <RadiocarbonDensityExhibit
            samples={BRAND_RADIOCARBON_SAMPLES}
            domain={[1000, 1270]}
            criticalZone={[1155, 1225]}
          />
        </section>

        <section className="dx-section">
          <div className="dx-section-head">
            <h2 className="dx-section-title">04 · Minimax Decision Tree & Trench Chronology Swimlanes</h2>
            <span className="dx-section-index">Interactive Outcome Simulation · Spring-Animated Trench Columns</span>
          </div>
          <DecisionTreeSwimlaneExhibit
            title="Minimax Outcome Decision Tree · Sample S-09"
            subtitle="Click a critical breakpoint interval to simulate the AMS dating outcome for Sample S-09 and watch surviving interpretations update."
            metricLabel="AVG ELIMINATED: 0.67"
            branches={BRAND_DECISION_BRANCHES}
            interpretations={['Theory A', 'Theory B']}
            domain={[1000, 1300]}
            columnLabels={['[T1]', '[T2]']}
            windowLabel="S-09"
          />
        </section>

        <section className="dx-section">
          <div className="dx-section-head">
            <h2 className="dx-section-title">05 · Radial APSP Entailment Chord Diagram</h2>
            <span className="dx-section-index">Interactive Pairwise Precedence Ring · Strictly Earlier vs Strictly Later</span>
          </div>
          <RadialEntailmentExhibit
            contexts={BRAND_RING_CONTEXTS}
            pairs={BRAND_ENTAILED_PAIRS}
            initialFocused="C-104"
          />
        </section>
      </main>
    </div>
  );
}
