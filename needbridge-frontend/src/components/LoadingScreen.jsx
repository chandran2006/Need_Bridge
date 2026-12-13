import { useTranslation } from 'react-i18next';

export const LoadingScreen = () => {
  const { t } = useTranslation();

  return (
    <div className="min-h-screen flex items-center justify-center bg-slate-100">
      <div className="text-center">
        <div className="inline-block w-12 h-12 border-4 border-primary border-t-transparent rounded-full animate-spin mb-4"></div>
        <p className="text-slate-600">{t('common.loading')}</p>
      </div>
    </div>
  );
};
