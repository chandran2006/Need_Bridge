import { useState } from 'react';
import { Link, useNavigate, useLocation } from 'react-router-dom';
import { useAuth } from '../context/AuthContext';
import { Heart, User, Building, Users as UsersIcon } from 'lucide-react';
import { useTranslation } from 'react-i18next';
import { LanguageSelector } from '../components/LanguageSelector';
import { ThemeToggle } from '../components/ThemeToggle';

export const RegisterPage = () => {
  const [formData, setFormData] = useState({
    username: '',
    password: '',
    email: '',
    role: 'REQUESTER',
    organizationName: '',
  });
  const [error, setError] = useState('');
  const [loading, setLoading] = useState(false);
  const { register } = useAuth();
  const navigate = useNavigate();
  const location = useLocation();
  const { t } = useTranslation();

  const from = location.state?.from?.pathname || '/dashboard';

  const selectedRole = location.search.includes('role=REQUESTER') ? 'REQUESTER' :
    location.search.includes('role=RESOURCE_PROVIDER') ? 'RESOURCE_PROVIDER' :
    location.search.includes('role=VOLUNTEER') ? 'VOLUNTEER' : formData.role;

  const handleRoleChange = (role) => {
    setFormData({ ...formData, role });
  };

  const validateForm = () => {
    if (!formData.username || formData.username.length < 3) {
      setError(t('auth.validationUsername'));
      return false;
    }
    if (formData.password.length < 8) {
      setError(t('auth.validationPassword'));
      return false;
    }
    if (!formData.email || !/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(formData.email)) {
      setError(t('auth.validationEmail'));
      return false;
    }
    if (formData.role === 'RESOURCE_PROVIDER' && !formData.organizationName) {
      setError(t('auth.validationOrganization'));
      return false;
    }
    return true;
  };

  const handleSubmit = async (e) => {
    e.preventDefault();
    setError('');
    setLoading(true);

    if (!validateForm()) {
      setLoading(false);
      return;
    }

    try {
      if (selectedRole === 'ADMIN') {
        setError(t('auth.adminRestricted'));
        setLoading(false);
        return;
      }

      const result = await register({
        username: formData.username,
        password: formData.password,
        email: formData.email,
        role: selectedRole,
      });

      if (result.success) {
        navigate(from, { replace: true });
      } else {
        setError(result.error);
      }
    } catch (err) {
      setError(err.message || t('auth.registrationFailed'));
    } finally {
      setLoading(false);
    }
  };

  const roleOptions = [
    { value: 'REQUESTER', label: t('auth.requester'), description: t('auth.requesterDesc'), icon: User, color: 'bg-primary text-white' },
    { value: 'RESOURCE_PROVIDER', label: t('auth.resourceProvider'), description: t('auth.resourceProviderDesc'), icon: Building, color: 'bg-emerald-700 text-white' },
    { value: 'VOLUNTEER', label: t('auth.volunteer'), description: t('auth.volunteerDesc'), icon: UsersIcon, color: 'bg-amber-700 text-white' },
  ];

  return (
    <div className="min-h-screen flex items-center justify-center bg-gradient-to-br from-slate-100 to-slate-200 px-4 py-12">
      {/* Background decoration */}
      <div className="absolute inset-0 overflow-hidden pointer-events-none">
        <div className="absolute -top-40 -right-40 w-80 h-80 bg-primary/10 rounded-full blur-3xl" />
        <div className="absolute -bottom-40 -left-40 w-80 h-80 bg-accent/10 rounded-full blur-3xl" />
      </div>

      <div className="relative w-full max-w-2xl">
        {/* Top bar: language and theme */}
        <div className="flex items-center justify-end mb-6">
          <div className="flex items-center gap-2">
            <LanguageSelector compact />
            <ThemeToggle compact />
          </div>
        </div>

        {/* Logo */}
        <div className="text-center mb-8">
          <Link
            to="/"
            className="inline-flex items-center gap-2.5 justify-center"
          >
            <div className="w-10 h-10 bg-primary rounded-xl flex items-center justify-center shadow-sm">
              <Heart size={20} className="text-white" />
            </div>
            <span className="font-bold text-2xl text-slate-800 tracking-tight">NeedBridge</span>
          </Link>
          <p className="text-slate-400 mt-2 text-sm">{t('auth.createAccountTitle')}</p>
        </div>

        <div className="bg-white rounded-2xl shadow-xl p-8">
          <h1 className="text-2xl font-bold text-slate-800 mb-2">{t('auth.joinTitle')}</h1>
          <p className="text-slate-500 text-sm mb-6">{t('auth.chooseRole')}</p>

          {/* Role Selection */}
          <div className="grid sm:grid-cols-3 gap-4 mb-6">
            {roleOptions.map((option) => {
              const Icon = option.icon;
              const isSelected = selectedRole === option.value;
              return (
                <button
                  key={option.value}
                  type="button"
                  onClick={() => handleRoleChange(option.value)}
                  className={`p-4 rounded-xl border-2 transition-all text-left ${
                    isSelected
                      ? 'border-primary bg-primary/5 shadow-sm'
                      : 'border-slate-200 bg-slate-50 hover:border-slate-300'
                  }`}
                >
                  <div className={`w-10 h-10 rounded-lg ${option.color} flex items-center justify-center mb-3`}>
                    <Icon size={22} />
                  </div>
                  <p className={`font-semibold ${isSelected ? 'text-primary' : 'text-slate-700'}`}>
                    {option.label}
                  </p>
                  <p className="text-xs text-slate-500 mt-1">{option.description}</p>
                </button>
              );
            })}
          </div>

          {error && (
            <div className="mb-6 p-4 bg-red-50 border border-red-200 rounded-xl flex items-start gap-3">
              <svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" className="text-red-500 flex-shrink-0 mt-0.5">
                <circle cx="12" cy="12" r="10" />
                <path d="M12 8v4M12 16h.01" />
              </svg>
              <p className="text-sm text-red-700">{error}</p>
            </div>
          )}

          <form onSubmit={handleSubmit} className="space-y-5">
            <div className="grid sm:grid-cols-2 gap-4">
              <div>
                <label htmlFor="username" className="block text-sm font-medium text-slate-700 mb-2">
                  {t('auth.usernameLabel')}
                </label>
                <input
                  type="text"
                  id="username"
                  value={formData.username}
                  onChange={(e) => setFormData({ ...formData, username: e.target.value })}
                  className="w-full px-4 py-3 border border-slate-200 rounded-xl text-slate-700 placeholder:text-slate-400 focus:outline-none focus:ring-2 focus:ring-primary/20 focus:border-primary transition-all"
                  placeholder={t('auth.usernamePlaceholderReg')}
                  required
                  minLength={3}
                />
              </div>
              <div>
                <label htmlFor="email" className="block text-sm font-medium text-slate-700 mb-2">
                  {t('auth.emailLabel')}
                </label>
                <input
                  type="email"
                  id="email"
                  value={formData.email}
                  onChange={(e) => setFormData({ ...formData, email: e.target.value })}
                  className="w-full px-4 py-3 border border-slate-200 rounded-xl text-slate-700 placeholder:text-slate-400 focus:outline-none focus:ring-2 focus:ring-primary/20 focus:border-primary transition-all"
                  placeholder={t('auth.emailPlaceholder')}
                  required
                />
              </div>
            </div>

            <div>
              <label htmlFor="password" className="block text-sm font-medium text-slate-700 mb-2">
                {t('auth.passwordLabel')}
              </label>
              <input
                type="password"
                id="password"
                value={formData.password}
                onChange={(e) => setFormData({ ...formData, password: e.target.value })}
                className="w-full px-4 py-3 border border-slate-200 rounded-xl text-slate-700 placeholder:text-slate-400 focus:outline-none focus:ring-2 focus:ring-primary/20 focus:border-primary transition-all"
                placeholder={t('auth.passwordMin')}
                required
                minLength={8}
              />
            </div>

            {selectedRole === 'RESOURCE_PROVIDER' && (
              <div>
                <label htmlFor="organizationName" className="block text-sm font-medium text-slate-700 mb-2">
                  {t('auth.organizationLabel')}
                </label>
                <input
                  type="text"
                  id="organizationName"
                  value={formData.organizationName}
                  onChange={(e) => setFormData({ ...formData, organizationName: e.target.value })}
                  className="w-full px-4 py-3 border border-slate-200 rounded-xl text-slate-700 placeholder:text-slate-400 focus:outline-none focus:ring-2 focus:ring-primary/20 focus:border-primary transition-all"
                  placeholder={t('auth.organizationPlaceholder')}
                  required
                />
              </div>
            )}

            <button
              type="submit"
              disabled={loading}
              className="w-full px-4 py-3 bg-primary text-white rounded-xl font-semibold hover:bg-primary-dark transition-colors disabled:opacity-50 disabled:cursor-not-allowed flex items-center justify-center gap-2"
            >
              {loading ? (
                <div className="w-5 h-5 border-2 border-white/30 border-t-white rounded-full animate-spin" />
              ) : (
                t('auth.createAccount')
              )}
            </button>
          </form>

          <div className="mt-6 pt-4 border-t border-slate-100 text-center">
            <p className="text-slate-400 text-sm">
              {t('auth.alreadyAccount')}{' '}
              <Link
                to={`/login?from=${encodeURIComponent(from)}`}
                className="text-primary font-medium hover:underline"
              >
                {t('auth.signInHere')}
              </Link>
            </p>
          </div>

          <p className="text-center text-slate-400 text-xs pt-4">
            {t('auth.terms')}
          </p>
        </div>
      </div>
    </div>
  );
};
