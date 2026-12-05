import {
  Activity,
  Flame,
  Layers,
  Play,
  RotateCcw,
  Sparkles,
} from "lucide-react";
import { AnimatePresence, motion } from "motion/react";
import { useEffect, useRef, useState } from "react";
import { Link } from "react-router-dom";
import "./DesignExploration.css";
import "./MotionExploration.css";

const VERTEX_SHADER_SOURCE = `
attribute vec2 a_pos;
varying vec2 v_uv;
void main() {
  v_uv = a_pos * 0.5 + 0.5;
  gl_Position = vec4(a_pos, 0.0, 1.0);
}
`;

const FRAGMENT_SHADER_SOURCE = `
precision highp float;
varying vec2 v_uv;
uniform float u_time;
uniform vec2 u_resolution;
uniform vec2 u_pointer;
uniform float u_conflict;

float hash(vec2 p) {
  return fract(sin(dot(p, vec2(127.1, 311.7))) * 43758.5453123);
}

float noise(vec2 p) {
  vec2 i = floor(p);
  vec2 f = fract(p);
  vec2 u = f * f * (3.0 - 2.0 * f);
  return mix(
    mix(hash(i + vec2(0.0, 0.0)), hash(i + vec2(1.0, 0.0)), u.x),
    mix(hash(i + vec2(0.0, 1.0)), hash(i + vec2(1.0, 1.0)), u.x),
    u.y
  );
}

float fbm(vec2 p) {
  float value = 0.0;
  float amp = 0.5;
  for (int i = 0; i < 5; i++) {
    value += amp * noise(p);
    p *= 2.04;
    amp *= 0.5;
  }
  return value;
}

void main() {
  vec2 aspect = vec2(u_resolution.x / max(u_resolution.y, 1.0), 1.0);
  vec2 p = (v_uv - 0.5) * aspect * 2.6;
  vec2 ptr = (u_pointer - 0.5) * aspect * 2.6;

  float drift = u_time * 0.14;
  float h = fbm(p + vec2(drift, -drift * 0.6));
  float h2 = fbm(p * 1.8 - vec2(drift * 0.8, drift * 0.4) + h * 1.1);
  float field = mix(h, h2, 0.55);

  float pointerDist = length(p - ptr);
  float pointerBloom = exp(-pointerDist * pointerDist * 2.4);
  field += pointerBloom * 0.22;

  float bands = field * 14.0;
  float contour = 1.0 - smoothstep(0.02, 0.09, abs(fract(bands) - 0.5));
  float majorContour = 1.0 - smoothstep(0.015, 0.06, abs(fract(bands * 0.25) - 0.5));

  vec3 abyss = vec3(0.031, 0.106, 0.200);
  vec3 cobalt = vec3(0.122, 0.337, 0.588);
  vec3 teal = vec3(0.051, 0.478, 0.373);
  vec3 meadow = vec3(0.357, 0.710, 0.380);
  vec3 chartreuse = vec3(0.867, 0.945, 0.243);
  vec3 vermilion = vec3(0.851, 0.267, 0.212);
  vec3 amber = vec3(0.910, 0.608, 0.235);

  vec3 base = mix(abyss, cobalt, smoothstep(0.18, 0.52, field));
  base = mix(base, teal, smoothstep(0.45, 0.68, field));
  base = mix(base, meadow, smoothstep(0.62, 0.84, field));

  vec3 lineColor = mix(meadow, chartreuse, smoothstep(0.5, 0.9, field));
  vec3 col = base + lineColor * contour * 0.42 + chartreuse * majorContour * 0.55;
  col += chartreuse * pointerBloom * 0.28;

  if (u_conflict > 0.01) {
    float wave = sin(pointerDist * 11.0 - u_time * 4.5) * 0.5 + 0.5;
    float pulse = exp(-pointerDist * 0.9) * wave * u_conflict;
    vec3 alert = mix(vermilion, amber, majorContour);
    col = mix(col, alert, clamp(pulse * 0.75 + contour * u_conflict * 0.38, 0.0, 0.9));
  }

  float vignette = 1.0 - smoothstep(0.45, 1.35, length((v_uv - 0.5) * aspect));
  col *= (0.72 + 0.28 * vignette);

  gl_FragColor = vec4(col, 1.0);
}
`;

