import { Link } from 'react-router-dom';
import ParticleMorphExhibit from '../three/ParticleMorphExhibit';
import OrganicShaderExhibit from '../three/OrganicShaderExhibit';
import ScrollTeardownExhibit from '../three/ScrollTeardownExhibit';
import CameraFlythroughExhibit from '../three/CameraFlythroughExhibit';
import InteractiveFieldExhibit from '../three/InteractiveFieldExhibit';
import GlassDepthBlurExhibit from '../three/GlassDepthBlurExhibit';
import { BRAND_TEARDOWN_CHAPTERS } from './brandFixtures';
import './DesignExploration.css';
import './MotionExploration.css';
import './ThreeExploration.css';

export default function ThreeExploration() {
  return (
    <div className="t3-page">
      <header className="dx-topbar">
        <div className="dx-brand">
          <img src="/favicon.svg" alt="Asuka" className="dx-brand-mark" />
          <div>
            <div className="dx-wordmark">ASUKA</div>
            <div className="dx-subtitle">Modern 3D WebGL Laboratory · Shaders · Particles · Camera · Glass · DoF</div>
          </div>
        </div>
        <nav className="mx-nav-links" aria-label="Exploration Views">
          <Link to="/" className="mx-nav-link">
            01 · Tokens & Matrix
          </Link>
          <Link to="/motions" className="mx-nav-link">
            02 · Motions & Shaders
          </Link>
          <Link to="/3ds" className="mx-nav-link mx-nav-link-active">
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
            <h1 className="dx-section-title">01 · Particle Morphing</h1>
            <span className="dx-section-index">7,500 GPU Points · Cubic Attribute Morph · Mid-Flight Turbulence</span>
          </div>
          <ParticleMorphExhibit />
        </section>

        <section className="dx-section">
          <div className="dx-section-head">
            <h2 className="dx-section-title">02 · Shader-Based Organic Object</h2>
            <span className="dx-section-index">3D Ashima Simplex Noise · Normal Displacement · Fresnel Iridescence</span>
          </div>
          <OrganicShaderExhibit />
        </section>

        <section className="dx-section">
          <div className="dx-section-head">
            <h2 className="dx-section-title">03 · Scroll-Driven Stratigraphic Teardown</h2>
            <span className="dx-section-index">Sticky 3D Viewport · Scroll-Synced Exploded Layers · Manual Scrub</span>
          </div>
          <ScrollTeardownExhibit chapters={BRAND_TEARDOWN_CHAPTERS} />
        </section>

        <section className="dx-section">
          <div className="dx-section-head">
            <h2 className="dx-section-title">04 · Camera Fly-Through</h2>
            <span className="dx-section-index">Catmull-Rom Spline Corridor · Pointer Banking · Speed & Scrub</span>
          </div>
          <CameraFlythroughExhibit />
        </section>

        <section className="dx-section">
          <div className="dx-section-head">
            <h2 className="dx-section-title">05 · Interactive Particle Field & Flow System</h2>
            <span className="dx-section-index">10,000 Advected Particles · Pointer Vortex / Repel / Curl Drift</span>
          </div>
          <InteractiveFieldExhibit />
        </section>

        <section className="dx-section">
          <div className="dx-section-head">
            <h2 className="dx-section-title">06 · Physical Glassmorphism & Contextual Depth Blur</h2>
            <span className="dx-section-index">MeshPhysicalMaterial Transmission · PMREM Studio · BokehPass DoF</span>
          </div>
          <GlassDepthBlurExhibit />
        </section>
      </main>
    </div>
  );
}
