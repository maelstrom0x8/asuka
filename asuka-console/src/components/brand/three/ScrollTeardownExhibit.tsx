import { useEffect, useRef, useState } from 'react';
import * as THREE from 'three';

const CHAPTERS: readonly { step: string; title: string; detail: string; range: [number, number] }[] = [
  {
    step: '01',
    title: 'Sealed Excavation Core',
    detail: 'Scroll down to explode the stratigraphic assembly. All layers start locked in their baseline spatial alignment.',
    range: [0, 0.25],
  },
  {
    step: '02',
    title: 'Outer Surface & Destruction Seal',
    detail: 'Upper levelling rubble (C-105) and destruction horizon (C-104) lift away, exposing the occupation floor and coin F-04.',
    range: [0.25, 0.55],
  },
  {
    step: '03',
    title: 'Internal Constraint Conduits',
    detail: 'With strata separated along Y, stratigraphic precedence arcs and the STN kernel become directly inspectable.',
    range: [0.55, 0.8],
  },
  {
    step: '04',
    title: 'Full Exploded Teardown',
    detail: 'Maximum separation reveals basal hearth C-101, boundary ditch C-201/C-202, and the glowing Relate graph core.',
    range: [0.8, 1.01],
  },
];

export default function ScrollTeardownExhibit() {
  const sectionRef = useRef<HTMLDivElement | null>(null);
  const mountRef = useRef<HTMLDivElement | null>(null);
  const [progress, setProgress] = useState<number>(0);
  const progressRef = useRef<number>(0);

  useEffect(() => {
    progressRef.current = progress;
  }, [progress]);

  useEffect(() => {
    const onScroll = () => {
      const el = sectionRef.current;
      if (!el) return;
      const rect = el.getBoundingClientRect();
      const scrollable = Math.max(1, el.offsetHeight - window.innerHeight * 0.7);
      const raw = (-rect.top + window.innerHeight * 0.15) / scrollable;
      const clamped = Math.min(1, Math.max(0, raw));
      setProgress(clamped);
    };
    window.addEventListener('scroll', onScroll, { passive: true });
    onScroll();
    return () => window.removeEventListener('scroll', onScroll);
  }, []);

  useEffect(() => {
    const container = mountRef.current;
    if (!container) return;

    const width = Math.max(1, container.clientWidth);
    const height = Math.max(1, container.clientHeight);
    const scene = new THREE.Scene();
    scene.background = new THREE.Color('#040d1a');

    const camera = new THREE.PerspectiveCamera(42, width / height, 0.1, 100);
    camera.position.set(6.2, 4.4, 7.6);
    camera.lookAt(0, 0.2, 0);

    const renderer = new THREE.WebGLRenderer({ antialias: true });
    renderer.setPixelRatio(Math.min(window.devicePixelRatio || 1, 2));
    renderer.setSize(width, height);
    container.appendChild(renderer.domElement);

    scene.add(new THREE.AmbientLight('#8fb8de', 1.1));
    const dir = new THREE.DirectionalLight('#ddf13e', 1.6);
    dir.position.set(6, 10, 6);
    scene.add(dir);

    const assembly = new THREE.Group();
    scene.add(assembly);

    const layers: { mesh: THREE.Object3D; restY: number; explodedY: number; rotOffset: number }[] = [];

    const specs = [
      { y: -1.2, ey: -2.4, w: 3.4, h: 0.35, d: 3.4, color: '#0d7a5f', edge: '#5bb561' },
      { y: -0.6, ey: -1.15, w: 3.1, h: 0.35, d: 3.1, color: '#1f5696', edge: '#89b4e3' },
      { y: 0.0, ey: 0.0, w: 1.55, h: 0.65, d: 1.55, color: '#ddf13e', edge: '#ffffff' },
      { y: 0.65, ey: 1.25, w: 3.1, h: 0.35, d: 3.1, color: '#d94436', edge: '#e89b3c' },
      { y: 1.25, ey: 2.45, w: 3.4, h: 0.35, d: 3.4, color: '#0e2747', edge: '#ddf13e' },
    ];

    for (let i = 0; i < specs.length; i++) {
      const s = specs[i];
      const g = new THREE.Group();
      const box = new THREE.BoxGeometry(s.w, s.h, s.d);
      const mat = new THREE.MeshPhysicalMaterial({
        color: s.color,
        roughness: 0.22,
        metalness: 0.2,
        transparent: true,
        opacity: i === 2 ? 0.92 : 0.68,
      });
      g.add(new THREE.Mesh(box, mat));
      g.add(new THREE.LineSegments(new THREE.EdgesGeometry(box), new THREE.LineBasicMaterial({ color: s.edge })));
      g.position.y = s.y;
      assembly.add(g);
      layers.push({ mesh: g, restY: s.y, explodedY: s.ey, rotOffset: (i - 2) * 0.24 });
    }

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

    let smoothP = 0;
    let rafId = 0;
    const tick = () => {
      if (visible) {
        smoothP += (progressRef.current - smoothP) * 0.1;
        assembly.rotation.y = smoothP * Math.PI * 1.35 + 0.35;
        assembly.rotation.x = Math.sin(smoothP * Math.PI) * 0.16;
        for (const l of layers) {
          l.mesh.position.y = THREE.MathUtils.lerp(l.restY, l.explodedY, smoothP);
          l.mesh.rotation.y = l.rotOffset * smoothP;
        }
        renderer.render(scene, camera);
      }
      rafId = requestAnimationFrame(tick);
    };
    rafId = requestAnimationFrame(tick);

    return () => {
      cancelAnimationFrame(rafId);
      io.disconnect();
      ro.disconnect();
      scene.traverse((obj) => {
        if (obj instanceof THREE.Mesh || obj instanceof THREE.LineSegments) {
          obj.geometry.dispose();
          if (Array.isArray(obj.material)) {
            obj.material.forEach((m) => m.dispose());
          } else {
            obj.material.dispose();
          }
        }
      });
      renderer.dispose();
      if (renderer.domElement.parentNode === container) {
        container.removeChild(renderer.domElement);
      }
    };
  }, []);

  return (
    <div ref={sectionRef} className="t3-scroll-grid">
      <div className="t3-scroll-sticky">
        <div ref={mountRef} className="t3-canvas-fill" />
        <div className="t3-exhibit-hud">
          <span className="dx-pill dx-pill-signal">SCROLL TEARDOWN · {Math.round(progress * 100)}%</span>
          <label className="t3-inline-slider">
            <span>MANUAL SCRUB</span>
            <input
              type="range"
              min={0}
              max={1}
              step={0.01}
              value={progress}
              onChange={(e) => setProgress(Number(e.target.value))}
              className="t3-range"
            />
          </label>
        </div>
      </div>

      <div className="t3-scroll-chapters">
        {CHAPTERS.map((ch) => {
          const active = progress >= ch.range[0] && progress < ch.range[1];
          return (
            <div key={ch.step} className={active ? 't3-chapter t3-chapter-active' : 't3-chapter'}>
              <span className="mono" style={{ fontSize: '0.72rem', color: 'var(--accent-brand)' }}>
                STAGE {ch.step}
              </span>
              <h3 style={{ margin: '0.25rem 0', fontSize: '1.15rem' }}>{ch.title}</h3>
              <p className="dx-muted">{ch.detail}</p>
            </div>
          );
        })}
      </div>
    </div>
  );
}
