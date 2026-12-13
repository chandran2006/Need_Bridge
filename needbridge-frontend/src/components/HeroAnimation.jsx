import { useEffect, useState } from 'react';
import {
  AlertTriangle,
  MapPin,
  ShoppingCart,
  Droplets,
  Heart,
  HandHelping,
  CheckCircle2,
  Truck,
  RefreshCw,
} from 'lucide-react';
import { useTranslation } from 'react-i18next';
import './HeroAnimation.css';

const STAGE_COUNT = 6;
const STAGE_MS = 3000;
const STAGE_KEYS = ['stage1', 'stage2', 'stage3', 'stage4', 'stage5', 'stage6'];

export const HeroAnimation = () => {
  const { t } = useTranslation();
  const [stage, setStage] = useState(0);
  const [reducedMotion, setReducedMotion] = useState(false);

  useEffect(() => {
    const mediaQuery = window.matchMedia('(prefers-reduced-motion: reduce)');
    const update = () => setReducedMotion(mediaQuery.matches);
    update();
    mediaQuery.addEventListener('change', update);
    return () => mediaQuery.removeEventListener('change', update);
  }, []);

  useEffect(() => {
    if (reducedMotion) return undefined;
    const timer = setInterval(() => {
      setStage((value) => (value + 1) % STAGE_COUNT);
    }, STAGE_MS);
    return () => clearInterval(timer);
  }, [reducedMotion]);

  const currentStage = reducedMotion ? 5 : stage;
  const showProviders = currentStage >= 1;
  const showVolunteer = currentStage >= 2;
  const showDelivery = currentStage >= 3;
  const showVerified = currentStage >= 4;
  const showUnfulfilled = currentStage >= 5;

  return (
    <div className="hero-anim-wrap">
      <div
        className={`hero-anim ${reducedMotion ? 'is-reduced' : ''}`}
        data-stage={currentStage}
        role="img"
        aria-label={`${t('hero.title')}. ${t('hero.verified')}.`}
      >
        <div className="hero-anim__grid" aria-hidden="true" />
        <div className="hero-anim__glow" aria-hidden="true" />

        <svg
          className={`hero-lines ${showProviders ? 'is-on' : ''}`}
          viewBox="0 0 100 100"
          preserveAspectRatio="none"
          aria-hidden="true"
        >
          <path d="M16,49 C28,42 38,34 49,29" />
          <path d="M84,49 C72,42 62,34 51,29" />
          <path d="M50,49 L50,31" />
          <path className="hero-line--volunteer" d="M18,67 C30,60 38,48 48,42" />
        </svg>

        <div className="hero-request">
          <div className="hero-request__top">
            <span className="hero-request__icon">
              <AlertTriangle size={15} />
            </span>
            <div className="hero-request__meta">
              <p className="hero-request__title">{t('hero.request')}</p>
              <p className="hero-request__loc">
                <MapPin size={9} /> {t('hero.location')}
              </p>
            </div>
            <span className={`hero-verified ${showVerified ? 'is-on' : ''}`}>
              <CheckCircle2 size={15} />
            </span>
          </div>

          <div className="hero-chips">
            <span className="hero-chip">
              <ShoppingCart size={9} /> {t('hero.foodKits')} <b>20</b>
            </span>
            <span className="hero-chip">
              <Droplets size={9} /> {t('hero.waterBottles')} <b>50</b>
            </span>
            <span className="hero-chip">
              <Heart size={9} /> {t('hero.medicine')} <b>1</b>
            </span>
          </div>

          <div className="hero-progress" aria-hidden="true">
            <span className="hero-progress__bar" />
          </div>
        </div>

        <div className={`hero-provider hero-provider--food ${showProviders ? 'is-on' : ''}`}>
          <span className="hero-provider__icon hero-provider__icon--food">
            <ShoppingCart size={12} />
          </span>
          {t('hero.foodProvider')}
        </div>

        <div className={`hero-provider hero-provider--medical ${showProviders ? 'is-on' : ''}`}>
          <span className="hero-provider__icon hero-provider__icon--medical">
            <Heart size={12} />
          </span>
          {t('hero.medicalProvider')}
        </div>

        <div className={`hero-provider hero-provider--water ${showProviders ? 'is-on' : ''}`}>
          <span className="hero-provider__icon hero-provider__icon--water">
            <Droplets size={12} />
          </span>
          {t('hero.waterProvider')}
        </div>

        <div className={`hero-volunteer ${showVolunteer ? 'is-on' : ''}`}>
          <span className="hero-volunteer__icon">
            <HandHelping size={12} />
          </span>
          {t('hero.volunteer')}
        </div>

        {showDelivery && (
          <>
            <span className="hero-dot hero-dot--food" aria-hidden="true" />
            <span className="hero-dot hero-dot--medical" aria-hidden="true" />
            <span className="hero-dot hero-dot--water" aria-hidden="true" />
          </>
        )}

        <div className={`hero-unfulfilled ${showUnfulfilled ? 'is-on' : ''}`}>
          <div className="hero-unfulfilled__head">
            <RefreshCw size={10} />
            {t('hero.stage6')}
          </div>
          <div className="hero-unfulfilled__row">
            <span>{t('hero.requiredKits')} <b>20</b></span>
            <span>{t('hero.deliveredKits')} <b>10</b></span>
            <span className="hero-unfulfilled__remaining">{t('hero.remainingKits')} <b>10</b></span>
          </div>
          <span className={`hero-alt ${showUnfulfilled ? 'is-on' : ''}`}>
            <Truck size={9} /> {t('hero.alternativeProvider')}
          </span>
        </div>
      </div>

      <div className="hero-stage">
        <span>{t('hero.stageLabel', { current: currentStage + 1, total: STAGE_COUNT })}</span>
        <span className="hero-stage__name">{t(`hero.${STAGE_KEYS[currentStage]}`)}</span>
        <span className="hero-stage__dots" aria-hidden="true">
          {Array.from({ length: STAGE_COUNT }).map((_, index) => (
            <span
              key={index}
              className={`hero-stage__dot ${index === currentStage ? 'is-active' : ''}`}
            />
          ))}
        </span>
      </div>
    </div>
  );
};
