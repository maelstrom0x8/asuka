import { useState } from 'react';
import { motion } from 'motion/react';
import { scaleLinear } from 'd3-scale';

export interface SwimlaneBar {
  col: number;
  code: string;
  start: number;
  end: number;
  color: string;
}

export interface BranchSpec {
  id: string;
  range: string;
  surviving: readonly string[];
  eliminated: readonly string[];
  windowRange: [number, number];
  bars: readonly SwimlaneBar[];
}

export default function DecisionTreeSwimlaneExhibit({
  title,
  subtitle,
  metricLabel,
  branches,
  interpretations,
  domain = [1000, 1300],
  columnLabels = ['[T1]', '[T2]'],
  windowLabel = 'WINDOW',
}: {
  title: string;
  subtitle: string;
  metricLabel: string;
  branches: readonly BranchSpec[];
  interpretations: readonly string[];
  domain?: [number, number];
  columnLabels?: [string, string];
  windowLabel?: string;
}) {
  const [branchId, setBranchId] = useState<string>(branches[0]?.id ?? '');
  const branch = branches.find((b) => b.id === branchId) ?? branches[0];

  if (!branch) {
    return null;
  }

  const yScale = scaleLinear().domain(domain).range([250, 20]);
  const ticks = yScale.ticks(4);

  return (
    <div className="gx-split-2">
      <div className="gx-card">
        <div className="dx-panel-head">
          <span className="dx-panel-label">{title}</span>
          <span className="dx-pill dx-pill-signal">{metricLabel}</span>
        </div>
        <p className="dx-muted">{subtitle}</p>

        <div className="gx-branch-list">
          {branches.map((b) => {
            const active = b.id === branch.id;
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
          {interpretations.map((theory) => {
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
            Trench Chronology Columns · {columnLabels[0]} vs {columnLabels[1]}
          </span>
          <span className="mono" style={{ fontSize: '0.72rem', color: '#ddf13e' }}>
            {windowLabel}: [{branch.windowRange[0]}, {branch.windowRange[1]}]
          </span>
        </div>

        <svg viewBox="0 0 380 280" className="gx-density-svg" role="img" aria-label="Trench Chronology Swimlanes">
          {ticks.map((yr) => (
            <g key={yr}>
              <line x1={52} y1={yScale(yr)} x2={360} y2={yScale(yr)} stroke="#1c3a5e" strokeDasharray="2 4" />
              <text x={44} y={yScale(yr) + 3} textAnchor="end" fill="#8ea6c2" fontFamily="Iosevka, monospace" fontSize="10">
                {yr}
              </text>
            </g>
          ))}

          <text x={130} y={14} textAnchor="middle" fill="#8ea6c2" fontFamily="Iosevka, monospace" fontSize="10">{columnLabels[0]}</text>
          <text x={270} y={14} textAnchor="middle" fill="#8ea6c2" fontFamily="Iosevka, monospace" fontSize="10">{columnLabels[1]}</text>

          {branch.bars.map((bar) => {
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
                  fill="#081b33"
                  fontFamily="Iosevka, monospace"
                  fontSize="10"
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
