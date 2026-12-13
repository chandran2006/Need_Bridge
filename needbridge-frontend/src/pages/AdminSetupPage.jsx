import { useEffect, useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { Heart, Eye, EyeOff, ShieldCheck, AlertTriangle } from 'lucide-react';
import { useAuth } from '../context/AuthContext';
import { adminAuthAPI } from '../services/api';

const EMAIL_PATTERN = /^[^\s@]+@[^\s@]+\.[^\s@]+$/;

export const AdminSetupPage = () => {
  const [formData, setFormData] = useState({ username: '', email: '', password: '', signupKey: '' });
  const [showPassword, setShowPassword] = useState(false);
  const [showKey, setShowKey] = useState(false);
  const [fieldErrors, setFieldErrors] = useState({});
  const [error, setError] = useState('');
  const [loading, setLoading] = useState(false);
  const [status, setStatus] = useState({ loading: true, adminExists: false, signupKeyConfigured: true });
  const { adminRegister } = useAuth();
  const navigate = useNavigate();

  useEffect(() => {
    let active = true;
    adminAuthAPI.setupStatus()
      .then((response) => {
        if (!active) return;
        setStatus({
          loading: false,
          adminExists: Boolean(response.data.adminExists),
          signupKeyConfigured: Boolean(response.data.signupKeyConfigured),
        });
      })
      .catch(() => {
        if (active) setStatus({ loading: false, adminExists: false, signupKeyConfigured: true });
      });
    return () => { active = false; };
  }, []);

  const validate = () => {
    const errors = {};
    if (!formData.username.trim()) errors.username = 'Username is required';
    if (!formData.email.trim()) {
      errors.email = 'Email is required';
    } else if (!EMAIL_PATTERN.test(formData.email.trim())) {
      errors.email = 'Enter a valid email address';
    }
    if (!formData.password) {
      errors.password = 'Password is required';
    } else if (formData.password.length < 8) {
      errors.password = 'Password must be at least 8 characters';
    }
    if (!formData.signupKey.trim()) errors.signupKey = 'Administrator sign-up key is required';
    setFieldErrors(errors);
    return Object.keys(errors).length === 0;
  };

  const handleSubmit = async (event) => {
    event.preventDefault();
    setError('');

    if (!validate()) {
      return;
    }

    setLoading(true);
    const result = await adminRegister({
      username: formData.username.trim(),
      email: formData.email.trim(),
      password: formData.password,
      adminSecretKey: formData.signupKey.trim(),
    });
    setLoading(false);

    if (result.success) {
      navigate('/admin', { replace: true });
    } else {
      setError(result.error);
    }
  };

  return (
    <div className="min-h-screen flex items-center justify-center bg-gradient-to-br from-slate-100 to-slate-200 px-4 py-12">
      <div className="relative w-full max-w-md">
        <div className="text-center mb-8">
          <Link to="/" className="inline-flex items-center gap-2.5 justify-center">
            <div className="w-10 h-10 bg-primary rounded-xl flex items-center justify-center shadow-sm">
              <Heart size={20} className="text-white" />
            </div>
            <span className="font-bold text-2xl text-slate-800 tracking-tight">NeedBridge</span>
          </Link>
          <p className="text-slate-500 mt-2 text-sm flex items-center justify-center gap-1.5">
            <ShieldCheck size={14} />
            First administrator setup
          </p>
        </div>

        <div className="bg-white rounded-2xl shadow-xl p-6 sm:p-8">
          {status.loading ? (
            <div className="py-10 text-center">
              <div className="inline-block w-10 h-10 border-4 border-primary border-t-transparent rounded-full animate-spin" />
              <p className="text-slate-500 text-sm mt-3">Checking the administrator status...</p>
            </div>
          ) : status.adminExists ? (
            <div>
              <h1 className="text-xl font-bold text-slate-800 mb-2">Administrator already exists</h1>
              <p className="text-slate-500 text-sm mb-6">
                This server already has an administrator. Sign in instead. Ask an existing administrator to create
                your account.
              </p>
              <Link
                to="/admin/login"
                className="block w-full text-center px-4 py-3 bg-primary text-white rounded-xl font-semibold hover:bg-primary-dark transition-colors"
              >
                Go to administrator sign in
              </Link>
            </div>
          ) : (
            <>
              <div className="mb-6">
                <h1 className="text-2xl font-bold text-slate-800 mb-2">Create the first administrator</h1>
                <p className="text-slate-500 text-sm">
                  This form needs the administrator sign-up key that the server owner set in ADMIN_SIGNUP_KEY.
                </p>
              </div>

              {!status.signupKeyConfigured && (
                <div className="mb-6 p-4 bg-amber-50 border border-amber-200 rounded-xl flex items-start gap-3">
                  <AlertTriangle size={20} className="text-amber-600 flex-shrink-0 mt-0.5" />
                  <p className="text-sm text-amber-800">
                    ADMIN_SIGNUP_KEY is not set on the server. Administrator sign-up is closed until the server
                    owner sets it and restarts the backend.
                  </p>
                </div>
              )}

              {error && (
                <div role="alert" className="mb-6 p-4 bg-red-50 border border-red-200 rounded-xl">
                  <p className="text-sm text-red-700">{error}</p>
                </div>
              )}

              <form onSubmit={handleSubmit} className="space-y-4" noValidate>
                <div>
                  <label htmlFor="setup-username" className="block text-sm font-medium text-slate-700 mb-2">Username</label>
                  <input
                    id="setup-username"
                    type="text"
                    value={formData.username}
                    onChange={(event) => setFormData({ ...formData, username: event.target.value })}
                    className="w-full px-4 py-3 border border-slate-200 rounded-xl text-slate-700 focus:outline-none focus:ring-2 focus:ring-primary/20 focus:border-primary"
                    autoComplete="username"
                    required
                  />
                  {fieldErrors.username && <p className="text-sm text-red-600 mt-1.5">{fieldErrors.username}</p>}
                </div>

                <div>
                  <label htmlFor="setup-email" className="block text-sm font-medium text-slate-700 mb-2">Email</label>
                  <input
                    id="setup-email"
                    type="email"
                    value={formData.email}
                    onChange={(event) => setFormData({ ...formData, email: event.target.value })}
                    className="w-full px-4 py-3 border border-slate-200 rounded-xl text-slate-700 focus:outline-none focus:ring-2 focus:ring-primary/20 focus:border-primary"
                    autoComplete="email"
                    required
                  />
                  {fieldErrors.email && <p className="text-sm text-red-600 mt-1.5">{fieldErrors.email}</p>}
                </div>

                <div>
                  <label htmlFor="setup-password" className="block text-sm font-medium text-slate-700 mb-2">Password</label>
                  <div className="relative">
                    <input
                      id="setup-password"
                      type={showPassword ? 'text' : 'password'}
                      value={formData.password}
                      onChange={(event) => setFormData({ ...formData, password: event.target.value })}
                      className="w-full px-4 py-3 pr-12 border border-slate-200 rounded-xl text-slate-700 focus:outline-none focus:ring-2 focus:ring-primary/20 focus:border-primary"
                      autoComplete="new-password"
                      required
                    />
                    <button
                      type="button"
                      onClick={() => setShowPassword((current) => !current)}
                      className="absolute right-2 top-1/2 -translate-y-1/2 p-2 text-slate-500 hover:text-slate-700 rounded-lg"
                      aria-label={showPassword ? 'Hide password' : 'Show password'}
                    >
                      {showPassword ? <EyeOff size={18} /> : <Eye size={18} />}
                    </button>
                  </div>
                  {fieldErrors.password && <p className="text-sm text-red-600 mt-1.5">{fieldErrors.password}</p>}
                </div>

                <div>
                  <label htmlFor="setup-key" className="block text-sm font-medium text-slate-700 mb-2">
                    Administrator sign-up key
                  </label>
                  <div className="relative">
                    <input
                      id="setup-key"
                      type={showKey ? 'text' : 'password'}
                      value={formData.signupKey}
                      onChange={(event) => setFormData({ ...formData, signupKey: event.target.value })}
                      className="w-full px-4 py-3 pr-12 border border-slate-200 rounded-xl text-slate-700 focus:outline-none focus:ring-2 focus:ring-primary/20 focus:border-primary"
                      autoComplete="off"
                      required
                    />
                    <button
                      type="button"
                      onClick={() => setShowKey((current) => !current)}
                      className="absolute right-2 top-1/2 -translate-y-1/2 p-2 text-slate-500 hover:text-slate-700 rounded-lg"
                      aria-label={showKey ? 'Hide sign-up key' : 'Show sign-up key'}
                    >
                      {showKey ? <EyeOff size={18} /> : <Eye size={18} />}
                    </button>
                  </div>
                  {fieldErrors.signupKey && <p className="text-sm text-red-600 mt-1.5">{fieldErrors.signupKey}</p>}
                </div>

                <button
                  type="submit"
                  disabled={loading || !status.signupKeyConfigured}
                  className="w-full px-4 py-3 bg-primary text-white rounded-xl font-semibold hover:bg-primary-dark transition-colors disabled:opacity-50 disabled:cursor-not-allowed flex items-center justify-center gap-2"
                >
                  {loading ? (
                    <>
                      <span className="w-5 h-5 border-2 border-white/30 border-t-white rounded-full animate-spin" />
                      Creating administrator...
                    </>
                  ) : (
                    'Create administrator'
                  )}
                </button>
              </form>

              <p className="mt-6 pt-4 border-t border-slate-100 text-center text-sm">
                <Link to="/admin/login" className="text-slate-400 hover:text-slate-600">
                  Back to administrator sign in
                </Link>
              </p>
            </>
          )}
        </div>
      </div>
    </div>
  );
};
