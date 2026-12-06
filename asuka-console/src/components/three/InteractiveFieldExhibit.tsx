import { useEffect, useRef, useState } from 'react';
import * as THREE from 'three';

export type FieldMode = 'attract' | 'repel' | 'drift';

const FIELD_COUNT = 10000;

const FIELD_VERTEX_SHADER = `
attribute float aSpeed;
varying float vSpeed;
void main() {
  vSpeed = aSpeed;
  vec4 mv = modelViewMatrix * vec4(position, 1.0);
  gl_PointSize = (14.0 + aSpeed * 18.0) / max(-mv.z, 1.0);
  gl_Position = projectionMatrix * mv;
}
`;

const FIELD_FRAGMENT_SHADER = `
varying float vSpeed;
void main() {
  vec2 c = gl_PointCoord - vec2(0.5);
  float d = length(c);
  if (d > 0.5) discard;
  float glow = pow(1.0 - d * 2.0, 2.0);
  vec3 cobalt = vec3(0.122, 0.337, 0.588);
  vec3 meadow = vec3(0.357, 0.710, 0.380);
  vec3 chartreuse = vec3(0.867, 0.945, 0.243);
  vec3 col = mix(cobalt, meadow, clamp(vSpeed * 1.4, 0.0, 1.0));
  col = mix(col, chartreuse, smoothstep(0.55, 1.15, vSpeed));
  gl_FragColor = vec4(col * 1.4, glow * 0.88);
}
`;

