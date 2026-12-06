import { useEffect, useRef } from "react";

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

export default function StratigraphicShaderCanvas({
  conflictPulse = false,
  className = "mx-shader-canvas",
}: {
  conflictPulse?: boolean;
  className?: string;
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

  return <canvas ref={canvasRef} className={className} />;
}
