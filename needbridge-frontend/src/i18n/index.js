import i18n from 'i18next';
import { initReactI18next } from 'react-i18next';
import LanguageDetector from 'i18next-browser-languagedetector';

import en from './locales/en/translation.json';
import ta from './locales/ta/translation.json';
import hi from './locales/hi/translation.json';

export const SUPPORTED_LANGUAGES = [
  { code: 'en', labelKey: 'language.english', nativeName: 'English', short: 'EN' },
  { code: 'ta', labelKey: 'language.tamil', nativeName: 'தமிழ்', short: 'த' },
  { code: 'hi', labelKey: 'language.hindi', nativeName: 'हिन्दी', short: 'हि' },
];

export const LANGUAGE_STORAGE_KEY = 'needbridge-language';

i18n
  .use(LanguageDetector)
  .use(initReactI18next)
  .init({
    resources: {
      en: { translation: en },
      ta: { translation: ta },
      hi: { translation: hi },
    },
    fallbackLng: 'en',
    supportedLngs: ['en', 'ta', 'hi'],
    nonExplicitSupportedLngs: true,
    load: 'languageOnly',
    interpolation: {
      escapeValue: false,
    },
    detection: {
      order: ['localStorage', 'navigator'],
      lookupLocalStorage: LANGUAGE_STORAGE_KEY,
      caches: ['localStorage'],
    },
  });

const applyDocumentLanguage = (language) => {
  if (typeof document === 'undefined') return;
  const base = (language || 'en').split('-')[0];
  document.documentElement.lang = base;
};

i18n.on('languageChanged', applyDocumentLanguage);
applyDocumentLanguage(i18n.language);

export default i18n;
