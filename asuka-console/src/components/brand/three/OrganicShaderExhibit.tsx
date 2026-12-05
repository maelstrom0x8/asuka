import { useEffect, useRef, useState } from 'react';
import * as THREE from 'three';

const ORGANIC_VERTEX_SHADER = `
uniform float uTime;
uniform float uTurbulence;
varying vec3 vNormal;
varying vec3 vViewPos;
varying float vDisp;

vec3 mod289(vec3 x) { return x - floor(x * (1.0 / 289.0)) * 289.0; }
vec4 mod289(vec4 x) { return x - floor(x * (1.0 / 289.0)) * 289.0; }
vec4 permute(vec4 x) { return mod289(((x * 34.0) + 1.0) * x); }
vec4 taylorInvSqrt(vec4 r) { return 1.79284291400159 - 0.85373472095314 * r; }

float snoise(vec3 v) {
  const vec2 C = vec2(1.0 / 6.0, 1.0 / 3.0);
  const vec4 D = vec4(0.0, 0.5, 1.0, 2.0);
  vec3 i = floor(v + dot(v, C.yyy));
  vec3 x0 = v - i + dot(i, C.xxx);
  vec3 g = step(x0.yzx, x0.xyz);
  vec3 l = 1.0 - g;
  vec3 i1 = min(g.xyz, l.zxy);
  vec3 i2 = max(g.xyz, l.zxy);
  vec3 x1 = x0 - i1 + C.xxx;
  vec3 x2 = x0 - i2 + C.yyy;
  vec3 x3 = x0 - D.yyy;
  i = mod289(i);
  vec4 p = permute(permute(permute(
             i.z + vec4(0.0, i1.z, i2.z, 1.0))
           + i.y + vec4(0.0, i1.y, i2.y, 1.0))
           + i.x + vec4(0.0, i1.x, i2.x, 1.0));
  float n_ = 0.142857142857;
  vec3 ns = n_ * D.wyz - D.xzx;
  vec4 j = p - 49.0 * floor(p * ns.z * ns.z);
  vec4 x_ = floor(j * ns.z);
  vec4 y_ = floor(j - 7.0 * x_);
  vec4 x = x_ * ns.x + ns.yyyy;
  vec4 y = y_ * ns.x + ns.yyyy;
  vec4 h = 1.0 - abs(x) - abs(y);
  vec4 b0 = vec4(x.xy, y.xy);
  vec4 b1 = vec4(x.zw, y.zw);
  vec4 s0 = floor(b0) * 2.0 + 1.0;
  vec4 s1 = floor(b1) * 2.0 + 1.0;
  vec4 sh = -step(h, vec4(0.0));
  vec4 a0 = b0.xzyw + s0.xzyw * sh.xxyy;
  vec4 a1 = b1.xzyw + s1.xzyw * sh.zzww;
  vec3 p0 = vec3(a0.xy, h.x);
  vec3 p1 = vec3(a0.zw, h.y);
  vec3 p2 = vec3(a1.xy, h.z);
  vec3 p3 = vec3(a1.zw, h.w);
  vec4 norm = taylorInvSqrt(vec4(dot(p0, p0), dot(p1, p1), dot(p2, p2), dot(p3, p3)));
  p0 *= norm.x; p1 *= norm.y; p2 *= norm.z; p3 *= norm.w;
  vec4 m = max(0.6 - vec4(dot(x0, x0), dot(x1, x1), dot(x2, x2), dot(x3, x3)), 0.0);
  m = m * m;
  return 42.0 * dot(m * m, vec4(dot(p0, x0), dot(p1, x1), dot(p2, x2), dot(p3, x3)));
}

void main() {
  float n1 = snoise(normal * 1.45 + vec3(uTime * 0.35, -uTime * 0.22, uTime * 0.18));
  float n2 = snoise(normal * 3.1 - vec3(uTime * 0.5, uTime * 0.3, -uTime * 0.4)) * 0.35;
  float disp = (n1 + n2) * uTurbulence;
  vec3 displaced = position + normal * disp;

  vDisp = disp;
  vNormal = normalize(normalMatrix * (normal + vec3(n1, n2, n1 - n2) * 0.25));
  vec4 mvPos = modelViewMatrix * vec4(displaced, 1.0);
  vViewPos = -mvPos.xyz;
  gl_Position = projectionMatrix * mvPos;
}
`;

