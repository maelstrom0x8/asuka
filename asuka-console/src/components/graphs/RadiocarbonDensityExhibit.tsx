import { useMemo, useState } from 'react';
import { scaleLinear } from 'd3-scale';

export interface SampleCurve {
  id: string;
  label: string;
  color: string;
  hull: [number, number];
  peaks: readonly { center: number; sigma: number; weight: number }[];
}

function densityAt(sample: SampleCurve, year: number): number {
  let sum = 0;
  for (const p of sample.peaks) {
    const z = (year - p.center) / p.sigma;
    sum += p.weight * Math.exp(-0.5 * z * z);
  }
  return sum;
}

export default function RadiocarbonDensityExhibit({
  samples,
  domain = [1000, 1270],
  criticalZone,
}: {
  samples: readonly SampleCurve[];
  domain?: [number, number];
  criticalZone?: [number, number];
}) {
  const [activeSampleId, setActiveSampleId] = useState<string>('ALL');
  const [showCriticalZone, setShowCriticalZone] = useState<boolean>(Boolean(criticalZone));
  const [hoverYear, setHoverYear] = useState<number | null>(Math.round((domain[0] + domain[1]) / 2));

  const width = 820;
  const height = 270;
  const padL = 52;
  const padR = 24;
  const padT = 26;
  const padB = 40;

  const xScale = useMemo(() => scaleLinear().domain(domain).range([padL, width - padR]), [domain]);
  const yScale = useMemo(() => scaleLinear().domain([0, 1.1]).range([height - padB, padT]), []);

  const bins = useMemo(() => {
    const out: number[] = [];
    for (let y = domain[0] + 5; y <= domain[1] - 5; y += 5) {
      out.push(y);
    }
    return out;
  }, [domain]);

  const ticks = useMemo(() => xScale.ticks(6), [xScale]);

  const visibleSamples = useMemo(
    () => (activeSampleId === 'ALL' ? samples : samples.filter((s) => s.id === activeSampleId)),
    [samples, activeSampleId],
  );

  return (
    <div className="gx-card gx-card-dark">
      <div className="gx-toolbar">
        <div className="gx-toolbar-group">
          <button
            type="button"
            className={activeSampleId === 'ALL' ? 'dx-btn dx-btn-canvas dx-btn-canvas-active' : 'dx-btn dx-btn-canvas'}
            onClick={() => setActiveSampleId('ALL')}
          >
            All Samples
          </button>
          {samples.map((s) => (
            <button
              key={s.id}
              type="button"
              className={activeSampleId === s.id ? 'dx-btn dx-btn-canvas dx-btn-canvas-active' : 'dx-btn dx-btn-canvas'}
              onClick={() => setActiveSampleId(s.id)}
            >
              {s.id.toUpperCase()}
            </button>
          ))}
        </div>
        {criticalZone && (
          <button
            type="button"
            className={showCriticalZone ? 'dx-btn dx-pill-conflict' : 'dx-btn dx-btn-canvas'}
            onClick={() => setShowCriticalZone((v) => !v)}
          >
            {showCriticalZone ? 'Critical Breakpoint Zone: ON' : 'Critical Breakpoint Zone: OFF'}
          </button>
        )}
      </div>

      <div className="gx-density-wrap">
        <svg
          viewBox={`0 0 ${width} ${height}`}
          className="gx-density-svg"
          onPointerMove={(e) => {
            const rect = e.currentTarget.getBoundingClientRect();
            const px = ((e.clientX - rect.left) / rect.width) * width;
            const year = Math.round(xScale.invert(px));
            if (year >= domain[0] && year <= domain[1]) {
              setHoverYear(year);
            }
          }}
          role="img"
          aria-label="Calibrated Radiocarbon Probability Distributions"
        >
          {showCriticalZone && criticalZone && (
            <g>
              <rect
                x={xScale(criticalZone[0])}
                y={padT}
                width={xScale(criticalZone[1]) - xScale(criticalZone[0])}
                height={height - padT - padB}
                fill="#d94436"
                fillOpacity={0.14}
              />
              <line x1={xScale(criticalZone[0])} y1={padT} x2={xScale(criticalZone[0])} y2={height - padB} stroke="#d94436" strokeDasharray="3 3" />
              <line x1={xScale(criticalZone[1])} y1={padT} x2={xScale(criticalZone[1])} y2={height - padB} stroke="#d94436" strokeDasharray="3 3" />
              <text x={xScale((criticalZone[0] + criticalZone[1]) / 2)} y={padT + 12} textAnchor="middle" fill="#e89b3c" fontFamily="Iosevka, monospace" fontSize="9.5">
                OVERLAP [{criticalZone[0]}, {criticalZone[1]}]
              </text>
            </g>
          )}

          {ticks.map((tick) => (
            <g key={tick}>
              <line x1={xScale(tick)} y1={padT} x2={xScale(tick)} y2={height - padB} stroke="#1c3a5e" strokeWidth="1" strokeDasharray="2 4" />
              <text x={xScale(tick)} y={height - 16} textAnchor="middle" fill="#8ea6c2" fontFamily="Iosevka, monospace" fontSize="10">
                {tick} CE
              </text>
            </g>
          ))}

          {visibleSamples.map((sample) => (
            <g key={sample.id}>
              {bins.map((year) => {
                const d = densityAt(sample, year);
                if (d < 0.03) return null;
                const barH = Math.max(2, yScale(0) - yScale(d));
                return (
                  <rect
                    key={`${sample.id}-${year}`}
                    x={xScale(year) - 4}
                    y={yScale(d)}
                    width={8}
                    height={barH}
                    fill={sample.color}
                    fillOpacity={0.78}
                  />
                );
              })}

              <line
                x1={xScale(sample.hull[0])}
                y1={height - padB + 4}
                x2={xScale(sample.hull[1])}
                y2={height - padB + 4}
                stroke={sample.color}
                strokeWidth="3"
              />
            </g>
          ))}

          {hoverYear !== null && (
            <g>
              <line x1={xScale(hoverYear)} y1={padT} x2={xScale(hoverYear)} y2={height - padB} stroke="#ddf13e" strokeWidth="1.2" />
              <text x={xScale(hoverYear) + 6} y={padT + 26} fill="#ddf13e" fontFamily="Iosevka, monospace" fontSize="10">
                {hoverYear} CE
              </text>
            </g>
          )}
        </svg>

        <div className="gx-legend-bar">
          {visibleSamples.map((s) => (
            <span key={s.id}>
              <i className="gx-dot" style={{ background: s.color }} />
              {s.label}
              {hoverYear !== null ? ` · p=${densityAt(s, hoverYear).toFixed(2)}` : ''}
            </span>
          ))}
        </div>
      </div>
    </div>
  );
}
