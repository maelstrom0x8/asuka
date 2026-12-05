import { Link } from 'react-router-dom';
import ElkHarrisMatrixExhibit from './graphs/ElkHarrisMatrixExhibit';
import ForceRelateGraphExhibit from './graphs/ForceRelateGraphExhibit';
import RadiocarbonDensityExhibit from './graphs/RadiocarbonDensityExhibit';
import DecisionTreeSwimlaneExhibit from './graphs/DecisionTreeSwimlaneExhibit';
import RadialEntailmentExhibit from './graphs/RadialEntailmentExhibit';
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
          <ElkHarrisMatrixExhibit />
        </section>

        <section className="dx-section">
          <div className="dx-section-head">
            <h2 className="dx-section-title">02 · Force-Directed Relate Property Graph</h2>
            <span className="dx-section-index">Live Spring Physics · Draggable Nodes · 2-Hop Conflict FieldNote Expansion</span>
          </div>
          <ForceRelateGraphExhibit />
        </section>

        <section className="dx-section">
          <div className="dx-section-head">
            <h2 className="dx-section-title">03 · Calibrated Radiocarbon Probability Density & Conservative Hulls</h2>
            <span className="dx-section-index">d3-scale Calendar Axis · Multi-Modal 14C Curves · Critical Overlap Zone</span>
          </div>
          <RadiocarbonDensityExhibit />
        </section>

        <section className="dx-section">
          <div className="dx-section-head">
            <h2 className="dx-section-title">04 · Minimax Outcome Decision Tree & Chronological Trench Swimlanes</h2>
            <span className="dx-section-index">Interactive Breakpoint Simulation · Spring-Animated Trench Interval Bars</span>
          </div>
          <DecisionTreeSwimlaneExhibit />
        </section>

        <section className="dx-section">
          <div className="dx-section-head">
            <h2 className="dx-section-title">05 · Radial APSP Entailment Chord Matrix</h2>
            <span className="dx-section-index">D[v, u] &lt; 0 Entailed Orderings · Earlier / Later / Unresolved Breakdown</span>
          </div>
          <RadialEntailmentExhibit />
        </section>
      </main>
    </div>
  );
}