interface StageDetail {
  id: "FORMATION" | "USE" | "CLOSURE";
  windowText: string;
  rule: string;
  description: string;
}

const STAGES: readonly StageDetail[] = [
  {
    id: "FORMATION",
    windowText: "[1080, 1140]",
    rule: "e_B^form <= s_A^form",
    description:
      "Primary deposition or construction event anchored by in situ organic material.",
  },
  {
    id: "USE",
    windowText: "[1140, 1195]",
    rule: "e_form <= s_use <= e_use",
    description:
      "Active functional life; intrusive finds like coin F-04 can be detached without deleting provenance.",
  },
  {
    id: "CLOSURE",
    windowText: "[1195, 1225]",
    rule: "e_B^close <= s_A^form (SEALS)",
    description:
      "Sealing horizon or destruction lens locking the upper temporal bound across connected contexts.",
  },
];

interface RunStep {
  id: string;
  trigger: string;
  status: "CONSISTENT" | "CONFLICT";
  detail: string;
}

const RUN_CHAIN: readonly RunStep[] = [
  {
    id: "RUN-01",
    trigger: "Baseline import",
    status: "CONSISTENT",
    detail: "Theory A & B live · S-09 #1",
  },
  {
    id: "RUN-02",
    trigger: "Accept F-04 TPQ",
    status: "CONFLICT",
    detail: "3 claims · GLOBALLY_MINIMUM",
  },
  {
    id: "RUN-03",
    trigger: "F-04 INTRUSIVE",
    status: "CONSISTENT",
    detail: "Constraint detached cleanly",
  },
  {
    id: "RUN-04",
    trigger: "Date S-09 AMS",
    status: "CONSISTENT",
    detail: "Theory B eliminated · -60y",
  },
];

