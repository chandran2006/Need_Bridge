import { useState, useEffect } from 'react';
import { Link, useLocation } from 'react-router-dom';
import { Menu, X, Heart } from 'lucide-react';
import { useTranslation } from 'react-i18next';
import { LanguageSelector } from '../components/LanguageSelector';
import { ThemeToggle } from '../components/ThemeToggle';

// Public navigation only. No dashboard, role or account shortcuts belong here.
const NAV_LINKS = [
  { to: '/', labelKey: 'nav.home', exact: true },
  { to: '/how-it-works', labelKey: 'nav.howItWorks' },
  { section: 'categories', labelKey: 'nav.categories' },
  { section: 'impact', labelKey: 'nav.impact' },
  { to: '/map', labelKey: 'nav.map' },
  { to: '/about', labelKey: 'nav.about' },
];

export const Navbar = () => {
  const [mobileOpen, setMobileOpen] = useState(false);
  const { t } = useTranslation();
  const location = useLocation();

  useEffect(() => {
    setMobileOpen(false);
  }, [location.pathname]);

  useEffect(() => {
    const handleKey = (e) => {
      if (e.key === 'Escape') setMobileOpen(false);
    };
    document.addEventListener('keydown', handleKey);
    return () => document.removeEventListener('keydown', handleKey);
  }, []);

  useEffect(() => {
    if (mobileOpen) {
      document.body.style.overflow = 'hidden';
    } else {
      document.body.style.overflow = '';
    }
    return () => { document.body.style.overflow = ''; };
  }, [mobileOpen]);

  // Section links point at /#categories and /#impact, so scroll to the section
  // after the landing page has rendered.
  useEffect(() => {
    if (!location.hash) return undefined;
    const timer = setTimeout(() => {
      const section = document.getElementById(location.hash.slice(1));
      if (section) section.scrollIntoView({ behavior: 'smooth', block: 'start' });
    }, 120);
    return () => clearTimeout(timer);
  }, [location.hash, location.pathname]);

  const closeMobile = () => setMobileOpen(false);

  const linkTo = (link) => (link.section ? `/#${link.section}` : link.to);

  const isActive = (link) => {
    if (link.section) {
      return location.pathname === '/' && location.hash === `#${link.section}`;
    }
    if (link.exact) {
      return location.pathname === link.to;
    }
    return location.pathname.startsWith(link.to) && location.pathname !== '/';
  };

  const renderLink = (link, mobile = false) => (
    <Link
      key={link.section || link.to}
      to={linkTo(link)}
      onClick={closeMobile}
      className={`
        ${mobile
          ? 'block px-4 py-3 text-base font-medium rounded-lg'
          : 'text-sm font-medium transition-colors px-2 py-1 rounded-lg'}
        ${isActive(link)
          ? 'text-white bg-primary'
          : mobile
            ? 'text-slate-700 hover:bg-slate-100'
            : 'text-slate-600 hover:text-primary hover:bg-slate-100'
        }
      `}
      aria-current={isActive(link) ? 'page' : undefined}
    >
      {t(link.labelKey)}
    </Link>
  );

  return (
    <>
      <header className="sticky top-0 z-50 w-full bg-white/95 backdrop-blur-sm border-b border-slate-200 shadow-sm">
        <div className="max-w-7xl mx-auto px-4 sm:px-6 lg:px-8">
          <div className="grid grid-cols-[auto_1fr_auto] md:flex md:items-center md:justify-between gap-3 h-16">
            <Link
              to="/"
              className="flex items-center gap-2.5 hover:opacity-90 transition-opacity"
            >
              <div className="w-9 h-9 bg-primary rounded-lg flex items-center justify-center shadow-sm">
                <Heart size={18} className="text-white" />
              </div>
              <span className="font-bold text-xl text-slate-800 tracking-tight">NeedBridge</span>
            </Link>

            {/* Center links */}
            <nav className="hidden md:flex items-center justify-center gap-1 flex-1 px-4">
              {NAV_LINKS.map((link) => renderLink(link, false))}
            </nav>

            <div className="flex items-center justify-end gap-2">
              <div className="hidden md:flex items-center gap-2">
                <LanguageSelector compact />
                <ThemeToggle compact />
              </div>

              {/* Authentication actions are always visible, signed in or not. */}
              <div className="hidden md:flex items-center gap-3">
                <Link
                  to="/login"
                  className="text-sm font-medium text-slate-600 hover:text-primary transition-colors"
                >
                  {t('auth.signIn')}
                </Link>
                <Link
                  to="/register"
                  className="inline-flex items-center justify-center px-4 py-2 text-sm font-medium text-primary bg-white border border-primary rounded-lg hover:bg-primary/5 transition-colors"
                >
                  {t('auth.getStarted')}
                </Link>
              </div>

              <button
                type="button"
                onClick={() => setMobileOpen((value) => !value)}
                className="md:hidden p-2 rounded-lg hover:bg-slate-100 text-slate-600"
                aria-label={t('common.menu')}
                aria-expanded={mobileOpen}
                aria-controls="mobile-menu"
              >
                {mobileOpen ? <X size={22} /> : <Menu size={22} />}
              </button>
            </div>
          </div>
        </div>
      </header>

      <div
        id="mobile-menu"
        className={`
          md:hidden fixed inset-x-0 top-16 z-40 bg-white border-b border-slate-200 shadow-lg
          transition-all duration-200 ease-out max-h-[calc(100vh-4rem)] overflow-y-auto
          ${mobileOpen ? 'translate-y-0 opacity-100' : '-translate-y-full opacity-0 pointer-events-none'}
        `}
        inert={mobileOpen ? undefined : true}
      >
        <nav className="px-4 py-4 space-y-1">
          {NAV_LINKS.map((link) => renderLink(link, true))}

          <div className="pt-3 border-t border-slate-100 mt-2 space-y-1">
            <Link
              to="/login"
              className="block px-4 py-3 text-base font-medium text-slate-700 hover:bg-slate-100 rounded-lg"
              onClick={closeMobile}
            >
              {t('auth.signIn')}
            </Link>
            <Link
              to="/register"
              className="block px-4 py-3 text-base font-medium text-primary rounded-lg"
              onClick={closeMobile}
            >
              {t('auth.getStarted')}
            </Link>
          </div>

          <div className="pt-3 border-t border-slate-100 mt-2 flex flex-col gap-2">
            <LanguageSelector />
            <ThemeToggle />
          </div>
        </nav>
      </div>

      {mobileOpen && (
        <div
          className="fixed inset-0 z-30 bg-black/20 md:hidden"
          onClick={closeMobile}
          aria-hidden="true"
        />
      )}
    </>
  );
};
