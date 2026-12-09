import { useState } from 'react';
import { Link } from 'react-router-dom';
import { motion } from 'motion/react';
import { ArrowRight } from 'lucide-react';
import { StratigraphicShaderCanvas } from '../components/motion';
import { PublicHeader } from '../components/PublicChrome';
import { Typewriter } from '../components/Typewriter';
import './LandingPage.css';

const HERO_HEADLINE = 'Stratigraphy that proves its own chronology.';

const REVEAL_TRANSITION = { duration: 0.9, ease: [0.22, 1, 0.36, 1] as const };

export default function LandingPage() {
  const [headlineDone, setHeadlineDone] = useState(false);
  const [leadDone, setLeadDone] = useState(false);

  return (
    <div className="lp-root">
      <PublicHeader />

      <section className="lp-hero-layer">
        <div className="lp-hero-shader">
          <StratigraphicShaderCanvas className="lp-shader-canvas" />
          <div className="lp-hero-scrim" />
        </div>

        <div className="lp-hero-center">
          <div className="lp-hero-copy">
            <motion.h1
              className="lp-hero-title"
              initial={{ opacity: 0, y: 18 }}
              animate={{ opacity: 1, y: 0 }}
              transition={REVEAL_TRANSITION}
            >
              <span className="visually-hidden">{HERO_HEADLINE}</span>
              <Typewriter text={HERO_HEADLINE} onComplete={() => setHeadlineDone(true)} />
            </motion.h1>
            <motion.p
              className="lp-hero-lead"
              initial={{ opacity: 0, y: 18 }}
              animate={headlineDone ? { opacity: 1, y: 0 } : { opacity: 0, y: 18 }}
              transition={REVEAL_TRANSITION}
              onAnimationComplete={() => {
                if (headlineDone) setLeadDone(true);
              }}
            >
              Trace dating contradictions back to the trench, hold competing site interpretations side by side, and
              decide which sample to date next with complete provenance.
            </motion.p>
            <motion.div
              className="lp-hero-actions"
              initial={{ opacity: 0, y: 18 }}
              animate={leadDone ? { opacity: 1, y: 0 } : { opacity: 0, y: 18 }}
              transition={REVEAL_TRANSITION}
            >
              <Link to="/excavations" className="lp-hero-cta">
                Get started
                <ArrowRight size={15} />
              </Link>
            </motion.div>
          </div>
        </div>
      </section>

      <div className="lp-copyright">© 2026 ezeo</div>
    </div>
  );
}
