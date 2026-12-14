import { useState, useEffect } from 'react';
import { useLocation, useNavigate } from 'react-router-dom';
import { Users, Package, AlertTriangle, CheckCircle, Clock, BarChart3, FileText, Search, Filter, Shield, Grid, List, Map, MessageSquare, Settings } from 'lucide-react';
import { adminAPI, requestAPI, resourceAPI, notificationAPI, adminAuthAPI } from '../services/api';
import { useAuth } from '../context/AuthContext';
import { useRealtimeEvent, useRealtimeReconnect } from '../context/RealtimeContext';
import { useToast } from '../components/Toast';
import { PageHeader, Card, StatusBadge, Badge, EmptyState, KpiCard, DataTable, LoadingSkeleton } from '../components/Common';
import { Modal, ConfirmDialog } from '../components/Modal';
import { AdminMap } from '../components/AdminMap';
import { useTranslation } from 'react-i18next';
import { formatDate, STATUS_OPTIONS } from '../utils/helpers';

const ADMIN_TABS = [
  'users', 'requests', 'resources', 'incidents', 'escalations',
  'analytics', 'audit', 'map', 'notifications', 'profile',
];

const tabFromPath = (pathname) => {
  const segment = pathname.replace(/^\/dashboard\/?/, '').split('/')[0];
  return ADMIN_TABS.includes(segment) ? segment : 'dashboard';
};

