import { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import {
  ShoppingCart, Droplets, Heart, Home, Car, HandHelping,
  ArrowRight, MapPin, Users, Package, ShieldCheck, Activity,
  ClipboardList, Search, Truck, AlertTriangle, CheckCircle,
  RefreshCw
} from 'lucide-react';
import { useTranslation } from 'react-i18next';
import { useAuth } from '../context/AuthContext';
import { publicAPI } from '../services/api';
import { HeroAnimation } from '../components/HeroAnimation';
import '../components/HeroAnimation.css';

const categories = [
  { nameKey: 'landing.catFood', descKey: 'landing.catFoodDesc', icon: ShoppingCart, color: '#10b981', badge: '#047857' },
  { nameKey: 'landing.catWater', descKey: 'landing.catWaterDesc', icon: Droplets, color: '#3b82f6', badge: '#1d4ed8' },
  { nameKey: 'landing.catMedicine', descKey: 'landing.catMedicineDesc', icon: Heart, color: '#ef4444', badge: '#b91c1c' },
  { nameKey: 'landing.catShelter', descKey: 'landing.catShelterDesc', icon: Home, color: '#8b5cf6', badge: '#6d28d9' },
  { nameKey: 'landing.catTransportation', descKey: 'landing.catTransportationDesc', icon: Car, color: '#f59e0b', badge: '#b45309' },
  { nameKey: 'landing.catOther', descKey: 'landing.catOtherDesc', icon: HandHelping, color: '#64748b', badge: '#475569' },
];

const steps = [
  { step: '01', titleKey: 'landing.step1Title', descriptionKey: 'landing.step1Desc', icon: ClipboardList },
  { step: '02', titleKey: 'landing.step2Title', descriptionKey: 'landing.step2Desc', icon: Search },
  { step: '03', titleKey: 'landing.step3Title', descriptionKey: 'landing.step3Desc', icon: Users },
  { step: '04', titleKey: 'landing.step4Title', descriptionKey: 'landing.step4Desc', icon: Truck },
];

export const PublicPage = () => {
  const { user } = useAuth();
  const { t } = useTranslation();
  const [stats, setStats] = useState(null);

  useEffect(() => {
    let active = true;
    publicAPI
      .getStats()
      .then(({ data }) => {
        if (active) setStats(data);
      })
      .catch(() => {
        if (active) setStats(null);
      });
    return () => {
      active = false;
    };
  }, []);

  const impactStats = [
    { labelKey: 'landing.statRequests', value: stats?.totalRequests, icon: ClipboardList, color: 'text-primary', bg: 'bg-primary/10' },
    { labelKey: 'landing.statResources', value: stats?.totalResources, icon: Package, color: 'text-emerald-500', bg: 'bg-emerald-500/10' },
    { labelKey: 'landing.statDeliveries', value: stats?.verifiedDeliveries, icon: Truck, color: 'text-amber-500', bg: 'bg-amber-500/10' },
    { labelKey: 'landing.statVolunteers', value: stats?.volunteers, icon: Users, color: 'text-purple-500', bg: 'bg-purple-500/10' },
  ];

  return (
    <div className="bg-white">
      {/* Hero */}
      <section className="relative overflow-hidden bg-gradient-to-br from-slate-50 via-white to-emerald-50">
        {/* Background decoration */}
        <div className="absolute inset-0 overflow-hidden pointer-events-none">
          <div className="absolute -top-40 -right-40 w-96 h-96 bg-primary/5 rounded-full blur-3xl" />
          <div className="absolute -bottom-40 -left-40 w-96 h-96 bg-accent/5 rounded-full blur-3xl" />
        </div>

        <div className="max-w-7xl mx-auto px-4 sm:px-6 lg:px-8 py-16 md:py-24 relative">
          <div className="grid lg:grid-cols-2 gap-10 lg:gap-12 items-center">
            {/* Hero text */}
            <div>
              <div className="inline-flex items-center gap-2 px-4 py-2 bg-primary/10 text-primary rounded-full text-sm font-medium mb-6">
                <span className="w-2 h-2 bg-primary rounded-full animate-pulse" />
                {t('landing.badge')}
              </div>

              <h1 className="text-4xl md:text-5xl font-bold text-slate-900 leading-tight mb-6">
                {t('landing.heroTitle1')}{' '}
                <span className="text-primary">{t('landing.heroTitle2')}</span>
              </h1>

              <p className="text-lg text-slate-600 mb-8 max-w-xl leading-relaxed">
                {t('landing.heroDesc')}
              </p>

              {/* CTA buttons */}
              <div className="flex flex-col sm:flex-row gap-4">
                {user ? (
                  <Link
                    to="/dashboard"
                    className="inline-flex items-center justify-center gap-2 px-7 py-3.5 bg-primary text-white rounded-xl font-semibold hover:bg-primary-dark transition-colors shadow-lg"
                  >
                    {t('landing.goDashboard')} <ArrowRight size={18} />
                  </Link>
                ) : (
                  <>
                    <Link
                      to="/register?role=REQUESTER"
                      className="inline-flex items-center justify-center gap-2 px-7 py-3.5 bg-primary text-white rounded-xl font-semibold hover:bg-primary-dark transition-colors shadow-lg"
                    >
                      {t('landing.requestEmergencyHelp')} <ArrowRight size={18} />
                    </Link>
                    <Link
                      to="/register?role=RESOURCE_PROVIDER"
                      className="inline-flex items-center justify-center gap-2 px-7 py-3.5 bg-white text-primary border-2 border-primary rounded-xl font-semibold hover:bg-slate-50 transition-colors"
                    >
                      {t('landing.provideResources')} <ArrowRight size={18} />
                    </Link>
                  </>
                )}
              </div>

              {/* Trust badges */}
              <div className="mt-8 flex flex-wrap gap-6 text-sm text-slate-500">
                <span className="flex items-center gap-2">
                  <ShieldCheck size={16} className="text-emerald-500" />
                  {t('landing.verifiedDelivery')}
                </span>
                <span className="flex items-center gap-2">
                  <Activity size={16} className="text-primary" />
                  {t('landing.realTimeMatching')}
                </span>
                <span className="flex items-center gap-2">
                  <MapPin size={16} className="text-amber-500" />
                  {t('landing.locationAware')}
                </span>
              </div>
            </div>

            {/* Hero animation */}
            <div className="relative">
              <HeroAnimation />
            </div>
          </div>
        </div>
      </section>

      {/* How it works */}
      <section id="how-it-works" className="py-20 bg-white">
        <div className="max-w-7xl mx-auto px-4 sm:px-6 lg:px-8">
          <div className="text-center mb-14">
            <h2 className="text-3xl md:text-4xl font-bold text-slate-800 mb-4">{t('landing.howTitle')}</h2>
            <p className="text-lg text-slate-500 max-w-2xl mx-auto">
              {t('landing.howDesc')}
            </p>
          </div>
          <div className="grid md:grid-cols-4 gap-6">
            {steps.map((item) => {
              const Icon = item.icon;
              return (
                <div
                  key={item.step}
                  className="p-6 rounded-2xl bg-slate-50 border border-slate-100 hover:border-primary/30 hover:shadow-lg transition-all"
                >
                  <div className="text-4xl font-bold text-primary/20 mb-3">{item.step}</div>
                  <div className="w-12 h-12 rounded-xl bg-primary/10 text-primary flex items-center justify-center mb-4">
                    <Icon size={24} />
                  </div>
                  <h3 className="text-lg font-semibold text-slate-800 mb-2">{t(item.titleKey)}</h3>
                  <p className="text-sm text-slate-500">{t(item.descriptionKey)}</p>
                </div>
              );
            })}
          </div>
        </div>
      </section>

      {/* Categories */}
      <section id="categories" className="py-20 bg-slate-50">
        <div className="max-w-7xl mx-auto px-4 sm:px-6 lg:px-8">
          <div className="text-center mb-14">
            <h2 className="text-3xl md:text-4xl font-bold text-slate-800 mb-4">{t('landing.categoriesTitle')}</h2>
            <p className="text-lg text-slate-500 max-w-2xl mx-auto">
              {t('landing.categoriesDesc')}
            </p>
          </div>
          <div className="grid sm:grid-cols-2 lg:grid-cols-3 gap-6">
            {categories.map((item) => {
              const Icon = item.icon;
              return (
                <div
                  key={item.nameKey}
                  className="p-6 bg-white rounded-2xl border border-slate-200 hover:shadow-lg transition-all group"
                >
                  <div
                    className="w-14 h-14 rounded-xl flex items-center justify-center mb-4 transition-transform group-hover:scale-110"
                    style={{ backgroundColor: `${item.color}20` }}
                  >
                    <Icon size={28} style={{ color: item.color }} />
                  </div>
                  <span
                    className="inline-block px-3 py-1 rounded-full text-xs font-medium text-white mb-3"
                    style={{ backgroundColor: item.badge }}
                  >
                    {t(item.nameKey)}
                  </span>
                  <p className="text-slate-500">{t(item.descKey)}</p>
                </div>
              );
            })}
          </div>
        </div>
      </section>

      {/* Impact */}
      <section id="impact" className="py-20 bg-white">
        <div className="max-w-7xl mx-auto px-4 sm:px-6 lg:px-8">
          <div className="text-center mb-14">
            <h2 className="text-3xl md:text-4xl font-bold text-slate-800 mb-4">{t('landing.impactTitle')}</h2>
            <p className="text-lg text-slate-500 max-w-2xl mx-auto">
              {t('landing.impactDesc')}
            </p>
          </div>
          <div className="grid sm:grid-cols-2 lg:grid-cols-4 gap-6">
            {impactStats.map((stat) => {
              const Icon = stat.icon;
              return (
                <div
                  key={stat.labelKey}
                  className="p-6 bg-slate-50 rounded-2xl border border-slate-100 text-center"
                >
                  <div className={`w-12 h-12 rounded-xl flex items-center justify-center mx-auto mb-4 ${stat.bg}`}>
                    <Icon size={24} className={stat.color} />
                  </div>
                  <p className="text-3xl font-bold text-slate-800 mb-1">
                    {typeof stat.value === 'number' ? stat.value.toLocaleString() : '—'}
                  </p>
                  <p className="text-sm text-slate-500">{t(stat.labelKey)}</p>
                </div>
              );
            })}
          </div>
        </div>
      </section>

      {/* Unfulfilled need intelligence */}
      <section className="py-20 bg-slate-50">
        <div className="max-w-7xl mx-auto px-4 sm:px-6 lg:px-8">
          <div className="grid lg:grid-cols-2 gap-12 items-start">
            {/* Left: explanation */}
            <div>
              <div className="inline-flex items-center gap-2 px-3 py-1.5 bg-amber-100 text-amber-700 rounded-full text-xs font-medium mb-4">
                <AlertTriangle size={14} />
                {t('landing.signature')}
              </div>
              <h2 className="text-3xl md:text-4xl font-bold text-slate-800 mb-4">
                {t('landing.unfulfilledTitle')}
              </h2>
              <p className="text-slate-600 mb-4 leading-relaxed">
                {t('landing.unfulfilledDesc1')}
              </p>
              <p className="text-slate-500 leading-relaxed">
                {t('landing.unfulfilledDesc2')}
              </p>

              {/* Visual: step indicators */}
              <div className="mt-8 space-y-4">
                {[
                  { label: t('landing.allocated'), icon: RefreshCw, color: 'text-blue-500', bg: 'bg-blue-500/10' },
                  { label: t('landing.verifiedDelivered'), icon: CheckCircle, color: 'text-emerald-500', bg: 'bg-emerald-500/10' },
                ].map((item, i) => {
                  const Icon = item.icon;
                  return (
                    <div key={i} className="flex items-center gap-3">
                      <div className={`w-8 h-8 rounded-lg flex items-center justify-center ${item.bg}`}>
                        <Icon size={16} className={item.color} />
                      </div>
                      <span className="text-sm font-medium text-slate-700">{item.label}</span>
                    </div>
                  );
                })}
                <div className="flex items-center gap-3 pt-2">
                  <div className="w-8 h-8 rounded-lg bg-red-50 flex items-center justify-center">
                    <AlertTriangle size={16} className="text-red-500" />
                  </div>
                  <span className="text-sm font-medium text-slate-700">
                    {t('landing.stillUnfulfilled')}
                  </span>
                </div>
              </div>
            </div>

            {/* Right: example bars */}
            <div className="bg-white rounded-2xl border border-slate-200 p-6 shadow-sm">
              <h3 className="font-semibold text-slate-800 mb-4">{t('landing.exampleFoodKits')}</h3>
              <div className="space-y-4 text-sm">
                {[
                  { label: t('common.required'), value: 20, color: 'bg-slate-400', max: 20 },
                  { label: t('landing.allocated'), value: 20, color: 'bg-blue-500', max: 20 },
                  { label: t('landing.verifiedDelivered'), value: 10, color: 'bg-emerald-500', max: 20 },
                ].map((row) => (
                  <div key={row.label}>
                    <div className="flex justify-between mb-1">
                      <span className="text-slate-500">{row.label}</span>
                      <span className="font-medium text-slate-700">{row.value}</span>
                    </div>
                    <div className="h-2.5 bg-slate-100 rounded-full overflow-hidden">
                      <div
                        className={`h-full ${row.color} rounded-full transition-all duration-500`}
                        style={{ width: `${(row.value / row.max) * 100}%` }}
                      />
                    </div>
                  </div>
                ))}
                <div className="pt-4 border-t border-slate-100 flex justify-between items-center">
                  <span className="font-medium text-slate-700">{t('landing.stillUnfulfilled')}</span>
                  <span className="text-lg font-bold text-red-600">10</span>
                </div>
              </div>
              <p className="text-xs text-slate-400 mt-4 text-center">
                {t('landing.mapNote')}
              </p>
            </div>
          </div>
        </div>
      </section>

      {/* Map */}
      <section id="map" className="py-20 bg-white">
        <div className="max-w-7xl mx-auto px-4 sm:px-6 lg:px-8">
          <div className="text-center mb-12">
            <h2 className="text-3xl md:text-4xl font-bold text-slate-800 mb-4">{t('landing.mapTitle')}</h2>
            <p className="text-lg text-slate-500 max-w-2xl mx-auto">
              {t('landing.mapDesc')}
            </p>
          </div>
          <div className="relative h-[420px] rounded-2xl overflow-hidden shadow-lg border border-slate-200 map-embed">
            <iframe
              title={t('landing.mapTitle')}
              className="h-full w-full border-0"
              src="https://www.openstreetmap.org/export/embed.html?bbox=68.0,8.0,97.0,35.0&layer=mapnik"
              loading="lazy"
            />
            <div className="absolute bottom-4 left-4 bg-white/95 backdrop-blur px-4 py-2 rounded-lg shadow text-sm text-slate-600">
              {t('landing.mapNote')}
            </div>
          </div>
        </div>
      </section>

      {/* About */}
      <section id="about" className="py-20 bg-slate-50">
        <div className="max-w-7xl mx-auto px-4 sm:px-6 lg:px-8">
          <div className="grid lg:grid-cols-2 gap-12 items-center">
            <div>
              <h2 className="text-3xl md:text-4xl font-bold text-slate-800 mb-6">{t('landing.aboutTitle')}</h2>
              <p className="text-lg text-slate-600 mb-4 leading-relaxed">
                {t('landing.aboutDesc1')}
              </p>
              <p className="text-slate-500 leading-relaxed">
                {t('landing.aboutDesc2')}
              </p>

              {/* Feature list */}
              <div className="mt-6 space-y-3">
                {[
                  { icon: ShieldCheck, labelKey: 'landing.featureProviders' },
                  { icon: MapPin, labelKey: 'landing.featureLocation' },
                  { icon: Activity, labelKey: 'landing.featureTracking' },
                  { icon: Users, labelKey: 'landing.featureVolunteers' },
                ].map((item) => {
                  const Icon = item.icon;
                  return (
                    <div key={item.labelKey} className="flex items-center gap-3">
                      <div className="w-8 h-8 rounded-lg bg-primary/10 text-primary flex items-center justify-center flex-shrink-0">
                        <Icon size={18} />
                      </div>
                      <span className="text-sm font-medium text-slate-700">{t(item.labelKey)}</span>
                    </div>
                  );
                })}
              </div>
            </div>

            {/* Visual cards */}
            <div className="grid grid-cols-2 gap-4">
              {[
                { icon: ShieldCheck, labelKey: 'landing.featureProviders', color: 'text-emerald-500', bg: 'bg-emerald-500/10' },
                { icon: MapPin, labelKey: 'landing.featureLocation', color: 'text-primary', bg: 'bg-primary/10' },
                { icon: Activity, labelKey: 'landing.featureTracking', color: 'text-amber-500', bg: 'bg-amber-500/10' },
                { icon: Users, labelKey: 'landing.featureVolunteers', color: 'text-purple-500', bg: 'bg-purple-500/10' },
              ].map((item) => {
                const Icon = item.icon;
                return (
                  <div
                    key={item.labelKey}
                    className="p-6 bg-white rounded-2xl text-center border border-slate-200 hover:shadow-md transition-shadow"
                  >
                    <div className={`w-12 h-12 rounded-xl flex items-center justify-center mx-auto mb-3 ${item.bg}`}>
                      <Icon size={24} className={item.color} />
                    </div>
                    <p className="text-sm font-medium text-slate-700">{t(item.labelKey)}</p>
                  </div>
                );
              })}
            </div>
          </div>
        </div>
      </section>

      {/* CTA */}
      <section className="py-20 bg-primary">
        <div className="max-w-4xl mx-auto px-4 sm:px-6 lg:px-8 text-center">
          <h2 className="text-3xl md:text-4xl font-bold text-white mb-4">{t('landing.ctaTitle')}</h2>
          <p className="text-lg text-white/80 mb-8 max-w-2xl mx-auto">
            {t('landing.ctaDesc')}
          </p>
          <div className="flex flex-col sm:flex-row gap-4 justify-center">
            <Link
              to="/register?role=REQUESTER"
              className="inline-flex items-center justify-center gap-2 px-8 py-4 bg-white text-primary rounded-xl text-lg font-semibold hover:bg-slate-100 transition-colors shadow-xl"
            >
              {t('landing.requestHelp')} <ArrowRight size={20} />
            </Link>
            <Link
              to="/register?role=RESOURCE_PROVIDER"
              className="inline-flex items-center justify-center gap-2 px-8 py-4 bg-white/20 text-white border-2 border-white rounded-xl text-lg font-semibold hover:bg-white/30 transition-colors"
            >
              {t('landing.becomeProvider')} <ArrowRight size={20} />
            </Link>
          </div>
        </div>
      </section>
    </div>
  );
};
