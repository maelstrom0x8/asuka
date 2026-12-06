import { useRef, useState } from 'react';
import { Link } from 'react-router-dom';
import { motion } from 'motion/react';
import { ArrowRight, Pause, Play, Volume2, VolumeX } from 'lucide-react';
import { StratigraphicShaderCanvas } from '../components/motion';
import { PublicFooter, PublicHeader } from '../components/PublicChrome';
import './LandingPage.css';

function ConflictTraceVisual() {
  return (
    <div className="lp-z-visual" aria-hidden="true">
      <svg viewBox="0 0 480 300" className="lp-z-svg">
        <defs>
          <linearGradient id="lp-conflict-arc" x1="0" y1="0" x2="1" y2="1">
            <stop offset="0%" stopColor="#d94436" />
            <stop offset="100%" stopColor="#ddf13e" />
          </linearGradient>
        </defs>
        <g stroke="rgba(168,189,214,0.12)" strokeWidth="1">
          <line x1="24" y1="74" x2="456" y2="74" />
          <line x1="24" y1="150" x2="456" y2="150" />
          <line x1="24" y1="226" x2="456" y2="226" />
        </g>
        <path
          d="M 142 94 L 142 130 M 142 170 L 142 206"
          stroke="#4c84c2"
          strokeWidth="1.5"
          fill="none"
        />
        <path
          d="M 228 150 C 276 150, 276 218, 308 218"
          stroke="url(#lp-conflict-arc)"
          strokeWidth="1.8"
          strokeDasharray="5 4"
          fill="none"
        />
        <g>
          <rect x="52" y="54" width="176" height="40" rx="6" fill="#0e2747" stroke="#2b4f7a" />
          <text x="66" y="78" fill="#f5f5f0" fontSize="12" className="mono">Context 101 · 1080-1160 CE</text>
        </g>
        <g>
          <rect x="52" y="130" width="176" height="40" rx="6" fill="rgba(217,68,54,0.14)" stroke="#d94436" />
          <text x="66" y="154" fill="#f5f5f0" fontSize="12" className="mono">Context 104 · Hearth Floor</text>
        </g>
        <g>
          <rect x="52" y="206" width="176" height="40" rx="6" fill="#0e2747" stroke="#2b4f7a" />
          <text x="66" y="230" fill="#a8bdd6" fontSize="12" className="mono">Context 107 · Clay Seal</text>
        </g>
        <g>
          <rect x="308" y="186" width="148" height="64" rx="6" fill="#040d1a" stroke="#d94436" />
          <text x="320" y="208" fill="#f29991" fontSize="10" className="mono">TRENCH NOTE 14</text>
          <text x="320" y="226" fill="#f5f5f0" fontSize="11.5">Root disturbance along</text>
          <text x="320" y="241" fill="#a8bdd6" fontSize="11.5">coin edge in 104</text>
        </g>
      </svg>
    </div>
  );
}

function CompetingChronologiesVisual() {
  return (
    <div className="lp-z-visual" aria-hidden="true">
      <svg viewBox="0 0 480 300" className="lp-z-svg">
        <g stroke="rgba(168,189,214,0.12)" strokeWidth="1">
          <line x1="72" y1="38" x2="72" y2="250" />
          <line x1="172" y1="38" x2="172" y2="250" />
          <line x1="272" y1="38" x2="272" y2="250" />
          <line x1="372" y1="38" x2="372" y2="250" />
        </g>
        <text x="58" y="270" fill="#7690ad" fontSize="10.5" className="mono">950 CE</text>
        <text x="155" y="270" fill="#7690ad" fontSize="10.5" className="mono">1050 CE</text>
        <text x="255" y="270" fill="#7690ad" fontSize="10.5" className="mono">1150 CE</text>
        <text x="355" y="270" fill="#7690ad" fontSize="10.5" className="mono">1250 CE</text>

        <rect x="34" y="60" width="412" height="72" rx="8" fill="#040d1a" stroke="#5bb561" />
        <text x="52" y="84" fill="#5bb561" fontSize="11" className="mono">INTERPRETATION A · SUPPORTED</text>
        <rect x="116" y="98" width="146" height="16" rx="4" fill="rgba(91,181,97,0.34)" stroke="#5bb561" />

        <rect x="34" y="152" width="412" height="72" rx="8" fill="#040d1a" stroke="#2b4f7a" />
        <text x="52" y="176" fill="#a8bdd6" fontSize="11" className="mono">INTERPRETATION B · SUPPORTED</text>
        <rect x="242" y="190" width="152" height="16" rx="4" fill="rgba(31,86,150,0.42)" stroke="#4c84c2" />

        <line x1="252" y1="44" x2="252" y2="244" stroke="#ddf13e" strokeWidth="1.4" strokeDasharray="4 4" />
        <rect x="206" y="20" width="92" height="22" rx="4" fill="#ddf13e" />
        <text x="219" y="34" fill="#081b33" fontSize="10.5" className="mono">1120 CE SPLIT</text>
      </svg>
    </div>
  );
}

