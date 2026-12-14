import { useState, useEffect } from 'react';
import { useTranslation } from 'react-i18next';
import { User, Mail, Phone, ShieldCheck, Save } from 'lucide-react';
import { authAPI } from '../services/api';
import { useAuth } from '../context/AuthContext';
import { useToast } from '../components/Toast';
import { PageHeader, Card, Badge, StatusBadge } from '../components/Common';
import { formatDate } from '../utils/helpers';

/**
 * The profile page of the signed-in account. It reads the real profile from
 * GET /auth/me and saves with PUT /auth/profile, so the dashboard navigation
 * item opens a working page for every role.
 */
export const ProfilePage = () => {
  const { user, updateProfile } = useAuth();
  const toast = useToast();
  const { t } = useTranslation();

  const [profile, setProfile] = useState(null);
  const [email, setEmail] = useState(user?.email || '');
  const [phone, setPhone] = useState('');
  const [saving, setSaving] = useState(false);
  const [loading, setLoading] = useState(true);

  useEffect(() => {
    let active = true;
    (async () => {
      try {
        const response = await authAPI.me();
        if (!active) return;
        setProfile(response.data);
        setEmail(response.data.email || '');
        setPhone(response.data.providerProfile?.phone || response.data.volunteerProfile?.phone || '');
      } catch (err) {
        if (active) toast.error(t('common.loadingError'));
      } finally {
        if (active) setLoading(false);
      }
    })();
    return () => { active = false; };
  }, []);

  const handleSave = async (event) => {
    event.preventDefault();
    setSaving(true);
    const payload = { email };
    if (phone.trim()) payload.phone = phone.trim();
    const result = await updateProfile(payload);
    setSaving(false);
    if (result.success) {
      toast.success(t('common.saved', { defaultValue: 'Saved' }));
    } else {
      toast.error(result.error || t('common.loadingError'));
    }
  };

  const role = profile?.role || user?.role;
  const providerProfile = profile?.providerProfile;
  const volunteerProfile = profile?.volunteerProfile;
  const isProvider = role === 'RESOURCE_PROVIDER';

  return (
    <div className="space-y-6">
      <PageHeader
        title={t('dashboard.profile', { defaultValue: 'My profile' })}
        description={t('common.accountDetails', { defaultValue: 'Your account details and verification state' })}
      />

      {loading ? (
        <Card><p className="text-sm text-slate-400">{t('common.loading')}</p></Card>
      ) : (
        <>
          <Card>
            <div className="flex flex-wrap items-center justify-between gap-3">
              <div className="flex items-center gap-3 min-w-0">
                <div className="w-12 h-12 rounded-full bg-primary/10 text-primary flex items-center justify-center text-lg font-semibold shrink-0">
                  {(profile?.username || user?.username || 'U')[0].toUpperCase()}
                </div>
                <div className="min-w-0">
                  <p className="font-semibold text-slate-800 break-words">{profile?.username || user?.username}</p>
                  <p className="text-sm text-slate-500">
                    {t(`role.${role}`, { defaultValue: role?.replace('_', ' ') })}
                  </p>
                </div>
              </div>
              <div className="flex flex-wrap items-center gap-2">
                <Badge variant="info">{t('common.id')}: {(profile?.id || '').slice(0, 8)}</Badge>
                {profile?.verificationStatus && <StatusBadge status={profile.verificationStatus} />}
                {profile?.verified && (
                  <Badge variant="success">
                    <ShieldCheck size={12} className="mr-1" />
                    {t('status.VERIFIED', { defaultValue: 'Verified' })}
                  </Badge>
                )}
              </div>
            </div>

            {isProvider && providerProfile && (
              <div className="mt-4 grid gap-3 sm:grid-cols-2 text-sm">
                <div>
                  <p className="text-xs text-slate-400">{t('common.organization', { defaultValue: 'Organization' })}</p>
                  <p className="text-slate-700">{providerProfile.organizationName || '—'}</p>
                </div>
                <div>
                  <p className="text-xs text-slate-400">{t('common.status')}</p>
                  <p className="text-slate-700">
                    {providerProfile.active
                      ? t('dashboard.providerActive', { defaultValue: 'Active — you can add stock' })
                      : t('dashboard.providerInactive', { defaultValue: 'Waiting for administrator verification' })}
                  </p>
                </div>
              </div>
            )}

            {role === 'VOLUNTEER' && volunteerProfile && (
              <div className="mt-4 grid gap-3 sm:grid-cols-2 text-sm">
                <div>
                  <p className="text-xs text-slate-400">{t('common.availability', { defaultValue: 'Availability' })}</p>
                  <p className="text-slate-700">{volunteerProfile.verificationStatus || 'AVAILABLE'}</p>
                </div>
                <div>
                  <p className="text-xs text-slate-400">{t('common.phone', { defaultValue: 'Phone' })}</p>
                  <p className="text-slate-700">{volunteerProfile.phone || '—'}</p>
                </div>
              </div>
            )}
          </Card>

          <Card>
            <h2 className="font-semibold text-slate-800 mb-4">
              {t('common.editProfile', { defaultValue: 'Edit profile' })}
            </h2>
            <form onSubmit={handleSave} className="space-y-4 max-w-xl">
              <div>
                <label className="block text-sm font-medium text-slate-700 mb-2" htmlFor="profile-email">
                  <Mail size={14} className="inline mr-1" />
                  {t('common.email')}
                </label>
                <input
                  id="profile-email"
                  type="email"
                  value={email}
                  onChange={(e) => setEmail(e.target.value)}
                  className="w-full px-4 py-2.5 border border-slate-300 rounded-lg text-sm focus:outline-none focus:ring-2 focus:ring-primary/20"
                  required
                />
              </div>
              <div>
                <label className="block text-sm font-medium text-slate-700 mb-2" htmlFor="profile-phone">
                  <Phone size={14} className="inline mr-1" />
                  {t('common.phone', { defaultValue: 'Phone' })}</label>
                <input
                  id="profile-phone"
                  type="tel"
                  value={phone}
                  onChange={(e) => setPhone(e.target.value)}
                  className="w-full px-4 py-2.5 border border-slate-300 rounded-lg text-sm focus:outline-none focus:ring-2 focus:ring-primary/20"
                  placeholder="+91..."
                />
              </div>
              <button
                type="submit"
                disabled={saving}
                className="inline-flex items-center gap-2 px-4 py-2 bg-primary text-white rounded-lg text-sm font-medium hover:bg-primary-dark disabled:opacity-60"
              >
                <Save size={16} />
                {saving ? t('common.saving', { defaultValue: 'Saving…' }) : t('common.save', { defaultValue: 'Save' })}
              </button>
            </form>
          </Card>

          <Card>
            <h2 className="font-semibold text-slate-800 mb-2">{t('dashboard.accountInfo', { defaultValue: 'Account' })}</h2>
            <div className="flex items-center gap-2 text-sm text-slate-600">
              <User size={16} className="text-slate-400" />
              {t('dashboard.memberSince', { defaultValue: 'Signed in as' })} {user?.username}
            </div>

          </Card>
        </>
      )}
    </div>
  );
};
