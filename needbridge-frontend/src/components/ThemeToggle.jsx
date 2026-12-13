import { Sun, Moon, Monitor } from 'lucide-react';
import { useTranslation } from 'react-i18next';
import { useTheme } from '../context/ThemeContext';

const options = [
  { value: 'light', icon: Sun, labelKey: 'theme.light' },
  { value: 'dark', icon: Moon, labelKey: 'theme.dark' },
  { value: 'system', icon: Monitor, labelKey: 'theme.system' },
];

export const ThemeToggle = ({ compact = false }) => {
  const { t } = useTranslation();
  const { mode, setMode } = useTheme();

  return (
    <div
      role="group"
      aria-label={t('theme.toggle')}
      className="inline-flex items-center gap-0.5 p-1 rounded-lg bg-slate-100 border border-slate-200"
    >
      {options.map((option) => {
        const Icon = option.icon;
        const active = mode === option.value;
        return (
          <button
            key={option.value}
            type="button"
            onClick={() => setMode(option.value)}
            aria-pressed={active}
            aria-label={t(option.labelKey)}
            title={t(option.labelKey)}
            className={`p-1.5 rounded-md transition-colors ${
              active
                ? 'bg-white text-primary shadow-sm'
                : 'text-slate-500 hover:text-slate-700'
            }`}
          >
            <Icon size={16} />
            {!compact && <span className="sr-only">{t(option.labelKey)}</span>}
          </button>
        );
      })}
    </div>
  );
};
