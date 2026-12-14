import { useState, useEffect, useCallback } from 'react';
import { useLocation, useNavigate } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import { Plus, Search, Filter, MapPin, Clock, Package, AlertTriangle, CheckCircle, X, ChevronDown, MoreVertical } from 'lucide-react';
import { requestAPI, notificationAPI } from '../services/api';
import { useAuth } from '../context/AuthContext';
import { useRealtimeEvent, useRealtimeReconnect } from '../context/RealtimeContext';
import { useToast } from '../components/Toast';
import { PageHeader, Card, StatusBadge, Badge, EmptyState, LoadingSkeleton } from '../components/Common';
import { Modal, ConfirmDialog } from '../components/Modal';
import { formatDate, formatStatus, getStatusColor, CATEGORIES } from '../utils/helpers';
import { RequesterTracking, RequesterHistory } from './requester/RequesterSections';

export const RequesterDashboard = () => {
  const { user } = useAuth();
  const navigate = useNavigate();
  const location = useLocation();
  const toast = useToast();
  const { t } = useTranslation();

  const section = (() => {
    const segment = location.pathname.replace(/^\/dashboard\/?/, '').split('/')[0];
    return ['new', 'tracking', 'history'].includes(segment) ? segment : 'requests';
  })();
  
  const [requests, setRequests] = useState([]);
  const [loading, setLoading] = useState(true);
  const [searchTerm, setSearchTerm] = useState('');
  const [statusFilter, setStatusFilter] = useState('');
  const [showNewRequestModal, setShowNewRequestModal] = useState(false);
  const [selectedRequest, setSelectedRequest] = useState(null);
  const [showRequestDetail, setShowRequestDetail] = useState(false);
  const [showCancelConfirm, setShowCancelConfirm] = useState(false);
  const [notifications, setNotifications] = useState([]);
  const [unreadCount, setUnreadCount] = useState(0);
  const [notifLoading, setNotifLoading] = useState(false);

  // Form state
  const [formData, setFormData] = useState({
    title: '',
    description: '',
    category: 'Food',
    requirements: [{ category: 'Food', itemName: '', requiredQuantity: 1, unit: 'kits', location: '', notes: '' }],
    locationDescription: '',
    contactPhone: '',
  });

  useEffect(() => {
    loadRequests();
    loadNotifications();
  }, []);

  // The sidebar "New request" link opens the create form directly.
  useEffect(() => {
    if (section === 'new') setShowNewRequestModal(true);
  }, [section]);

  // After a reconnect, fetch what was missed while the socket was down.
  useRealtimeReconnect(() => {
    loadRequests(true);
    loadNotifications();
  });

  // Live updates: the backend pushes these only for this requester's own data.
  useRealtimeEvent((event) => {
    if (['REQUEST_CREATED', 'REQUEST_UPDATED', 'REQUEST_VERIFIED', 'REQUEST_MATCHED',
      'ALLOCATION_CREATED', 'ALLOCATION_ACCEPTED', 'RESOURCE_DISPATCHED',
      'DELIVERY_UPDATED', 'FULFILMENT_UPDATED', 'NOTIFICATION_CREATED'].includes(event.eventType)) {
      loadRequests(true);
      loadNotifications();
    }
  });

  const loadRequests = async (silent = false) => {
    try {
      if (!silent) setLoading(true);
      const response = await requestAPI.getAll({ page: 0, size: 20, sort: 'createdAt:desc' });
      setRequests(response.data.content || []);
    } catch (err) {
      if (!silent) toast.error(t('dashboard.failedLoadRequests'));
    } finally {
      if (!silent) setLoading(false);
    }
  };

  const loadNotifications = async () => {
    try {
      setNotifLoading(true);
      const response = await notificationAPI.getAll({ page: 0, size: 10 });
      setNotifications(response.data.content || []);
      setUnreadCount(response.data.unread_count || 0);
    } catch (err) {
      console.error('Failed to load notifications:', err);
    } finally {
      setNotifLoading(false);
    }
  };

  const filteredRequests = requests.filter(req => {
    const matchesSearch = req.title?.toLowerCase().includes(searchTerm.toLowerCase()) ||
      req.description?.toLowerCase().includes(searchTerm.toLowerCase());
    const matchesStatus = !statusFilter || req.status === statusFilter;
    return matchesSearch && matchesStatus;
  });

  const stats = {
    total: requests.length,
    active: requests.filter(r => r.status === 'ACTIVE').length,
    pending: requests.filter(r => r.status === 'PENDING').length,
    fulfilled: requests.filter(r => r.status === 'FULFILLED').length,
    partial: requests.filter(r => r.status === 'PARTIALLY_FULFILLED').length,
  };

  const handleCreateRequest = async () => {
    try {
      const response = await requestAPI.create(formData);
      toast.success(t('dashboard.requestCreated'));
      setShowNewRequestModal(false);
      setFormData({
        title: '',
        description: '',
        category: 'Food',
        requirements: [{ category: 'Food', itemName: '', requiredQuantity: 1, unit: 'kits', location: '', notes: '' }],
        locationDescription: '',
        contactPhone: '',
      });
      loadRequests();
      navigate('/dashboard');
    } catch (err) {
      toast.error(err.response?.data?.error || t('dashboard.failedCreateRequest'));
    }
  };

  const handleCancelRequest = async (id) => {
    try {
      await requestAPI.updateStatus(id, 'CANCELLED');
      toast.success(t('dashboard.requestCancelled'));
      loadRequests();
    } catch (err) {
      toast.error(t('dashboard.failedCancelRequest'));
    }
  };

  const handleUpdateStatus = async (id, status) => {
    try {
      await requestAPI.updateStatus(id, status);
      toast.success(t('dashboard.statusUpdated'));
      setShowRequestDetail(false);
      loadRequests();
    } catch (err) {
      toast.error(t('dashboard.failedUpdateStatus'));
    }
  };

  const addRequirement = () => {
    setFormData({
      ...formData,
      requirements: [
        ...formData.requirements,
        { category: 'Food', itemName: '', requiredQuantity: 1, unit: 'kits', location: '', notes: '' }
      ]
    });
  };

  const removeRequirement = (index) => {
    setFormData({
      ...formData,
      requirements: formData.requirements.filter((_, i) => i !== index)
    });
  };

  const updateRequirement = (index, field, value) => {
    const newRequirements = [...formData.requirements];
    newRequirements[index][field] = value;
    setFormData({ ...formData, requirements: newRequirements });
  };

  if (section === 'tracking') {
    return (
      <div className="space-y-6">
        <PageHeader
          title="Delivery tracking"
          description="Provider assignments and verified delivery records for your requests"
        />
        <RequesterTracking />
      </div>
    );
  }

  if (section === 'history') {
    return (
      <div className="space-y-6">
        <PageHeader
          title="Request history"
          description="The audit trail of one of your requests"
        />
        <RequesterHistory />
      </div>
    );
  }

  return (
    <div className="space-y-6">
      <PageHeader
        title={t('dashboard.myRequests')}
        description={t('dashboard.myRequestsDesc')}
        actions={
          <button
            onClick={() => setShowNewRequestModal(true)}
            className="inline-flex items-center gap-2 px-4 py-2 bg-primary text-white rounded-lg text-sm font-medium hover:bg-primary-dark transition-colors shadow-sm"
          >
            <Plus size={16} />
            {t('dashboard.newRequest')}
          </button>
        }
      />

      {/* Stats */}
      <div className="grid grid-cols-2 lg:grid-cols-5 gap-4">
        <Card>
          <div className="flex items-center justify-between">
            <div>
              <p className="text-sm text-slate-500">{t('dashboard.totalRequests')}</p>
              <p className="text-2xl font-bold text-slate-800">{stats.total}</p>
            </div>
            <div className="w-10 h-10 rounded-lg bg-primary/10 text-primary flex items-center justify-center">
              <Package size={20} />
            </div>
          </div>
        </Card>
        <Card>
          <div className="flex items-center justify-between">
            <div>
              <p className="text-sm text-slate-500">{t('dashboard.active')}</p>
              <p className="text-2xl font-bold text-primary">{stats.active}</p>
            </div>
            <div className="w-10 h-10 rounded-lg bg-primary/10 text-primary flex items-center justify-center">
              <AlertTriangle size={20} />
            </div>
          </div>
        </Card>
        <Card>
          <div className="flex items-center justify-between">
            <div>
              <p className="text-sm text-slate-500">{t('dashboard.pending')}</p>
              <p className="text-2xl font-bold text-amber-500">{stats.pending}</p>
            </div>
            <div className="w-10 h-10 rounded-lg bg-amber-500/10 text-amber-500 flex items-center justify-center">
              <Clock size={20} />
            </div>
          </div>
        </Card>
        <Card>
          <div className="flex items-center justify-between">
            <div>
              <p className="text-sm text-slate-500">{t('dashboard.partiallyFulfilled')}</p>
              <p className="text-2xl font-bold text-purple-500">{stats.partial}</p>
            </div>
            <div className="w-10 h-10 rounded-lg bg-purple-500/10 text-purple-500 flex items-center justify-center">
              <CheckCircle size={20} />
            </div>
          </div>
        </Card>
        <Card>
          <div className="flex items-center justify-between">
            <div>
              <p className="text-sm text-slate-500">{t('dashboard.fulfilled')}</p>
              <p className="text-2xl font-bold text-emerald-500">{stats.fulfilled}</p>
            </div>
            <div className="w-10 h-10 rounded-lg bg-emerald-500/10 text-emerald-500 flex items-center justify-center">
              <CheckCircle size={20} />
            </div>
          </div>
        </Card>
      </div>

      {/* Filters */}
      <div className="flex flex-col sm:flex-row gap-4">
        <div className="flex-1 relative">
          <Search size={18} className="absolute left-3 top-1/2 -translate-y-1/2 text-slate-400" />
          <input
            type="text"
            placeholder={t('common.searchRequests')}
            value={searchTerm}
            onChange={(e) => setSearchTerm(e.target.value)}
            className="w-full pl-10 pr-4 py-2 bg-white border border-slate-200 rounded-lg text-sm focus:outline-none focus:border-primary focus:ring-1 focus:ring-primary/20"
          />
        </div>
        <div className="flex gap-2">
          <select
            value={statusFilter}
            onChange={(e) => setStatusFilter(e.target.value)}
            className="px-4 py-2 bg-white border border-slate-200 rounded-lg text-sm focus:outline-none focus:border-primary"
          >
            <option value="">{t('common.allStatus')}</option>
            <option value="PENDING">{t('status.PENDING')}</option>
            <option value="ACTIVE">{t('status.ACTIVE')}</option>
            <option value="IN_PROGRESS">{t('status.IN_PROGRESS')}</option>
            <option value="PARTIALLY_FULFILLED">{t('status.PARTIALLY_FULFILLED')}</option>
            <option value="FULFILLED">{t('status.FULFILLED')}</option>
            <option value="CANCELLED">{t('status.CANCELLED')}</option>
          </select>
        </div>
      </div>

      {/* Request List */}
      {loading ? (
        <div className="space-y-4">
          {[1, 2, 3].map((i) => (
            <div key={i} className="bg-white rounded-xl border border-slate-200 p-5 animate-pulse">
              <div className="h-5 bg-slate-200 rounded w-1/4 mb-3"></div>
              <div className="h-4 bg-slate-200 rounded w-3/4 mb-2"></div>
              <div className="h-4 bg-slate-200 rounded w-1/2"></div>
            </div>
          ))}
        </div>
      ) : filteredRequests.length === 0 ? (
        <EmptyState
          icon={Package}
          title={t('dashboard.noRequests')}
          description={t('dashboard.noRequestsDesc')}
          action={
            <button
              onClick={() => setShowNewRequestModal(true)}
              className="inline-flex items-center gap-2 px-4 py-2 bg-primary text-white rounded-lg text-sm font-medium hover:bg-primary-dark transition-colors"
            >
              <Plus size={16} />
              {t('dashboard.createRequest')}
            </button>
          }
        />
      ) : (
        <div className="space-y-4">
          {filteredRequests.map((request) => (
            <Card key={request.id} hover className="cursor-pointer" onClick={() => { setSelectedRequest(request); setShowRequestDetail(true); }}>
              <div className="flex items-start justify-between gap-3">
                <div className="flex-1 min-w-0">
                  <div className="flex items-center gap-3 mb-2">
                    <h3 className="font-semibold text-slate-800 truncate">{request.title}</h3>
                    <StatusBadge status={request.status} />
                  </div>
                  <p className="text-sm text-slate-500 line-clamp-2 mb-3">{request.description}</p>
                  <div className="flex flex-wrap items-center gap-4 text-xs text-slate-400">
                    <span className="flex items-center gap-1">
                      <MapPin size={14} />
                      {request.locationDescription || t('dashboard.noLocation')}
                    </span>
                    <span className="flex items-center gap-1">
                      <Clock size={14} />
                      {formatDate(request.createdAt)}
                    </span>
                    {request.category && (
                      <Badge variant="primary">{request.category}</Badge>
                    )}
                  </div>
                </div>
                <button
                  className="p-2 rounded-lg hover:bg-slate-100 text-slate-400"
                  onClick={(e) => {
                    e.stopPropagation();
                    if (request.status === 'PENDING' || request.status === 'ACTIVE') {
                      setShowCancelConfirm(true);
                      setSelectedRequest(request);
                    }
                  }}
                >
                  <MoreVertical size={18} />
                </button>
              </div>
              {/* Requirements summary */}
              {request.requirements && request.requirements.length > 0 && (
                <div className="mt-4 pt-4 border-t border-slate-100">
                  <p className="text-xs text-slate-400 mb-2">{t('dashboard.requirements')}</p>
                  <div className="flex flex-wrap gap-2">
                    {request.requirements.map((req, idx) => (
                      <Badge key={idx} variant="default">
                        {req.itemName || req.category}: {req.requiredQuantity} {req.unit}
                      </Badge>
                    ))}
                  </div>
                </div>
              )}
              {request.priority && (
                <div className="mt-3 flex items-center gap-2">
                  <Badge variant={request.priority === 'CRITICAL' ? 'danger' : request.priority === 'HIGH' ? 'warning' : 'default'}>
                    {t('common.priority')}: {t(`priority.${request.priority}`, { defaultValue: request.priority })}
                  </Badge>
                  {request.priorityScore && (
                    <span className="text-xs text-slate-400">
                      {t('common.score', { score: request.priorityScore.toFixed(1) })}
                    </span>
                  )}
                </div>
              )}
            </Card>
          ))}
        </div>
      )}

      {/* New Request Modal */}
      <Modal
        isOpen={showNewRequestModal}
        onClose={() => setShowNewRequestModal(false)}
        title={t('dashboard.submitEmergencyRequest')}
        size="lg"
      >
        <form onSubmit={(e) => { e.preventDefault(); handleCreateRequest(); }} className="space-y-6">
          <div>
            <label className="block text-sm font-medium text-slate-700 mb-2">{t('dashboard.titleLabel')}</label>
            <input
              type="text"
              value={formData.title}
              onChange={(e) => setFormData({ ...formData, title: e.target.value })}
              className="w-full px-4 py-3 border border-slate-300 rounded-lg focus:outline-none focus:ring-2 focus:ring-primary/20"
              placeholder={t('dashboard.titlePlaceholder')}
              required
            />
          </div>

          <div>
            <label className="block text-sm font-medium text-slate-700 mb-2">{t('dashboard.descriptionLabel')}</label>
            <textarea
              value={formData.description}
              onChange={(e) => setFormData({ ...formData, description: e.target.value })}
              className="w-full px-4 py-3 border border-slate-300 rounded-lg focus:outline-none focus:ring-2 focus:ring-primary/20"
              placeholder={t('dashboard.descriptionPlaceholder')}
              rows={3}
            />
          </div>

          {/* Requirements */}
          <div className="space-y-4">
            <div className="flex items-center justify-between">
              <label className="text-sm font-medium text-slate-700">{t('dashboard.requirementsLabel')}</label>
              <button
                type="button"
                onClick={addRequirement}
                className="text-sm text-primary hover:text-primary-dark font-medium flex items-center gap-1"
              >
                <Plus size={14} />
                {t('dashboard.addRequirement')}
              </button>
            </div>

            {formData.requirements.map((req, index) => (
              <div key={index} className="p-4 bg-slate-50 rounded-lg border border-slate-200 relative">
                <button
                  type="button"
                  onClick={() => removeRequirement(index)}
                  className="absolute top-2 right-2 p-1 rounded text-slate-400 hover:text-red-500 hover:bg-red-50"
                >
                  <X size={16} />
                </button>

                <div className="grid sm:grid-cols-2 lg:grid-cols-4 gap-3 mb-3">
                  <div>
                    <label className="block text-xs text-slate-500 mb-1">{t('dashboard.categoryLabel')}</label>
                    <select
                      value={req.category}
                      onChange={(e) => updateRequirement(index, 'category', e.target.value)}
                      className="w-full px-3 py-2 border border-slate-200 rounded-lg text-sm focus:outline-none focus:ring-2 focus:ring-primary/20"
                    >
                      {CATEGORIES.map(cat => (
                        <option key={cat.value} value={cat.value}>{cat.label}</option>
                      ))}
                    </select>
                  </div>
                  <div>
                    <label className="block text-xs text-slate-500 mb-1">{t('dashboard.itemName')}</label>
                    <input
                      type="text"
                      value={req.itemName}
                      onChange={(e) => updateRequirement(index, 'itemName', e.target.value)}
                      className="w-full px-3 py-2 border border-slate-200 rounded-lg text-sm focus:outline-none focus:ring-2 focus:ring-primary/20"
                      placeholder={t('dashboard.itemNamePlaceholder')}
                    />
                  </div>
                  <div>
                    <label className="block text-xs text-slate-500 mb-1">{t('dashboard.quantityLabel')}</label>
                    <input
                      type="number"
                      min="1"
                      value={req.requiredQuantity}
                      onChange={(e) => updateRequirement(index, 'requiredQuantity', parseInt(e.target.value) || 1)}
                      className="w-full px-3 py-2 border border-slate-200 rounded-lg text-sm focus:outline-none focus:ring-2 focus:ring-primary/20"
                      placeholder="1"
                    />
                  </div>
                  <div>
                    <label className="block text-xs text-slate-500 mb-1">{t('dashboard.unitLabel')}</label>
                    <select
                      value={req.unit}
                      onChange={(e) => updateRequirement(index, 'unit', e.target.value)}
                      className="w-full px-3 py-2 border border-slate-200 rounded-lg text-sm focus:outline-none focus:ring-2 focus:ring-primary/20"
                    >
                      <option value="kits">{t('dashboard.unitKits')}</option>
                      <option value="units">{t('dashboard.unitUnits')}</option>
                      <option value="bottles">{t('dashboard.unitBottles')}</option>
                      <option value="packs">{t('dashboard.unitPacks')}</option>
                      <option value="items">{t('dashboard.unitItems')}</option>
                    </select>
                  </div>
                </div>

                <div className="grid sm:grid-cols-2 gap-3">
                  <div>
                    <label className="block text-xs text-slate-500 mb-1">{t('dashboard.locationLabel')}</label>
                    <input
                      type="text"
                      value={req.location}
                      onChange={(e) => updateRequirement(index, 'location', e.target.value)}
                      className="w-full px-3 py-2 border border-slate-200 rounded-lg text-sm focus:outline-none focus:ring-2 focus:ring-primary/20"
                      placeholder={t('dashboard.locationPlaceholder')}
                    />
                  </div>
                  <div>
                    <label className="block text-xs text-slate-500 mb-1">{t('dashboard.notesLabel')}</label>
                    <input
                      type="text"
                      value={req.notes}
                      onChange={(e) => updateRequirement(index, 'notes', e.target.value)}
                      className="w-full px-3 py-2 border border-slate-200 rounded-lg text-sm focus:outline-none focus:ring-2 focus:ring-primary/20"
                      placeholder={t('dashboard.notesPlaceholder')}
                    />
                  </div>
                </div>
              </div>
            ))}
          </div>

          <div className="grid sm:grid-cols-2 gap-4">
            <div>
              <label className="block text-sm font-medium text-slate-700 mb-2">{t('dashboard.locationDescription')}</label>
              <input
                type="text"
                value={formData.locationDescription}
                onChange={(e) => setFormData({ ...formData, locationDescription: e.target.value })}
                className="w-full px-4 py-3 border border-slate-300 rounded-lg focus:outline-none focus:ring-2 focus:ring-primary/20"
                placeholder={t('dashboard.locationDescPlaceholder')}
              />
            </div>
            <div>
              <label className="block text-sm font-medium text-slate-700 mb-2">{t('dashboard.contactPhone')}</label>
              <input
                type="tel"
                value={formData.contactPhone}
                onChange={(e) => setFormData({ ...formData, contactPhone: e.target.value })}
                className="w-full px-4 py-3 border border-slate-300 rounded-lg focus:outline-none focus:ring-2 focus:ring-primary/20"
                placeholder={t('dashboard.contactPhonePlaceholder')}
              />
            </div>
          </div>

          <div className="flex justify-end gap-3 pt-4">
            <button
              type="button"
              onClick={() => setShowNewRequestModal(false)}
              className="px-4 py-2 border border-slate-300 rounded-lg text-sm font-medium hover:bg-slate-50 transition-colors"
            >
              {t('common.cancel')}
            </button>
            <button
              type="submit"
              className="px-4 py-2 bg-primary text-white rounded-lg text-sm font-medium hover:bg-primary-dark transition-colors"
            >
              {t('dashboard.submitRequest')}
            </button>
          </div>
        </form>
      </Modal>

      {/* Request Detail Modal */}
      <Modal
        isOpen={showRequestDetail}
        onClose={() => setShowRequestDetail(false)}
        title={t('dashboard.requestDetails')}
        size="lg"
      >
        {selectedRequest && (
          <div className="space-y-6">
            <div>
              <div className="flex items-center gap-3 mb-2">
                <h2 className="text-xl font-semibold text-slate-800">{selectedRequest.title}</h2>
                <StatusBadge status={selectedRequest.status} />
              </div>
              <p className="text-slate-500">{selectedRequest.description}</p>
            </div>

            <div className="grid sm:grid-cols-2 gap-4">
              <Card>
                <p className="text-xs text-slate-400 mb-1">{t('common.created')}</p>
                <p className="text-sm font-medium">{formatDate(selectedRequest.createdAt)}</p>
              </Card>
              <Card>
                <p className="text-xs text-slate-400 mb-1">{t('dashboard.lastUpdated')}</p>
                <p className="text-sm font-medium">{formatDate(selectedRequest.updatedAt)}</p>
              </Card>
              {selectedRequest.locationDescription && (
                <Card>
                  <p className="text-xs text-slate-400 mb-1">{t('common.location')}</p>
                  <p className="text-sm font-medium flex items-center gap-2">
                    <MapPin size={14} />
                    {selectedRequest.locationDescription}
                  </p>
                </Card>
              )}
              {selectedRequest.priority && (
                <Card>
                  <p className="text-xs text-slate-400 mb-1">{t('dashboard.priorityLabel')}</p>
                  <div className="flex items-center gap-2">
                    <Badge variant={selectedRequest.priority === 'CRITICAL' ? 'danger' : selectedRequest.priority === 'HIGH' ? 'warning' : 'default'}>
                      {t(`priority.${selectedRequest.priority}`, { defaultValue: selectedRequest.priority })}
                    </Badge>
                    {selectedRequest.priorityScore && (
                      <span className="text-sm text-slate-500">{t('common.score', { score: selectedRequest.priorityScore.toFixed(1) })}</span>
                    )}
                  </div>
                  {selectedRequest.priorityExplanation && (
                    <p className="text-xs text-slate-400 mt-2">{selectedRequest.priorityExplanation}</p>
                  )}
                </Card>
              )}
            </div>

            {/* Requirements */}
            <Card>
              <h3 className="font-medium text-slate-700 mb-3">{t('dashboard.requirements')}</h3>
              <div className="space-y-3">
                {selectedRequest.requirements?.map((req, idx) => (
                  <div key={idx} className="flex items-center justify-between p-3 bg-slate-50 rounded-lg">
                    <div>
                      <p className="font-medium text-slate-700">{req.itemName || req.category}</p>
                      <p className="text-xs text-slate-400">{req.category} • {req.location}</p>
                    </div>
                    <div className="text-right">
                      <p className="font-semibold">{req.requiredQuantity} {req.unit}</p>
                      <p className="text-xs text-slate-400">{t('common.required')}</p>
                    </div>
                  </div>
                ))}
              </div>
            </Card>

            {/* Actions */}
            <div className="flex justify-end gap-3 pt-4 border-t border-slate-200">
              <button
                onClick={() => setShowRequestDetail(false)}
                className="px-4 py-2 border border-slate-300 rounded-lg text-sm font-medium hover:bg-slate-50 transition-colors"
              >
                {t('dashboard.close')}
              </button>
              {selectedRequest.status === 'PENDING' || selectedRequest.status === 'ACTIVE' ? (
                <button
                  onClick={() => {
                    setShowCancelConfirm(true);
                    setSelectedRequest(selectedRequest);
                  }}
                  className="px-4 py-2 bg-red-700 text-white rounded-lg text-sm font-medium hover:bg-red-800 transition-colors"
                >
                  {t('dashboard.cancelRequest')}
                </button>
              ) : null}
            </div>
          </div>
        )}
      </Modal>

      {/* Cancel Confirmation */}
      <ConfirmDialog
        isOpen={showCancelConfirm}
        onClose={() => setShowCancelConfirm(false)}
        onConfirm={() => selectedRequest && handleCancelRequest(selectedRequest.id)}
        title={t('dashboard.cancelRequest')}
        message={t('dashboard.cancelRequestMsg', { title: selectedRequest?.title })}
        confirmLabel={t('dashboard.cancelRequest')}
        danger
      />

      {/* Notifications Sidebar */}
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
              <div
                key={notif.id}
                className={`px-4 py-3 border-b border-slate-100 hover:bg-slate-50 cursor-pointer ${
                  !notif.read ? 'bg-primary/5' : ''
                }`}
                onClick={() => notificationAPI.markAsRead(notif.id)}
              >
                <p className="text-sm font-medium text-slate-700">{notif.title}</p>
                <p className="text-xs text-slate-500 mt-1">{notif.message}</p>
                <p className="text-xs text-slate-400 mt-1">
                  {formatDate(notif.createdAt)}
                </p>
              </div>
            ))
          )}
        </div>
        <div className="px-4 py-2 border-t border-slate-100">
          <button
            onClick={() => navigate('/dashboard/notifications')}
            className="text-sm text-primary hover:text-primary-dark font-medium w-full text-center"
          >
            {t('dashboard.viewAllNotifications')}
          </button>
        </div>
      </div>
    </div>
  );
};
