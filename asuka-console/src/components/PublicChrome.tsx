import { useEffect, useState } from 'react';
import { Link, useLocation } from 'react-router-dom';
import { ArrowUpRight } from 'lucide-react';

const NAV_LINKS: readonly { to: string; label: string }[] = [
  { to: '/methodology', label: 'Methodology' },
  { to: '/guide', label: 'Field Guide' },
  { to: '/changelog', label: 'Changelog' },
];

export function PublicHeader() {
  const { pathname } = useLocation();
  const [scrolled, setScrolled] = useState<boolean>(false);

  useEffect(() => {
    const onScroll = () => {
      setScrolled(window.scrollY > 44);
    };
    onScroll();
    window.addEventListener('scroll', onScroll, { passive: true });
    return () => window.removeEventListener('scroll', onScroll);
  }, []);

  return (
    <header className={scrolled ? 'lp-header lp-header-scrolled' : 'lp-header'}>
      <div className={scrolled ? 'lp-header-inner lp-header-capsule' : 'lp-header-inner'}>
        <div className="lp-header-left">
          <Link to="/" className="lp-brand-link">
            <img src="/favicon.svg" alt="Asuka" className="lp-brand-mark" />
            <span className="lp-wordmark">ASUKA</span>
          </Link>
          <nav className="lp-nav" aria-label="Primary">
            {NAV_LINKS.map((item) => (
              <Link
                key={item.to}
                to={item.to}
                className={pathname === item.to ? 'lp-nav-link lp-nav-link-active' : 'lp-nav-link'}
              >
                {item.label}
              </Link>
            ))}
          </nav>
        </div>

        <div className="lp-header-right">
          <span className="lp-version mono">{__APP_VERSION__}</span>
          <a
            href="https://github.com/maelstrom0x8/asuka"
            target="_blank"
            rel="noreferrer"
            className="lp-icon-link"
            aria-label="Asuka on GitHub"
          >
            <svg width="16" height="16" viewBox="0 0 24 24" fill="currentColor" aria-hidden="true">
              <path d="M12 2C6.48 2 2 6.58 2 12.26c0 4.54 2.87 8.39 6.84 9.75.5.09.68-.22.68-.49 0-.24-.01-.88-.01-1.73-2.78.62-3.37-1.37-3.37-1.37-.45-1.18-1.11-1.5-1.11-1.5-.91-.64.07-.63.07-.63 1 .07 1.53 1.06 1.53 1.06.9 1.57 2.35 1.12 2.92.86.09-.67.35-1.12.63-1.38-2.22-.26-4.56-1.14-4.56-5.08 0-1.12.39-2.04 1.03-2.76-.1-.26-.45-1.31.1-2.73 0 0 .84-.28 2.75 1.05a9.35 9.35 0 0 1 5 0c1.91-1.33 2.75-1.05 2.75-1.05.55 1.42.2 2.47.1 2.73.64.72 1.03 1.64 1.03 2.76 0 3.95-2.34 4.82-4.57 5.07.36.32.68.94.68 1.9 0 1.37-.01 2.48-.01 2.82 0 .27.18.59.69.49A10.26 10.26 0 0 0 22 12.26C22 6.58 17.52 2 12 2Z" />
            </svg>
          </a>
          <Link to="/excavations" className="lp-header-cta">
            Get started
          </Link>
        </div>
      </div>
    </header>
  );
}

export function PublicFooter() {
  return (
    <footer className="lp-footer">
      <div className="lp-footer-inner">
        <div className="lp-footer-brand">
          <Link to="/" className="lp-brand-link">
            <img src="/favicon.svg" alt="Asuka" className="lp-brand-mark" />
            <span className="lp-wordmark">ASUKA</span>
          </Link>
          <p className="lp-footer-copy">
            Stratigraphic and chronological reasoning for field archaeology.
          </p>
          <div className="lp-footer-legal">© 2026 ezeo</div>
        </div>

        <div className="lp-footer-cols">
          <div className="lp-footer-col">
            <div className="lp-footer-head">Product</div>
            <Link to="/" className="lp-footer-link">Overview</Link>
            <Link to="/methodology" className="lp-footer-link">Methodology</Link>
            <Link to="/changelog" className="lp-footer-link">Changelog</Link>
            <Link to="/excavations" className="lp-footer-link">Get started</Link>
          </div>

          <div className="lp-footer-col">
            <div className="lp-footer-head">Resources</div>
            <Link to="/guide" className="lp-footer-link">Field Guide</Link>
            <a
              href="https://github.com/maelstrom0x8/asuka"
              target="_blank"
              rel="noreferrer"
              className="lp-footer-link"
            >
              GitHub <ArrowUpRight size={12} />
            </a>
          </div>
        </div>
      </div>
    </footer>
  );
}
