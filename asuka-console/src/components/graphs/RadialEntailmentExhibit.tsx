import { useState } from "react";

export type EntailmentPair = readonly [string, string];

export default function RadialEntailmentExhibit({
  contexts,
  pairs,
  initialFocused,
}: {
  contexts: readonly string[];
  pairs: readonly EntailmentPair[];
  initialFocused?: string;
}) {
  const [focused, setFocused] = useState<string>(
    initialFocused ?? contexts[0] ?? "",
  );

  if (contexts.length === 0) {
    return null;
  }

  const cx = 210;
  const cy = 190;
  const radius = 135;

  const coords = new Map<
    string,
    { x: number; y: number; lx: number; ly: number }
  >();
  contexts.forEach((code, idx) => {
    const angle = (idx / contexts.length) * Math.PI * 2 - Math.PI / 2;
    coords.set(code, {
      x: cx + Math.cos(angle) * radius,
      y: cy + Math.sin(angle) * radius,
      lx: cx + Math.cos(angle) * (radius + 26),
      ly: cy + Math.sin(angle) * (radius + 26),
    });
  });

  const earlierCount = pairs.filter(([, later]) => later === focused).length;
  const laterCount = pairs.filter(([earlier]) => earlier === focused).length;

  return (
    <div className="gx-card gx-card-dark">
      <div className="gx-toolbar">
        <span className="dx-pill dx-pill-signal">
          APSP ENTAILMENT CHORDS · FOCUS: {focused} ({earlierCount} EARLIER ·{" "}
          {laterCount} LATER)
        </span>
        <span
          className="mono"
          style={{ fontSize: "0.72rem", color: "#9db2cc" }}
        >
          HOVER OR CLICK ANY CONTEXT AROUND THE RING
        </span>
      </div>

      <div className="gx-radial-grid">
        <svg
          viewBox="0 0 420 380"
          className="gx-radial-svg"
          role="img"
          aria-label="Radial APSP Entailment Chord Diagram"
        >
          <circle
            cx={cx}
            cy={cy}
            r={radius}
            fill="none"
            stroke="#1c3a5e"
            strokeWidth="1"
            strokeDasharray="3 4"
          />
          <circle
            cx={cx}
            cy={cy}
            r={radius * 0.62}
            fill="none"
            stroke="#0e2747"
            strokeWidth="1"
          />

          {pairs.map(([earlier, later]) => {
            const p1 = coords.get(earlier);
            const p2 = coords.get(later);
            if (!p1 || !p2) return null;
            const touchesFocus = earlier === focused || later === focused;
            const stroke =
              earlier === focused
                ? "#5bb561"
                : later === focused
                  ? "#1f5696"
                  : "#1c3a5e";
            return (
              <path
                key={`${earlier}-${later}`}
                d={`M ${p1.x} ${p1.y} Q ${cx} ${cy} ${p2.x} ${p2.y}`}
                fill="none"
                stroke={stroke}
                strokeWidth={touchesFocus ? 2.4 : 1}
                opacity={touchesFocus ? 0.95 : 0.2}
              />
            );
          })}

          {contexts.map((code) => {
            const pt = coords.get(code)!;
            const isFocus = code === focused;
            const isEarlier = pairs.some(
              ([e, l]) => e === code && l === focused,
            );
            const isLater = pairs.some(([e, l]) => e === focused && l === code);
            const fill = isFocus
              ? "#ddf13e"
              : isEarlier
                ? "#1f5696"
                : isLater
                  ? "#5bb561"
                  : "#0e2747";
            return (
              <g
                key={code}
                onMouseEnter={() => setFocused(code)}
                onClick={() => setFocused(code)}
                style={{ cursor: "pointer" }}
              >
                <circle
                  cx={pt.x}
                  cy={pt.y}
                  r={isFocus ? 10 : 7}
                  fill={fill}
                  stroke="#f5f5f0"
                  strokeWidth={isFocus ? 2 : 1}
                />
                <text
                  x={pt.lx}
                  y={pt.ly + 4}
                  textAnchor="middle"
                  fill={isFocus ? "#ddf13e" : "#b5cbe4"}
                  fontFamily="Iosevka, monospace"
                  fontSize="10.5"
                  fontWeight={isFocus ? "600" : "400"}
                >
                  {code}
                </text>
              </g>
            );
          })}
        </svg>

        <div className="gx-radial-meta">
          <div className="dx-panel-label" style={{ color: "#ddf13e" }}>
            Entailment Breakdown · {focused}
          </div>
          <p
            className="mono"
            style={{
              fontSize: "0.76rem",
              color: "#b5cbe4",
              lineHeight: 1.6,
              margin: 0,
            }}
          >
            An ordering u &lt; v is logically forced
            (ENTAILED_BY_ACCEPTED_CONSTRAINTS) when APSP shortest-path distance
            D[v, u] &lt; 0.
          </p>
          <div className="gx-legend-stack">
            <span>
              <i className="gx-dot" style={{ background: "#1f5696" }} />{" "}
              Strictly Earlier than {focused} ({earlierCount})
            </span>
            <span>
              <i className="gx-dot" style={{ background: "#5bb561" }} />{" "}
              Strictly Later than {focused} ({laterCount})
            </span>
            <span>
              <i className="gx-dot" style={{ background: "#2a4c73" }} />{" "}
              Unresolved Ordering (
              {Math.max(0, contexts.length - 1 - earlierCount - laterCount)})
            </span>
          </div>
        </div>
      </div>
    </div>
  );
}
