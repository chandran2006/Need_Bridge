import i18n from 'i18next';
import { initReactI18next } from 'react-i18next';
import LanguageDetector from 'i18next-browser-languagedetector';
import resources from './resources';

i18n
  .use(LanguageDetector)
  .use(initReactI18next)
  .init({
    fallbackLng: 'en',
    interpolation: {
      escapeValue: false,
    },
    resources,
  });

export const LANGUAGE_STORAGE_KEY = 'needbridge-language';
export const SUPPORTED_LANGUAGES = [
  { code: 'en', short: 'EN', nativeName: 'English', labelKey: 'language.english' },
  { code: 'ta', short: 'TA', nativeName: 'தமிழ்', labelKey: 'language.tamil' },
  { code: 'hi', short: 'हि', nativeName: 'हिन्दी', labelKey: 'language.hindi' },
];