function StratigraphicShaderCanvas({
  conflictPulse,
}: {
  conflictPulse: boolean;
}) {
  const canvasRef = useRef<HTMLCanvasElement | null>(null);
  const pointerRef = useRef<{ x: number; y: number }>({ x: 0.58, y: 0.45 });
  const conflictRef = useRef<number>(conflictPulse ? 1 : 0);

  useEffect(() => {
    conflictRef.current = conflictPulse ? 1 : 0;
  }, [conflictPulse]);

  useEffect(() => {
    const canvas = canvasRef.current;
    if (!canvas) return;
    const gl = canvas.getContext("webgl", { antialias: true, alpha: false });
    if (!gl) return;

    const compile = (type: number, source: string): WebGLShader | null => {
      const shader = gl.createShader(type);
      if (!shader) return null;
      gl.shaderSource(shader, source);
      gl.compileShader(shader);
      if (!gl.getShaderParameter(shader, gl.COMPILE_STATUS)) {
        gl.deleteShader(shader);
        return null;
      }
      return shader;
    };

    const vs = compile(gl.VERTEX_SHADER, VERTEX_SHADER_SOURCE);
    const fs = compile(gl.FRAGMENT_SHADER, FRAGMENT_SHADER_SOURCE);
    if (!vs || !fs) return;

    const program = gl.createProgram();
    if (!program) return;
    gl.attachShader(program, vs);
    gl.attachShader(program, fs);
    gl.linkProgram(program);
    if (!gl.getProgramParameter(program, gl.LINK_STATUS)) {
      gl.deleteProgram(program);
      gl.deleteShader(vs);
      gl.deleteShader(fs);
      return;
    }

    const buffer = gl.createBuffer();
    gl.bindBuffer(gl.ARRAY_BUFFER, buffer);
    gl.bufferData(
      gl.ARRAY_BUFFER,
      new Float32Array([-1, -1, 1, -1, -1, 1, -1, 1, 1, -1, 1, 1]),
      gl.STATIC_DRAW,
    );

    const posLoc = gl.getAttribLocation(program, "a_pos");
    const timeLoc = gl.getUniformLocation(program, "u_time");
    const resLoc = gl.getUniformLocation(program, "u_resolution");
    const ptrLoc = gl.getUniformLocation(program, "u_pointer");
    const conflictLoc = gl.getUniformLocation(program, "u_conflict");

    const reducedMotion = window.matchMedia(
      "(prefers-reduced-motion: reduce)",
    ).matches;
    let currentConflict = conflictRef.current;
    let rafId = 0;
    const startMs = performance.now();

    const resize = () => {
      const dpr = Math.min(window.devicePixelRatio || 1, 2);
      const rect = canvas.getBoundingClientRect();
      const w = Math.max(1, Math.floor(rect.width * dpr));
      const h = Math.max(1, Math.floor(rect.height * dpr));
      if (canvas.width !== w || canvas.height !== h) {
        canvas.width = w;
        canvas.height = h;
      }
      gl.viewport(0, 0, w, h);
    };

    const render = (now: number) => {
      resize();
      currentConflict += (conflictRef.current - currentConflict) * 0.08;
      const elapsed = reducedMotion ? 1.2 : (now - startMs) * 0.001;

      gl.useProgram(program);
      gl.bindBuffer(gl.ARRAY_BUFFER, buffer);
      gl.enableVertexAttribArray(posLoc);
      gl.vertexAttribPointer(posLoc, 2, gl.FLOAT, false, 0, 0);

      gl.uniform1f(timeLoc, elapsed);
      gl.uniform2f(resLoc, canvas.width, canvas.height);
      gl.uniform2f(ptrLoc, pointerRef.current.x, pointerRef.current.y);
      gl.uniform1f(conflictLoc, currentConflict);

      gl.drawArrays(gl.TRIANGLES, 0, 6);
      if (!reducedMotion) {
        rafId = requestAnimationFrame(render);
      }
    };

    rafId = requestAnimationFrame(render);

    const handleMove = (event: PointerEvent) => {
      const rect = canvas.getBoundingClientRect();
      pointerRef.current = {
        x: Math.min(
          1,
          Math.max(0, (event.clientX - rect.left) / Math.max(1, rect.width)),
        ),
        y: Math.min(
          1,
          Math.max(
            0,
            1 - (event.clientY - rect.top) / Math.max(1, rect.height),
          ),
        ),
      };
      if (reducedMotion) {
        render(performance.now());
      }
    };

    canvas.addEventListener("pointermove", handleMove);
    return () => {
      cancelAnimationFrame(rafId);
      canvas.removeEventListener("pointermove", handleMove);
      gl.deleteBuffer(buffer);
      gl.deleteProgram(program);
      gl.deleteShader(vs);
      gl.deleteShader(fs);
    };
  }, []);

  return <canvas ref={canvasRef} className="mx-shader-canvas" />;
}