export default function InteractiveFieldExhibit({
  initialMode = 'attract',
  showHud = true,
  className,
}: {
  initialMode?: FieldMode;
  showHud?: boolean;
  className?: string;
} = {}) {
  const mountRef = useRef<HTMLDivElement | null>(null);
  const [mode, setMode] = useState<FieldMode>(initialMode);
  const modeRef = useRef<FieldMode>(initialMode);

  useEffect(() => {
    modeRef.current = mode;
  }, [mode]);

  useEffect(() => {
    const container = mountRef.current;
    if (!container) return;

    const width = Math.max(1, container.clientWidth);
    const height = Math.max(1, container.clientHeight);
    const scene = new THREE.Scene();
    scene.background = new THREE.Color('#040d1a');

    const camera = new THREE.PerspectiveCamera(50, width / height, 0.1, 100);
    camera.position.set(0, 0, 7.2);

    const renderer = new THREE.WebGLRenderer({ antialias: true });
    renderer.setPixelRatio(Math.min(window.devicePixelRatio || 1, 2));
    renderer.setSize(width, height);
    container.appendChild(renderer.domElement);

    const positions = new Float32Array(FIELD_COUNT * 3);
    const velocities = new Float32Array(FIELD_COUNT * 3);
    const speeds = new Float32Array(FIELD_COUNT);

    for (let i = 0; i < FIELD_COUNT; i++) {
      const a = ((i * 1664525 + 1013904223) >>> 0) / 4294967295;
      const b = ((i * 22695477 + 1) >>> 0) / 4294967295;
      const c = ((i * 1103515245 + 12345) >>> 0) / 4294967295;
      positions[i * 3] = (a - 0.5) * 9.0;
      positions[i * 3 + 1] = (b - 0.5) * 5.2;
      positions[i * 3 + 2] = (c - 0.5) * 3.6;
      speeds[i] = 0.2;
    }

    const geo = new THREE.BufferGeometry();
    const posAttr = new THREE.BufferAttribute(positions, 3);
    const speedAttr = new THREE.BufferAttribute(speeds, 1);
    geo.setAttribute('position', posAttr);
    geo.setAttribute('aSpeed', speedAttr);

    const mat = new THREE.ShaderMaterial({
      vertexShader: FIELD_VERTEX_SHADER,
      fragmentShader: FIELD_FRAGMENT_SHADER,
      transparent: true,
      depthWrite: false,
      blending: THREE.AdditiveBlending,
    });

    const points = new THREE.Points(geo, mat);
    scene.add(points);

    const pointerWorld = new THREE.Vector3(0, 0, 0);
    let pointerActive = false;

    const onMove = (e: PointerEvent) => {
      const rect = container.getBoundingClientRect();
      const nx = ((e.clientX - rect.left) / rect.width) * 2 - 1;
      const ny = -((e.clientY - rect.top) / rect.height) * 2 + 1;
      pointerWorld.set(nx * 4.5, ny * 2.7, 0);
      pointerActive = true;
    };
    const onLeave = () => {
      pointerActive = false;
    };
    container.addEventListener('pointermove', onMove);
    container.addEventListener('pointerleave', onLeave);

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
      if (visible && !reducedMotion) {
        const t = (now - startMs) * 0.001;
        const currentMode = modeRef.current;
        const px = pointerActive ? pointerWorld.x : Math.cos(t * 0.8) * 2.2;
        const py = pointerActive ? pointerWorld.y : Math.sin(t * 1.1) * 1.2;

        for (let i = 0; i < FIELD_COUNT; i++) {
          const idx = i * 3;
          let x = positions[idx];
          let y = positions[idx + 1];
          let z = positions[idx + 2];

          const fx = Math.sin(y * 0.85 + t * 0.65) * 0.012;
          const fy = Math.cos(x * 0.85 - t * 0.55) * 0.012;
          const fz = Math.sin((x + y) * 0.6 + t * 0.5) * 0.009;

          let vx = (velocities[idx] + fx) * 0.94;
          let vy = (velocities[idx + 1] + fy) * 0.94;
          let vz = (velocities[idx + 2] + fz) * 0.94;

          if (currentMode !== 'drift') {
            const dx = px - x;
            const dy = py - y;
            const dz = -z;
            const distSq = dx * dx + dy * dy + dz * dz + 0.35;
            const force = (currentMode === 'attract' ? 0.038 : -0.055) / distSq;
            vx += dx * force - dy * force * 0.45;
            vy += dy * force + dx * force * 0.45;
            vz += dz * force * 0.5;
          }

          x += vx;
          y += vy;
          z += vz;

          if (x > 4.8) x = -4.8;
          if (x < -4.8) x = 4.8;
          if (y > 2.9) y = -2.9;
          if (y < -2.9) y = 2.9;
          if (z > 2.2) z = -2.2;
          if (z < -2.2) z = 2.2;

          positions[idx] = x;
          positions[idx + 1] = y;
          positions[idx + 2] = z;
          velocities[idx] = vx;
          velocities[idx + 1] = vy;
          velocities[idx + 2] = vz;
          speeds[i] = Math.min(1.2, Math.sqrt(vx * vx + vy * vy + vz * vz) * 14.0);
        }

        posAttr.needsUpdate = true;
        speedAttr.needsUpdate = true;
        renderer.render(scene, camera);
      } else if (visible) {
        renderer.render(scene, camera);
      }
      rafId = requestAnimationFrame(tick);
    };
    rafId = requestAnimationFrame(tick);

    return () => {
      cancelAnimationFrame(rafId);
      io.disconnect();
      ro.disconnect();
      container.removeEventListener('pointermove', onMove);
      container.removeEventListener('pointerleave', onLeave);
      geo.dispose();
      mat.dispose();
      renderer.dispose();
      if (renderer.domElement.parentNode === container) {
        container.removeChild(renderer.domElement);
      }
    };
  }, []);

  if (!showHud) {
    return <div ref={mountRef} className={className ?? 't3-canvas-fill'} />;
  }

  return (
    <div className="t3-exhibit-card">
      <div className="t3-exhibit-viewport">
        <div ref={mountRef} className="t3-canvas-fill" />
        <div className="t3-exhibit-hud">
          <span className="dx-pill dx-pill-signal">10,000 FLOW PARTICLES · POINTER FORCE FIELD</span>
          <div className="t3-hud-group">
            {(['attract', 'repel', 'drift'] as const).map((m) => (
              <button
                key={m}
                type="button"
                className={mode === m ? 'dx-btn dx-btn-canvas dx-btn-canvas-active' : 'dx-btn dx-btn-canvas'}
                onClick={() => setMode(m)}
              >
                {m === 'attract' ? 'Attract Vortex' : m === 'repel' ? 'Repel Shockwave' : 'Curl Drift'}
              </button>
            ))}
          </div>
        </div>
      </div>
    </div>
  );
}
