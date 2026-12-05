import { useEffect, useRef, useState } from 'react';
import * as THREE from 'three';

export default function CameraFlythroughExhibit() {
  const mountRef = useRef<HTMLDivElement | null>(null);
  const [playing, setPlaying] = useState<boolean>(true);
  const [speed, setSpeed] = useState<number>(1.0);
  const [splineT, setSplineT] = useState<number>(0);

  const stateRef = useRef({ playing: true, speed: 1.0, manualT: -1, pointerX: 0, pointerY: 0 });

  useEffect(() => {
    stateRef.current.playing = playing;
  }, [playing]);

  useEffect(() => {
    stateRef.current.speed = speed;
  }, [speed]);

  useEffect(() => {
    const container = mountRef.current;
    if (!container) return;

    const width = Math.max(1, container.clientWidth);
    const height = Math.max(1, container.clientHeight);
    const scene = new THREE.Scene();
    scene.background = new THREE.Color('#040d1a');
    scene.fog = new THREE.FogExp2('#040d1a', 0.055);

    const camera = new THREE.PerspectiveCamera(62, width / height, 0.1, 80);
    const renderer = new THREE.WebGLRenderer({ antialias: true });
    renderer.setPixelRatio(Math.min(window.devicePixelRatio || 1, 2));
    renderer.setSize(width, height);
    container.appendChild(renderer.domElement);

    const curvePoints = [
      new THREE.Vector3(0, 0, 0),
      new THREE.Vector3(3.5, 1.4, -10),
      new THREE.Vector3(-3.2, -1.1, -20),
      new THREE.Vector3(2.8, 1.8, -30),
      new THREE.Vector3(-2.6, 0.2, -40),
      new THREE.Vector3(0, 0, -50),
    ];
    const curve = new THREE.CatmullRomCurve3(curvePoints, true, 'catmullrom', 0.5);

    const tubeGeo = new THREE.TubeGeometry(curve, 180, 2.4, 16, true);
    const tubeMat = new THREE.MeshBasicMaterial({
      color: '#1c3a5e',
      wireframe: true,
      transparent: true,
      opacity: 0.35,
    });
    scene.add(new THREE.Mesh(tubeGeo, tubeMat));

    const ringGeo = new THREE.TorusGeometry(2.25, 0.035, 8, 40);
    for (let i = 0; i < 36; i++) {
      const t = i / 36;
      const pt = curve.getPointAt(t);
      const tangent = curve.getTangentAt(t);
      const color = i % 6 === 0 ? '#ddf13e' : i % 3 === 0 ? '#5bb561' : '#1f5696';
      const ring = new THREE.Mesh(ringGeo, new THREE.MeshBasicMaterial({ color }));
      ring.position.copy(pt);
      ring.lookAt(pt.clone().add(tangent));
      scene.add(ring);
    }

    const beaconGeo = new THREE.OctahedronGeometry(0.18, 0);
    for (let i = 0; i < 24; i++) {
      const t = (i + 0.5) / 24;
      const pt = curve.getPointAt(t);
      const angle = i * 1.9;
      const beacon = new THREE.Mesh(
        beaconGeo,
        new THREE.MeshBasicMaterial({ color: i % 5 === 0 ? '#d94436' : '#ddf13e' }),
      );
      beacon.position.set(pt.x + Math.cos(angle) * 1.1, pt.y + Math.sin(angle) * 1.1, pt.z);
      scene.add(beacon);
    }

    const onPointerMove = (e: PointerEvent) => {
      const rect = container.getBoundingClientRect();
      stateRef.current.pointerX = ((e.clientX - rect.left) / rect.width - 0.5) * 2;
      stateRef.current.pointerY = ((e.clientY - rect.top) / rect.height - 0.5) * 2;
    };
    container.addEventListener('pointermove', onPointerMove);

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

    let t = 0;
    let rafId = 0;
    let lastTime = performance.now();
    let hudCounter = 0;
    const reducedMotion = window.matchMedia('(prefers-reduced-motion: reduce)').matches;

    const tick = (now: number) => {
      const dt = Math.min(0.05, (now - lastTime) * 0.001);
      lastTime = now;
      if (visible) {
        const st = stateRef.current;
        if (st.manualT >= 0) {
          t = st.manualT;
          st.manualT = -1;
        } else if (st.playing && !reducedMotion) {
          t = (t + dt * 0.045 * st.speed) % 1;
        }
        const pos = curve.getPointAt(t);
        const ahead = curve.getPointAt((t + 0.035) % 1);
        camera.position.set(pos.x + st.pointerX * 0.45, pos.y - st.pointerY * 0.35, pos.z);
        camera.lookAt(ahead);
        camera.rotation.z += -st.pointerX * 0.14;
        renderer.render(scene, camera);

        hudCounter++;
        if (hudCounter % 8 === 0) {
          setSplineT(t);
        }
      }
      rafId = requestAnimationFrame(tick);
    };
    rafId = requestAnimationFrame(tick);

    return () => {
      cancelAnimationFrame(rafId);
      io.disconnect();
      ro.disconnect();
      container.removeEventListener('pointermove', onPointerMove);
      scene.traverse((obj) => {
        if (obj instanceof THREE.Mesh) {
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
    <div className="t3-exhibit-card">
      <div className="t3-exhibit-viewport">
        <div ref={mountRef} className="t3-canvas-fill" />
        <div className="t3-exhibit-hud">
          <span className="dx-pill dx-pill-signal">
            SPLINE CAMERA FLY-THROUGH · t={splineT.toFixed(2)}
          </span>
          <div className="t3-hud-group">
            <button
              type="button"
              className={playing ? 'dx-btn dx-btn-canvas dx-btn-canvas-active' : 'dx-btn dx-btn-canvas'}
              onClick={() => setPlaying((v) => !v)}
            >
              {playing ? 'Pause Flight' : 'Resume Flight'}
            </button>
            <label className="t3-inline-slider">
              <span>SPEED {speed.toFixed(1)}x</span>
              <input
                type="range"
                min={0.2}
                max={2.6}
                step={0.2}
                value={speed}
                onChange={(e) => setSpeed(Number(e.target.value))}
                className="t3-range"
              />
            </label>
            <label className="t3-inline-slider">
              <span>SCRUB</span>
              <input
                type="range"
                min={0}
                max={0.99}
                step={0.01}
                value={splineT}
                onChange={(e) => {
                  const next = Number(e.target.value);
                  setSplineT(next);
                  stateRef.current.manualT = next;
                }}
                className="t3-range"
              />
            </label>
          </div>
        </div>
      </div>
    </div>
  );
}
