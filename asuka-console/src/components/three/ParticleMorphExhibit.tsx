import { useEffect, useRef, useState } from 'react';
import * as THREE from 'three';

type MorphShape = 'sphere' | 'torus' | 'matrix' | 'helix';

const SHAPE_LABELS: readonly { id: MorphShape; label: string }[] = [
  { id: 'sphere', label: '01 · Fibonacci Sphere' },
  { id: 'torus', label: '02 · Temporal Torus Knot' },
  { id: 'matrix', label: '03 · Harris Lattice' },
  { id: 'helix', label: '04 · Dual-Theory Helix' },
];

const PARTICLE_COUNT = 7500;

const MORPH_VERTEX_SHADER = `
attribute vec3 aTarget;
attribute float aSeed;
uniform float uProgress;
uniform float uTime;
varying float vMix;
varying float vSeed;

void main() {
  float ease = uProgress * uProgress * (3.0 - 2.0 * uProgress);
  vec3 pos = mix(position, aTarget, ease);

  float burst = sin(ease * 3.14159265);
  vec3 swirl = vec3(
    sin(uTime * 1.4 + aSeed * 19.0 + pos.y * 1.5),
    cos(uTime * 1.2 + aSeed * 23.0 + pos.z * 1.5),
    sin(uTime * 1.6 + aSeed * 13.0 + pos.x * 1.5)
  );
  pos += swirl * (0.04 + burst * 0.42);

  vMix = ease;
  vSeed = aSeed;

  vec4 mvPos = modelViewMatrix * vec4(pos, 1.0);
  gl_PointSize = (18.0 + aSeed * 16.0) / max(-mvPos.z, 1.0);
  gl_Position = projectionMatrix * mvPos;
}
`;

const MORPH_FRAGMENT_SHADER = `
varying float vMix;
varying float vSeed;

void main() {
  vec2 c = gl_PointCoord - vec2(0.5);
  float dist = length(c);
  if (dist > 0.5) discard;

  float glow = pow(1.0 - dist * 2.0, 2.2);
  vec3 cobalt = vec3(0.122, 0.337, 0.588);
  vec3 meadow = vec3(0.357, 0.710, 0.380);
  vec3 chartreuse = vec3(0.867, 0.945, 0.243);

  vec3 col = mix(cobalt, meadow, smoothstep(0.15, 0.8, vSeed));
  col = mix(col, chartreuse, smoothstep(0.72, 1.0, vSeed) * 0.85 + sin(vMix * 3.14159) * 0.35);

  gl_FragColor = vec4(col * 1.35, glow * 0.92);
}
`;

function generateShapePositions(shape: MorphShape, count: number): Float32Array {
  const out = new Float32Array(count * 3);
  if (shape === 'sphere') {
    const phi = Math.PI * (3 - Math.sqrt(5));
    for (let i = 0; i < count; i++) {
      const y = 1 - (i / (count - 1)) * 2;
      const r = Math.sqrt(Math.max(0, 1 - y * y));
      const theta = phi * i;
      const rad = 2.25;
      out[i * 3] = Math.cos(theta) * r * rad;
      out[i * 3 + 1] = y * rad;
      out[i * 3 + 2] = Math.sin(theta) * r * rad;
    }
  } else if (shape === 'torus') {
    for (let i = 0; i < count; i++) {
      const t = (i / count) * Math.PI * 2 * 3;
      const p = 2;
      const q = 3;
      const r = Math.cos(q * t) + 2.0;
      const spread = ((i % 17) / 17 - 0.5) * 0.28;
      out[i * 3] = (r * Math.cos(p * t)) * 0.78 + spread;
      out[i * 3 + 1] = (r * Math.sin(p * t)) * 0.78 + spread;
      out[i * 3 + 2] = (-Math.sin(q * t)) * 1.05;
    }
  } else if (shape === 'matrix') {
    const side = Math.ceil(Math.cbrt(count));
    const step = 3.6 / side;
    for (let i = 0; i < count; i++) {
      const x = i % side;
      const y = Math.floor(i / side) % side;
      const z = Math.floor(i / (side * side));
      out[i * 3] = (x - side / 2) * step;
      out[i * 3 + 1] = (y - side / 2) * step;
      out[i * 3 + 2] = (z - side / 2) * step;
    }
  } else {
    for (let i = 0; i < count; i++) {
      const t = (i / count) * Math.PI * 8 - Math.PI * 4;
      const strand = i % 2 === 0 ? 0 : Math.PI;
      const rad = 1.35 + ((i % 11) / 11 - 0.5) * 0.25;
      out[i * 3] = Math.cos(t + strand) * rad;
      out[i * 3 + 1] = (i / count - 0.5) * 4.4;
      out[i * 3 + 2] = Math.sin(t + strand) * rad;
    }
  }
  return out;
}