function NextSampleVisual() {
  return (
    <div className="lp-z-visual" aria-hidden="true">
      <svg viewBox="0 0 480 300" className="lp-z-svg">
        <rect x="38" y="44" width="404" height="62" rx="8" fill="rgba(221,241,62,0.07)" stroke="#ddf13e" />
        <text x="56" y="69" fill="#ddf13e" fontSize="11" className="mono">HIGHEST-VALUE SAMPLE · S-09 CHARCOAL</text>
        <text x="56" y="90" fill="#f5f5f0" fontSize="12.5">Context 204 · Resolves remaining chronological split</text>

        <path
          d="M 240 106 L 240 138 M 240 138 L 132 138 L 132 164 M 240 138 L 348 138 L 348 164"
          stroke="#2b4f7a"
          strokeWidth="1.5"
          fill="none"
        />

        <rect x="38" y="164" width="188" height="86" rx="8" fill="#040d1a" stroke="#5bb561" />
        <text x="54" y="188" fill="#5bb561" fontSize="10.5" className="mono">BEFORE 1120 CE</text>
        <text x="54" y="211" fill="#f5f5f0" fontSize="12.5">Interpretation B ruled out</text>
        <text x="54" y="232" fill="#a8bdd6" fontSize="11.5">Narrows site span by 68 yrs</text>

        <rect x="254" y="164" width="188" height="86" rx="8" fill="#040d1a" stroke="#4c84c2" />
        <text x="270" y="188" fill="#a8bdd6" fontSize="10.5" className="mono">AFTER 1120 CE</text>
        <text x="270" y="211" fill="#f5f5f0" fontSize="12.5">Interpretation A ruled out</text>
        <text x="270" y="232" fill="#a8bdd6" fontSize="11.5">Confirms late phase rebuild</text>
      </svg>
    </div>
  );
}

