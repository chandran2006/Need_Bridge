import { Link, Outlet } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import { Navbar } from '../components/Navbar';

export const PublicLayout = () => {
  const { t } = useTranslation();

  return (
    <div className="min-h-screen bg-white flex flex-col">
      <Navbar />
      <main className="flex-1">
        <Outlet />
      </main>
      <footer className="border-t border-slate-200 bg-white">
        <div className="max-w-7xl mx-auto px-4 sm:px-6 lg:px-8 py-8">
          <div className="grid sm:grid-cols-2 lg:grid-cols-4 gap-6">
            <div>
              <h3 className="font-semibold text-slate-800 mb-3">{t('landing.footerPlatform')}</h3>
              <ul className="space-y-2 text-sm text-slate-500">
                <li>
                  <a href="#how-it-works" className="hover:text-primary transition-colors">
                    {t('nav.howItWorks')}
                  </a>
                </li>
                <li>
                  <a href="#categories" className="hover:text-primary transition-colors">
                    {t('nav.categories')}
                  </a>
                </li>
                <li>
                  <a href="#impact" className="hover:text-primary transition-colors">
                    {t('nav.impact')}
                  </a>
                </li>
                <li>
                  <a href="#about" className="hover:text-primary transition-colors">
                    {t('nav.about')}
                  </a>
                </li>
              </ul>
            </div>
            <div>
              <h3 className="font-semibold text-slate-800 mb-3">{t('landing.footerLiveMap')}</h3>
              <ul className="space-y-2 text-sm text-slate-500">
                <li>
                  <a href="#map" className="hover:text-primary transition-colors">
                    {t('nav.map')}
                  </a>
                </li>
              </ul>
            </div>
            <div>
              <h3 className="font-semibold text-slate-800 mb-3">{t('landing.footerAccount')}</h3>
              <ul className="space-y-2 text-sm text-slate-500">
                <li>
                  <Link to="/login" className="hover:text-primary transition-colors">
                    {t('auth.signInHere')}
                  </Link>
                </li>
                <li>
                  <Link to="/register" className="hover:text-primary transition-colors">
                    {t('auth.registerHere')}
                  </Link>
                </li>
              </ul>
            </div>
            <div>
              <h3 className="font-semibold text-slate-800 mb-3">{t('landing.footerEmergency')}</h3>
              <p className="text-sm text-slate-500 mb-2">
                {t('landing.footerEmergencyNote')}
              </p>
              <a
                href="tel:108"
                className="inline-flex items-center gap-2 px-3 py-1.5 bg-red-50 text-red-600 rounded-lg text-sm font-medium hover:bg-red-100 transition-colors"
              >
                {t('landing.call108')}
              </a>
            </div>
          </div>
          <div className="mt-8 pt-6 border-t border-slate-200 flex flex-col sm:flex-row justify-between items-center gap-2 text-sm text-slate-400">
            <p>{t('landing.rights', { year: new Date().getFullYear() })}</p>
            <p>{t('landing.footerPlatformText')}</p>
          </div>
        </div>
      </footer>
    </div>
  );
};
