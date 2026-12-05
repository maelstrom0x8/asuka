import { useState } from 'react';
import { motion } from 'motion/react';
import { scaleLinear } from 'd3-scale';

type BranchId = 'early' | 'overlap' | 'late';

interface BranchSpec {
  id: BranchId;
  range: string;
  surviving: readonly ('Theory A' | 'Theory B')[];
  eliminated: readonly ('Theory A' | 'Theory B')[];
  s09Window: [number, number];
}

const BRANCHES: readonly BranchSpec[] = [
  { id: 'early', range: '[-inf, 1154]', surviving: ['Theory A'], eliminated: ['Theory B'], s09Window: [1080, 1140] },
  { id: 'overlap', range: '[1155, 1225]', surviving: ['Theory A', 'Theory B'], eliminated: [], s09Window: [1155, 1225] },
  { id: 'late', range: '[1226, +inf]', surviving: ['Theory B'], eliminated: ['Theory A'], s09Window: [1230, 1280] },
];

export default function DecisionTreeSwimlaneExhibit() {
  const [branchId, setBranchId] = useState<BranchId>('early');
  const branch = BRANCHES.find((b) => b.id === branchId) ?? BRANCHES[0];

  const yScale = scaleLinear().domain([1000, 1300]).range([250, 20]);

  const bars = [
    { col: 0, code: 'C-101', start: 1030, end: 1155, color: '#1f5696' },
    { col: 0, code: 'C-104', start: 1155, end: 1225, color: '#5bb561' },
    { col: 1, code: 'C-202 (S-09)', start: branch.s09Window[0], end: branch.s09Window[1], color: '#ddf13e' },
    { col: 1, code: 'C-203', start: branch.s09Window[1], end: 1290, color: '#0d7a5f' },
  ];

  return (
    <div className="gx-split-2">
      <div className="gx-card">
        <div className="dx-panel-head">
          <span className="dx-panel-label">Minimax Outcome Decision Tree · Sample S-09</span>
          <span className="dx-pill dx-pill-signal">AVG ELIMINATED: 0.67</span>
        </div>
        <p className="dx-muted">
          Click a critical breakpoint interval to simulate the AMS dating outcome for Sample S-09 and watch surviving interpretations update.
        </p>

        <div className="gx-branch-list">
          {BRANCHES.map((b) => {
            const active = b.id === branchId;
            return (
              <button
                key={b.id}
                type="button"
                className={active ? 'gx-branch-btn gx-branch-btn-active' : 'gx-branch-btn'}
                onClick={() => setBranchId(b.id)}
              >
                <div className="dx-panel-head">
                  <strong className="mono">{b.range}</strong>
                  <span className="mono" style={{ fontSize: '0.72rem' }}>
                    {b.eliminated.length > 0 ? `ELIMINATES ${b.eliminated.join(', ')}` : 'BOTH SURVIVE'}
                  </span>
                </div>
                <div className="mono" style={{ fontSize: '0.72rem', opacity: 0.85 }}>
                  Surviving: {b.surviving.join(' · ')}
                </div>
              </button>
            );
          })}
        </div>

        <div className="dx-theory-list">
          {(['Theory A', 'Theory B'] as const).map((theory) => {
            const alive = branch.surviving.includes(theory);
            return (
              <div key={theory} className="dx-theory-row">
                <strong>{theory}</strong>
                <span className={alive ? 'dx-pill dx-pill-consistent' : 'dx-pill dx-pill-conflict'}>
                  {alive ? 'CONSISTENT_WITH_EVIDENCE' : 'INCONSISTENT_WITH_EVIDENCE'}
                </span>
              </div>
            );
          })}
        </div>
      </div>

      <div className="gx-card gx-card-dark">
        <div className="dx-panel-head">
          <span className="dx-panel-label" style={{ color: '#9db2cc' }}>
            Trench Chronology Columns · [T1] vs [T2]
          </span>
          <span className="mono" style={{ fontSize: '0.72rem', color: '#ddf13e' }}>
            S-09: [{branch.s09Window[0]}, {branch.s09Window[1]}]
          </span>
        </div>

        <svg viewBox="0 0 380 280" className="gx-density-svg" role="img" aria-label="Trench Chronology Swimlanes">
          {[1000, 1100, 1200, 1300].map((yr) => (
            <g key={yr}>
              <line x1={52} y1={yScale(yr)} x2={360} y2={yScale(yr)} stroke="#1c3a5e" strokeDasharray="2 4" />
              <text x={44} y={yScale(yr) + 3} textAnchor="end" fill="#8ea6c2" fontFamily="Iosevka, monospace" fontSize="10">
                {yr}
              </text>
            </g>
          ))}

          <text x={130} y={14} textAnchor="middle" fill="#8ea6c2" fontFamily="Iosevka, monospace" fontSize="10">[T1]</text>
          <text x={270} y={14} textAnchor="middle" fill="#8ea6c2" fontFamily="Iosevka, monospace" fontSize="10">[T2]</text>

          {bars.map((bar) => {
            const top = yScale(bar.end);
            const h = Math.max(12, yScale(bar.start) - top);
            const x = bar.col === 0 ? 85 : 225;
            return (
              <g key={bar.code}>
                <motion.rect
                  x={x}
                  width={90}
                  fill={bar.color}
                  fillOpacity={0.85}
                  stroke="#081b33"
                  animate={{ y: top, height: h }}
                  transition={{ type: 'spring', stiffness: 260, damping: 24 }}
                />
                <motion.text
                  x={x + 45}
                  textAnchor="middle"
                  fill={bar.color === '#ddf13e' ? '#081b33' : '#f5f5f0'}
                  fontFamily="Iosevka, monospace"
                  fontSize="9.5"
                  fontWeight="600"
                  animate={{ y: top + h / 2 + 3 }}
                  transition={{ type: 'spring', stiffness: 260, damping: 24 }}
                >
                  {bar.code}
                </motion.text>
              </g>
            );
          })}
        </svg>
      </div>
    </div>
  );
}