export default function LandingPage() {
  const videoRef = useRef<HTMLVideoElement | null>(null);
  const [playing, setPlaying] = useState<boolean>(false);
  const [muted, setMuted] = useState<boolean>(true);
  const [videoAvailable, setVideoAvailable] = useState<boolean>(true);

  const togglePlay = () => {
    const el = videoRef.current;
    if (!el || !videoAvailable) return;
    if (el.paused) {
      void el.play();
      setPlaying(true);
    } else {
      el.pause();
      setPlaying(false);
    }
  };

  const toggleMute = () => {
    const el = videoRef.current;
    if (!el) return;
    el.muted = !el.muted;
    setMuted(el.muted);
  };

  return (
    <div className="lp-root">
      <PublicHeader />

      <section className="lp-hero">
        <div className="lp-hero-shader">
          <StratigraphicShaderCanvas className="lp-shader-canvas" />
          <div className="lp-hero-scrim" />
        </div>

        <div className="lp-hero-inner">
          <motion.div
            className="lp-hero-copy"
            initial={{ opacity: 0, y: 18 }}
            animate={{ opacity: 1, y: 0 }}
            transition={{ type: 'spring', stiffness: 250, damping: 28 }}
          >
            <h1 className="lp-hero-title">
              Stratigraphy that proves
              <br />
              its own chronology.
            </h1>
            <p className="lp-hero-lead">
              Trace dating contradictions back to the trench, hold competing site interpretations side by side, and
              decide which sample to date next with complete provenance.
            </p>
            <div className="lp-hero-actions">
              <Link to="/excavations" className="lp-hero-cta">
                Get started
                <ArrowRight size={15} />
              </Link>
            </div>
          </motion.div>

          <motion.div
            className="lp-video-frame"
            initial={{ opacity: 0, y: 24 }}
            animate={{ opacity: 1, y: 0 }}
            transition={{ delay: 0.1, type: 'spring', stiffness: 220, damping: 28 }}
          >
            <div className="lp-video-viewport">
              {videoAvailable && (
                <video
                  ref={videoRef}
                  className="lp-video-el"
                  src="/demo/asuka-walkthrough.mp4"
                  muted={muted}
                  playsInline
                  loop
                  onError={() => setVideoAvailable(false)}
                  onPlay={() => setPlaying(true)}
                  onPause={() => setPlaying(false)}
                />
              )}

              {(!videoAvailable || !playing) && (
                <div className="lp-video-poster">
                  <div className="lp-video-poster-grid" />
                  <div className="lp-video-poster-center">
                    <button
                      type="button"
                      className="lp-video-play"
                      onClick={togglePlay}
                      disabled={!videoAvailable}
                      aria-label={videoAvailable ? 'Play walkthrough video' : 'Walkthrough video slot'}
                    >
                      <Play size={22} />
                    </button>
                    <div className="lp-video-caption">
                      {videoAvailable
                        ? 'Watch the excavation walkthrough'
                        : 'Product walkthrough film · 16:9 showcase'}
                    </div>
                  </div>
                </div>
              )}

              {videoAvailable && playing && (
                <div className="lp-video-controls">
                  <button type="button" className="lp-video-ctrl" onClick={togglePlay} aria-label="Pause">
                    <Pause size={13} />
                  </button>
                  <button
                    type="button"
                    className="lp-video-ctrl"
                    onClick={toggleMute}
                    aria-label={muted ? 'Unmute' : 'Mute'}
                  >
                    {muted ? <VolumeX size={13} /> : <Volume2 size={13} />}
                  </button>
                </div>
              )}
            </div>
          </motion.div>
        </div>
      </section>

      <section className="lp-z-sections">
        <motion.div
          className="lp-z-row"
          initial={{ opacity: 0, y: 20 }}
          whileInView={{ opacity: 1, y: 0 }}
          viewport={{ once: true, amount: 0.25 }}
          transition={{ duration: 0.4 }}
        >
          <ConflictTraceVisual />
          <div className="lp-z-copy">
            <span className="lp-z-eyebrow">Conflict Tracing</span>
            <h2 className="lp-z-heading">Trace every dating contradiction to the trench</h2>
            <p className="lp-z-body">
              When an intrusive coin or disputed layer breaks the site sequence, Asuka isolates the smallest set of
              conflicting observations and surfaces the original field notes recorded in the trench.
            </p>
            <Link to="/methodology" className="lp-z-link">
              Read methodology <ArrowRight size={14} />
            </Link>
          </div>
        </motion.div>

        <motion.div
          className="lp-z-row lp-z-row-flip"
          initial={{ opacity: 0, y: 20 }}
          whileInView={{ opacity: 1, y: 0 }}
          viewport={{ once: true, amount: 0.25 }}
          transition={{ duration: 0.4 }}
        >
          <div className="lp-z-copy">
            <span className="lp-z-eyebrow">Competing Chronologies</span>
            <h2 className="lp-z-heading">Hold rival site interpretations until evidence decides</h2>
            <p className="lp-z-body">
              Keep multiple chronological readings active at once. As new dates arrive or intrusive finds are
              reclassified, Asuka updates every implied date window and marks which theories survive.
            </p>
            <Link to="/guide" className="lp-z-link">
              Explore field guide <ArrowRight size={14} />
            </Link>
          </div>
          <CompetingChronologiesVisual />
        </motion.div>

        <motion.div
          className="lp-z-row"
          initial={{ opacity: 0, y: 20 }}
          whileInView={{ opacity: 1, y: 0 }}
          viewport={{ once: true, amount: 0.25 }}
          transition={{ duration: 0.4 }}
        >
          <NextSampleVisual />
          <div className="lp-z-copy">
            <span className="lp-z-eyebrow">Sampling Strategy</span>
            <h2 className="lp-z-heading">Know which sample to date next</h2>
            <p className="lp-z-body">
              Laboratory dating budgets are finite. Asuka ranks undated finds by their power to separate surviving
              interpretations and shows the exact calendar threshold each outcome will settle.
            </p>
            <Link to="/excavations" className="lp-z-link">
              Get started <ArrowRight size={14} />
            </Link>
          </div>
        </motion.div>
      </section>

      <PublicFooter />
    </div>
  );
}
