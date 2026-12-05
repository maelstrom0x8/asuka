import { useState } from 'react';
import { Link } from 'react-router-dom';
import { AlertTriangle, CheckCircle2, Compass, Database, GitBranch, ShieldOff } from 'lucide-react';
import './DesignExploration.css';
import './MotionExploration.css';

interface SwatchSpec {
  name: string;
  token: string;
  hex: string;
  role: string;
}

interface MatrixNodeSpec {
  id: string;
  code: string;
  trench: 'T1' | 'T2';
  label: string;
  windowText: string;
  x: number;
  y: number;
  hull: boolean;
  conflict: boolean;
}

const SWATCHES: readonly SwatchSpec[] = [
  { name: 'Abyss', token: '--palette-abyss', hex: '#081B33', role: 'Matrix canvas / dark ink' },
  { name: 'Navy', token: '--palette-navy', hex: '#0E2747', role: 'Dark elevated surface' },
  { name: 'Lab Paper', token: '--palette-paper', hex: '#F5F5F0', role: 'Light workbench surface' },
  { name: 'Meadow', token: '--palette-meadow', hex: '#5BB561', role: 'Brand mark / consistent' },
  { name: 'Chartreuse', token: '--palette-chartreuse', hex: '#DDF13E', role: 'Focal signal / selected' },
  { name: 'Cobalt', token: '--palette-cobalt', hex: '#1F5696', role: 'Stratigraphic edges / Theory A' },
  { name: 'Teal', token: '--palette-teal', hex: '#0D7A5F', role: 'Entailed / Theory B' },
  { name: 'Vermilion', token: '--palette-vermilion', hex: '#D94436', role: 'Conflict loop / inconsistent' },
  { name: 'Amber', token: '--palette-amber', hex: '#E89B3C', role: 'Intrusive / disputed warning' },
];

const MATRIX_NODES: readonly MatrixNodeSpec[] = [
  { id: 'ctx-105', code: 'C-105', trench: 'T1', label: 'Levelling rubble', windowText: '[1155, +inf]', x: 140, y: 58, hull: false, conflict: false },
  { id: 'ctx-104', code: 'C-104', trench: 'T1', label: 'Destruction lens', windowText: '[1155, 1225]', x: 140, y: 152, hull: true, conflict: true },
  { id: 'ctx-103', code: 'C-103', trench: 'T1', label: 'Occupation floor', windowText: '[1030, 1225]', x: 140, y: 248, hull: false, conflict: true },
  { id: 'ctx-102', code: 'C-102', trench: 'T1', label: 'Foundation wall', windowText: '[1030, 1225]', x: 140, y: 344, hull: false, conflict: false },
  { id: 'ctx-101', code: 'C-101', trench: 'T1', label: 'Basal hearth clay', windowText: '[1030, 1155]', x: 140, y: 440, hull: true, conflict: false },
  { id: 'ctx-203', code: 'C-203', trench: 'T2', label: 'Cobbled yard', windowText: '[1080, +inf]', x: 430, y: 152, hull: false, conflict: false },
  { id: 'ctx-202', code: 'C-202', trench: 'T2', label: 'Primary ditch fill · S-09', windowText: '[1080, 1140]', x: 430, y: 280, hull: true, conflict: false },
  { id: 'ctx-201', code: 'C-201', trench: 'T2', label: 'Boundary ditch cut', windowText: '[-inf, 1140]', x: 430, y: 400, hull: false, conflict: false },
];

const MATRIX_EDGES: readonly { from: string; to: string; label: string; conflict: boolean }[] = [
  { from: 'ctx-105', to: 'ctx-104', label: 'ABOVE', conflict: false },
  { from: 'ctx-104', to: 'ctx-103', label: 'SEALS', conflict: true },
  { from: 'ctx-103', to: 'ctx-102', label: 'ABOVE', conflict: false },
  { from: 'ctx-102', to: 'ctx-101', label: 'ABOVE', conflict: false },
  { from: 'ctx-203', to: 'ctx-202', label: 'SEALS', conflict: false },
  { from: 'ctx-202', to: 'ctx-201', label: 'FILLS', conflict: false },
];

