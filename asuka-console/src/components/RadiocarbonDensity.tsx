import { useMemo } from 'react';
import { scaleLinear } from 'd3-scale';
import type { DatedSampleRecord } from '../api/types';
import { usePreferences } from '../preferences';
import { formatYearBound } from './matrixLayout';

export default function RadiocarbonDensity({ samples }: { samples: readonly DatedSampleRecord[] }) {
  const { preferences } = usePreferences();
  const notation = preferences.dateNotation;

  const { domainMin, domainMax } = useMemo(() => {
    if (samples.length === 0) return { domainMin: 900, domainMax: 1300 };
    let min = Infinity;
    let max = -Infinity;
    for (const s of samples) {
      if (s.hullEarliest < min) min = s.hullEarliest;
      if (s.hullLatest > max) max = s.hullLatest;
      for (const iv of s.calibratedIntervals) {
        if (iv.earliest < min) min = iv.earliest;
        if (iv.latest > max) max = iv.latest;
      }
    }
    const pad = Math.max(25, Math.round((max - min) * 0.12));
    return { domainMin: min - pad, domainMax: max + pad };
  }, [samples]);

  if (samples.length === 0) {
    return <p className="ak-muted">No radiocarbon samples recorded for this excavation yet.</p>;
  }

  const width = 760;
  const rowH = 44;
  const padL = 160;
  const padR = 24;
  const padT = 16;
  const padB = 34;
  const height = padT + samples.length * rowH + padB;

  const xScale = scaleLinear().domain([domainMin, domainMax]).range([padL, width - padR]);
  const ticks = xScale.ticks(6);

  return (
    <svg viewBox={`0 0 ${width} ${height}`} className="ak-radio-svg" role="img" aria-label="Calibrated radiocarbon intervals">
      {ticks.map((t) => (
        <g key={t}>
          <line
            x1={xScale(t)}
            y1={padT}
            x2={xScale(t)}
            y2={height - padB}
            stroke="#1c3a5e"
            strokeDasharray="2 4"
          />
          <text
            x={xScale(t)}
            y={height - 12}
            textAnchor="middle"
            fill="#7690ad"
            fontSize="10"
            className="mono"
          >
            {formatYearBound(t, notation)}
          </text>
        </g>
      ))}

      {samples.map((sample, idx) => {
        const y = padT + idx * rowH + rowH / 2;
        const hullX1 = xScale(sample.hullEarliest);
        const hullX2 = xScale(sample.hullLatest);
        return (
          <g key={sample.id}>
            <text x={10} y={y + 4} fill="#f5f5f0" fontSize="11.5" className="mono">
              {sample.labCode || sample.id}
            </text>
            <line
              x1={hullX1}
              y1={y}
              x2={hullX2}
              y2={y}
              stroke={sample.isConservativeHull ? '#ddf13e' : '#5bb561'}
              strokeWidth={sample.isConservativeHull ? 2 : 1.5}
              strokeDasharray={sample.isConservativeHull ? '4 3' : undefined}
            />
            {sample.calibratedIntervals.map((iv, iIdx) => {
              const x1 = xScale(iv.earliest);
              const x2 = Math.max(x1 + 4, xScale(iv.latest));
              return (
                <rect
                  key={iIdx}
                  x={x1}
                  y={y - 7}
                  width={x2 - x1}
                  height={14}
                  rx={3}
                  fill="#5bb561"
                  fillOpacity={0.75}
                />
              );
            })}
          </g>
        );
      })}
    </svg>
  );
}
