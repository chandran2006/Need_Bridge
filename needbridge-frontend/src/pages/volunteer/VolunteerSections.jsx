import { useState, useEffect, useCallback } from 'react';
import { useTranslation } from 'react-i18next';
import { Truck, Package, CheckCircle, AlertTriangle, MapPin, Clock } from 'lucide-react';
import { allocationAPI } from '../../services/api';
import { useRealtimeEvent } from '../../context/RealtimeContext';
import { useToast } from '../../components/Toast';
import { Card, Badge, StatusBadge, EmptyState, PageHeader } from '../../components/Common';
import { Modal } from '../../components/Modal';
import { formatDate } from '../../utils/helpers';

const STATUS_GROUPS = {
  pending: (a) => a.status === 'PENDING',
  accepted: (a) => a.status === 'ACCEPTED',
  active: (a) => a.status === 'DISPATCHED',
  completed: (a) => a.status === 'COMPLETED',
  cancelled: (a) => ['REJECTED', 'CANCELLED'].includes(a.status),
};

/**
 * Every delivery the volunteer is working on. The list comes from
 * GET /allocations, which returns the volunteer's own assignments plus the
 * open PENDING deliveries and nothing belonging to another volunteer.
 */
export const VolunteerAssignments = ({ mode = 'all' }) => {
  const toast = useToast();
  const { t } = useTranslation();
  const [tasks, setTasks] = useState([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [selected, setSelected] = useState(null);

  const load = useCallback(async (silent = false) => {
    if (!silent) setLoading(true);
    try {
      const response = await allocationAPI.getMine({ page: 0, size: 100 });
      setTasks(response.data.content || []);
      setError('');
    } catch (err) {
      setError(err.response?.data?.error || t('dashboard.failedLoadTasks'));
    } finally {
      setLoading(false);
    }
  }, [t]);

  useEffect(() => { load(); }, [load]);

  useRealtimeEvent((event) => {
    if (['ALLOCATION_CREATED', 'ALLOCATION_ACCEPTED', 'VOLUNTEER_ASSIGNED',
      'RESOURCE_DISPATCHED', 'DELIVERY_UPDATED', 'DELIVERY_VERIFIED'].includes(event?.eventType)) {
      load(true);
    }
  });

  const act = async (fn, fallback) => {
    try {
      await fn();
      toast.success(t('dashboard.statusUpdated', { defaultValue: 'Updated' }));
      setSelected(null);
      load(true);
    } catch (err) {
      toast.error(err.response?.data?.error || fallback);
    }
  };

  const visible = tasks.filter((task) => {
    if (mode === 'history') return STATUS_GROUPS.completed(task) || STATUS_GROUPS.cancelled(task);
    if (mode === 'active') return STATUS_GROUPS.accepted(task) || STATUS_GROUPS.active(task);
    return true;
  });

  if (loading) return <Card><p className="text-sm text-slate-400">{t('common.loading')}</p></Card>;

  if (error) {
    return (
      <EmptyState
        icon={AlertTriangle}
        title={t('dashboard.tasksUnavailable', { defaultValue: 'Deliveries could not load' })}
        description={error}
      />
    );
  }

  if (visible.length === 0) {
    return (
      <EmptyState
        icon={Package}
        title={t('dashboard.noTasks')}
        description={t('dashboard.noTasksDesc')}
      />
    );
  }

  return (
    <div className="space-y-3">
      {visible.map((task) => (
        <Card key={task.id} className="cursor-pointer hover:bg-slate-50" onClick={() => setSelected(task)}>
          <div className="flex flex-wrap items-start justify-between gap-3">
            <div className="min-w-0">
              <div className="flex flex-wrap items-center gap-2">
                <span className="font-semibold text-slate-800">
                  {task.deliveryInstructions || t('dashboard.deliveryTask', { defaultValue: 'Delivery task' })}
                </span>
                <StatusBadge status={task.status} />
              </div>
              <div className="mt-1 flex flex-wrap items-center gap-3 text-xs text-slate-500">
                <span className="flex items-center gap-1">
                  <Package size={13} />
                  {task.quantity} {task.unit}
                </span>
                <span className="flex items-center gap-1">
                  <Clock size={13} />
                  {formatDate(task.createdAt)}
                </span>
                <span>#{task.id?.slice(0, 8)}</span>
              </div>
              {(task.pickupAddress || task.deliveryAddress) && (
                <div className="mt-2 space-y-0.5 text-xs text-slate-500">
                  {task.pickupAddress && <p className="flex items-center gap-1"><MapPin size={12} /> ↑ {task.pickupAddress}</p>}
                  {task.deliveryAddress && <p className="flex items-center gap-1"><MapPin size={12} /> ↓ {task.deliveryAddress}</p>}
                </div>
              )}
            </div>
            <div className="flex flex-wrap items-center gap-2">
              {task.status === 'PENDING' && (
                <button
                  onClick={(e) => { e.stopPropagation(); act(() => allocationAPI.accept(task.id, null), t('dashboard.failedAccept')); }}
                  className="px-3 py-1.5 bg-emerald-700 text-white rounded-lg text-xs font-medium hover:bg-emerald-800"
                >
                  {t('dashboard.accept')}
                </button>
              )}
              {task.status === 'ACCEPTED' && (
                <button
                  onClick={(e) => { e.stopPropagation(); act(() => allocationAPI.dispatch(task.id), t('dashboard.failedDispatch')); }}
                  className="px-3 py-1.5 bg-primary text-white rounded-lg text-xs font-medium hover:bg-primary-dark"
                >
                  {t('dashboard.dispatch', { defaultValue: 'Start delivery' })}
                </button>
              )}
              {task.status === 'DISPATCHED' && (
                <button
                  onClick={(e) => { e.stopPropagation(); act(() => allocationAPI.complete(task.id), t('dashboard.failedComplete')); }}
                  className="px-3 py-1.5 bg-emerald-700 text-white rounded-lg text-xs font-medium hover:bg-emerald-800"
                >
                  {t('dashboard.complete')}
                </button>
              )}
            </div>
          </div>
        </Card>
      ))}

      <Modal isOpen={!!selected} onClose={() => setSelected(null)} title={t('dashboard.taskDetails')}>
        {selected && (
          <div className="space-y-4">
            <div className="flex flex-wrap items-center gap-2">
              <StatusBadge status={selected.status} />
              <Badge variant="info">{selected.quantity} {selected.unit}</Badge>
              <span className="text-xs text-slate-400">#{selected.id?.slice(0, 8)}</span>
            </div>
            <div className="text-sm text-slate-600 space-y-2">
              <p><span className="text-slate-400">{t('dashboard.requestLabel', { defaultValue: 'Request' })}: </span>{selected.requestId}</p>
              {selected.pickupAddress && <p><span className="text-slate-400">{t('dashboard.pickup', { defaultValue: 'Pickup' })}: </span>{selected.pickupAddress}</p>}
              {selected.deliveryAddress && <p><span className="text-slate-400">{t('dashboard.delivery', { defaultValue: 'Delivery' })}: </span>{selected.deliveryAddress}</p>}
              {selected.deliveryInstructions && <p><span className="text-slate-400">{t('dashboard.deliveryInstructions', { defaultValue: 'Instructions' })}: </span>{selected.deliveryInstructions}</p>}
              <p className="text-xs text-slate-400">
                {t('common.created')}: {formatDate(selected.createdAt)}
                {selected.acceptedAt ? ` · ${t('status.ACCEPTED', { defaultValue: 'Accepted' })}: ${formatDate(selected.acceptedAt)}` : ''}
                {selected.completedAt ? ` · ${t('dashboard.completed', { defaultValue: 'Completed' })}: ${formatDate(selected.completedAt)}` : ''}
              </p>
            </div>
            <p className="text-xs text-slate-500 bg-slate-50 p-3 rounded-lg">
              {t('dashboard.deliveryVerificationNote', {
                defaultValue: 'The requirement counts as fulfilled only after the delivery is verified in the fulfilment workflow.',
              })}
            </p>
            <div className="flex justify-end">
              <button onClick={() => setSelected(null)} className="px-4 py-2 border border-slate-300 rounded-lg text-sm font-medium">
                {t('dashboard.close')}
              </button>
            </div>
          </div>
        )}
      </Modal>
    </div>
  );
};

/** Completed and cancelled deliveries. */
export const VolunteerHistory = () => (
  <div className="space-y-4">
    <PageHeader
      title="Delivery history"
      description="Completed and cancelled deliveries"
    />
    <VolunteerAssignments mode="history" />
  </div>
);
