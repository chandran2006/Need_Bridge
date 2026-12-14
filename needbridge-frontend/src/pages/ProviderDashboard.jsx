import { useState, useEffect } from 'react';
import { Link, useLocation } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import { Plus, Search, Package, MapPin, Clock, RefreshCw, Truck, CheckCircle, X, ChevronDown } from 'lucide-react';
import { resourceAPI, matchingAPI, notificationAPI } from '../services/api';
import { useAuth } from '../context/AuthContext';
import { useRealtimeEvent, useRealtimeReconnect } from '../context/RealtimeContext';
import { useToast } from '../components/Toast';
import { PageHeader, Card, StatusBadge, Badge, EmptyState, KpiCard } from '../components/Common';
import { Modal, ConfirmDialog } from '../components/Modal';
import { formatDate, formatDistance, CATEGORIES, unitKey } from '../utils/helpers';
import { AvailableRequests, ProviderAllocations, InventoryTable, ProviderHistory } from './provider/ProviderSections';

export const ProviderDashboard = () => {
  const { user } = useAuth();
  const location = useLocation();
  const toast = useToast();
  const { t } = useTranslation();

  const section = location.pathname
    .replace(/^\/dashboard\/provider\/?/, '')
    .split('/')[0] || 'resources';

  const [resources, setResources] = useState([]);
  const [loading, setLoading] = useState(true);
  const [searchTerm, setSearchTerm] = useState('');
  const [filterCategory, setFilterCategory] = useState('');
  const [filterStatus, setFilterStatus] = useState('');
  const [showAddResource, setShowAddResource] = useState(false);
  const [showAllocationDetail, setShowAllocationDetail] = useState(false);
  const [selectedAllocation, setSelectedAllocation] = useState(null);
  const [notifications, setNotifications] = useState([]);
  const [unreadCount, setUnreadCount] = useState(0);

  // Resource form
  const [resourceForm, setResourceForm] = useState({
    category: 'Food',
    itemName: '',
    totalQuantity: 100,
    unit: 'kits',
    locationDescription: '',
    expiryDate: '',
  });

  // Allocation form
  const [allocationForm, setAllocationForm] = useState({
    resourceId: '',
    requestId: '',
    requirementId: '',
    quantity: 10,
    volunteerId: '',
    deliveryInstructions: '',
    pickupAddress: '',
    deliveryAddress: '',
  });

  useEffect(() => {
    loadResources();
    loadNotifications();
  }, []);

  // After a reconnect, fetch what was missed while the socket was down.
  useRealtimeReconnect(() => {
    loadResources(true);
    loadNotifications();
  });

  // Live updates for matching requests and this provider's allocations.
  useRealtimeEvent((event) => {
    if (['REQUEST_CREATED', 'REQUEST_UPDATED', 'REQUEST_VERIFIED', 'REQUEST_MATCHED',
      'ALLOCATION_CREATED', 'ALLOCATION_ACCEPTED', 'ALLOCATION_REJECTED',
      'VOLUNTEER_ASSIGNED', 'RESOURCE_DISPATCHED', 'DELIVERY_UPDATED',
      'FULFILMENT_UPDATED', 'NOTIFICATION_CREATED'].includes(event.eventType)) {
      loadResources(true);
      loadNotifications();
    }
  });

  const loadResources = async (silent = false) => {
    try {
      if (!silent) setLoading(true);
      const response = await resourceAPI.getAll({ page: 0, size: 50 });
      setResources(response.data.content || []);
    } catch (err) {
      if (!silent) toast.error(t('dashboard.failedLoadResources'));
    } finally {
      if (!silent) setLoading(false);
    }
  };

  const loadNotifications = async () => {
    try {
      const response = await notificationAPI.getAll({ page: 0, size: 10 });
      setNotifications(response.data.content || []);
      setUnreadCount(response.data.unread_count || 0);
    } catch (err) {
      console.error('Failed to load notifications:', err);
    }
  };

  const filteredResources = resources.filter(r => {
    const matchesSearch = r.itemName?.toLowerCase().includes(searchTerm.toLowerCase()) ||
      r.category?.toLowerCase().includes(searchTerm.toLowerCase());
    const matchesCategory = !filterCategory || r.category === filterCategory;
    const matchesStatus = !filterStatus || r.status === filterStatus;
    return matchesSearch && matchesCategory && matchesStatus;
  });

  const stats = {
    total: resources.length,
    available: resources.filter(r => r.status === 'AVAILABLE').length,
    reserved: resources.filter(r => r.status === 'RESERVED').length,
    dispatched: resources.filter(r => r.status === 'DISPATCHED').length,
    totalQuantity: resources.reduce((sum, r) => sum + r.availableQuantity, 0),
    reservedQuantity: resources.reduce((sum, r) => sum + r.reservedQuantity, 0),
  };

  const handleAddResource = async () => {
    try {
      const response = await resourceAPI.create(resourceForm);
      toast.success(t('dashboard.resourceAdded'));
      setShowAddResource(false);
      setResourceForm({
        category: 'Food',
        itemName: '',
        totalQuantity: 100,
        unit: 'kits',
        locationDescription: '',
        expiryDate: '',
      });
      loadResources();
    } catch (err) {
      toast.error(err.response?.data?.error || t('dashboard.failedAddResource'));
    }
  };

  const handleUpdateAvailability = async (id, status) => {
    try {
      await resourceAPI.updateAvailability(id, status);
      toast.success(t('dashboard.availabilityUpdated'));
      loadResources();
    } catch (err) {
      toast.error(t('dashboard.failedAvailability'));
    }
  };

  if (section === 'available') {
    return (
      <div className="space-y-6">
        <PageHeader
          title="Available Requests"
          description="Open emergency requests your current stock can serve"
        />
        <AvailableRequests />
      </div>
    );
  }

  if (section === 'allocations') {
    return (
      <div className="space-y-6">
        <PageHeader
          title="Allocations"
          description="Your reservations, from incoming to delivered"
        />
        <ProviderAllocations />
      </div>
    );
  }

  if (section === 'inventory') {
    return (
      <div className="space-y-6">
        <PageHeader
          title="Inventory"
          description="Total, available, reserved, dispatched and verified quantities"
        />
        <InventoryTable />
      </div>
    );
  }

  if (section === 'history') {
    return (
      <div className="space-y-6">
        <PageHeader
          title="Delivery history"
          description="Completed, rejected and cancelled allocations"
        />
        <ProviderHistory />
      </div>
    );
  }

  return (
    <div className="space-y-6">
      <PageHeader
        title={t('dashboard.providerDashboard')}
        description={t('dashboard.providerDesc')}
        actions={
          <button
            onClick={() => setShowAddResource(true)}
            className="inline-flex items-center gap-2 px-4 py-2 bg-primary text-white rounded-lg text-sm font-medium hover:bg-primary-dark transition-colors shadow-sm"
          >
            <Plus size={16} />
            {t('dashboard.addResource')}
          </button>
        }
      />

      {/* Stats */}
      <div className="grid grid-cols-2 lg:grid-cols-5 gap-4">
        <KpiCard title={t('dashboard.totalResources')} value={stats.total} icon={Package} color="bg-slate-100" />
        <KpiCard title={t('common.available')} value={stats.available} icon={CheckCircle} color="bg-emerald-100" />
        <KpiCard title={t('common.reserved')} value={stats.reserved} icon={RefreshCw} color="bg-amber-100" />
        <KpiCard title={t('common.dispatched')} value={stats.dispatched} icon={Truck} color="bg-blue-100" />
        <KpiCard title={t('dashboard.availableQty')} value={stats.totalQuantity} icon={Package} color="bg-primary/10" />
      </div>

      {/* Filters */}
      <div className="flex flex-col sm:flex-row gap-4">
        <div className="flex-1 min-w-0 relative">
          <Search size={18} className="absolute left-3 top-1/2 -translate-y-1/2 text-slate-400" />
          <input
            type="text"
            placeholder={t('common.searchResources')}
            value={searchTerm}
            onChange={(e) => setSearchTerm(e.target.value)}
            className="w-full pl-10 pr-4 py-2 bg-white border border-slate-200 rounded-lg text-sm focus:outline-none focus:border-primary focus:ring-1 focus:ring-primary/20"
          />
        </div>
        <div className="flex flex-wrap gap-2 min-w-0">
          <select
            value={filterCategory}
            onChange={(e) => setFilterCategory(e.target.value)}
            className="flex-1 sm:flex-none min-w-0 px-4 py-2 bg-white border border-slate-200 rounded-lg text-sm focus:outline-none focus:border-primary"
          >
            <option value="">{t('common.allCategories')}</option>
            {CATEGORIES.map(cat => (
              <option key={cat.value} value={cat.value}>{t(`category.${cat.value}`)}</option>
            ))}
          </select>
          <select
            value={filterStatus}
            onChange={(e) => setFilterStatus(e.target.value)}
            className="flex-1 sm:flex-none min-w-0 px-4 py-2 bg-white border border-slate-200 rounded-lg text-sm focus:outline-none focus:border-primary"
          >
            <option value="">{t('common.allStatus')}</option>
            <option value="AVAILABLE">{t('status.AVAILABLE')}</option>
            <option value="RESERVED">{t('status.RESERVED')}</option>
            <option value="DISPATCHED">{t('status.DISPATCHED')}</option>
            <option value="OUT_OF_STOCK">{t('status.OUT_OF_STOCK')}</option>
            <option value="DEACTIVATED">{t('status.DEACTIVATED')}</option>
          </select>
        </div>
      </div>

      {/* Resource List */}
      {loading ? (
        <div className="space-y-4">
          {[1, 2, 3].map((i) => (
            <Card key={i} className="animate-pulse">
              <div className="h-5 bg-slate-200 rounded w-1/4 mb-3"></div>
              <div className="h-4 bg-slate-200 rounded w-3/4 mb-2"></div>
              <div className="h-4 bg-slate-200 rounded w-1/2"></div>
            </Card>
          ))}
        </div>
      ) : filteredResources.length === 0 ? (
        <EmptyState
          icon={Package}
          title={t('dashboard.noResources')}
          description={t('dashboard.noResourcesDesc')}
          action={
            <button
              onClick={() => setShowAddResource(true)}
              className="inline-flex items-center gap-2 px-4 py-2 bg-primary text-white rounded-lg text-sm font-medium hover:bg-primary-dark transition-colors"
            >
              <Plus size={16} />
              {t('dashboard.addResource')}
            </button>
          }
        />
      ) : (
        <div className="space-y-4">
          {filteredResources.map((resource) => (
            <Card key={resource.id} className="hover:bg-slate-50 transition-colors">
              <div className="flex items-start justify-between">
                <div className="flex-1 min-w-0">
                  <div className="flex items-center gap-3 mb-2">
                    <h3 className="font-semibold text-slate-800">{resource.itemName}</h3>
                    <Badge variant="primary">{t(`category.${resource.category}`, { defaultValue: resource.category })}</Badge>
                    <StatusBadge status={resource.status} />
                  </div>
                  <div className="flex flex-wrap items-center gap-4 text-sm text-slate-500 mb-3">
                    <span className="flex items-center gap-1">
                      <Package size={14} />
                      {t('dashboard.availableSuffix', { count: resource.availableQuantity, unit: t(unitKey(resource.unit), { defaultValue: resource.unit }) })}
                    </span>
                    {resource.reservedQuantity > 0 && (
                      <span className="flex items-center gap-1 text-amber-600">
                        <RefreshCw size={14} />
                        {t('dashboard.reservedSuffix', { count: resource.reservedQuantity })}
                      </span>
                    )}
                    {resource.dispatchedQuantity > 0 && (
                      <span className="flex items-center gap-1 text-blue-600">
                        <Truck size={14} />
                        {t('dashboard.dispatchedSuffix', { count: resource.dispatchedQuantity })}
                      </span>
                    )}
                    {resource.expiryDate && (
                      <span className="flex items-center gap-1 text-slate-400">
                        <Clock size={14} />
                        {t('dashboard.expiresLabel', { date: formatDate(resource.expiryDate) })}
                      </span>
                    )}
                  </div>
                  {resource.locationDescription && (
                    <p className="text-sm text-slate-400 flex items-center gap-2">
                      <MapPin size={14} />
                      {resource.locationDescription}
                    </p>
                  )}
                </div>
                <div className="flex items-center gap-2">
                  {resource.status === 'AVAILABLE' && (
                    <button
                      onClick={() => handleUpdateAvailability(resource.id, 'RESERVED')}
                      className="px-3 py-1.5 bg-amber-700 text-white rounded-lg text-xs font-medium hover:bg-amber-800 transition-colors"
                    >
                      {t('dashboard.reserve')}
                    </button>
                  )}
                  {resource.status === 'RESERVED' && (
                    <button
                      onClick={() => handleUpdateAvailability(resource.id, 'AVAILABLE')}
                      className="px-3 py-1.5 bg-emerald-700 text-white rounded-lg text-xs font-medium hover:bg-emerald-800 transition-colors"
                    >
                      {t('dashboard.release')}
                    </button>
                  )}
                  {resource.status === 'DISPATCHED' && (
                    <button
                      onClick={() => handleUpdateAvailability(resource.id, 'AVAILABLE')}
                      className="px-3 py-1.5 bg-primary text-white rounded-lg text-xs font-medium hover:bg-primary-dark transition-colors"
                    >
                      {t('dashboard.complete')}
                    </button>
                  )}
                </div>
              </div>
              {/* Inventory bar */}
              {resource.totalQuantity > 0 && (
                <div className="mt-4 pt-4 border-t border-slate-100">
                  <div className="flex items-center justify-between text-sm mb-1">
                    <span className="text-slate-500">{t('dashboard.inventoryLabel')}</span>
                    <span className="font-medium">
                      {resource.availableQuantity} / {resource.totalQuantity} {t(unitKey(resource.unit), { defaultValue: resource.unit })}
                    </span>
                  </div>
                  <div className="h-2 bg-slate-200 rounded-full overflow-hidden">
                    <div
                      className="h-full bg-emerald-500 rounded-full transition-all"
                      style={{ width: `${(resource.availableQuantity / resource.totalQuantity) * 100}%` }}
                    />
                  </div>
                  <div className="flex justify-between text-xs text-slate-400 mt-1">
                    <span>{t('dashboard.availableLabel', { count: resource.availableQuantity })}</span>
                    <span>{t('dashboard.reservedLabel', { count: resource.reservedQuantity })}</span>
                    {resource.dispatchedQuantity > 0 && <span>{t('dashboard.dispatchedLabel', { count: resource.dispatchedQuantity })}</span>}
                  </div>
                </div>
              )}
            </Card>
          ))}
        </div>
      )}

      {/* Add Resource Modal */}
      <Modal
        isOpen={showAddResource}
        onClose={() => setShowAddResource(false)}
        title={t('dashboard.addNewResource')}
        size="lg"
      >
        <form onSubmit={(e) => { e.preventDefault(); handleAddResource(); }} className="space-y-6">
          <div className="grid sm:grid-cols-2 gap-4">
            <div>
              <label className="block text-sm font-medium text-slate-700 mb-2">{t('dashboard.categoryLabel')} *</label>
              <select
                value={resourceForm.category}
                onChange={(e) => setResourceForm({ ...resourceForm, category: e.target.value })}
                className="w-full px-4 py-3 border border-slate-300 rounded-lg focus:outline-none focus:ring-2 focus:ring-primary/20"
              >
                {CATEGORIES.map(cat => (
                  <option key={cat.value} value={cat.value}>{t(`category.${cat.value}`)}</option>
                ))}
              </select>
            </div>
            <div>
              <label className="block text-sm font-medium text-slate-700 mb-2">{t('dashboard.unitLabel')}</label>
              <select
                value={resourceForm.unit}
                onChange={(e) => setResourceForm({ ...resourceForm, unit: e.target.value })}
                className="w-full px-4 py-3 border border-slate-300 rounded-lg focus:outline-none focus:ring-2 focus:ring-primary/20"
              >
                <option value="kits">{t('dashboard.unitKits')}</option>
                <option value="units">{t('dashboard.unitUnits')}</option>
                <option value="bottles">{t('dashboard.unitBottles')}</option>
                <option value="packs">{t('dashboard.unitPacks')}</option>
                <option value="items">{t('dashboard.unitItems')}</option>
              </select>
            </div>
          </div>

          <div>
            <label className="block text-sm font-medium text-slate-700 mb-2">{t('dashboard.itemName')} *</label>
            <input
              type="text"
              value={resourceForm.itemName}
              onChange={(e) => setResourceForm({ ...resourceForm, itemName: e.target.value })}
              className="w-full px-4 py-3 border border-slate-300 rounded-lg focus:outline-none focus:ring-2 focus:ring-primary/20"
              placeholder={t('dashboard.itemNamePlaceholder2')}
              required
            />
          </div>

          <div>
            <label className="block text-sm font-medium text-slate-700 mb-2">{t('dashboard.totalQuantity')}</label>
            <input
              type="number"
              min="1"
              value={resourceForm.totalQuantity}
              onChange={(e) => setResourceForm({ ...resourceForm, totalQuantity: parseInt(e.target.value) || 1 })}
              className="w-full px-4 py-3 border border-slate-300 rounded-lg focus:outline-none focus:ring-2 focus:ring-primary/20"
              placeholder="100"
              required
            />
          </div>

          <div className="grid sm:grid-cols-2 gap-4">
            <div>
              <label className="block text-sm font-medium text-slate-700 mb-2">{t('dashboard.locationDescription')}</label>
              <input
                type="text"
                value={resourceForm.locationDescription}
                onChange={(e) => setResourceForm({ ...resourceForm, locationDescription: e.target.value })}
                className="w-full px-4 py-3 border border-slate-300 rounded-lg focus:outline-none focus:ring-2 focus:ring-primary/20"
                placeholder={t('dashboard.locationDescriptionPlaceholder')}
              />
            </div>
            <div>
              <label className="block text-sm font-medium text-slate-700 mb-2">{t('dashboard.expiryDate')}</label>
              <input
                type="date"
                value={resourceForm.expiryDate}
                onChange={(e) => setResourceForm({ ...resourceForm, expiryDate: e.target.value })}
                className="w-full px-4 py-3 border border-slate-300 rounded-lg focus:outline-none focus:ring-2 focus:ring-primary/20"
              />
            </div>
          </div>

          <div className="flex justify-end gap-3 pt-4">
            <button
              type="button"
              onClick={() => setShowAddResource(false)}
              className="px-4 py-2 border border-slate-300 rounded-lg text-sm font-medium hover:bg-slate-50 transition-colors"
            >
              {t('common.cancel')}
            </button>
            <button
              type="submit"
              className="px-4 py-2 bg-primary text-white rounded-lg text-sm font-medium hover:bg-primary-dark transition-colors"
            >
              {t('dashboard.addResource')}
            </button>
          </div>
        </form>
      </Modal>

      {/* Notifications */}
      <div className="hidden lg:block fixed bottom-4 right-4 w-80 bg-white rounded-xl shadow-lg border border-slate-200 overflow-hidden">
        <div className="px-4 py-3 border-b border-slate-100 flex items-center justify-between">
          <h3 className="font-medium text-slate-700">{t('common.notifications')}</h3>
          <Badge variant="primary">{unreadCount}</Badge>
        </div>
        <div className="max-h-80 overflow-y-auto">
          {notifications.length === 0 ? (
            <div className="px-4 py-8 text-center text-slate-400 text-sm">
              {t('common.noNotifications')}
            </div>
          ) : (
            notifications.slice(0, 5).map((notif) => (
              <div key={notif.id} className="px-4 py-3 border-b border-slate-100">
                <p className="text-sm font-medium text-slate-700">{notif.title}</p>
                <p className="text-xs text-slate-500 mt-1">{notif.message}</p>
              </div>
            ))
          )}
        </div>
      </div>
    </div>
  );
};