export default function DesignExploration() {
  const [selectedId, setSelectedId] = useState<string>('ctx-104');
  const [coinIntrusive, setCoinIntrusive] = useState<boolean>(false);

  const selectedNode = MATRIX_NODES.find((n) => n.id === selectedId) ?? MATRIX_NODES[1];
  const nodeMap = new Map(MATRIX_NODES.map((n) => [n.id, n]));

  return (
    <div className="dx-page">
      <header className="dx-topbar">
        <div className="dx-brand">
          <img src="/favicon.svg" alt="Asuka" className="dx-brand-mark" />
          <div>
            <div className="dx-wordmark">ASUKA</div>
            <div className="dx-subtitle">Design System Exploration · System Theme (No Toggle)</div>
          </div>
        </div>
        <div className="dx-status-cluster">
          <nav className="mx-nav-links" aria-label="Exploration Views">
            <Link to="/" className="mx-nav-link mx-nav-link-active">
              01 · Tokens & Matrix
            </Link>
            <Link to="/motions" className="mx-nav-link">
              02 · Motions & Shaders
            </Link>
            <Link to="/3ds" className="mx-nav-link">
              03 · 3D Lab
            </Link>
            <Link to="/graphs" className="mx-nav-link">
              04 · Graphs
            </Link>
          </nav>
          <span className={coinIntrusive ? 'dx-pill dx-pill-consistent' : 'dx-pill dx-pill-conflict'}>
            {coinIntrusive ? <CheckCircle2 size={13} /> : <AlertTriangle size={13} />}
            {coinIntrusive ? 'STN CONSISTENT' : 'CONFLICT · GLOBALLY_MINIMUM'}
          </span>
          <span className="dx-pill">
            <ShieldOff size={13} />
            AGENT OFFLINE
          </span>
        </div>
      </header>

      <main className="dx-main">
        <section className="dx-section">
          <div className="dx-section-head">
            <h1 className="dx-section-title">01 · Dual-Polarity Stratigraphic Workbench Preview</h1>
            <span className="dx-section-index">elkjs + Custom SVG · d3-scale Ruler · Split Inspector</span>
          </div>

          <div className="dx-workbench">
            <div className="dx-canvas-pane">
              <div className="dx-canvas-header">
                <span>STRATIGRAPHIC MATRIX · TRANSITIVE-REDUCED DAG · [T1] [T2]</span>
                <div className="dx-canvas-controls">
                  <button
                    type="button"
                    className={!coinIntrusive ? 'dx-btn dx-btn-canvas dx-btn-canvas-active' : 'dx-btn dx-btn-canvas'}
                    onClick={() => setCoinIntrusive(false)}
                  >
                    Conflict State
                  </button>
                  <button
                    type="button"
                    className={coinIntrusive ? 'dx-btn dx-btn-canvas dx-btn-canvas-active' : 'dx-btn dx-btn-canvas'}
                    onClick={() => setCoinIntrusive(true)}
                  >
                    Intrusive Detached
                  </button>
                </div>
              </div>

              <svg viewBox="0 0 660 510" className="dx-matrix-svg" role="img" aria-label="Stratigraphic Matrix Specimen">
                <defs>
                  <pattern id="dx-hatch" width="6" height="6" patternTransform="rotate(45 0 0)" patternUnits="userSpaceOnUse">
                    <line x1="0" y1="0" x2="0" y2="6" stroke="#5BB561" strokeWidth="1.5" strokeOpacity="0.45" />
                  </pattern>
                </defs>

                <line x1="68" y1="30" x2="68" y2="485" stroke="#1C3A5E" strokeWidth="1" />
                {[
                  { year: '1300 CE', y: 60 },
                  { year: '1225 CE', y: 155 },
                  { year: '1155 CE', y: 265 },
                  { year: '1080 CE', y: 365 },
                  { year: '1000 CE', y: 465 },
                ].map((tick) => (
                  <g key={tick.year}>
                    <line x1="62" y1={tick.y} x2="645" y2={tick.y} stroke="#1C3A5E" strokeWidth="1" strokeDasharray="2 4" />
                    <text x="56" y={tick.y + 3} textAnchor="end" fill="#8EA6C2" fontFamily="Iosevka, monospace" fontSize="10">
                      {tick.year}
                    </text>
                  </g>
                ))}

                <text x="140" y="24" fill="#8EA6C2" fontFamily="Iosevka, monospace" fontSize="11">[T1 · STRUCTURE]</text>
                <text x="430" y="24" fill="#8EA6C2" fontFamily="Iosevka, monospace" fontSize="11">[T2 · BOUNDARY DITCH]</text>

                {MATRIX_EDGES.map((edge) => {
                  const from = nodeMap.get(edge.from);
                  const to = nodeMap.get(edge.to);
                  if (!from || !to) return null;
                  const isConflictEdge = !coinIntrusive && edge.conflict;
                  return (
                    <g key={`${edge.from}-${edge.to}`}>
                      <line
                        x1={from.x + 88}
                        y1={from.y + 52}
                        x2={to.x + 88}
                        y2={to.y}
                        stroke={isConflictEdge ? '#D94436' : '#1F5696'}
                        strokeWidth={isConflictEdge ? 2.5 : 1.5}
                      />
                      <text
                        x={from.x + 96}
                        y={(from.y + 52 + to.y) / 2 + 3}
                        fill={isConflictEdge ? '#D94436' : '#8EA6C2'}
                        fontFamily="Iosevka, monospace"
                        fontSize="9"
                      >
                        {edge.label}
                      </text>
                    </g>
                  );
                })}

                {MATRIX_NODES.map((node) => {
                  const isSelected = node.id === selectedId;
                  const isConflictNode = !coinIntrusive && node.conflict;
                  const borderColor = isSelected
                    ? '#DDF13E'
                    : isConflictNode
                      ? '#D94436'
                      : node.hull
                        ? '#5BB561'
                        : '#1C3A5E';

                  return (
                    <g
                      key={node.id}
                      transform={`translate(${node.x}, ${node.y})`}
                      onClick={() => setSelectedId(node.id)}
                      style={{ cursor: 'pointer' }}
                    >
                      <rect
                        width="176"
                        height="52"
                        fill={node.hull ? 'url(#dx-hatch)' : '#0E2747'}
                        stroke={borderColor}
                        strokeWidth={isSelected || isConflictNode ? 2 : 1}
                      />
                      <rect width="176" height="52" fill="#0E2747" fillOpacity={node.hull ? 0.74 : 0} />
                      <rect width="4" height="52" fill={borderColor} />
                      <text x="14" y="21" fill={isSelected ? '#DDF13E' : '#F5F5F0'} fontFamily="Titillium Web, sans-serif" fontWeight="900" fontSize="14">
                        {node.code}
                      </text>
                      <text x="166" y="21" textAnchor="end" fill="#8EA6C2" fontFamily="Iosevka, monospace" fontSize="10">
                        {node.windowText}
                      </text>
                      <text x="14" y="39" fill="#A8BDD6" fontFamily="Titillium Web, sans-serif" fontSize="11">
                        {node.label}
                      </text>
                    </g>
                  );
                })}

                <text x="642" y="498" textAnchor="end" fill="#8EA6C2" fontFamily="Iosevka, monospace" fontSize="9">
                  + HATCH = CONSERVATIVE HULL · CLICK NODE TO INSPECT
                </text>
              </svg>
            </div>

            <aside className="dx-side-pane">
              <div className="dx-panel dx-panel-signal">
                <div className="dx-panel-head">
                  <span className="dx-panel-label">Selected Context · {selectedNode.trench}</span>
                  <span className="mono">{selectedNode.windowText}</span>
                </div>
                <div className="dx-big-code">{selectedNode.code}</div>
                <p className="dx-muted">{selectedNode.label}</p>
              </div>

              <div className="dx-panel">
                <div className="dx-panel-head">
                  <span className="dx-panel-label">Conflict Spotlight</span>
                  <span className={coinIntrusive ? 'dx-pill dx-pill-consistent' : 'dx-pill dx-pill-conflict'}>
                    {coinIntrusive ? 'RESOLVED' : '3 CLAIMS · GLOBALLY_MINIMUM'}
                  </span>
                </div>
                <blockquote className="dx-quote">
                  note-02 · "Root channels and animal burrows observed near the north baulk where copper coin F-04 was recovered."
                </blockquote>
                <div>
                  <button
                    type="button"
                    className="dx-btn dx-btn-primary"
                    onClick={() => setCoinIntrusive((v) => !v)}
                  >
                    {coinIntrusive ? 'Re-enable Coin TPQ Conflict' : 'Mark F-04 SUSPECTED_INTRUSIVE'}
                  </button>
                </div>
              </div>

              <div className="dx-panel">
                <div className="dx-panel-head">
                  <span className="dx-panel-label">Competing Interpretations & Next Investigation</span>
                  <Compass size={15} />
                </div>
                <div className="dx-theory-list">
                  <div className="dx-theory-row">
                    <span><strong>Theory A</strong> · Pre-Destruction Ditch</span>
                    <span className="dx-pill dx-pill-consistent">CONSISTENT</span>
                  </div>
                  <div className="dx-theory-row">
                    <span><strong>Theory B</strong> · Post-Destruction Ditch</span>
                    <span className="dx-pill dx-pill-consistent">CONSISTENT</span>
                  </div>
                </div>
                <div className="dx-panel-label">Top Ranked: Date Sample S-09 (ctx-202) · avgEliminated 0.67</div>
                <div className="dx-breakpoint-bar">
                  <div className="dx-bp-seg dx-bp-a">
                    <strong>[-inf, 1154]</strong>
                    <span>Eliminates B</span>
                  </div>
                  <div className="dx-bp-seg dx-bp-ambig">
                    <strong>[1155, 1225]</strong>
                    <span>Both survive</span>
                  </div>
                  <div className="dx-bp-seg dx-bp-b">
                    <strong>[1226, +inf]</strong>
                    <span>Eliminates A</span>
                  </div>
                </div>
              </div>
            </aside>
          </div>
        </section>

        <section className="dx-section">
          <div className="dx-section-head">
            <h2 className="dx-section-title">02 · Color Tokens & System Polarity</h2>
            <span className="dx-section-index">prefers-color-scheme Automatic · Brand Accent #5BB561</span>
          </div>

          <div className="dx-swatches">
            {SWATCHES.map((s) => (
              <div key={s.token} className="dx-swatch">
                <div className="dx-swatch-chip" style={{ backgroundColor: s.hex }} />
                <div className="dx-swatch-meta">
                  <span className="dx-swatch-name">{s.name}</span>
                  <span className="dx-swatch-hex">{s.hex}</span>
                  <span className="dx-swatch-hex">{s.role}</span>
                </div>
              </div>
            ))}
          </div>
        </section>

        <section className="dx-section">
          <div className="dx-section-head">
            <h2 className="dx-section-title">03 · Typography & Analytical Data Surfaces</h2>
            <span className="dx-section-index">Titillium Web + Iosevka (Tabular Numerals)</span>
          </div>

          <div className="dx-grid-2">
            <div className="dx-card">
              <div className="dx-panel-head">
                <span className="dx-panel-label">Type Specimen</span>
                <GitBranch size={15} />
              </div>
              <div className="dx-type-row">
                <span style={{ fontSize: '2.2rem', fontWeight: 900, letterSpacing: '-0.02em' }}>S-09 · C-202</span>
                <span className="mono">Titillium Web 900</span>
              </div>
              <div className="dx-type-row">
                <span style={{ fontSize: '1.25rem', fontWeight: 700 }}>Stratigraphic Conflict Provenance</span>
                <span className="mono">Titillium Web 700</span>
              </div>
              <div className="dx-type-row">
                <span className="mono" style={{ fontSize: '0.92rem' }}>OxA-41201 · 945 +/- 22 BP · [1030, 1155]</span>
                <span className="mono">Iosevka 400/600</span>
              </div>
            </div>

            <div className="dx-card">
              <div className="dx-panel-head">
                <span className="dx-panel-label">Cross-Run Bound Diff & Read-Only Cypher</span>
                <Database size={15} />
              </div>
              <table className="dx-diff-table">
                <thead>
                  <tr>
                    <th>Context</th>
                    <th>Stage</th>
                    <th>Before</th>
                    <th>After</th>
                    <th>Tightened</th>
                  </tr>
                </thead>
                <tbody>
                  <tr>
                    <td>C-202</td>
                    <td>FORMATION</td>
                    <td>[-inf, 1225]</td>
                    <td>[1080, 1140]</td>
                    <td className="dx-delta-positive">BOUNDED (60y)</td>
                  </tr>
                  <tr>
                    <td>C-104</td>
                    <td>FORMATION</td>
                    <td>[1155, 1225]</td>
                    <td>[1155, 1225]</td>
                    <td>0y</td>
                  </tr>
                </tbody>
              </table>
              <pre className="dx-cypher-box">
{`MATCH (curr:AnalysisRun {id: $runId})-[:SUPERSEDES]->(prev:AnalysisRun)
RETURN curr.id, prev.id, curr.isFeasible`}
              </pre>
            </div>
          </div>
        </section>
      </main>
    </div>
  );
}