export default function MotionExploration() {
  const [conflictPulse, setConflictPulse] = useState<boolean>(false);
  const [activeStage, setActiveStage] =
    useState<StageDetail["id"]>("FORMATION");
  const [tightened, setTightened] = useState<boolean>(false);
  const [isolateConflict, setIsolateConflict] = useState<boolean>(true);
  const [cascadeKey, setCascadeKey] = useState<number>(0);

  const stageObj = STAGES.find((s) => s.id === activeStage) ?? STAGES[0];

  return (
    <div className="mx-page">
      <header className="dx-topbar">
        <div className="dx-brand">
          <img src="/favicon.svg" alt="Asuka" className="dx-brand-mark" />
          <div>
            <div className="dx-wordmark">ASUKA</div>
            <div className="dx-subtitle">
              Motion · Shaders · Gradients · Blooms Lab
            </div>
          </div>
        </div>
        <nav className="mx-nav-links" aria-label="Exploration Views">
          <Link to="/" className="mx-nav-link">
            01 · Tokens & Matrix
          </Link>
          <Link to="/motions" className="mx-nav-link mx-nav-link-active">
            02 · Motions & Shaders
          </Link>
          <Link to="/3ds" className="mx-nav-link">
            03 · 3D Lab
          </Link>
          <Link to="/graphs" className="mx-nav-link">
            04 · Graphs
          </Link>
        </nav>
      </header>

      <main className="dx-main">
        <section className="dx-section">
          <div className="dx-section-head">
            <h1 className="dx-section-title">
              01 · GLSL Stratigraphic Contour & Bloom Shader
            </h1>
            <span className="dx-section-index">
              WebGL Fragment Shader · Pointer Depth Probe · Conflict Shockwave
            </span>
          </div>

          <div className="mx-shader-stage">
            <StratigraphicShaderCanvas conflictPulse={conflictPulse} />
            <div className="mx-shader-overlay">
              <div className="mx-shader-hud-top">
                <span className="dx-pill dx-pill-signal">
                  <Sparkles size={13} />
                  LIVE GLSL · 5-OCTAVE FBM ISOLINES
                </span>
                <div className="mx-shader-controls">
                  <button
                    type="button"
                    className={
                      !conflictPulse
                        ? "dx-btn dx-btn-canvas dx-btn-canvas-active"
                        : "dx-btn dx-btn-canvas"
                    }
                    onClick={() => setConflictPulse(false)}
                  >
                    Consistent Strata
                  </button>
                  <button
                    type="button"
                    className={
                      conflictPulse
                        ? "dx-btn dx-btn-canvas dx-btn-canvas-active"
                        : "dx-btn dx-btn-canvas"
                    }
                    onClick={() => setConflictPulse(true)}
                  >
                    <Flame
                      size={12}
                      style={{ verticalAlign: "middle", marginRight: 4 }}
                    />
                    Conflict Shockwave
                  </button>
                </div>
              </div>

              <div className="mx-shader-hud-bottom">
                <div>
                  <h2 className="mx-shader-title">TOPOLOGICAL DEPTH FIELD</h2>
                  <p className="mx-shader-caption">
                    Move pointer across the canvas to shift the radial
                    chartreuse depth bloom · Toggle Conflict Shockwave for
                    negative-cycle alert energy
                  </p>
                </div>
                <span
                  className="mono"
                  style={{ fontSize: "0.74rem", color: "#ddf13e" }}
                >
                  COORDINATE 01 · 1000..1300 CE
                </span>
              </div>
            </div>
          </div>
        </section>

        <section className="dx-section">
          <div className="dx-section-head">
            <h2 className="dx-section-title">
              02 · Spring Layout Morphs & Luminous Bound Tightening
            </h2>
            <span className="dx-section-index">
              motion/react layoutId · Spring Physics · Gradient Bloom Bars
            </span>
          </div>

          <div className="mx-grid-2">
            <div className="mx-lab-card">
              <div className="dx-panel-head">
                <span className="dx-panel-label">
                  Shared-Element Stage Morph
                </span>
                <Layers size={15} />
              </div>

              <div className="mx-tabs" role="tablist">
                {STAGES.map((stage) => {
                  const isActive = stage.id === activeStage;
                  return (
                    <button
                      key={stage.id}
                      type="button"
                      role="tab"
                      aria-selected={isActive}
                      className={isActive ? "mx-tab mx-tab-active" : "mx-tab"}
                      onClick={() => setActiveStage(stage.id)}
                    >
                      {isActive && (
                        <motion.span
                          layoutId="asuka-stage-pill"
                          className="mx-tab-pill"
                          transition={{
                            type: "spring",
                            stiffness: 420,
                            damping: 32,
                          }}
                        />
                      )}
                      {stage.id}
                    </button>
                  );
                })}
              </div>

              <AnimatePresence mode="wait">
                <motion.div
                  key={stageObj.id}
                  className="mx-stage-readout"
                  initial={{ opacity: 0, y: 10, filter: "blur(4px)" }}
                  animate={{ opacity: 1, y: 0, filter: "blur(0px)" }}
                  exit={{ opacity: 0, y: -8, filter: "blur(4px)" }}
                  transition={{ duration: 0.22 }}
                >
                  <div className="dx-panel-head">
                    <strong style={{ fontSize: "1.15rem" }}>
                      {stageObj.id}
                    </strong>
                    <span
                      className="mono"
                      style={{ color: "var(--accent-brand)", fontWeight: 600 }}
                    >
                      {stageObj.windowText}
                    </span>
                  </div>
                  <div
                    className="mono"
                    style={{
                      fontSize: "0.76rem",
                      color: "var(--text-secondary)",
                    }}
                  >
                    {stageObj.rule}
                  </div>
                  <p className="dx-muted">{stageObj.description}</p>
                </motion.div>
              </AnimatePresence>
            </div>

            <div className="mx-lab-card mx-lab-card-dark">
              <div className="dx-panel-head">
                <span className="dx-panel-label" style={{ color: "#9db2cc" }}>
                  STN Bound Tightening Transition (C-202 · Sample S-09)
                </span>
                <button
                  type="button"
                  className="dx-btn dx-btn-canvas dx-btn-canvas-active"
                  onClick={() => setTightened((v) => !v)}
                >
                  <Play
                    size={11}
                    style={{ verticalAlign: "middle", marginRight: 5 }}
                  />
                  {tightened ? "Reset to Pre-Date" : "Apply S-09 AMS Date"}
                </button>
              </div>

              <div className="mx-bound-track">
                <motion.div
                  className="mx-bound-bar"
                  animate={{
                    left: tightened ? "26.6%" : "4%",
                    width: tightened ? "20%" : "71%",
                  }}
                  transition={{ type: "spring", stiffness: 210, damping: 24 }}
                >
                  {tightened
                    ? "[1080, 1140] · 60y"
                    : "[-inf, 1225] · UNBOUNDED"}
                </motion.div>
              </div>
              <div className="mx-ruler-ticks">
                <span>1000 CE</span>
                <span>1075 CE</span>
                <span>1150 CE</span>
                <span>1225 CE</span>
                <span>1300 CE</span>
              </div>
              <p
                className="mono"
                style={{ fontSize: "0.76rem", color: "#a8bdd6", margin: 0 }}
              >
                {tightened
                  ? "RUN-04: Theory B transitioned to INCONSISTENT_WITH_EVIDENCE. Theory A survives."
                  : "RUN-01: Both Theory A and Theory B survive. Click Apply S-09 AMS Date to watch the bound compress."}
              </p>
            </div>
          </div>
        </section>

        <section className="dx-section">
          <div className="dx-section-head">
            <h2 className="dx-section-title">
              03 · SVG Bloom Filters, QuickXplain Spotlight & Gradients
            </h2>
            <span className="dx-section-index">
              feGaussianBlur Bloom · Animated Negative-Cycle Flow · Mesh
              Surfaces
            </span>
          </div>

          <div className="mx-lab-card mx-lab-card-dark">
            <div className="dx-panel-head">
              <span className="dx-panel-label" style={{ color: "#9db2cc" }}>
                QuickXplain Minimal Conflict Isolation Sweep
              </span>
              <button
                type="button"
                className="dx-btn dx-btn-canvas dx-btn-canvas-active"
                onClick={() => setIsolateConflict((v) => !v)}
              >
                <Activity
                  size={12}
                  style={{ verticalAlign: "middle", marginRight: 5 }}
                />
                {isolateConflict
                  ? "Show Full Graph"
                  : "Isolate Minimal Conflict"}
              </button>
            </div>

            <svg
              viewBox="0 0 820 185"
              className="mx-bloom-svg"
              role="img"
              aria-label="Conflict Bloom Flow"
            >
              <defs>
                <filter
                  id="mx-bloom-red"
                  x="-40%"
                  y="-40%"
                  width="180%"
                  height="180%"
                >
                  <feGaussianBlur stdDeviation="5" result="blur" />
                  <feMerge>
                    <feMergeNode in="blur" />
                    <feMergeNode in="SourceGraphic" />
                  </feMerge>
                </filter>
                <filter
                  id="mx-bloom-lime"
                  x="-40%"
                  y="-40%"
                  width="180%"
                  height="180%"
                >
                  <feGaussianBlur stdDeviation="4" result="blur" />
                  <feMerge>
                    <feMergeNode in="blur" />
                    <feMergeNode in="SourceGraphic" />
                  </feMerge>
                </filter>
                <linearGradient
                  id="mx-edge-grad"
                  x1="0%"
                  y1="0%"
                  x2="100%"
                  y2="0%"
                >
                  <stop offset="0%" stopColor="#D94436" />
                  <stop offset="50%" stopColor="#E89B3C" />
                  <stop offset="100%" stopColor="#D94436" />
                </linearGradient>
              </defs>

              <motion.g
                animate={{ opacity: isolateConflict ? 0.22 : 0.9 }}
                transition={{ duration: 0.35 }}
              >
                <line
                  x1="145"
                  y1="92"
                  x2="250"
                  y2="92"
                  stroke="#1F5696"
                  strokeWidth="2"
                />
                <rect
                  x="20"
                  y="64"
                  width="125"
                  height="56"
                  fill="#0E2747"
                  stroke="#1C3A5E"
                />
                <text
                  x="34"
                  y="88"
                  fill="#F5F5F0"
                  fontFamily="Titillium Web, sans-serif"
                  fontWeight="900"
                  fontSize="14"
                >
                  C-101
                </text>
                <text
                  x="34"
                  y="106"
                  fill="#8EA6C2"
                  fontFamily="Iosevka, monospace"
                  fontSize="10"
                >
                  [1030, 1155]
                </text>
              </motion.g>

              <g filter="url(#mx-bloom-red)">
                <path
                  d="M 380 92 L 490 92"
                  fill="none"
                  stroke="url(#mx-edge-grad)"
                  strokeWidth="3"
                  className="mx-edge-flow"
                />
                <path
                  d="M 620 68 C 620 22, 315 22, 315 64"
                  fill="none"
                  stroke="#D94436"
                  strokeWidth="2.5"
                  className="mx-edge-flow"
                />
                <text
                  x="468"
                  y="34"
                  textAnchor="middle"
                  fill="#E89B3C"
                  fontFamily="Iosevka, monospace"
                  fontSize="10"
                >
                  NEGATIVE CYCLE · F-04 TPQ (1265) &gt; C-104 SEAL (1225)
                </text>
              </g>

              <g filter={isolateConflict ? "url(#mx-bloom-red)" : undefined}>
                <rect
                  x="250"
                  y="64"
                  width="130"
                  height="56"
                  fill="#1A1020"
                  stroke="#D94436"
                  strokeWidth="2"
                />
                <text
                  x="264"
                  y="88"
                  fill="#F5F5F0"
                  fontFamily="Titillium Web, sans-serif"
                  fontWeight="900"
                  fontSize="14"
                >
                  C-103
                </text>
                <text
                  x="264"
                  y="106"
                  fill="#E89B3C"
                  fontFamily="Iosevka, monospace"
                  fontSize="10"
                >
                  F-04 TPQ &gt;= 1265
                </text>

                <rect
                  x="490"
                  y="64"
                  width="130"
                  height="56"
                  fill="#1A1020"
                  stroke="#D94436"
                  strokeWidth="2"
                />
                <text
                  x="504"
                  y="88"
                  fill="#F5F5F0"
                  fontFamily="Titillium Web, sans-serif"
                  fontWeight="900"
                  fontSize="14"
                >
                  C-104
                </text>
                <text
                  x="504"
                  y="106"
                  fill="#E89B3C"
                  fontFamily="Iosevka, monospace"
                  fontSize="10"
                >
                  SEAL [1155, 1225]
                </text>
              </g>

              <motion.g
                animate={{ opacity: isolateConflict ? 0.22 : 0.95 }}
                transition={{ duration: 0.35 }}
                filter="url(#mx-bloom-lime)"
              >
                <line
                  x1="620"
                  y1="92"
                  x2="680"
                  y2="92"
                  stroke="#5BB561"
                  strokeWidth="2"
                />
                <rect
                  x="680"
                  y="64"
                  width="120"
                  height="56"
                  fill="#0E2747"
                  stroke="#5BB561"
                  strokeWidth="1.5"
                />
                <text
                  x="694"
                  y="88"
                  fill="#DDF13E"
                  fontFamily="Titillium Web, sans-serif"
                  fontWeight="900"
                  fontSize="14"
                >
                  C-105
                </text>
                <text
                  x="694"
                  y="106"
                  fill="#8EA6C2"
                  fontFamily="Iosevka, monospace"
                  fontSize="10"
                >
                  [1155, +inf]
                </text>
              </motion.g>
            </svg>
          </div>

          <div className="mx-gradient-gallery">
            <motion.div
              className="mx-gradient-tile mx-grad-strata"
              whileHover={{ y: -4, scale: 1.01 }}
              transition={{ type: "spring", stiffness: 360, damping: 24 }}
            >
              <span
                className="mono"
                style={{ fontSize: "0.72rem", color: "#ddf13e" }}
              >
                SURFACE 01
              </span>
              <div>
                <strong style={{ fontSize: "1.15rem", display: "block" }}>
                  Strata Mesh Gradient
                </strong>
                <span
                  className="mono"
                  style={{ fontSize: "0.72rem", opacity: 0.85 }}
                >
                  Abyss · Cobalt · Meadow · Chartreuse
                </span>
              </div>
            </motion.div>

            <motion.div
              className="mx-gradient-tile mx-grad-conflict"
              whileHover={{ y: -4, scale: 1.01 }}
              transition={{ type: "spring", stiffness: 360, damping: 24 }}
            >
              <span
                className="mono"
                style={{ fontSize: "0.72rem", color: "#e89b3c" }}
              >
                SURFACE 02
              </span>
              <div>
                <strong style={{ fontSize: "1.15rem", display: "block" }}>
                  Conflict Thermal Bloom
                </strong>
                <span
                  className="mono"
                  style={{ fontSize: "0.72rem", opacity: 0.85 }}
                >
                  Vermilion · Amber · Deep Plum
                </span>
              </div>
            </motion.div>

            <motion.div
              className="mx-gradient-tile mx-grad-chronology"
              whileHover={{ y: -4, scale: 1.01 }}
              transition={{ type: "spring", stiffness: 360, damping: 24 }}
            >
              <span
                className="mono"
                style={{
                  fontSize: "0.72rem",
                  color: "#081b33",
                  background: "#ddf13e",
                  padding: "0.15rem 0.4rem",
                  alignSelf: "flex-start",
                }}
              >
                SURFACE 03
              </span>
              <div
                style={{
                  background: "rgba(8, 27, 51, 0.78)",
                  padding: "0.5rem 0.65rem",
                }}
              >
                <strong style={{ fontSize: "1.15rem", display: "block" }}>
                  Conic Chronology Spectrum
                </strong>
                <span
                  className="mono"
                  style={{ fontSize: "0.72rem", opacity: 0.9 }}
                >
                  Calibrated Interval & Phase Sweep
                </span>
              </div>
            </motion.div>
          </div>
        </section>

        <section className="dx-section">
          <div className="dx-section-head">
            <h2 className="dx-section-title">
              04 · Staggered AnalysisRun Provenance Cascade
            </h2>
            <button
              type="button"
              className="dx-btn dx-btn-primary"
              onClick={() => setCascadeKey((k) => k + 1)}
            >
              <RotateCcw
                size={12}
                style={{ verticalAlign: "middle", marginRight: 5 }}
              />
              Replay Cascade
            </button>
          </div>

          <div key={cascadeKey} className="mx-run-chain">
            {RUN_CHAIN.map((run, index) => (
              <motion.div
                key={run.id}
                className={
                  run.status === "CONFLICT"
                    ? "mx-run-node mx-run-node-conflict"
                    : index === RUN_CHAIN.length - 1
                      ? "mx-run-node mx-run-node-active"
                      : "mx-run-node"
                }
                initial={{ opacity: 0, y: 18, scale: 0.96 }}
                animate={{ opacity: 1, y: 0, scale: 1 }}
                transition={{
                  type: "spring",
                  stiffness: 320,
                  damping: 26,
                  delay: index * 0.08,
                }}
              >
                <div className="dx-panel-head">
                  <strong className="mono" style={{ fontSize: "0.9rem" }}>
                    {run.id}
                  </strong>
                  <span
                    className={
                      run.status === "CONFLICT"
                        ? "dx-pill dx-pill-conflict"
                        : "dx-pill dx-pill-consistent"
                    }
                  >
                    {run.status}
                  </span>
                </div>
                <div style={{ fontWeight: 700, fontSize: "0.95rem" }}>
                  {run.trigger}
                </div>
                <div
                  className="mono"
                  style={{
                    fontSize: "0.72rem",
                    color: "var(--text-secondary)",
                  }}
                >
                  {run.detail}
                </div>
              </motion.div>
            ))}
          </div>
        </section>
      </main>
    </div>
  );
}
