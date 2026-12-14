import { useState, useEffect, useCallback } from 'react';
import { useTranslation } from 'react-i18next';
import { Package, Truck, CheckCircle, X, Search, MapPin, Clock, AlertTriangle } from 'lucide-react';
import { requestAPI, resourceAPI, matchingAPI, allocationAPI, providerAPI } from '../../services/api';
import { useRealtimeEvent } from '../../context/RealtimeContext';
import { useToast } from '../../components/Toast';
import { PageHeader, Card, Badge, StatusBadge, EmptyState, KpiCard } from '../../components/Common';
import { Modal, ConfirmDialog } from '../../components/Modal';
import { formatDate } from '../../utils/helpers';

const sameCategory = (a, b) => (a || '').toLowerCase() === (b || '').toLowerCase();

/**
 * Open requests the provider can serve with its current stock.
 * The backend builds this list from the provider's own inventory, so the
 * browser never decides what an eligible provider may see.
 */
export const AvailableRequests = () => {
  const toast = useToast();
  const { t } = useTranslation();
  const [feed, setFeed] = useState([]);
  const [resources, setResources] = useState([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [search, setSearch] = useState('');
  // 0 means "no distance limit". The value comes from the provider settings.
  const [radiusKm, setRadiusKm] = useState(0);
  const [offer, setOffer] = useState(null);
  const [offerForm, setOfferForm] = useState({
    resourceId: '', quantity: 1, pickupAddress: '', deliveryAddress: '', deliveryInstructions: '',
  });
  const [saving, setSaving] = useState(false);

  const load = useCallback(async (silent = false) => {
    if (!silent) setLoading(true);
    try {
      const params = radiusKm > 0 ? { maxDistanceMeters: radiusKm * 1000 } : undefined;
      const [feedResponse, resourceResponse] = await Promise.all([
        requestAPI.getAvailable(params),
        resourceAPI.getAll({ page: 0, size: 200 }),
      ]);
      setFeed(feedResponse.data.content || []);
      setResources(resourceResponse.data.content || []);
      setError('');
    } catch (err) {
      setError(err.response?.data?.error || t('common.loadingError'));
    } finally {
      setLoading(false);
    }
  }, [t, radiusKm]);

  useEffect(() => { load(); }, [load]);

  // Start with the radius saved in the provider settings.
  useEffect(() => {
    (async () => {
      try {
        const response = await providerAPI.getSettings();
        const saved = Number(response.data.serviceRadiusMeters) || 0;
        if (saved > 0) setRadiusKm(Math.round(saved / 1000));
      } catch (err) {
        // The feed still works without saved settings.
      }
    })();
  }, []);

  // A new or verified request appears without a manual refresh.
  useRealtimeEvent((event) => {
    if (['REQUEST_CREATED', 'REQUEST_VERIFIED', 'REQUEST_UPDATED', 'ALLOCATION_CREATED',
      'FULFILMENT_UPDATED'].includes(event?.eventType)) {
      load(true);
    }
  });

  // The allocation service refuses a unit mismatch, so only offer stock whose
  // unit matches the requirement (a blank unit on either side matches).
  const unitFits = (resourceUnit, requirementUnit) => {
    if (!resourceUnit || !requirementUnit) return true;
    return resourceUnit.toLowerCase() === requirementUnit.toLowerCase();
  };

  const matchingResources = (requirement) =>
    resources.filter((resource) =>
      sameCategory(resource.category, requirement.category)
      && resource.availableQuantity > 0
      && unitFits(resource.unit, requirement.unit));

  const openOffer = (request, requirement) => {
    const options = matchingResources(requirement);
    const first = options[0];
    setOffer({ request, requirement, options });
    setOfferForm({
      resourceId: first?.id || '',
      quantity: Math.min(requirement.remainingQuantity, first?.availableQuantity || 1),
      pickupAddress: '',
      deliveryAddress: request.locationDescription || '',
      deliveryInstructions: '',
    });
  };

  const submitOffer = async () => {
    if (!offer) return;
    const resource = offer.options.find((item) => item.id === offerForm.resourceId);
    if (!resource) {
      toast.error(t('dashboard.chooseResource', { defaultValue: 'Choose a resource' }));
      return;
    }
    if (offerForm.quantity < 1) {
      toast.error(t('dashboard.quantityPositive', { defaultValue: 'Quantity must be at least 1' }));
      return;
    }
    if (offerForm.quantity > resource.availableQuantity) {
      toast.error(t('dashboard.quantityTooHigh', { defaultValue: 'Quantity is more than your available stock' }));
      return;
    }
    setSaving(true);
    try {
      await matchingAPI.createAllocation({
        requestId: offer.request.id,
        requirementId: offer.requirement.requirementId,
        resourceId: offerForm.resourceId,
        quantity: Number(offerForm.quantity),
        pickupAddress: offerForm.pickupAddress || undefined,
        deliveryAddress: offerForm.deliveryAddress || undefined,
        deliveryInstructions: offerForm.deliveryInstructions || undefined,
      });
      toast.success(t('dashboard.allocationCreated', { defaultValue: 'Allocation created and stock reserved' }));
      setOffer(null);
      load(true);
    } catch (err) {
      toast.error(err.response?.data?.error || t('dashboard.allocationFailed', { defaultValue: 'Could not create the allocation' }));
    } finally {
      setSaving(false);
    }
  };

  const filtered = feed.filter((request) => {
    if (!search) return true;
    const haystack = `${request.title} ${request.category} ${request.locationDescription}`.toLowerCase();
    return haystack.includes(search.toLowerCase());
  });

  if (loading) {
    return <Card><p className="text-sm text-slate-400">{t('common.loading')}</p></Card>;
  }

  if (error) {
    return (
      <EmptyState
        icon={AlertTriangle}
        title={t('dashboard.availableRequestsUnavailable', { defaultValue: 'Available requests could not load' })}
        description={error}
      />
    );
  }

  return (
    <div className="space-y-4">
      <div className="flex flex-col sm:flex-row gap-3">
        <div className="relative flex-1">
          <Search size={18} className="absolute left-3 top-1/2 -translate-y-1/2 text-slate-400" />
          <input
            type="text"
            value={search}
            onChange={(e) => setSearch(e.target.value)}
            placeholder={t('common.searchRequests')}
            className="w-full pl-10 pr-4 py-2 bg-white border border-slate-200 rounded-lg text-sm focus:outline-none focus:border-primary"
          />
        </div>
        <div className="flex items-center gap-2">
          <label htmlFor="feed-radius" className="text-sm text-slate-600 whitespace-nowrap">
            {t('dashboard.distanceFilter', { defaultValue: 'Within' })}
          </label>
          <select
            id="feed-radius"
            value={radiusKm}
            onChange={(e) => setRadiusKm(Number(e.target.value))}
            className="px-3 py-2 bg-white border border-slate-200 rounded-lg text-sm"
          >
            <option value={0}>{t('dashboard.anyDistance', { defaultValue: 'Any distance' })}</option>
            {[5, 10, 25, 50, 100].map((km) => (
              <option key={km} value={km}>{km} km</option>
            ))}
          </select>
        </div>
      </div>

      {filtered.length === 0 ? (
        <EmptyState
          icon={Package}
          title={t('dashboard.noAvailableRequests', { defaultValue: 'No open request matches your stock' })}
          description={t('dashboard.noAvailableRequestsDesc', {
            defaultValue: 'Add stock in a category that an open request needs, then check again.',
          })}
        />
      ) : (
        <div className="space-y-4">
          {filtered.map((request) => (
            <Card key={request.id}>
              <div className="flex flex-wrap items-start justify-between gap-3">
                <div className="min-w-0">
                  <div className="flex flex-wrap items-center gap-2">
                    <h3 className="font-semibold text-slate-800 break-words">{request.title}</h3>
                    <StatusBadge status={request.status} />
                    {request.priority && (
                      <Badge variant={request.priority === 'CRITICAL' ? 'danger' : request.priority === 'HIGH' ? 'warning' : 'default'}>
                        {t(`priority.${request.priority}`, { defaultValue: request.priority })}
                      </Badge>
                    )}
                    {request.verificationStatus === 'VERIFIED' && (
                      <Badge variant="success">{t('status.VERIFIED', { defaultValue: 'Verified' })}</Badge>
                    )}
                    {request.distanceMeters != null && (
                      <Badge variant="info">
                        {request.distanceMeters < 1000
                          ? `${request.distanceMeters} m`
                          : `${(request.distanceMeters / 1000).toFixed(1)} km`}
                      </Badge>
                    )}
                  </div>
                  <div className="mt-2 flex flex-wrap items-center gap-4 text-xs text-slate-500">
                    <span className="flex items-center gap-1">
                      <MapPin size={13} />
                      {request.locationDescription || t('dashboard.noLocation')}
                    </span>
                    <span className="flex items-center gap-1">
                      <Clock size={13} />
                      {formatDate(request.createdAt)}
                    </span>
                    <span>#{request.id?.slice(0, 8)}</span>
                  </div>
                </div>
              </div>

              <div className="mt-4 space-y-3">
                {(request.requirements || []).map((requirement) => {
                  const options = matchingResources(requirement);
                  return (
                    <div
                      key={requirement.requirementId}
                      className="flex flex-wrap items-center justify-between gap-3 p-3 bg-slate-50 rounded-lg"
                    >
                      <div className="min-w-0">
                        <p className="text-sm font-medium text-slate-700 break-words">
                          {requirement.itemName || requirement.category}
                        </p>
                        <p className="text-xs text-slate-500 mt-0.5">
                          {t('dashboard.remaining', { defaultValue: 'Still needed' })}:{' '}
                          <span className="font-medium">{requirement.remainingQuantity}</span> {requirement.unit}
                          {' · '}
                          {t('dashboard.yourStock', { defaultValue: 'Your stock' })}: {requirement.yourAvailableQuantity} {requirement.unit}
                        </p>
                      </div>
                      <button
                        onClick={() => openOffer(request, requirement)}
                        disabled={options.length === 0}
                        className="px-3 py-1.5 bg-primary text-white rounded-lg text-xs font-medium hover:bg-primary-dark disabled:opacity-50"
                      >
                        {t('dashboard.offerResources', { defaultValue: 'Offer resources' })}
                      </button>
                    </div>
                  );
                })}
              </div>
            </Card>
          ))}
        </div>
      )}

      <Modal isOpen={!!offer} onClose={() => setOffer(null)} title={t('dashboard.offerResources', { defaultValue: 'Offer resources' })}>
        {offer && (
          <form
            className="space-y-4"
            onSubmit={(e) => { e.preventDefault(); submitOffer(); }}
          >
            <p className="text-sm text-slate-600">
              {offer.request.title} — {offer.requirement.itemName || offer.requirement.category}
            </p>
            <div>
              <label className="block text-sm font-medium text-slate-700 mb-2">{t('dashboard.resource', { defaultValue: 'Resource' })}</label>
              <select
                value={offerForm.resourceId}
                onChange={(e) => setOfferForm({ ...offerForm, resourceId: e.target.value })}
                className="w-full px-4 py-2.5 border border-slate-300 rounded-lg text-sm"
              >
                {offer.options.map((resource) => (
                  <option key={resource.id} value={resource.id}>
                    {resource.itemName} — {resource.availableQuantity} {resource.unit} {t('common.available')}
                  </option>
                ))}
              </select>
            </div>
            <div>
              <label className="block text-sm font-medium text-slate-700 mb-2">{t('dashboard.quantityLabel')}</label>
              <input
                type="number"
                min="1"
                value={offerForm.quantity}
                onChange={(e) => setOfferForm({ ...offerForm, quantity: Number(e.target.value) })}
                className="w-full px-4 py-2.5 border border-slate-300 rounded-lg text-sm"
                required
              />
            </div>
            <div>
              <label className="block text-sm font-medium text-slate-700 mb-2">{t('dashboard.pickup', { defaultValue: 'Pickup address' })}</label>
              <input
                type="text"
                value={offerForm.pickupAddress}
                onChange={(e) => setOfferForm({ ...offerForm, pickupAddress: e.target.value })}
                className="w-full px-4 py-2.5 border border-slate-300 rounded-lg text-sm"
                placeholder={t('dashboard.pickupPlaceholder', { defaultValue: 'Where the volunteer collects the stock' })}
              />
            </div>
            <div>
              <label className="block text-sm font-medium text-slate-700 mb-2">{t('dashboard.delivery', { defaultValue: 'Delivery address' })}</label>
              <input
                type="text"
                value={offerForm.deliveryAddress}
                onChange={(e) => setOfferForm({ ...offerForm, deliveryAddress: e.target.value })}
                className="w-full px-4 py-2.5 border border-slate-300 rounded-lg text-sm"
              />
            </div>
            <div>
              <label className="block text-sm font-medium text-slate-700 mb-2">{t('dashboard.deliveryInstructions', { defaultValue: 'Delivery instructions' })}</label>
              <input
                type="text"
                value={offerForm.deliveryInstructions}
                onChange={(e) => setOfferForm({ ...offerForm, deliveryInstructions: e.target.value })}
                className="w-full px-4 py-2.5 border border-slate-300 rounded-lg text-sm"
              />
            </div>
            <div className="flex justify-end gap-3 pt-2">
              <button type="button" onClick={() => setOffer(null)} className="px-4 py-2 border border-slate-300 rounded-lg text-sm font-medium">
                {t('common.cancel')}
              </button>
              <button type="submit" disabled={saving} className="px-4 py-2 bg-primary text-white rounded-lg text-sm font-medium disabled:opacity-60">
                {saving ? t('common.saving', { defaultValue: 'Saving…' }) : t('dashboard.offerResources', { defaultValue: 'Offer resources' })}
              </button>
            </div>
          </form>
        )}
      </Modal>
    </div>
  );
};

/** The provider's own allocations, grouped by status, with real actions. */
export const ProviderAllocations = () => {
  const toast = useToast();
  const { t } = useTranslation();
  const [allocations, setAllocations] = useState([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [tab, setTab] = useState('PENDING');
  const [rejectTarget, setRejectTarget] = useState(null);
  const [rejectReason, setRejectReason] = useState('');

  const load = useCallback(async (silent = false) => {
    if (!silent) setLoading(true);
    try {
      const response = await matchingAPI.getProviderAllocations({ page: 0, size: 100 });
      setAllocations(response.data.content || []);
      setError('');
    } catch (err) {
      setError(err.response?.data?.error || t('common.loadingError'));
    } finally {
      setLoading(false);
    }
  }, [t]);

  useEffect(() => { load(); }, [load]);

  useRealtimeEvent((event) => {
    if (['ALLOCATION_ACCEPTED', 'ALLOCATION_REJECTED', 'RESOURCE_DISPATCHED',
      'DELIVERY_UPDATED', 'DELIVERY_VERIFIED', 'FULFILMENT_UPDATED'].includes(event?.eventType)) {
      load(true);
    }
  });

  const groups = {
    PENDING: (a) => a.status === 'PENDING',
    ACCEPTED: (a) => a.status === 'ACCEPTED',
    DISPATCHED: (a) => a.status === 'DISPATCHED',
    CLOSED: (a) => ['COMPLETED', 'REJECTED', 'CANCELLED'].includes(a.status),
  };
  const list = allocations.filter(groups[tab] || (() => false));

  // Open the first tab that has rows, so the page never starts on an empty tab.
  useEffect(() => {
    if (loading) return;
    if (allocations.filter(groups[tab]).length > 0) return;
    const next = ['PENDING', 'ACCEPTED', 'DISPATCHED', 'CLOSED']
      .find((key) => allocations.filter(groups[key]).length > 0);
    if (next) setTab(next);
  });

  const act = async (fn, messageKey, fallback) => {
    try {
      await fn();
      toast.success(t(messageKey, { defaultValue: fallback }));
      setRejectTarget(null);
      setRejectReason('');
      load(true);
    } catch (err) {
      toast.error(err.response?.data?.error || t('common.loadingError'));
    }
  };

  if (error) {
    return (
      <EmptyState
        icon={AlertTriangle}
        title={t('dashboard.allocationsUnavailable', { defaultValue: 'Allocations could not load' })}
        description={error}
      />
    );
  }

  return (
    <div className="space-y-4">
      <div className="flex gap-2 bg-white p-1 rounded-lg border border-slate-200 w-fit overflow-x-auto">
        {['PENDING', 'ACCEPTED', 'DISPATCHED', 'CLOSED'].map((key) => (
          <button
            key={key}
            onClick={() => setTab(key)}
            className={`px-3 py-2 rounded-md text-sm font-medium whitespace-nowrap ${
              tab === key ? 'bg-primary text-white' : 'text-slate-600 hover:bg-slate-50'
            }`}
          >
            {t(`status.${key}`, { defaultValue: key === 'CLOSED' ? 'Closed' : key })}
            <span className="ml-2 text-xs opacity-80">{allocations.filter(groups[key]).length}</span>
          </button>
        ))}
      </div>

      {loading ? (
        <Card><p className="text-sm text-slate-400">{t('common.loading')}</p></Card>
      ) : list.length === 0 ? (
        <EmptyState
          icon={Truck}
          title={t('dashboard.noAllocations', { defaultValue: 'No allocation in this state' })}
          description={t('dashboard.noAllocationsDesc', { defaultValue: 'Offer resources on an available request to create one.' })}
        />
      ) : (
        <div className="space-y-3">
          {list.map((allocation) => (
            <Card key={allocation.id}>
              <div className="flex flex-wrap items-start justify-between gap-3">
                <div className="min-w-0">
                  <div className="flex flex-wrap items-center gap-2">
                    <span className="font-semibold text-slate-800">
                      {allocation.quantity} {allocation.unit}
                    </span>
                    <StatusBadge status={allocation.status} />
                    <span className="text-xs text-slate-400">#{allocation.id?.slice(0, 8)}</span>
                  </div>
                  <p className="text-xs text-slate-500 mt-1">
                    {t('dashboard.requestLabel', { defaultValue: 'Request' })} {allocation.requestId?.slice(0, 8)}
                    {allocation.volunteerId ? ` · ${t('common.volunteer', { defaultValue: 'Volunteer' })} ${allocation.volunteerId.slice(0, 8)}` : ''}
                  </p>
                  {(allocation.pickupAddress || allocation.deliveryAddress) && (
                    <div className="mt-2 text-xs text-slate-500 space-y-0.5">
                      {allocation.pickupAddress && <p>↑ {allocation.pickupAddress}</p>}
                      {allocation.deliveryAddress && <p>↓ {allocation.deliveryAddress}</p>}
                    </div>
                  )}
                  {allocation.rejectionReason && (
                    <p className="text-xs text-red-600 mt-2">{allocation.rejectionReason}</p>
                  )}
                </div>
                <div className="flex flex-wrap items-center gap-2">
                  {allocation.status === 'PENDING' && (
                    <button
                      onClick={() => { setRejectTarget(allocation); setRejectReason(''); }}
                      className="px-3 py-1.5 bg-slate-200 text-slate-700 rounded-lg text-xs font-medium hover:bg-slate-300"
                    >
                      {t('dashboard.reject', { defaultValue: 'Reject' })}
                    </button>
                  )}
                  {allocation.status === 'ACCEPTED' && (
                    <button
                      onClick={() => act(() => allocationAPI.dispatch(allocation.id), 'dashboard.dispatchedSaved', 'Marked as dispatched')}
                      className="px-3 py-1.5 bg-primary text-white rounded-lg text-xs font-medium hover:bg-primary-dark"
                    >
                      {t('dashboard.markDispatched', { defaultValue: 'Mark dispatched' })}
                    </button>
                  )}
                  {allocation.status === 'DISPATCHED' && (
                    <button
                      onClick={() => act(() => allocationAPI.complete(allocation.id), 'dashboard.completedSaved', 'Marked as completed')}
                      className="px-3 py-1.5 bg-emerald-700 text-white rounded-lg text-xs font-medium hover:bg-emerald-800"
                    >
                      {t('dashboard.markCompleted', { defaultValue: 'Mark delivered' })}
                    </button>
                  )}
                </div>
              </div>
            </Card>
          ))}
        </div>
      )}

      <Modal isOpen={!!rejectTarget} onClose={() => setRejectTarget(null)} title={t('dashboard.reject', { defaultValue: 'Reject allocation' })}>
        <div className="space-y-4">
          <p className="text-sm text-slate-600">
            {rejectTarget?.quantity} {rejectTarget?.unit} — {t('dashboard.rejectReasonHint', { defaultValue: 'The reservation is released when you reject.' })}
          </p>
          <textarea
            value={rejectReason}
            onChange={(e) => setRejectReason(e.target.value)}
            rows={3}
            className="w-full px-4 py-2.5 border border-slate-300 rounded-lg text-sm"
            placeholder={t('dashboard.rejectReasonPlaceholder', { defaultValue: 'Reason (for example: stock reserved for another emergency)' })}
          />
          <div className="flex justify-end gap-3">
            <button onClick={() => setRejectTarget(null)} className="px-4 py-2 border border-slate-300 rounded-lg text-sm font-medium">
              {t('common.cancel')}
            </button>
            <button
              onClick={() => act(
                () => allocationAPI.reject(rejectTarget.id, rejectReason.trim() || 'Rejected by provider'),
                'dashboard.rejectedSaved',
                'Allocation rejected and stock released',
              )}
              disabled={!rejectReason.trim()}
              className="px-4 py-2 bg-red-700 text-white rounded-lg text-sm font-medium disabled:opacity-50"
            >
              {t('dashboard.reject', { defaultValue: 'Reject' })}
            </button>
          </div>
        </div>
      </Modal>
    </div>
  );
};

/** Inventory with the five quantities that must never be confused. */
export const InventoryTable = () => {
  const toast = useToast();
  const { t } = useTranslation();
  const [resources, setResources] = useState([]);
  const [loading, setLoading] = useState(true);
  const [editing, setEditing] = useState(null);
  const [editForm, setEditForm] = useState({
    itemName: '', category: 'Food', totalQuantity: 0, unit: 'kits',
    locationDescription: '', expiryDate: '',
  });
  const [saving, setSaving] = useState(false);

  const load = useCallback(async () => {
    try {
      const response = await resourceAPI.getAll({ page: 0, size: 200 });
      setResources(response.data.content || []);
    } catch (err) {
      toast.error(err.response?.data?.error || t('common.loadingError'));
    } finally {
      setLoading(false);
    }
  }, [t]);

  useEffect(() => { load(); }, [load]);

  const changeStatus = async (id, status) => {
    try {
      await resourceAPI.updateAvailability(id, status);
      toast.success(t('dashboard.availabilityUpdated'));
      load();
    } catch (err) {
      toast.error(err.response?.data?.error || t('dashboard.failedAvailability'));
    }
  };

  const openEdit = (resource) => {
    setEditing(resource);
    setEditForm({
      itemName: resource.itemName || '',
      category: resource.category || 'Food',
      totalQuantity: resource.totalQuantity ?? 0,
      unit: resource.unit || 'kits',
      locationDescription: resource.locationDescription || '',
      expiryDate: resource.expiryDate ? String(resource.expiryDate).slice(0, 10) : '',
    });
  };

  const saveEdit = async (event) => {
    event.preventDefault();
    if (!editing) return;
    if (!editForm.itemName.trim()) {
      toast.error(t('dashboard.itemNameRequired', { defaultValue: 'Enter an item name' }));
      return;
    }
    // The server checks this too. The browser check gives a fast message.
    const committed = (editing.reservedQuantity || 0) + (editing.dispatchedQuantity || 0);
    if (Number(editForm.totalQuantity) < committed) {
      toast.error(t('dashboard.totalBelowCommitted', {
        defaultValue: `Total quantity cannot be below ${committed} (reserved plus dispatched)`,
      }));
      return;
    }
    setSaving(true);
    try {
      await resourceAPI.update(editing.id, {
        itemName: editForm.itemName.trim(),
        category: editForm.category,
        totalQuantity: Number(editForm.totalQuantity),
        unit: editForm.unit,
        locationDescription: editForm.locationDescription,
        expiryDate: editForm.expiryDate || null,
      });
      toast.success(t('dashboard.resourceUpdated', { defaultValue: 'Resource updated' }));
      setEditing(null);
      load();
    } catch (err) {
      toast.error(err.response?.data?.error || t('dashboard.failedUpdateResource', { defaultValue: 'Could not update the resource' }));
    } finally {
      setSaving(false);
    }
  };

  const totals = resources.reduce((sum, resource) => ({
    total: sum.total + (resource.totalQuantity || 0),
    available: sum.available + (resource.availableQuantity || 0),
    reserved: sum.reserved + (resource.reservedQuantity || 0),
    dispatched: sum.dispatched + (resource.dispatchedQuantity || 0),
    verified: sum.verified + (resource.verifiedDeliveredQuantity || 0),
  }), { total: 0, available: 0, reserved: 0, dispatched: 0, verified: 0 });

  if (loading) return <Card><p className="text-sm text-slate-400">{t('common.loading')}</p></Card>;

  return (
    <div className="space-y-4">
      <div className="grid grid-cols-2 lg:grid-cols-5 gap-3">
        <KpiCard title={t('common.total')} value={totals.total} icon={Package} color="bg-slate-100" />
        <KpiCard title={t('common.available')} value={totals.available} icon={CheckCircle} color="bg-emerald-100" />
        <KpiCard title={t('common.reserved')} value={totals.reserved} icon={Clock} color="bg-amber-100" />
        <KpiCard title={t('common.dispatched')} value={totals.dispatched} icon={Truck} color="bg-blue-100" />
        <KpiCard title={t('dashboard.verifiedDelivered', { defaultValue: 'Verified delivered' })} value={totals.verified} icon={CheckCircle} color="bg-primary/10" />
      </div>

      {resources.length === 0 ? (
        <EmptyState icon={Package} title={t('dashboard.noResources')} description={t('dashboard.noResourcesDesc')} />
      ) : (
        <Card className="p-0 overflow-x-auto">
          <table className="w-full min-w-[720px]">
            <thead>
              <tr className="border-b border-slate-200 bg-slate-50 text-left text-sm text-slate-600">
                <th className="px-4 py-3">{t('common.item')}</th>
                <th className="px-4 py-3">{t('common.category')}</th>
                <th className="px-4 py-3">{t('common.status')}</th>
                <th className="px-4 py-3">{t('common.total')}</th>
                <th className="px-4 py-3">{t('common.available')}</th>
                <th className="px-4 py-3">{t('common.reserved')}</th>
                <th className="px-4 py-3">{t('common.dispatched')}</th>
                <th className="px-4 py-3">{t('dashboard.verifiedDelivered', { defaultValue: 'Verified delivered' })}</th>
                <th className="px-4 py-3">{t('common.actions')}</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-slate-100 text-sm">
              {resources.map((resource) => (
                <tr key={resource.id}>
                  <td className="px-4 py-3 font-medium text-slate-700">{resource.itemName}</td>
                  <td className="px-4 py-3">{t(`category.${resource.category}`, { defaultValue: resource.category })}</td>
                  <td className="px-4 py-3">
                    <select
                      value={resource.status}
                      onChange={(e) => changeStatus(resource.id, e.target.value)}
                      className="px-2 py-1 border border-slate-200 rounded text-xs"
                    >
                      {['AVAILABLE', 'RESERVED', 'DISPATCHED', 'OUT_OF_STOCK', 'DEACTIVATED'].map((status) => (
                        <option key={status} value={status}>{t(`status.${status}`, { defaultValue: status })}</option>
                      ))}
                    </select>
                  </td>
                  <td className="px-4 py-3">{resource.totalQuantity} {resource.unit}</td>
                  <td className="px-4 py-3 font-medium text-emerald-700">{resource.availableQuantity}</td>
                  <td className="px-4 py-3 text-amber-700">{resource.reservedQuantity}</td>
                  <td className="px-4 py-3 text-blue-700">{resource.dispatchedQuantity}</td>
                  <td className="px-4 py-3">{resource.verifiedDeliveredQuantity || 0}</td>
                  <td className="px-4 py-3">
                    <div className="flex flex-wrap gap-2">
                      <button
                        type="button"
                        onClick={() => openEdit(resource)}
                        className="px-2.5 py-1 border border-slate-300 rounded text-xs font-medium hover:bg-slate-50"
                      >
                        {t('common.edit', { defaultValue: 'Edit' })}
                      </button>
                      {resource.status === 'DEACTIVATED' ? (
                        <button
                          type="button"
                          onClick={() => changeStatus(resource.id, 'AVAILABLE')}
                          className="px-2.5 py-1 bg-emerald-700 text-white rounded text-xs font-medium hover:bg-emerald-800"
                        >
                          {t('dashboard.reactivate', { defaultValue: 'Reactivate' })}
                        </button>
                      ) : (
                        <button
                          type="button"
                          onClick={() => changeStatus(resource.id, 'DEACTIVATED')}
                          className="px-2.5 py-1 bg-slate-700 text-white rounded text-xs font-medium hover:bg-slate-800"
                        >
                          {t('dashboard.deactivate', { defaultValue: 'Deactivate' })}
                        </button>
                      )}
                    </div>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </Card>
      )}

      <Modal
        isOpen={!!editing}
        onClose={() => setEditing(null)}
        title={t('dashboard.editResource', { defaultValue: 'Edit resource' })}
      >
        {editing && (
          <form className="space-y-4" onSubmit={saveEdit}>
            <div>
              <label htmlFor="edit-item-name" className="block text-sm font-medium text-slate-700 mb-2">{t('common.item')}</label>
              <input
                id="edit-item-name"
                type="text"
                value={editForm.itemName}
                onChange={(e) => setEditForm({ ...editForm, itemName: e.target.value })}
                className="w-full px-4 py-2.5 border border-slate-300 rounded-lg text-sm"
                required
              />
            </div>
            <div className="grid grid-cols-2 gap-3">
              <div>
                <label htmlFor="edit-category" className="block text-sm font-medium text-slate-700 mb-2">{t('common.category')}</label>
                <select
                  id="edit-category"
                  value={editForm.category}
                  onChange={(e) => setEditForm({ ...editForm, category: e.target.value })}
                  className="w-full px-4 py-2.5 border border-slate-300 rounded-lg text-sm"
                >
                  {['Food', 'Water', 'Medicine', 'Shelter', 'Transportation', 'Other'].map((category) => (
                    <option key={category} value={category}>{t(`category.${category}`, { defaultValue: category })}</option>
                  ))}
                </select>
              </div>
              <div>
                <label htmlFor="edit-unit" className="block text-sm font-medium text-slate-700 mb-2">{t('common.unit')}</label>
                <input
                  id="edit-unit"
                  type="text"
                  value={editForm.unit}
                  onChange={(e) => setEditForm({ ...editForm, unit: e.target.value })}
                  className="w-full px-4 py-2.5 border border-slate-300 rounded-lg text-sm"
                />
              </div>
            </div>
            <div>
              <label htmlFor="edit-total" className="block text-sm font-medium text-slate-700 mb-2">{t('common.total')}</label>
              <input
                id="edit-total"
                type="number"
                min={(editing.reservedQuantity || 0) + (editing.dispatchedQuantity || 0)}
                value={editForm.totalQuantity}
                onChange={(e) => setEditForm({ ...editForm, totalQuantity: e.target.value })}
                className="w-full px-4 py-2.5 border border-slate-300 rounded-lg text-sm"
                required
              />
              <p className="text-xs text-slate-500 mt-1">
                {t('dashboard.committedStock', { defaultValue: 'Reserved plus dispatched' })}:{' '}
                {(editing.reservedQuantity || 0) + (editing.dispatchedQuantity || 0)} {editing.unit}
              </p>
            </div>
            <div>
              <label htmlFor="edit-location" className="block text-sm font-medium text-slate-700 mb-2">{t('dashboard.location', { defaultValue: 'Location' })}</label>
              <input
                id="edit-location"
                type="text"
                value={editForm.locationDescription}
                onChange={(e) => setEditForm({ ...editForm, locationDescription: e.target.value })}
                className="w-full px-4 py-2.5 border border-slate-300 rounded-lg text-sm"
              />
            </div>
            <div>
              <label htmlFor="edit-expiry" className="block text-sm font-medium text-slate-700 mb-2">{t('common.expiry')}</label>
              <input
                id="edit-expiry"
                type="date"
                value={editForm.expiryDate}
                onChange={(e) => setEditForm({ ...editForm, expiryDate: e.target.value })}
                className="w-full px-4 py-2.5 border border-slate-300 rounded-lg text-sm"
              />
            </div>
            <div className="flex justify-end gap-3 pt-2">
              <button type="button" onClick={() => setEditing(null)} className="px-4 py-2 border border-slate-300 rounded-lg text-sm font-medium">
                {t('common.cancel')}
              </button>
              <button type="submit" disabled={saving} className="px-4 py-2 bg-primary text-white rounded-lg text-sm font-medium disabled:opacity-60">
                {saving ? t('common.saving', { defaultValue: 'Saving…' }) : t('common.save')}
              </button>
            </div>
          </form>
        )}
      </Modal>
    </div>
  );
};

/** Provider availability settings: pause the feed and set the search radius. */
export const ProviderSettings = () => {
  const toast = useToast();
  const { t } = useTranslation();
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [saving, setSaving] = useState(false);
  const [form, setForm] = useState({
    organizationName: '', contactPerson: '', phone: '',
    acceptingAllocations: true, serviceRadiusKm: 50,
  });
  const [meta, setMeta] = useState({ active: false, verificationStatus: '' });

  const load = useCallback(async () => {
    try {
      const response = await providerAPI.getSettings();
      setForm({
        organizationName: response.data.organizationName || '',
        contactPerson: response.data.contactPerson || '',
        phone: response.data.phone || '',
        acceptingAllocations: response.data.acceptingAllocations !== false,
        serviceRadiusKm: Math.round((Number(response.data.serviceRadiusMeters) || 50000) / 1000),
      });
      setMeta({
        active: !!response.data.active,
        verificationStatus: response.data.verificationStatus || '',
      });
      setError('');
    } catch (err) {
      setError(err.response?.data?.error || t('common.loadingError'));
    } finally {
      setLoading(false);
    }
  }, [t]);

  useEffect(() => { load(); }, [load]);

  const save = async (event) => {
    event.preventDefault();
    setSaving(true);
    try {
      await providerAPI.updateSettings({
        organizationName: form.organizationName,
        contactPerson: form.contactPerson,
        phone: form.phone,
        acceptingAllocations: form.acceptingAllocations,
        serviceRadiusMeters: Number(form.serviceRadiusKm) * 1000,
      });
      toast.success(t('dashboard.settingsSaved', { defaultValue: 'Settings saved' }));
      load();
    } catch (err) {
      toast.error(err.response?.data?.error || t('dashboard.failedSaveSettings', { defaultValue: 'Could not save the settings' }));
    } finally {
      setSaving(false);
    }
  };

  if (loading) return <Card><p className="text-sm text-slate-400">{t('common.loading')}</p></Card>;
  if (error) {
    return (
      <EmptyState
        icon={AlertTriangle}
        title={t('dashboard.settingsUnavailable', { defaultValue: 'Settings could not load' })}
        description={error}
      />
    );
  }

  return (
    <Card className="max-w-xl">
      <form className="space-y-4" onSubmit={save}>
        <div className="flex flex-wrap items-center gap-2">
          <Badge variant={meta.active ? 'success' : 'warning'}>
            {meta.active
              ? t('dashboard.providerActive', { defaultValue: 'Active' })
              : t('dashboard.providerInactive', { defaultValue: 'Waiting for verification' })}
          </Badge>
          <Badge variant="info">{meta.verificationStatus}</Badge>
        </div>

        <label className="flex items-start gap-3 p-3 bg-slate-50 rounded-lg">
          <input
            type="checkbox"
            checked={form.acceptingAllocations}
            onChange={(e) => setForm({ ...form, acceptingAllocations: e.target.checked })}
            className="mt-1"
          />
          <span>
            <span className="block text-sm font-medium text-slate-700">
              {t('dashboard.acceptingAllocations', { defaultValue: 'Show new opportunities' })}
            </span>
            <span className="block text-xs text-slate-500 mt-0.5">
              {t('dashboard.acceptingAllocationsDesc', {
                defaultValue: 'When this is off, the available request feed is empty. Your stock and deliveries stay unchanged.',
              })}
            </span>
          </span>
        </label>

        <div>
          <label htmlFor="settings-radius" className="block text-sm font-medium text-slate-700 mb-2">
            {t('dashboard.serviceRadius', { defaultValue: 'Service radius' })}
          </label>
          <div className="flex items-center gap-2">
            <input
              id="settings-radius"
              type="number"
              min="1"
              max="200"
              value={form.serviceRadiusKm}
              onChange={(e) => setForm({ ...form, serviceRadiusKm: Number(e.target.value) })}
              className="w-28 px-4 py-2.5 border border-slate-300 rounded-lg text-sm"
              required
            />
            <span className="text-sm text-slate-500">km</span>
          </div>
          <p className="text-xs text-slate-500 mt-1">
            {t('dashboard.serviceRadiusDesc', {
              defaultValue: 'The dashboard feed starts with this radius. Requests without coordinates are hidden when a radius is used.',
            })}
          </p>
        </div>

        <div>
          <label htmlFor="settings-org" className="block text-sm font-medium text-slate-700 mb-2">
            {t('dashboard.organization', { defaultValue: 'Organization' })}
          </label>
          <input
            id="settings-org"
            type="text"
            value={form.organizationName}
            onChange={(e) => setForm({ ...form, organizationName: e.target.value })}
            className="w-full px-4 py-2.5 border border-slate-300 rounded-lg text-sm"
          />
        </div>

        <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
          <div>
            <label htmlFor="settings-contact" className="block text-sm font-medium text-slate-700 mb-2">
              {t('dashboard.contactPerson', { defaultValue: 'Contact person' })}
            </label>
            <input
              id="settings-contact"
              type="text"
              value={form.contactPerson}
              onChange={(e) => setForm({ ...form, contactPerson: e.target.value })}
              className="w-full px-4 py-2.5 border border-slate-300 rounded-lg text-sm"
            />
          </div>
          <div>
            <label htmlFor="settings-phone" className="block text-sm font-medium text-slate-700 mb-2">
              {t('dashboard.phone', { defaultValue: 'Phone' })}
            </label>
            <input
              id="settings-phone"
              type="tel"
              value={form.phone}
              onChange={(e) => setForm({ ...form, phone: e.target.value })}
              className="w-full px-4 py-2.5 border border-slate-300 rounded-lg text-sm"
            />
          </div>
        </div>

        <button
          type="submit"
          disabled={saving}
          className="px-4 py-2 bg-primary text-white rounded-lg text-sm font-medium hover:bg-primary-dark disabled:opacity-60"
        >
          {saving ? t('common.saving', { defaultValue: 'Saving…' }) : t('common.save')}
        </button>
      </form>
    </Card>
  );
};

/** Closed allocations: the provider's delivery record. */
export const ProviderHistory = () => {
  const { t } = useTranslation();
  const [allocations, setAllocations] = useState([]);
  const [loading, setLoading] = useState(true);

  useEffect(() => {
    (async () => {
      try {
        const response = await matchingAPI.getProviderAllocations({ page: 0, size: 100 });
        setAllocations((response.data.content || []).filter((a) =>
          ['COMPLETED', 'REJECTED', 'CANCELLED'].includes(a.status)));
      } catch (err) {
        // The empty state tells the provider that there is no history yet.
      } finally {
        setLoading(false);
      }
    })();
  }, []);

  if (loading) return <Card><p className="text-sm text-slate-400">{t('common.loading')}</p></Card>;
  if (allocations.length === 0) {
    return (
      <EmptyState
        icon={CheckCircle}
        title={t('dashboard.noHistoryTitle', { defaultValue: 'No closed allocation yet' })}
        description={t('dashboard.noHistoryDesc', { defaultValue: 'Completed, rejected and cancelled allocations appear here.' })}
      />
    );
  }

  return (
    <div className="space-y-3">
      {allocations.map((allocation) => (
        <Card key={allocation.id}>
          <div className="flex flex-wrap items-center justify-between gap-3">
            <div className="min-w-0">
              <div className="flex flex-wrap items-center gap-2">
                <span className="font-semibold text-slate-800">{allocation.quantity} {allocation.unit}</span>
                <StatusBadge status={allocation.status} />
              </div>
              <p className="text-xs text-slate-500 mt-1">
                {t('dashboard.requestLabel', { defaultValue: 'Request' })} {allocation.requestId?.slice(0, 8)}
                {allocation.completedAt ? ` · ${formatDate(allocation.completedAt)}` : ''}
              </p>
              {allocation.rejectionReason && <p className="text-xs text-red-600 mt-1">{allocation.rejectionReason}</p>}
            </div>
          </div>
        </Card>
      ))}
    </div>
  );
};
