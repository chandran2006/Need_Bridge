import { useState, useEffect, useCallback } from 'react';
import { useTranslation } from 'react-i18next';
import { Package, Truck, CheckCircle, AlertTriangle, FileText } from 'lucide-react';
import { requestAPI } from '../../services/api';
import { useToast } from '../../components/Toast';
import { Card, Badge, StatusBadge, EmptyState, PageHeader } from '../../components/Common';
import { formatDate } from '../../utils/helpers';

/**
 * Delivery tracking for the requester. It reads the real allocation and
 * fulfilment records from GET /requests/{id}/deliveries, so an accepted
 * allocation never looks like a fulfilled need.
 */
export const RequesterTracking = () => {
  const toast = useToast();
  const { t } = useTranslation();
  const [requests, setRequests] = useState([]);
  const [selectedId, setSelectedId] = useState('');
  const [tracking, setTracking] = useState(null);
  const [loading, setLoading] = useState(true);

  const loadRequests = useCallback(async () => {
    try {
      const response = await requestAPI.getAll({ page: 0, size: 50, sort: 'createdAt:desc' });
      const content = response.data.content || [];
      setRequests(content);
      if (content.length > 0) setSelectedId((current) => current || content[0].id);
    } catch (err) {
      toast.error(err.response?.data?.error || t('dashboard.failedLoadRequests'));
    } finally {
      setLoading(false);
    }
  }, [t, toast]);

  useEffect(() => { loadRequests(); }, [loadRequests]);

  useEffect(() => {
    if (!selectedId) return;
    let active = true;
    (async () => {
      try {
        const response = await requestAPI.getDeliveries(selectedId);
        if (active) setTracking(response.data);
      } catch (err) {
        if (active) setTracking(null);
      }
    })();
    return () => { active = false; };
  }, [selectedId]);

  const selected = requests.find((request) => request.id === selectedId);

  if (loading) return <Card><p className="text-sm text-slate-400">{t('common.loading')}</p></Card>;

  if (requests.length === 0) {
    return (
      <EmptyState
        icon={Truck}
        title={t('dashboard.noRequests')}
        description={t('dashboard.noRequestsDesc')}
      />
    );
  }

  return (
    <div className="space-y-4">
      <div className="flex flex-col sm:flex-row sm:items-center gap-3">
        <label className="text-sm text-slate-600" htmlFor="tracking-request">
          {t('dashboard.selectRequest', { defaultValue: 'Request' })}
        </label>
        <select
          id="tracking-request"
          value={selectedId}
          onChange={(e) => setSelectedId(e.target.value)}
          className="px-4 py-2 bg-white border border-slate-200 rounded-lg text-sm min-w-0 max-w-full"
        >
          {requests.map((request) => (
            <option key={request.id} value={request.id}>
              {request.title} (#{request.id?.slice(0, 8)})
            </option>
          ))}
        </select>
      </div>

      {selected && (
        <Card>
          <div className="flex flex-wrap items-center justify-between gap-3">
            <div className="min-w-0">
              <h2 className="font-semibold text-slate-800 break-words">{selected.title}</h2>
              <p className="text-xs text-slate-400 mt-1">
                #{selected.id?.slice(0, 8)} · {formatDate(selected.createdAt)}
              </p>
            </div>
            <div className="flex flex-wrap items-center gap-2">
              <StatusBadge status={tracking?.status || selected.status} />
              {selected.priority && <Badge variant="info">{t(`priority.${selected.priority}`, { defaultValue: selected.priority })}</Badge>}
            </div>
          </div>

          <div className="mt-4 space-y-3">
            {(tracking?.requirements || selected.requirements || []).map((requirement, index) => {
              const required = requirement.requiredQuantity || 0;
              const fulfilled = requirement.fulfilledQuantity || 0;
              const percent = required > 0 ? Math.min(100, Math.round((fulfilled / required) * 100)) : 0;
              return (
                <div key={requirement.id || index}>
                  <div className="flex flex-wrap items-center justify-between gap-2 text-sm">
                    <span className="font-medium text-slate-700">
                      {requirement.itemName || requirement.category}
                    </span>
                    <span className="text-slate-500">
                      {fulfilled} / {required} {requirement.unit}
                    </span>
                  </div>
                  <div className="mt-1 h-2 bg-slate-200 rounded-full overflow-hidden">
                    <div className="h-full bg-emerald-500" style={{ width: `${percent}%` }} />
                  </div>
                  <p className="text-xs text-slate-400 mt-1">
                    {t('dashboard.verifiedOnly', {
                      defaultValue: 'Only verified delivered quantity counts toward fulfilment.',
                    })}
                  </p>
                </div>
              );
            })}
          </div>
        </Card>
      )}

      <Card>
        <h3 className="font-semibold text-slate-800 mb-3">{t('dashboard.providerAssignments', { defaultValue: 'Provider assignments' })}</h3>
        {(tracking?.allocations || []).length === 0 ? (
          <p className="text-sm text-slate-400">
            {t('dashboard.noAllocationsYet', { defaultValue: 'No provider has offered resources yet.' })}
          </p>
        ) : (
          <div className="overflow-x-auto">
            <table className="w-full min-w-[620px] text-sm">
              <thead>
                <tr className="border-b border-slate-200 bg-slate-50 text-left text-slate-600">
                  <th className="px-3 py-2">{t('common.provider', { defaultValue: 'Provider' })}</th>
                  <th className="px-3 py-2">{t('common.quantity')}</th>
                  <th className="px-3 py-2">{t('common.status')}</th>
                  <th className="px-3 py-2">{t('common.volunteer', { defaultValue: 'Volunteer' })}</th>
                  <th className="px-3 py-2">{t('common.created')}</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-slate-100">
                {tracking.allocations.map((allocation) => (
                  <tr key={allocation.id}>
                    <td className="px-3 py-2 font-mono text-xs">{allocation.providerId?.slice(0, 8)}…</td>
                    <td className="px-3 py-2">{allocation.quantity} {allocation.unit}</td>
                    <td className="px-3 py-2"><StatusBadge status={allocation.status} /></td>
                    <td className="px-3 py-2 font-mono text-xs">{allocation.volunteerId ? `${allocation.volunteerId.slice(0, 8)}…` : '—'}</td>
                    <td className="px-3 py-2 text-slate-400">{formatDate(allocation.acceptedAt || allocation.dispatchedAt)}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
      </Card>

      <Card>
        <h3 className="font-semibold text-slate-800 mb-3">{t('dashboard.deliveryRecords', { defaultValue: 'Delivery records' })}</h3>
        {(tracking?.fulfilments || []).length === 0 ? (
          <p className="text-sm text-slate-400">
            {t('dashboard.noDeliveryRecords', { defaultValue: 'No delivery has been recorded yet.' })}
          </p>
        ) : (
          <div className="space-y-2">
            {tracking.fulfilments.map((fulfilment) => (
              <div key={fulfilment.id} className="flex flex-wrap items-center justify-between gap-2 p-3 bg-slate-50 rounded-lg">
                <div className="min-w-0">
                  <p className="text-sm text-slate-700">
                    {t('dashboard.verifiedDelivered', { defaultValue: 'Verified delivered' })}: {fulfilment.deliveredQuantity} {fulfilment.unit}
                  </p>
                  <p className="text-xs text-slate-400 mt-0.5">
                    {t('common.provider', { defaultValue: 'Provider' })} {fulfilment.providerId?.slice(0, 8)}…
                    {fulfilment.confirmationTimestamp ? ` · ${formatDate(fulfilment.confirmationTimestamp)}` : ''}
                  </p>
                </div>
                <StatusBadge status={fulfilment.status} />
              </div>
            ))}
          </div>
        )}
      </Card>
    </div>
  );
};

/** Audit history of one request. */
export const RequesterHistory = () => {
  const toast = useToast();
  const { t } = useTranslation();
  const [requests, setRequests] = useState([]);
  const [selectedId, setSelectedId] = useState('');
  const [history, setHistory] = useState([]);
  const [loading, setLoading] = useState(true);

  useEffect(() => {
    (async () => {
      try {
        const response = await requestAPI.getAll({ page: 0, size: 50, sort: 'createdAt:desc' });
        const content = response.data.content || [];
        setRequests(content);
        if (content.length > 0) setSelectedId(content[0].id);
      } catch (err) {
        toast.error(err.response?.data?.error || t('dashboard.failedLoadRequests'));
      } finally {
        setLoading(false);
      }
    })();
  }, [t, toast]);

  useEffect(() => {
    if (!selectedId) return;
    let active = true;
    (async () => {
      try {
        const response = await requestAPI.getHistory(selectedId);
        if (active) setHistory(response.data.statusHistory || []);
      } catch (err) {
        if (active) setHistory([]);
      }
    })();
    return () => { active = false; };
  }, [selectedId]);

  if (loading) return <Card><p className="text-sm text-slate-400">{t('common.loading')}</p></Card>;
  if (requests.length === 0) {
    return <EmptyState icon={FileText} title={t('dashboard.noRequests')} description={t('dashboard.noRequestsDesc')} />;
  }

  return (
    <div className="space-y-4">
      <select
        value={selectedId}
        onChange={(e) => setSelectedId(e.target.value)}
        className="px-4 py-2 bg-white border border-slate-200 rounded-lg text-sm max-w-full"
        aria-label={t('dashboard.selectRequest', { defaultValue: 'Request' })}
      >
        {requests.map((request) => (
          <option key={request.id} value={request.id}>
            {request.title} (#{request.id?.slice(0, 8)})
          </option>
        ))}
      </select>

      <Card>
        {history.length === 0 ? (
          <p className="text-sm text-slate-400">{t('dashboard.noHistoryEntries', { defaultValue: 'No audit entry for this request yet.' })}</p>
        ) : (
          <ol className="space-y-3">
            {history.map((entry, index) => (
              <li key={`${entry.action}-${index}`} className="flex gap-3">
                <span className="mt-1 w-2 h-2 rounded-full bg-primary shrink-0" />
                <div className="min-w-0">
                  <p className="text-sm font-medium text-slate-700">{entry.action}</p>
                  {entry.details && <p className="text-xs text-slate-500 break-words">{entry.details}</p>}
                  <p className="text-xs text-slate-400 mt-0.5">
                    {entry.username ? `${entry.username} · ` : ''}{formatDate(entry.createdAt)}
                  </p>
                </div>
              </li>
            ))}
          </ol>
        )}
      </Card>
    </div>
  );
};

export const RequesterSectionHeader = ({ title, description }) => (
  <PageHeader title={title} description={description} />
);