export default function ParticleMorphExhibit() {
  const mountRef = useRef<HTMLDivElement | null>(null);
  const [activeShape, setActiveShape] = useState<MorphShape>('sphere');
  const shapeTriggerRef = useRef<((shape: MorphShape) => void) | null>(null);

  useEffect(() => {
    const container = mountRef.current;
    if (!container) return;

    const width = Math.max(1, container.clientWidth);
    const height = Math.max(1, container.clientHeight);
    const scene = new THREE.Scene();
    scene.background = new THREE.Color('#040d1a');

    const camera = new THREE.PerspectiveCamera(48, width / height, 0.1, 100);
    camera.position.set(0, 0.3, 6.4);

    const renderer = new THREE.WebGLRenderer({ antialias: true });
    renderer.setPixelRatio(Math.min(window.devicePixelRatio || 1, 2));
    renderer.setSize(width, height);
    container.appendChild(renderer.domElement);

    const cache: Record<MorphShape, Float32Array> = {
      sphere: generateShapePositions('sphere', PARTICLE_COUNT),
      torus: generateShapePositions('torus', PARTICLE_COUNT),
      matrix: generateShapePositions('matrix', PARTICLE_COUNT),
      helix: generateShapePositions('helix', PARTICLE_COUNT),
    };

    const seeds = new Float32Array(PARTICLE_COUNT);
    for (let i = 0; i < PARTICLE_COUNT; i++) {
      seeds[i] = ((i * 2654435761) >>> 0) / 4294967295;
    }

    const geo = new THREE.BufferGeometry();
    const posAttr = new THREE.BufferAttribute(new Float32Array(cache.sphere), 3);
    const targetAttr = new THREE.BufferAttribute(new Float32Array(cache.sphere), 3);
    geo.setAttribute('position', posAttr);
    geo.setAttribute('aTarget', targetAttr);
    geo.setAttribute('aSeed', new THREE.BufferAttribute(seeds, 1));

    const mat = new THREE.ShaderMaterial({
      vertexShader: MORPH_VERTEX_SHADER,
      fragmentShader: MORPH_FRAGMENT_SHADER,
      uniforms: {
        uProgress: { value: 1 },
        uTime: { value: 0 },
      },
      transparent: true,
      depthWrite: false,
      blending: THREE.AdditiveBlending,
    });

    const points = new THREE.Points(geo, mat);
    scene.add(points);

    let progress = 1;
    let currentShape: MorphShape = 'sphere';

    shapeTriggerRef.current = (next: MorphShape) => {
      if (next === currentShape) return;
      posAttr.array.set(cache[currentShape]);
      posAttr.needsUpdate = true;
      targetAttr.array.set(cache[next]);
      targetAttr.needsUpdate = true;
      currentShape = next;
      progress = 0;
    };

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
        progress = Math.min(1, progress + 0.018);
        mat.uniforms.uProgress.value = progress;
        mat.uniforms.uTime.value = elapsed;
        points.rotation.y = elapsed * 0.24;
        points.rotation.x = Math.sin(elapsed * 0.3) * 0.18;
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

  const selectShape = (shape: MorphShape) => {
    setActiveShape(shape);
    shapeTriggerRef.current?.(shape);
  };

  return (
    <div className="t3-exhibit-card">
      <div className="t3-exhibit-viewport">
        <div ref={mountRef} className="t3-canvas-fill" />
        <div className="t3-exhibit-hud">
          <span className="dx-pill dx-pill-signal">7,500 POINTS · CUSTOM VERTEX MORPH</span>
          <div className="t3-hud-group">
            {SHAPE_LABELS.map((item) => (
              <button
                key={item.id}
                type="button"
                className={
                  activeShape === item.id
                    ? 'dx-btn dx-btn-canvas dx-btn-canvas-active'
                    : 'dx-btn dx-btn-canvas'
                }
                onClick={() => selectShape(item.id)}
              >
                {item.label}
              </button>
            ))}
          </div>
        </div>
      </div>
    </div>
  );
}
