import { useState, useEffect, useCallback } from 'react';
import { useParams, useNavigate } from 'react-router-dom';
import { ArrowLeft, MapPin, Phone, Package, AlertTriangle } from 'lucide-react';
import { useTranslation } from 'react-i18next';
import { requestAPI } from '../services/api';
import { useRealtimeEvent } from '../context/RealtimeContext';
import { Card, StatusBadge, Badge, EmptyState } from '../components/Common';
import { formatDate } from '../utils/helpers';

/**
 * One request, opened from a notification or a link.
 * Admins see any request; a requester sees only their own request.
 * The page reloads itself when a live event names this request.
 */
export const RequestDetailPage = () => {
  const { id } = useParams();
  const navigate = useNavigate();
  const { t } = useTranslation();
  const [request, setRequest] = useState(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');

  const load = useCallback(async ({ silent = false } = {}) => {
    if (!silent) setLoading(true);
    try {
      const response = await requestAPI.getById(id);
      setRequest(response.data);
      setError('');
    } catch (err) {
      const status = err.response?.status;
      setError(
        status === 403
          ? t('common.noAccess', { defaultValue: 'You do not have access to this request.' })
          : status === 404
            ? t('common.requestNotFound', { defaultValue: 'This request was not found.' })
            : err.response?.data?.error || t('common.loadingError')
      );
    } finally {
      setLoading(false);
    }
  }, [id, t]);

  useEffect(() => {
    load();
  }, [load]);

  useRealtimeEvent((event) => {
    if (!event) return;
    if (event.entityId === id || event.data?.requestId === id) load({ silent: true });
  });

  const back = (
    <button
      onClick={() => navigate(-1)}
      className="inline-flex items-center gap-2 text-sm text-slate-600 hover:text-slate-900"
    >
      <ArrowLeft size={16} />
      {t('common.back', { defaultValue: 'Back' })}
    </button>
  );

  if (loading) {
    return (
      <div className="space-y-4">
        {back}
        <Card>
          <p className="text-sm text-slate-400">{t('common.loading')}</p>
        </Card>
      </div>
    );
  }

  if (error || !request) {
    return (
      <div className="space-y-4">
        {back}
        <EmptyState
          icon={AlertTriangle}
          title={t('common.requestUnavailable', { defaultValue: 'Request not available' })}
          description={error || t('common.loadingError')}
        />
      </div>
    );
  }

  const requirements = request.requirements || [];

  return (
    <div className="space-y-5 min-w-0">
      {back}

      <Card>
        <div className="flex flex-wrap items-start justify-between gap-3">
          <div className="min-w-0">
            <h1 className="text-xl sm:text-2xl font-bold text-slate-800 break-words">
              {request.title}
            </h1>
            <p className="text-sm text-slate-500 mt-1">
              {t('dashboard.createdOn', { defaultValue: 'Created' })} {formatDate(request.createdAt)}
            </p>
          </div>
          <div className="flex flex-wrap items-center gap-2">
            <StatusBadge status={request.status} />
            {request.priority && <Badge variant="info">{request.priority}</Badge>}
            {request.category && <Badge>{request.category}</Badge>}
          </div>
        </div>

        {request.description && (
          <p className="text-sm text-slate-600 mt-4 whitespace-pre-line break-words">
            {request.description}
          </p>
        )}

        <div className="grid gap-3 sm:grid-cols-2 mt-4">
          <div className="flex items-start gap-2 text-sm text-slate-600">
            <MapPin size={16} className="text-slate-400 mt-0.5 shrink-0" />
            <span className="min-w-0 break-words">
              {request.locationDescription || t('common.notGiven', { defaultValue: 'Not given' })}
            </span>
          </div>
          <div className="flex items-start gap-2 text-sm text-slate-600">
            <Phone size={16} className="text-slate-400 mt-0.5 shrink-0" />
            <span className="min-w-0 break-words">
              {request.contactPhone || t('common.notGiven', { defaultValue: 'Not given' })}
            </span>
          </div>
        </div>
      </Card>

      <Card>
        <h2 className="text-base font-semibold text-slate-800 flex items-center gap-2">
          <Package size={18} className="text-primary" />
          {t('dashboard.requirements', { defaultValue: 'Requirements' })}
        </h2>

        {requirements.length === 0 ? (
          <p className="text-sm text-slate-400 mt-3">
            {t('dashboard.noRequirements', { defaultValue: 'No requirements listed.' })}
          </p>
        ) : (
          <ul className="mt-3 divide-y divide-slate-100">
            {requirements.map((requirement) => (
              <li key={requirement.id} className="py-3 flex flex-wrap items-center justify-between gap-2">
                <div className="min-w-0">
                  <p className="text-sm font-medium text-slate-700 break-words">
                    {requirement.itemName || requirement.category}
                  </p>
                  <p className="text-xs text-slate-400 mt-0.5">{requirement.category}</p>
                </div>
                <div className="text-sm text-slate-600 shrink-0">
                  <span className="font-medium">{requirement.fulfilledQuantity || 0}</span>
                  {' / '}
                  {requirement.requiredQuantity} {requirement.unit || ''}
                </div>
              </li>
            ))}
          </ul>
        )}
      </Card>
    </div>
  );
};