export const AdminDashboard = () => {
  const { user, updateProfile } = useAuth();
  const navigate = useNavigate();
  const location = useLocation();
  const toast = useToast();
  const { t } = useTranslation();

  const [activeTab, setActiveTab] = useState(() => tabFromPath(location.pathname));

  // The sidebar uses real URLs such as /dashboard/users, so the tab follows the path.
  useEffect(() => {
    setActiveTab(tabFromPath(location.pathname));
  }, [location.pathname]);
  const [dashboard, setDashboard] = useState(null);
  const [loading, setLoading] = useState(true);
  const [requests, setRequests] = useState([]);
  const [users, setUsers] = useState([]);
  const [resources, setResources] = useState([]);
  const [incidents, setIncidents] = useState([]);
  const [auditLogs, setAuditLogs] = useState([]);
  const [analytics, setAnalytics] = useState(null);
  const [escalations, setEscalations] = useState([]);
  const [notifications, setNotifications] = useState([]);
  const [profileEmail, setProfileEmail] = useState(user?.email || '');
  const [newAdmin, setNewAdmin] = useState({ username: '', email: '', password: '' });
  const [creatingAdmin, setCreatingAdmin] = useState(false);
  const [rejectTarget, setRejectTarget] = useState(null);
  const [rejectReason, setRejectReason] = useState('');

  // Filters
  const [requestFilter, setRequestFilter] = useState({ status: '', priority: '', search: '' });
  const [userFilter, setUserFilter] = useState({ role: '', verification: '' });
  const [resourceFilter, setResourceFilter] = useState({ category: '', status: '' });
  const [page, setPage] = useState(0);
  const [totalPages, setTotalPages] = useState(1);

  useEffect(() => {
    loadDashboard();
  }, []);

  useEffect(() => {
    setProfileEmail(user?.email || '');
  }, [user?.email]);

  useEffect(() => {
    if (activeTab === 'map') {
      loadRequests();
      loadResources();
    }
    if (activeTab === 'notifications') {
      loadNotifications();
    }
  }, [activeTab]);

  const loadDashboard = async (silent = false) => {
    try {
      if (!silent) setLoading(true);
      const response = await adminAPI.getDashboard();
      setDashboard(response.data);
    } catch (err) {
      console.error('Failed to load dashboard:', err);
    } finally {
      if (!silent) setLoading(false);
    }
  };

  const loadNotifications = async () => {
    try {
      const response = await notificationAPI.getAll({ page: 0, size: 10 });
      setNotifications(response.data.content || []);
    } catch (err) {
      console.error('Failed to load notifications:', err);
    }
  };

  const handleVerifyUser = async (row) => {
    try {
      await adminAPI.setUserVerification(row.id, !row.verified);
      toast.success(t('admin.verifiedSuccess', { defaultValue: 'Verification updated' }));
      loadUsers();
      loadDashboard();
    } catch (err) {
      toast.error(t('admin.failedVerify'));
    }
  };

  const markNotificationRead = async (id) => {
    try {
      await notificationAPI.markAsRead(id);
      setNotifications((list) => list.map((item) => (item.id === id ? { ...item, read: true } : item)));
    } catch (err) {
      toast.error(t('common.loadingError'));
    }
  };

  const saveProfile = async (event) => {
    event.preventDefault();
    const result = await updateProfile({ email: profileEmail });
    if (result.success) {
      toast.success(t('admin.verifiedSuccess', { defaultValue: 'Profile updated' }));
    } else {
      toast.error(result.error || t('common.loadingError'));
    }
  };

  /** Only an administrator can reach this endpoint; the backend enforces the role. */
  const handleCreateAdmin = async (event) => {
    event.preventDefault();
    setCreatingAdmin(true);
    try {
      await adminAuthAPI.createAdmin(newAdmin);
      toast.success(t('admin.adminCreated', { defaultValue: 'Administrator created' }));
      setNewAdmin({ username: '', email: '', password: '' });
      loadUsers();
    } catch (err) {
      toast.error(err.response?.data?.error || t('admin.adminCreateFailed', { defaultValue: 'Could not create administrator' }));
    } finally {
      setCreatingAdmin(false);
    }
  };

  const loadRequests = async () => {
    try {
      const response = await adminAPI.getRequests({
        page,
        size: 20,
        status: requestFilter.status,
        priority: requestFilter.priority,
        sortBy: 'createdAt:desc',
      });
      setRequests(response.data.content || []);
      setTotalPages(response.data.total_pages || 1);
    } catch (err) {
      toast.error(t('dashboard.failedLoadRequests'));
    }
  };

  const loadUsers = async () => {
    try {
      const response = await adminAPI.getUsers({
        page,
        size: 20,
        role: userFilter.role,
        verificationStatus: userFilter.verification,
      });
      setUsers(response.data.content || []);
    } catch (err) {
      toast.error(t('admin.failedLoadUsers'));
    }
  };

  const loadResources = async () => {
    try {
      const response = await adminAPI.getResources({
        page,
        size: 20,
        category: resourceFilter.category,
        status: resourceFilter.status,
      });
      setResources(response.data.content || []);
    } catch (err) {
      toast.error(t('dashboard.failedLoadResources'));
    }
  };

  const loadIncidents = async () => {
    try {
      const response = await adminAPI.getIncidents({ page, size: 20 });
      setIncidents(response.data.content || []);
    } catch (err) {
      toast.error(t('admin.failedLoadIncidents'));
    }
  };

  const loadAuditLogs = async () => {
    try {
      const response = await adminAPI.getAuditLogs({ page, size: 20 });
      setAuditLogs(response.data.content || []);
    } catch (err) {
      toast.error(t('admin.failedLoadAudit'));
    }
  };

  const loadAnalytics = async () => {
    try {
      const response = await adminAPI.getAnalytics();
      setAnalytics(response.data);
    } catch (err) {
      toast.error(t('admin.failedLoadAnalytics'));
    }
  };

  const loadEscalations = async () => {
    try {
      const response = await adminAPI.getEscalations();
      setEscalations(response.data.content || []);
    } catch (err) {
      console.error('Failed to load escalations:', err);
    }
  };

  // Load data when filters change
  useEffect(() => {
    if (activeTab === 'requests') loadRequests();
    if (activeTab === 'escalations') loadEscalations();
  }, [activeTab, requestFilter, page]);

  useEffect(() => {
    if (activeTab === 'users') loadUsers();
  }, [activeTab, userFilter, page]);

  useEffect(() => {
    if (activeTab === 'resources') loadResources();
  }, [activeTab, resourceFilter, page]);

  useEffect(() => {
    if (activeTab === 'incidents') loadIncidents();
  }, [activeTab]);

  useEffect(() => {
    if (activeTab === 'audit') loadAuditLogs();
  }, [activeTab]);

  useEffect(() => {
    if (activeTab === 'analytics') loadAnalytics();
  }, [activeTab]);

  useEffect(() => {
    loadNotifications();
  }, []);

  /** Verify or reject a request. A rejection needs a reason. */
  const handleVerifyRequest = async (id, verified, reason) => {
    if (!verified && !reason?.trim()) {
      toast.error(t('admin.reasonRequired', { defaultValue: 'Give a reason for the rejection' }));
      return;
    }
    try {
      await adminAPI.verifyRequest(id, verified, reason?.trim());
      toast.success(verified ? t('admin.requestVerified') : t('admin.requestRejected'));
      setRejectTarget(null);
      setRejectReason('');
      loadRequests();
      loadDashboard(true);
    } catch (err) {
      toast.error(err.response?.data?.error || t('admin.failedVerify'));
    }
  };

  // After a reconnect, fetch what was missed while the socket was down.
  useRealtimeReconnect(() => {
    loadDashboard(true);
    loadNotifications();
  });

  // Live admin feed: every saved change updates the counters and open tab.
  useRealtimeEvent((event) => {
    if (!event?.eventType) return;
    loadDashboard(true);
    loadNotifications();
    if (['REQUEST_CREATED', 'REQUEST_VERIFIED', 'REQUEST_REJECTED', 'REQUEST_UPDATED',
      'DELIVERY_VERIFIED', 'FULFILMENT_UPDATED'].includes(event.eventType)) {
      if (activeTab === 'requests') loadRequests();
      if (activeTab === 'users') loadUsers();
    }
    if (['ALLOCATION_CREATED', 'ALLOCATION_ACCEPTED', 'RESOURCE_DISPATCHED',
      'DELIVERY_UPDATED'].includes(event.eventType)) {
      if (activeTab === 'resources') loadResources();
    }
    if (['REQUEST_VERIFIED', 'REQUEST_REJECTED', 'DELIVERY_VERIFIED'].includes(event.eventType)
      && activeTab === 'audit') {
      loadAuditLogs();
    }
  });

  return (
    <div className="space-y-6">
      <PageHeader
        title={t('dashboard.adminDashboard')}
        description={t('dashboard.adminDesc')}
        actions={
          <div className="flex items-center gap-2 text-sm text-slate-500">
            <span className="flex items-center gap-1">
              <span className="w-2 h-2 bg-emerald-500 rounded-full animate-pulse"></span>
              {t('common.systemOnline')}
            </span>
            <Badge variant="default">{t('common.usersCount', { count: dashboard?.totalUsers || 0 })}</Badge>
          </div>
        }
      />

      {/* Tabs */}
      <div className="flex gap-1 bg-white p-1 rounded-lg border border-slate-200 w-fit overflow-x-auto">
        {[
          { id: 'dashboard', labelKey: 'admin.tabDashboard', icon: Grid },
          { id: 'requests', labelKey: 'admin.tabRequests', icon: Package },
          { id: 'users', labelKey: 'admin.tabUsers', icon: Users },
          { id: 'resources', labelKey: 'admin.tabResources', icon: Package },
          { id: 'incidents', labelKey: 'admin.tabIncidents', icon: AlertTriangle },
          { id: 'escalations', labelKey: 'admin.tabEscalations', icon: Shield },
          { id: 'analytics', labelKey: 'admin.tabAnalytics', icon: BarChart3 },
          { id: 'audit', labelKey: 'admin.tabAudit', icon: FileText },
          { id: 'map', labelKey: 'nav.map', icon: Map },
          { id: 'notifications', labelKey: 'common.notifications', icon: MessageSquare },
          { id: 'profile', labelKey: 'dashboard.profile', icon: Settings },
        ].map((tab) => (
          <button
            key={tab.id}
            onClick={() => {
              setActiveTab(tab.id);
              if (tab.id === 'dashboard') {
                loadDashboard();
                loadEscalations();
              }
            }}
            className={`flex items-center gap-2 px-4 py-2 rounded-md text-sm font-medium transition-colors whitespace-nowrap ${
              activeTab === tab.id
                ? 'bg-primary text-white shadow-sm'
                : 'text-slate-600 hover:bg-slate-100'
            }`}
          >
            <tab.icon size={16} />
            {t(tab.labelKey)}
          </button>
        ))}
      </div>

      {/* Dashboard Tab */}
      {activeTab === 'dashboard' && (
        <>
          {/* KPI Cards */}
          <div className="grid grid-cols-2 lg:grid-cols-4 gap-4">
            <KpiCard title={t('admin.totalUsers')} value={dashboard?.totalUsers || 0} icon={Users} color="bg-primary/10" />
            <KpiCard title={t('dashboard.totalRequests')} value={dashboard?.totalRequests || 0} icon={Package} color="bg-amber-100" />
            <KpiCard title={t('admin.critical')} value={dashboard?.criticalRequests || 0} icon={AlertTriangle} color="bg-red-100" />
            <KpiCard title={t('dashboard.fulfilled')} value={dashboard?.fulfilledRequests || 0} icon={CheckCircle} color="bg-emerald-100" />
          </div>

          <div className="grid grid-cols-2 lg:grid-cols-4 gap-4">
            <KpiCard title={t('admin.highPriority')} value={dashboard?.highPriorityRequests || 0} icon={Clock} color="bg-orange-100" />
            <KpiCard title={t('admin.availableResources')} value={dashboard?.availableResources || 0} icon={Package} color="bg-emerald-100" />
            <KpiCard title={t('admin.activeProviders')} value={dashboard?.activeProviders || 0} icon={Users} color="bg-blue-100" />
            <KpiCard title={t('admin.activeVolunteers')} value={dashboard?.activeVolunteers || 0} icon={Users} color="bg-purple-100" />
          </div>

          <div className="grid grid-cols-2 lg:grid-cols-3 gap-4">
            <KpiCard title={t('dashboard.partiallyFulfilled')} value={dashboard?.partiallyFulfilledRequests || 0} icon={Clock} color="bg-purple-100" />
            <KpiCard title={t('admin.unfulfilledNeeds')} value={dashboard?.unfulfilledRequests || 0} icon={AlertTriangle} color="bg-red-100" />
            <KpiCard title={t('admin.pendingVerification')} value={dashboard?.pendingVerification || 0} icon={Clock} color="bg-amber-100" />
          </div>

          <div className="grid grid-cols-2 lg:grid-cols-3 gap-4">
            <KpiCard title={t('admin.escalated')} value={dashboard?.escalatedRequests || 0} icon={Shield} color="bg-red-100" />
          </div>

          {/* Escalations Alert */}
          {dashboard?.escalatedRequests > 0 && (
            <Card className="bg-red-50 border-red-200">
              <div className="flex items-center gap-3">
                <AlertTriangle size={24} className="text-red-500" />
                <div>
                  <h3 className="font-semibold text-red-800">{t('admin.escalatedRequests', { count: dashboard.escalatedRequests })}</h3>
                  <p className="text-sm text-red-600">
                    {dashboard.escalatedRequests === 1
                      ? t('admin.escalatedOne')
                      : t('admin.escalatedMany', { count: dashboard.escalatedRequests })}
                  </p>
                </div>
                <button
                  onClick={() => setActiveTab('escalations')}
                  className="ml-auto px-4 py-2 bg-red-700 text-white rounded-lg text-sm font-medium hover:bg-red-800"
                >
                  {t('admin.viewEscalations')}
                </button>
              </div>
            </Card>
          )}

          {/* Recent Activity */}
          <Card>
            <h3 className="font-semibold text-slate-700 mb-4">{t('admin.recentEscalations')}</h3>
            {escalations.length === 0 ? (
              <p className="text-slate-400 text-sm">{t('admin.noActiveEscalations')}</p>
            ) : (
              <div className="space-y-3">
                {escalations.slice(0, 5).map((esc) => (
                  <div key={esc.id} className="flex items-center justify-between p-3 bg-white rounded-lg border border-slate-200">
                    <div>
                      <p className="text-sm font-medium text-slate-700 truncate max-w-md">
                        {esc.escalateReason}
                      </p>
                      <p className="text-xs text-slate-400 mt-1">
                        {t('admin.escalatedAt', { date: formatDate(esc.createdAt) })} • {t('admin.level')}: {t(`priority.${esc.level}`, { defaultValue: esc.level.replace('_', ' ') })}
                      </p>
                    </div>
                    <Badge variant="danger">{t(`priority.${esc.level}`, { defaultValue: esc.level.replace('_', ' ') })}</Badge>
                  </div>
                ))}
              </div>
            )}
          </Card>

          {/* Recent Notifications */}
          <Card>
            <h3 className="font-semibold text-slate-700 mb-4">{t('admin.recentNotifications')}</h3>
            {notifications.length === 0 ? (
              <p className="text-slate-400 text-sm">{t('admin.noNotifications')}</p>
            ) : (
              <div className="space-y-3">
                {notifications.slice(0, 5).map((notif) => (
                  <div key={notif.id} className={`p-3 rounded-lg ${!notif.read ? 'bg-primary/5' : 'bg-slate-50'}`}>
                    <p className="text-sm font-medium text-slate-700">{notif.title}</p>
                    <p className="text-xs text-slate-500 mt-1">{notif.message}</p>
                    <p className="text-xs text-slate-400 mt-1">{formatDate(notif.createdAt)}</p>
                  </div>
                ))}
              </div>
            )}
          </Card>
        </>
      )}

      {/* Requests Tab */}
      {activeTab === 'requests' && (
        <>
          <div className="flex flex-col sm:flex-row gap-4 mb-4">
            <div className="flex-1 relative">
              <Search size={18} className="absolute left-3 top-1/2 -translate-y-1/2 text-slate-400" />
              <input
                type="text"
                placeholder={t('common.searchRequests')}
                value={requestFilter.search}
                onChange={(e) => setRequestFilter({ ...requestFilter, search: e.target.value })}
                className="w-full pl-10 pr-4 py-2 bg-white border border-slate-200 rounded-lg text-sm focus:outline-none focus:border-primary"
              />
            </div>
            <div className="flex gap-2">
              <select
                value={requestFilter.status}
                onChange={(e) => setRequestFilter({ ...requestFilter, status: e.target.value })}
                className="px-4 py-2 bg-white border border-slate-200 rounded-lg text-sm"
              >
                <option value="">{t('common.allStatus')}</option>
                {STATUS_OPTIONS.map(opt => (
                  <option key={opt.value} value={opt.value}>{t(`status.${opt.value}`)}</option>
                ))}
              </select>
              <select
                value={requestFilter.priority}
                onChange={(e) => setRequestFilter({ ...requestFilter, priority: e.target.value })}
                className="px-4 py-2 bg-white border border-slate-200 rounded-lg text-sm"
              >
                <option value="">{t('common.allPriority')}</option>
                <option value="CRITICAL">{t('priority.CRITICAL')}</option>
                <option value="HIGH">{t('priority.HIGH')}</option>
                <option value="MEDIUM">{t('priority.MEDIUM')}</option>
                <option value="LOW">{t('priority.LOW')}</option>
              </select>
            </div>
          </div>

          {loading ? (
            <div className="space-y-4">
              {[1, 2, 3].map((i) => (
                <LoadingSkeleton key={i} className="h-24 w-full" />
              ))}
            </div>
          ) : requests.length === 0 ? (
            <EmptyState icon={Package} title={t('admin.noRequestsTitle')} description={t('admin.noRequestsFilter')} />
          ) : (
            <DataTable
              columns={[
                { key: 'id', header: t('common.id'), width: '100px', render: (row) => <span className="font-mono text-xs">{row.id?.slice(0, 8)}...</span> },
                { key: 'title', header: t('common.title'), render: (row) => <span className="font-medium">{row.title}</span> },
                { key: 'status', header: t('common.status'), render: (row) => <StatusBadge status={row.status} /> },
                { key: 'priority', header: t('common.priority'), render: (row) => <Badge variant={row.priority === 'CRITICAL' ? 'danger' : row.priority === 'HIGH' ? 'warning' : 'default'}>{t(`priority.${row.priority}`, { defaultValue: row.priority })}</Badge> },
                { key: 'requesterId', header: t('common.requester'), render: (row) => <span className="text-slate-500">{row.requesterId?.slice(0, 8)}...</span> },
                { key: 'category', header: t('common.category'), render: (row) => <Badge variant="info">{t(`category.${row.category}`, { defaultValue: row.category })}</Badge> },
                { key: 'createdAt', header: t('common.created'), render: (row) => <span className="text-slate-400 text-sm">{formatDate(row.createdAt)}</span> },
                { key: 'actions', header: t('common.actions'), width: '100px', render: (row) => (
                  <div className="flex items-center gap-2">
                    {row.status === 'PENDING' && (
                      <>
                        <button
                          onClick={() => handleVerifyRequest(row.id, true)}
                          className="p-1.5 text-emerald-500 hover:bg-emerald-50 rounded"
                          title={t('admin.verify')}
                        >
                          <CheckCircle size={16} />
                        </button>
                        <button
                          onClick={() => {
                            setRejectTarget(row);
                            setRejectReason('');
                          }}
                          className="p-1.5 text-red-500 hover:bg-red-50 rounded"
                          title={t('admin.reject')}
                        >
                          <Filter size={16} />
                        </button>
                      </>
                    )}
                  </div>
                )},
              ]}
              data={requests}
              emptyMessage={t('dashboard.noRequests')}
            />
          )}
        </>
      )}

      {/* Users Tab */}
      {activeTab === 'users' && (
        <>
          <div className="flex flex-col sm:flex-row gap-4 mb-4">
            <div className="flex gap-2">
              <select
                value={userFilter.role}
                onChange={(e) => setUserFilter({ ...userFilter, role: e.target.value })}
                className="px-4 py-2 bg-white border border-slate-200 rounded-lg text-sm"
              >
                <option value="">{t('common.allRoles')}</option>
                <option value="ADMIN">{t('role.ADMIN')}</option>
                <option value="REQUESTER">{t('role.REQUESTER')}</option>
                <option value="RESOURCE_PROVIDER">{t('role.RESOURCE_PROVIDER')}</option>
                <option value="VOLUNTEER">{t('role.VOLUNTEER')}</option>
              </select>
              <select
                value={userFilter.verification}
                onChange={(e) => setUserFilter({ ...userFilter, verification: e.target.value })}
                className="px-4 py-2 bg-white border border-slate-200 rounded-lg text-sm"
              >
                <option value="">{t('admin.allVerification')}</option>
                <option value="PENDING">{t('status.PENDING')}</option>
                <option value="VERIFIED">{t('status.VERIFIED')}</option>
                <option value="REJECTED">{t('status.REJECTED')}</option>
              </select>
            </div>
          </div>

          {loading ? (
            <div className="space-y-4">
              {[1, 2, 3].map((i) => (
                <LoadingSkeleton key={i} className="h-16 w-full" />
              ))}
            </div>
          ) : users.length === 0 ? (
            <EmptyState icon={Users} title={t('admin.noUsersTitle')} description={t('admin.noUsersFilter')} />
          ) : (
            <DataTable
              columns={[
                { key: 'id', header: t('common.id'), width: '100px', render: (row) => <span className="font-mono text-xs">{row.id?.slice(0, 8)}...</span> },
                { key: 'username', header: t('common.username'), render: (row) => <span className="font-medium">{row.username}</span> },
                { key: 'email', header: t('common.email'), render: (row) => <span className="text-slate-500">{row.email}</span> },
                { key: 'role', header: t('common.role'), render: (row) => <Badge variant="primary">{t(`role.${row.role}`, { defaultValue: row.role })}</Badge> },
                { key: 'verificationStatus', header: t('admin.verification'), render: (row) => <StatusBadge status={row.verificationStatus} /> },
                { key: 'verified', header: t('admin.verified'), render: (row) => <span className="text-sm">{row.verified ? t('common.yes') : t('common.no')}</span> },
                { key: 'createdAt', header: t('common.created'), render: (row) => <span className="text-slate-400 text-sm">{formatDate(row.createdAt)}</span> },
                {
                  key: 'actions',
                  header: t('common.actions'),
                  render: (row) => (
                    <button
                      type="button"
                      onClick={() => handleVerifyUser(row)}
                      className={
                        row.verified
                          ? 'px-3 py-1.5 text-xs font-medium rounded-lg bg-slate-200 text-slate-700 hover:bg-slate-300'
                          : 'px-3 py-1.5 text-xs font-medium rounded-lg bg-emerald-700 text-white hover:bg-emerald-800'
                      }
                    >
                      {row.verified ? t('admin.unverify', { defaultValue: 'Unverify' }) : t('admin.verify')}
                    </button>
                  ),
                },
              ]}
              data={users}
              emptyMessage={t('admin.noUsersTitle')}
            />
          )}
        </>
      )}

      {/* Resources Tab */}
      {activeTab === 'resources' && (
        <>
          <div className="flex flex-col sm:flex-row gap-4 mb-4">
            <div className="flex gap-2">
              <select
                value={resourceFilter.category}
                onChange={(e) => setResourceFilter({ ...resourceFilter, category: e.target.value })}
                className="px-4 py-2 bg-white border border-slate-200 rounded-lg text-sm"
              >
                <option value="">{t('common.allCategories')}</option>
                {['Food', 'Water', 'Medicine', 'Shelter', 'Transportation', 'Other'].map(cat => (
                  <option key={cat} value={cat}>{t(`category.${cat}`, { defaultValue: cat })}</option>
                ))}
              </select>
              <select
                value={resourceFilter.status}
                onChange={(e) => setResourceFilter({ ...resourceFilter, status: e.target.value })}
                className="px-4 py-2 bg-white border border-slate-200 rounded-lg text-sm"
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

          {loading ? (
            <div className="space-y-4">
              {[1, 2, 3].map((i) => (
                <LoadingSkeleton key={i} className="h-20 w-full" />
              ))}
            </div>
          ) : resources.length === 0 ? (
            <EmptyState icon={Package} title={t('admin.noResourcesTitle')} description={t('admin.noResourcesFilter')} />
          ) : (
            <DataTable
              columns={[
                { key: 'id', header: t('common.id'), width: '100px', render: (row) => <span className="font-mono text-xs">{row.id?.slice(0, 8)}...</span> },
                { key: 'itemName', header: t('common.item'), render: (row) => <span className="font-medium">{row.itemName}</span> },
                { key: 'category', header: t('common.category'), render: (row) => <Badge variant="info">{t(`category.${row.category}`, { defaultValue: row.category })}</Badge> },
                { key: 'status', header: t('common.status'), render: (row) => <StatusBadge status={row.status} /> },
                { key: 'availableQuantity', header: t('common.available'), render: (row) => <span className="font-medium">{row.availableQuantity} {row.unit}</span> },
                { key: 'totalQuantity', header: t('common.total'), render: (row) => <span className="text-slate-500">{row.totalQuantity} {row.unit}</span> },
                { key: 'providerId', header: t('common.provider'), render: (row) => <span className="text-slate-400">{row.providerId?.slice(0, 8)}...</span> },
                { key: 'expiryDate', header: t('common.expiry'), render: (row) => row.expiryDate ? <span className="text-slate-400 text-sm">{formatDate(row.expiryDate)}</span> : '-' },
              ]}
              data={resources}
              emptyMessage={t('dashboard.noResources')}
            />
          )}
        </>
      )}

      {/* Incidents Tab */}
      {activeTab === 'incidents' && (
        <>
          {loading ? (
            <div className="space-y-4">
              {[1, 2, 3].map((i) => (
                <LoadingSkeleton key={i} className="h-16 w-full" />
              ))}
            </div>
          ) : incidents.length === 0 ? (
            <EmptyState icon={AlertTriangle} title={t('admin.noIncidentsTitle')} description={t('admin.noIncidentsDesc')} />
          ) : (
            <DataTable
              columns={[
                { key: 'id', header: t('common.id'), width: '100px', render: (row) => <span className="font-mono text-xs">{row.id?.slice(0, 8)}...</span> },
                { key: 'code', header: t('common.code'), render: (row) => <Badge variant="primary">{row.code}</Badge> },
                { key: 'title', header: t('common.title'), render: (row) => <span className="font-medium">{row.title}</span> },
                { key: 'type', header: t('common.type'), render: (row) => <Badge variant="info">{row.type}</Badge> },
                { key: 'status', header: t('common.status'), render: (row) => <StatusBadge status={row.status} /> },
                { key: 'createdAt', header: t('common.created'), render: (row) => <span className="text-slate-400 text-sm">{formatDate(row.createdAt)}</span> },
              ]}
              data={incidents}
              emptyMessage={t('admin.noIncidentsTitle')}
            />
          )}
        </>
      )}

      {/* Escalations Tab */}
      {activeTab === 'escalations' && (
        <>
          {loading ? (
            <div className="space-y-4">
              {[1, 2, 3].map((i) => (
                <LoadingSkeleton key={i} className="h-20 w-full" />
              ))}
            </div>
          ) : escalations.length === 0 ? (
            <Card className="bg-emerald-50 border-emerald-200">
              <div className="flex items-center gap-3">
                <CheckCircle size={24} className="text-emerald-500" />
                <div>
                  <h3 className="font-semibold text-emerald-800">{t('admin.noEscalationsTitle')}</h3>
                  <p className="text-sm text-emerald-600">{t('admin.noEscalationsDesc')}</p>
                </div>
              </div>
            </Card>
          ) : (
            <div className="space-y-4">
              {escalations.map((esc) => (
                <Card key={esc.id} className="border-l-4 border-l-red-500">
                  <div className="flex items-start justify-between">
                    <div>
                      <div className="flex items-center gap-3 mb-2">
                        <Badge variant="danger">{t(`priority.${esc.level}`, { defaultValue: esc.level.replace('_', ' ') })}</Badge>
                        <span className="text-xs text-slate-400">
                          {t('admin.escalatedAt', { date: formatDate(esc.createdAt) })}
                        </span>
                      </div>
                      <p className="font-medium text-slate-700">{esc.escalateReason}</p>
                      <p className="text-sm text-slate-400 mt-2">
                        {t('admin.requestLabel')} <span className="font-mono">{esc.requestId?.slice(0, 8)}...</span>
                      </p>
                      <p className="text-sm text-slate-400">
                        {t('admin.expiresLabel', { date: esc.expiresAt ? formatDate(esc.expiresAt) : t('admin.na') })}
                      </p>
                    </div>
                    <div className="flex items-center gap-2">
                      <Badge variant="warning">{t(`status.${esc.status}`, { defaultValue: esc.status })}</Badge>
                    </div>
                  </div>
                </Card>
              ))}
            </div>
          )}
        </>
      )}

      {/* Analytics Tab */}
      {activeTab === 'analytics' && (
        <>
          {loading ? (
            <div className="space-y-4">
              {[1, 2, 3, 4].map((i) => (
                <LoadingSkeleton key={i} className="h-32 w-full" />
              ))}
            </div>
          ) : analytics ? (
            <div className="grid grid-cols-2 lg:grid-cols-4 gap-4">
              <Card>
                <p className="text-sm text-slate-500 mb-1">{t('admin.analyticsTotalRequests')}</p>
                <p className="text-2xl font-bold">{analytics.requestCountByStatus}</p>
                <div className="mt-3 h-2 bg-slate-200 rounded-full overflow-hidden">
                  <div className="h-full bg-primary rounded-full" style={{ width: '70%' }}></div>
                </div>
              </Card>
              <Card>
                <p className="text-sm text-slate-500 mb-1">{t('admin.analyticsTotalResources')}</p>
                <p className="text-2xl font-bold">{analytics.resourceCountByCategory}</p>
                <div className="mt-3 h-2 bg-slate-200 rounded-full overflow-hidden">
                  <div className="h-full bg-emerald-500 rounded-full" style={{ width: '60%' }}></div>
                </div>
              </Card>
              <Card>
                <p className="text-sm text-slate-500 mb-1">{t('admin.analyticsTotalAllocations')}</p>
                <p className="text-2xl font-bold">{analytics.allocationCountByStatus}</p>
                <div className="mt-3 h-2 bg-slate-200 rounded-full overflow-hidden">
                  <div className="h-full bg-amber-500 rounded-full" style={{ width: '45%' }}></div>
                </div>
              </Card>
              <Card>
                <p className="text-sm text-slate-500 mb-1">{t('admin.analyticsDeliveredRequired')}</p>
                <p className="text-2xl font-bold">{analytics.totalVerifiedDelivered} / {analytics.totalRequiredQuantity}</p>
                <div className="mt-3 h-2 bg-slate-200 rounded-full overflow-hidden">
                  <div className="h-full bg-accent rounded-full" style={{ width: `${(analytics.totalVerifiedDelivered / Math.max(1, analytics.totalRequiredQuantity)) * 100}%` }}></div>
                </div>
              </Card>
            </div>
          ) : (
            <EmptyState icon={BarChart3} title={t('admin.noAnalyticsTitle')} description={t('admin.noAnalyticsDesc')} />
          )}
        </>
      )}

      {/* Audit Tab */}
      {activeTab === 'audit' && (
        <>
          <div className="flex flex-col sm:flex-row gap-4 mb-4">
            <div className="flex gap-2">
              <select
                value=""
                onChange={(e) => {}}
                className="px-4 py-2 bg-white border border-slate-200 rounded-lg text-sm"
              >
                <option value="">{t('common.allActions')}</option>
                <option value="CREATE_REQUEST">{t('admin.auditCreateRequest')}</option>
                <option value="UPDATE_REQUEST">{t('admin.auditUpdateRequest')}</option>
                <option value="CREATE_RESOURCE">{t('admin.auditCreateResource')}</option>
              </select>
            </div>
          </div>

          {loading ? (
            <div className="space-y-4">
              {[1, 2, 3].map((i) => (
                <LoadingSkeleton key={i} className="h-16 w-full" />
              ))}
            </div>
          ) : auditLogs.length === 0 ? (
            <EmptyState icon={FileText} title={t('admin.noAuditTitle')} description={t('admin.noAuditDesc')} />
          ) : (
            <DataTable
              columns={[
                { key: 'id', header: t('common.id'), width: '80px', render: (row) => <span className="font-mono text-xs">{row.id?.slice(0, 8)}...</span> },
                { key: 'username', header: t('common.user'), render: (row) => <span className="font-medium">{row.username}</span> },
                { key: 'action', header: t('common.action'), render: (row) => <Badge variant="info">{row.action}</Badge> },
                { key: 'resourceType', header: t('common.type'), render: (row) => <span className="text-slate-500">{row.resourceType}</span> },
                { key: 'resourceId', header: t('common.resource'), render: (row) => <span className="font-mono text-xs text-slate-400">{row.resourceId?.slice(0, 8)}...</span> },
                { key: 'outcome', header: t('common.outcome'), render: (row) => <Badge variant={row.outcome === 'SUCCESS' ? 'success' : 'danger'}>{row.outcome}</Badge> },
                { key: 'createdAt', header: t('common.created'), render: (row) => <span className="text-slate-400 text-sm">{formatDate(row.createdAt)}</span> },
              ]}
              data={auditLogs}
              emptyMessage={t('admin.noAuditTitle')}
            />
          )}
        </>
      )}

      {/* Map Tab */}
      {activeTab === 'map' && (
        <>
          <div className="flex flex-wrap items-center gap-4 text-sm text-slate-500">
            <span className="flex items-center gap-2">
              <span className="w-2.5 h-2.5 rounded-full bg-red-600" />
              {t('admin.mapRequestsLegend', { defaultValue: 'Emergency requests' })}
            </span>
            <span className="flex items-center gap-2">
              <span className="w-2.5 h-2.5 rounded-full bg-primary" />
              {t('admin.mapResourcesLegend', { defaultValue: 'Available resources' })}
            </span>
          </div>
          {requests.length === 0 && resources.length === 0 ? (
            <EmptyState
              icon={Map}
              title={t('admin.noMapTitle', { defaultValue: 'No map markers yet' })}
              description={t('admin.noMapDesc', { defaultValue: 'Markers appear when requests and resources have coordinates.' })}
            />
          ) : (
            <Card className="p-2">
              <AdminMap requests={requests} resources={resources} />
            </Card>
          )}
        </>
      )}

      {/* Notifications Tab */}
      {activeTab === 'notifications' && (
        <>
          {notifications.length === 0 ? (
            <EmptyState
              icon={MessageSquare}
              title={t('admin.noNotifications')}
              description={t('common.noNotifications')}
            />
          ) : (
            <Card className="p-0">
              <div className="divide-y divide-slate-100">
                {notifications.map((notif) => (
                  <div
                    key={notif.id}
                    className={`flex items-start gap-3 px-4 py-3 ${!notif.read ? 'bg-primary/5' : ''}`}
                  >
                    <div className="flex-1 min-w-0">
                      <p className="text-sm font-medium text-slate-700">{notif.title}</p>
                      <p className="text-xs text-slate-500 mt-1">{notif.message}</p>
                      <p className="text-xs text-slate-400 mt-1">{formatDate(notif.createdAt)}</p>
                    </div>
                    {!notif.read && (
                      <button
                        type="button"
                        onClick={() => markNotificationRead(notif.id)}
                        className="px-3 py-1.5 text-xs font-medium rounded-lg bg-primary text-white hover:bg-primary-dark"
                      >
                        {t('admin.markRead', { defaultValue: 'Mark read' })}
                      </button>
                    )}
                  </div>
                ))}
              </div>
            </Card>
          )}
        </>
      )}

      {/* Profile Tab */}
      {activeTab === 'profile' && (
        <Card className="max-w-xl">
          <h3 className="font-semibold text-slate-800 mb-1">{t('dashboard.profile')}</h3>
          <p className="text-sm text-slate-500 mb-4">{user?.username}</p>

          <dl className="grid grid-cols-2 gap-3 text-sm mb-6">
            <div>
              <dt className="text-slate-500">{t('common.role')}</dt>
              <dd className="font-medium text-slate-700">{t(`role.${user?.role}`, { defaultValue: user?.role })}</dd>
            </div>
            <div>
              <dt className="text-slate-500">{t('admin.verification')}</dt>
              <dd className="font-medium text-slate-700">{user?.verificationStatus || '—'}</dd>
            </div>
          </dl>

          <form onSubmit={saveProfile} className="space-y-3">
            <label htmlFor="admin-profile-email" className="block text-sm font-medium text-slate-700">
              {t('common.email')}
            </label>
            <input
              id="admin-profile-email"
              type="email"
              value={profileEmail}
              onChange={(event) => setProfileEmail(event.target.value)}
              className="w-full px-4 py-2.5 bg-white border border-slate-200 rounded-lg text-sm"
              required
            />
            <button
              type="submit"
              className="px-4 py-2 bg-primary text-white rounded-lg text-sm font-medium hover:bg-primary-dark transition-colors"
            >
              {t('common.save')}
            </button>
          </form>
        </Card>
      )}

      {/* Add administrator (existing-admin authorization workflow) */}
      {activeTab === 'profile' && (
        <Card className="max-w-xl">
          <h3 className="font-semibold text-slate-800 mb-1">
            {t('admin.addAdministrator', { defaultValue: 'Add an administrator' })}
          </h3>
          <p className="text-sm text-slate-500 mb-4">
            {t('admin.addAdministratorDesc', {
              defaultValue: 'Only a signed-in administrator can do this. The new account gets the ADMIN role.',
            })}
          </p>
          <form onSubmit={handleCreateAdmin} className="space-y-3">
            <input
              type="text"
              value={newAdmin.username}
              onChange={(event) => setNewAdmin({ ...newAdmin, username: event.target.value })}
              placeholder={t('common.username')}
              className="w-full px-4 py-2.5 bg-white border border-slate-200 rounded-lg text-sm"
              required
            />
            <input
              type="email"
              value={newAdmin.email}
              onChange={(event) => setNewAdmin({ ...newAdmin, email: event.target.value })}
              placeholder={t('common.email')}
              className="w-full px-4 py-2.5 bg-white border border-slate-200 rounded-lg text-sm"
              required
            />
            <input
              type="password"
              value={newAdmin.password}
              onChange={(event) => setNewAdmin({ ...newAdmin, password: event.target.value })}
              placeholder={t('auth.password')}
              className="w-full px-4 py-2.5 bg-white border border-slate-200 rounded-lg text-sm"
              minLength={8}
              required
            />
            <button
              type="submit"
              disabled={creatingAdmin}
              className="px-4 py-2 bg-emerald-700 text-white rounded-lg text-sm font-medium hover:bg-emerald-800 transition-colors disabled:opacity-50"
            >
              {creatingAdmin
                ? t('common.saving', { defaultValue: 'Saving...' })
                : t('admin.addAdministrator', { defaultValue: 'Add an administrator' })}
            </button>
          </form>
        </Card>
      )}

      {/* Reject request with a reason */}
      <Modal
        isOpen={Boolean(rejectTarget)}
        onClose={() => setRejectTarget(null)}
        title={t('admin.rejectRequest', { defaultValue: 'Reject request' })}
        size="md"
      >
        <form
          onSubmit={(event) => {
            event.preventDefault();
            if (rejectTarget) handleVerifyRequest(rejectTarget.id, false, rejectReason);
          }}
          className="space-y-4"
        >
          <p className="text-sm text-slate-600">
            {rejectTarget?.title}
          </p>
          <div>
            <label className="block text-sm font-medium text-slate-700 mb-2">
              {t('admin.rejectionReason', { defaultValue: 'Reason' })}
            </label>
            <textarea
              value={rejectReason}
              onChange={(event) => setRejectReason(event.target.value)}
              rows={3}
              required
              minLength={3}
              className="w-full px-4 py-2.5 bg-white border border-slate-200 rounded-lg text-sm focus:outline-none focus:border-primary"
              placeholder={t('admin.rejectionReasonPlaceholder', { defaultValue: 'Why is this request rejected?' })}
            />
          </div>
          <div className="flex justify-end gap-3">
            <button
              type="button"
              onClick={() => setRejectTarget(null)}
              className="px-4 py-2 border border-slate-300 rounded-lg text-sm font-medium hover:bg-slate-50"
            >
              {t('common.cancel')}
            </button>
            <button
              type="submit"
              className="px-4 py-2 bg-red-700 text-white rounded-lg text-sm font-medium hover:bg-red-800"
            >
              {t('admin.reject', { defaultValue: 'Reject' })}
            </button>
          </div>
        </form>
      </Modal>

      {/* Notifications (dashboard tab only) */}
      {activeTab === 'dashboard' && (
      <div className="hidden lg:block fixed bottom-4 right-4 w-80 bg-white rounded-xl shadow-lg border border-slate-200 overflow-hidden">
        <div className="px-4 py-3 border-b border-slate-100 flex items-center justify-between">
          <h3 className="font-medium text-slate-700">{t('dashboard.adminNotifications')}</h3>
          <Badge variant="primary">{notifications.filter(n => !n.read).length}</Badge>
        </div>
        <div className="max-h-80 overflow-y-auto">
          {notifications.length === 0 ? (
            <div className="px-4 py-8 text-center text-slate-400 text-sm">
              {t('admin.noNotifications')}
            </div>
          ) : (
            notifications.slice(0, 5).map((notif) => (
              <div key={notif.id} className={`px-4 py-3 border-b border-slate-100 ${!notif.read ? 'bg-primary/5' : ''}`}>
                <p className="text-sm font-medium text-slate-700">{notif.title}</p>
                <p className="text-xs text-slate-500 mt-1">{notif.message}</p>
              </div>
            ))
          )}
        </div>
      </div>
      )}
    </div>
  );
};
