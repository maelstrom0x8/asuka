import { useEffect, useRef, useState } from 'react';
import * as THREE from 'three';
import { EffectComposer } from 'three/examples/jsm/postprocessing/EffectComposer.js';
import { RenderPass } from 'three/examples/jsm/postprocessing/RenderPass.js';
import { BokehPass } from 'three/examples/jsm/postprocessing/BokehPass.js';
import { OutputPass } from 'three/examples/jsm/postprocessing/OutputPass.js';

export default function GlassDepthBlurExhibit() {
  const mountRef = useRef<HTMLDivElement | null>(null);
  const [focus, setFocus] = useState<number>(5.2);
  const [aperture, setAperture] = useState<number>(0.0028);
  const bokehRef = useRef<BokehPass | null>(null);

  useEffect(() => {
    const pass = bokehRef.current;
    if (!pass) return;
    const uniforms = pass.uniforms as Record<string, THREE.IUniform<number>>;
    if (uniforms.focus) uniforms.focus.value = focus;
    if (uniforms.aperture) uniforms.aperture.value = aperture;
  }, [focus, aperture]);

  useEffect(() => {
    const container = mountRef.current;
    if (!container) return;

    const width = Math.max(1, container.clientWidth);
    const height = Math.max(1, container.clientHeight);
    const scene = new THREE.Scene();
    scene.background = new THREE.Color('#040d1a');

    const camera = new THREE.PerspectiveCamera(45, width / height, 0.5, 40);
    camera.position.set(0, 0.4, 7.6);

    const renderer = new THREE.WebGLRenderer({ antialias: true });
    renderer.setPixelRatio(Math.min(window.devicePixelRatio || 1, 2));
    renderer.setSize(width, height);
    renderer.toneMapping = THREE.ACESFilmicToneMapping;
    container.appendChild(renderer.domElement);

    const pmrem = new THREE.PMREMGenerator(renderer);
    const envScene = new THREE.Scene();
    envScene.background = new THREE.Color('#081b33');
    const lightStrip1 = new THREE.Mesh(
      new THREE.PlaneGeometry(8, 2),
      new THREE.MeshBasicMaterial({ color: '#ddf13e', side: THREE.DoubleSide }),
    );
    lightStrip1.position.set(4, 4, 2);
    lightStrip1.lookAt(0, 0, 0);
    envScene.add(lightStrip1);
    const lightStrip2 = new THREE.Mesh(
      new THREE.PlaneGeometry(8, 2),
      new THREE.MeshBasicMaterial({ color: '#5bb561', side: THREE.DoubleSide }),
    );
    lightStrip2.position.set(-4, -2, 3);
    lightStrip2.lookAt(0, 0, 0);
    envScene.add(lightStrip2);
    const envRT = pmrem.fromScene(envScene);
    scene.environment = envRT.texture;
    pmrem.dispose();

    scene.add(new THREE.AmbientLight('#8fb8de', 0.8));
    const key = new THREE.DirectionalLight('#ffffff', 1.6);
    key.position.set(5, 8, 6);
    scene.add(key);

    const glassMat = new THREE.MeshPhysicalMaterial({
      color: '#e8f5ff',
      transmission: 0.94,
      opacity: 1,
      transparent: true,
      roughness: 0.08,
      ior: 1.52,
      thickness: 1.6,
      clearcoat: 1.0,
      clearcoatRoughness: 0.06,
      attenuationColor: new THREE.Color('#5bb561'),
      attenuationDistance: 2.5,
    });

    const prism = new THREE.Mesh(new THREE.OctahedronGeometry(1.35, 0), glassMat);
    prism.position.set(-1.35, 0.15, 1.9);
    scene.add(prism);

    const ringLens = new THREE.Mesh(new THREE.TorusGeometry(1.05, 0.32, 32, 64), glassMat);
    ringLens.position.set(1.55, -0.1, 0.4);
    scene.add(ringLens);

    const bgOrbs: THREE.Mesh[] = [];
    const orbSpecs = [
      { pos: [-2.6, 1.1, -2.5], r: 0.72, color: '#ddf13e' },
      { pos: [0.2, -0.8, -3.2], r: 0.95, color: '#5bb561' },
      { pos: [2.9, 1.2, -2.8], r: 0.85, color: '#1f5696' },
      { pos: [-0.8, 1.4, -4.6], r: 0.65, color: '#d94436' },
      { pos: [1.8, -1.3, -4.2], r: 0.78, color: '#0d7a5f' },
    ];
    for (const s of orbSpecs) {
      const m = new THREE.Mesh(
        new THREE.SphereGeometry(s.r, 32, 32),
        new THREE.MeshStandardMaterial({
          color: s.color,
          emissive: s.color,
          emissiveIntensity: 0.85,
          roughness: 0.3,
        }),
      );
      m.position.set(s.pos[0], s.pos[1], s.pos[2]);
      scene.add(m);
      bgOrbs.push(m);
    }

    const composer = new EffectComposer(renderer);
    composer.addPass(new RenderPass(scene, camera));
    const bokehPass = new BokehPass(scene, camera, {
      focus: 5.2,
      aperture: 0.0028,
      maxblur: 0.015,
    });
    bokehRef.current = bokehPass;
    composer.addPass(bokehPass);
    composer.addPass(new OutputPass());

    const ro = new ResizeObserver(() => {
      const w = Math.max(1, container.clientWidth);
      const h = Math.max(1, container.clientHeight);
      camera.aspect = w / h;
      camera.updateProjectionMatrix();
      renderer.setSize(w, h);
      composer.setSize(w, h);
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
        const t = reducedMotion ? 0 : (now - startMs) * 0.001;
        prism.rotation.y = t * 0.42;
        prism.rotation.x = Math.sin(t * 0.35) * 0.3;
        ringLens.rotation.x = t * 0.32;
        ringLens.rotation.y = t * 0.5;
        bgOrbs.forEach((orb, idx) => {
          orb.position.y += Math.sin(t * 1.1 + idx) * 0.003;
        });
        composer.render();
      }
      rafId = requestAnimationFrame(tick);
    };
    rafId = requestAnimationFrame(tick);

    return () => {
      cancelAnimationFrame(rafId);
      io.disconnect();
      ro.disconnect();
      composer.dispose();
      envRT.dispose();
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

        <div className="t3-glass-float">
          <span className="mono" style={{ fontSize: '0.68rem', color: '#ddf13e' }}>
            FROSTED GLASSMORPHIC LAYER
          </span>
          <strong style={{ fontSize: '1.05rem' }}>Refractive IOR 1.52 + Bokeh DoF</strong>
          <span className="mono" style={{ fontSize: '0.7rem', color: '#c4d8ee' }}>
            Rack focus between foreground prism (5.2) and background strata (10.5)
          </span>
        </div>

        <div className="t3-exhibit-hud">
          <span className="dx-pill dx-pill-signal">TRANSMISSION GLASS + BOKEH DEPTH BLUR</span>
          <div className="t3-hud-group">
            <label className="t3-inline-slider">
              <span>FOCUS {focus.toFixed(1)}</span>
              <input
                type="range"
                min={3.5}
                max={12.5}
                step={0.1}
                value={focus}
                onChange={(e) => setFocus(Number(e.target.value))}
                className="t3-range"
              />
            </label>
            <label className="t3-inline-slider">
              <span>BLUR {(aperture * 1000).toFixed(1)}</span>
              <input
                type="range"
                min={0.0}
                max={0.008}
                step={0.0004}
                value={aperture}
                onChange={(e) => setAperture(Number(e.target.value))}
                className="t3-range"
              />
            </label>
          </div>
        </div>
      </div>
    </div>
  );
}