const ORGANIC_FRAGMENT_SHADER = `
uniform float uConflict;
varying vec3 vNormal;
varying vec3 vViewPos;
varying float vDisp;

void main() {
  vec3 N = normalize(vNormal);
  vec3 V = normalize(vViewPos);
  vec3 L = normalize(vec3(0.7, 0.9, 0.6));
  vec3 H = normalize(L + V);

  float diff = max(dot(N, L), 0.0);
  float spec = pow(max(dot(N, H), 0.0), 42.0);
  float fresnel = pow(1.0 - max(dot(N, V), 0.0), 3.0);

  vec3 abyss = vec3(0.031, 0.106, 0.200);
  vec3 cobalt = vec3(0.122, 0.337, 0.588);
  vec3 teal = vec3(0.051, 0.478, 0.373);
  vec3 meadow = vec3(0.357, 0.710, 0.380);
  vec3 chartreuse = vec3(0.867, 0.945, 0.243);
  vec3 vermilion = vec3(0.851, 0.267, 0.212);

  float t = clamp(vDisp * 1.4 + 0.5, 0.0, 1.0);
  vec3 base = mix(abyss, cobalt, smoothstep(0.0, 0.45, t));
  base = mix(base, teal, smoothstep(0.35, 0.75, t));
  base = mix(base, meadow, smoothstep(0.65, 1.0, t));

  vec3 rimColor = mix(chartreuse, vermilion, uConflict);
  vec3 col = base * (0.35 + 0.85 * diff) + rimColor * fresnel * 1.15 + vec3(0.95, 1.0, 0.88) * spec * 0.55;

  gl_FragColor = vec4(col, 1.0);
}
`;

export default function OrganicShaderExhibit() {
  const mountRef = useRef<HTMLDivElement | null>(null);
  const [turbulence, setTurbulence] = useState<number>(0.42);
  const [conflictMode, setConflictMode] = useState<boolean>(false);
  const uniformsRef = useRef<{ uTurbulence: { value: number }; uConflict: { value: number } } | null>(null);

  useEffect(() => {
    if (uniformsRef.current) {
      uniformsRef.current.uTurbulence.value = turbulence;
      uniformsRef.current.uConflict.value = conflictMode ? 1 : 0;
    }
  }, [turbulence, conflictMode]);

  useEffect(() => {
    const container = mountRef.current;
    if (!container) return;

    const width = Math.max(1, container.clientWidth);
    const height = Math.max(1, container.clientHeight);
    const scene = new THREE.Scene();
    scene.background = new THREE.Color('#040d1a');

    const camera = new THREE.PerspectiveCamera(44, width / height, 0.1, 100);
    camera.position.set(0, 0, 5.2);

    const renderer = new THREE.WebGLRenderer({ antialias: true });
    renderer.setPixelRatio(Math.min(window.devicePixelRatio || 1, 2));
    renderer.setSize(width, height);
    container.appendChild(renderer.domElement);

    const geo = new THREE.IcosahedronGeometry(1.6, 40);
    const uniforms = {
      uTime: { value: 0 },
      uTurbulence: { value: 0.42 },
      uConflict: { value: 0 },
    };
    uniformsRef.current = uniforms;

    const mat = new THREE.ShaderMaterial({
      vertexShader: ORGANIC_VERTEX_SHADER,
      fragmentShader: ORGANIC_FRAGMENT_SHADER,
      uniforms,
    });
    const mesh = new THREE.Mesh(geo, mat);
    scene.add(mesh);

    const ro = new ResizeObserver(() => {
      const w = Math.max(1, container.clientWidth);
      const h = Math.max(1, container.clientHeight);
      camera.aspect = w / h;
      camera.updateProjectionMatrix();
      renderer.setSize(w, h);
    });
    ro.observe(container);

    let visible = true;
    const io = new IntersectionObserver((entries) => {
      visible = entries[0]?.isIntersecting ?? true;
    });
    io.observe(container);

    let rafId = 0;
    const startMs = performance.now();
    const reducedMotion = window.matchMedia('(prefers-reduced-motion: reduce)').matches;

    const tick = (now: number) => {
      if (visible) {
        const elapsed = reducedMotion ? 0 : (now - startMs) * 0.001;
        uniforms.uTime.value = elapsed;
        mesh.rotation.y = elapsed * 0.22;
        mesh.rotation.x = Math.sin(elapsed * 0.18) * 0.2;
        renderer.render(scene, camera);
      }
      rafId = requestAnimationFrame(tick);
    };
    rafId = requestAnimationFrame(tick);

    return () => {
      cancelAnimationFrame(rafId);
      io.disconnect();
      ro.disconnect();
      geo.dispose();
      mat.dispose();
      renderer.dispose();
      if (renderer.domElement.parentNode === container) {
        container.removeChild(renderer.domElement);
      }
    };
  }, []);

  return (
    <div className="t3-exhibit-card">
      <div className="t3-exhibit-viewport">
        <div ref={mountRef} className="t3-canvas-fill" />
        <div className="t3-exhibit-hud">
          <span className="dx-pill dx-pill-signal">3D SIMPLEX NOISE · FRESNEL IRIDESCENCE</span>
          <div className="t3-hud-group">
            <label className="t3-inline-slider">
              <span>TURBULENCE {turbulence.toFixed(2)}</span>
              <input
                type="range"
                min={0.05}
                max={0.85}
                step={0.02}
                value={turbulence}
                onChange={(e) => setTurbulence(Number(e.target.value))}
                className="t3-range"
              />
            </label>
            <button
              type="button"
              className={conflictMode ? 'dx-btn dx-pill-conflict' : 'dx-btn dx-btn-canvas'}
              onClick={() => setConflictMode((v) => !v)}
            >
              {conflictMode ? 'Thermal Rim: ON' : 'Thermal Rim: OFF'}
            </button>
          </div>
        </div>
      </div>
    </div>
  );
}
