import { useMemo, useState } from 'react';
import { scaleLinear } from 'd3-scale';

interface SampleCurve {
  id: string;
  label: string;
  color: string;
  hull: [number, number];
  peaks: readonly { center: number; sigma: number; weight: number }[];
}

const SAMPLES: readonly SampleCurve[] = [
  {
    id: 'oxa-41201',
    label: 'OxA-41201 · C-101 Hearth (945 +/- 22 BP)',
    color: '#1f5696',
    hull: [1030, 1155],
    peaks: [
      { center: 1062, sigma: 18, weight: 0.55 },
      { center: 1122, sigma: 16, weight: 0.72 },
    ],
  },
  {
    id: 'smp-09',
    label: 'Sample S-09 · C-202 Ditch Fill (Bimodal AMS)',
    color: '#5bb561',
    hull: [1080, 1140],
    peaks: [
      { center: 1098, sigma: 11, weight: 0.85 },
      { center: 1126, sigma: 10, weight: 0.62 },
    ],
  },
  {
    id: 'oxa-41205',
    label: 'OxA-41205 · C-104 Destruction Seal (860 +/- 20 BP)',
    color: '#ddf13e',
    hull: [1155, 1225],
    peaks: [{ center: 1192, sigma: 18, weight: 0.92 }],
  },
];

function densityAt(sample: SampleCurve, year: number): number {
  let sum = 0;
  for (const p of sample.peaks) {
    const z = (year - p.center) / p.sigma;
    sum += p.weight * Math.exp(-0.5 * z * z);
  }
  return sum;
}

export default function RadiocarbonDensityExhibit() {
  const [activeSampleId, setActiveSampleId] = useState<string>('ALL');
  const [showCriticalZone, setShowCriticalZone] = useState<boolean>(true);
  const [hoverYear, setHoverYear] = useState<number | null>(1120);

  const width = 820;
  const height = 270;
  const padL = 52;
  const padR = 24;
  const padT = 26;
  const padB = 40;

  const xScale = useMemo(() => scaleLinear().domain([1000, 1270]).range([padL, width - padR]), []);
  const yScale = useMemo(() => scaleLinear().domain([0, 1.1]).range([height - padB, padT]), []);

  const bins = useMemo(() => {
    const out: number[] = [];
    for (let y = 1005; y <= 1265; y += 5) {
      out.push(y);
    }
    return out;
  }, []);

  const visibleSamples = useMemo(
    () => (activeSampleId === 'ALL' ? SAMPLES : SAMPLES.filter((s) => s.id === activeSampleId)),
    [activeSampleId],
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
          {SAMPLES.map((s) => (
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
        <button
          type="button"
          className={showCriticalZone ? 'dx-btn dx-pill-conflict' : 'dx-btn dx-btn-canvas'}
          onClick={() => setShowCriticalZone((v) => !v)}
        >
          {showCriticalZone ? 'Critical Breakpoint Zone: ON' : 'Critical Breakpoint Zone: OFF'}
        </button>
      </div>

      <div className="gx-density-wrap">
        <svg
          viewBox={`0 0 ${width} ${height}`}
          className="gx-density-svg"
          onPointerMove={(e) => {
            const rect = e.currentTarget.getBoundingClientRect();
            const px = ((e.clientX - rect.left) / rect.width) * width;
            const year = Math.round(xScale.invert(px));
            if (year >= 1000 && year <= 1270) {
              setHoverYear(year);
            }
          }}
          role="img"
          aria-label="Calibrated Radiocarbon Probability Distributions"
        >
          {showCriticalZone && (
            <g>
              <rect
                x={xScale(1155)}
                y={padT}
                width={xScale(1225) - xScale(1155)}
                height={height - padT - padB}
                fill="#d94436"
                fillOpacity={0.14}
              />
              <line x1={xScale(1155)} y1={padT} x2={xScale(1155)} y2={height - padB} stroke="#d94436" strokeDasharray="3 3" />
              <line x1={xScale(1225)} y1={padT} x2={xScale(1225)} y2={height - padB} stroke="#d94436" strokeDasharray="3 3" />
              <text x={xScale(1190)} y={padT + 12} textAnchor="middle" fill="#e89b3c" fontFamily="Iosevka, monospace" fontSize="9.5">
                OVERLAP [1155, 1225]
              </text>
            </g>
          )}

          {[1000, 1050, 1100, 1150, 1200, 1250].map((tick) => (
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
