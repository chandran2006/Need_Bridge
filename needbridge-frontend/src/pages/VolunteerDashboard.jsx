import { useState, useEffect } from 'react';
import { useLocation } from 'react-router-dom';
import { MapPin, Clock, Package, CheckCircle, Truck, ChevronRight, Navigation } from 'lucide-react';
import { useTranslation } from 'react-i18next';
import { allocationAPI, notificationAPI } from '../services/api';
import { useAuth } from '../context/AuthContext';
import { useRealtimeEvent, useRealtimeReconnect } from '../context/RealtimeContext';
import { useToast } from '../components/Toast';
import { PageHeader, Card, StatusBadge, Badge, EmptyState, KpiCard } from '../components/Common';
import { Modal } from '../components/Modal';
import { formatDate, formatStatus } from '../utils/helpers';
import { VolunteerAssignments } from './volunteer/VolunteerSections';

export const VolunteerDashboard = () => {
  const { user } = useAuth();
  const location = useLocation();
  const toast = useToast();
  const { t } = useTranslation();

  const section = location.pathname
    .replace(/^\/dashboard\/volunteer\/?/, '')
    .split('/')[0] || 'overview';

  const [tasks, setTasks] = useState([]);
  const [loading, setLoading] = useState(true);
  const [activeTab, setActiveTab] = useState('pending');
  const [selectedTask, setSelectedTask] = useState(null);
  const [showTaskDetail, setShowTaskDetail] = useState(false);
  const [notifications, setNotifications] = useState([]);
  const [unreadCount, setUnreadCount] = useState(0);

  useEffect(() => {
    loadTasks();
    loadNotifications();
  }, []);

  // After a reconnect, fetch what was missed while the socket was down.
  useRealtimeReconnect(() => {
    loadTasks(true);
    loadNotifications();
  });

  // Live updates for delivery opportunities and assignments.
  useRealtimeEvent((event) => {
    if (['REQUEST_CREATED', 'VOLUNTEER_ASSIGNED', 'ALLOCATION_CREATED',
      'ALLOCATION_ACCEPTED', 'RESOURCE_DISPATCHED', 'DELIVERY_UPDATED',
      'FULFILMENT_UPDATED', 'NOTIFICATION_CREATED'].includes(event.eventType)) {
      loadTasks(true);
      loadNotifications();
    }
  });

  const loadTasks = async (silent = false) => {
    try {
      if (!silent) setLoading(true);
      const response = await allocationAPI.getMine({ page: 0, size: 50 });
      setTasks(response.data.content || []);
    } catch (err) {
      if (!silent) toast.error(err.response?.data?.error || t('dashboard.failedLoadTasks'));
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

  const pendingTasks = tasks.filter(t => t.status === 'PENDING' || t.status === 'ACCEPTED');
  const dispatchedTasks = tasks.filter(t => t.status === 'DISPATCHED');
  const completedTasks = tasks.filter(t => t.status === 'COMPLETED' || t.status === 'CANCELLED');

  const stats = {
    pending: pendingTasks.length,
    dispatched: dispatchedTasks.length,
    completed: completedTasks.length,
  };

  const handleAcceptTask = async (id) => {
    try {
      await allocationAPI.accept(id, null);
      toast.success(t('dashboard.taskAccepted'));
      loadTasks();
    } catch (err) {
      toast.error(err.response?.data?.error || t('dashboard.failedAccept'));
    }
  };

  const handleDispatchTask = async (id) => {
    try {
      await allocationAPI.dispatch(id);
      toast.success(t('dashboard.taskDispatched'));
      setShowTaskDetail(false);
      loadTasks();
    } catch (err) {
      toast.error(t('dashboard.failedDispatch'));
    }
  };

  const handleCompleteTask = async (id) => {
    try {
      await allocationAPI.complete(id);
      toast.success(t('dashboard.taskCompleted'));
      setShowTaskDetail(false);
      loadTasks();
    } catch (err) {
      toast.error(t('dashboard.failedComplete'));
    }
  };

  const getTaskList = () => {
    switch (activeTab) {
      case 'pending': return pendingTasks;
      case 'dispatched': return dispatchedTasks;
      case 'completed': return completedTasks;
      default: return [];
    }
  };

  if (section === 'assignments') {
    return (
      <div className="space-y-6">
        <PageHeader
          title="My Assignments"
          description="Open deliveries you can take, and the work assigned to you"
        />
        <VolunteerAssignments mode="all" />
      </div>
    );
  }

  if (section === 'history') {
    return (
      <div className="space-y-6">
        <PageHeader
          title="Delivery history"
          description="Completed and cancelled deliveries"
        />
        <VolunteerAssignments mode="history" />
      </div>
    );
  }

  return (
    <div className="space-y-6">
      <PageHeader
        title={t('dashboard.volunteerDashboard')}
        description={t('dashboard.volunteerDesc')}
        actions={
          <div className="flex items-center gap-2 text-sm text-slate-500">
            <Navigation size={16} />
            <span>{t('dashboard.deliveriesCompleted', { count: stats.completed })}</span>
          </div>
        }
      />

      {/* Stats */}
      <div className="grid grid-cols-2 sm:grid-cols-3 gap-3 sm:gap-4">
        <KpiCard title={t('dashboard.pendingTasks')} value={stats.pending} icon={Clock} color="bg-amber-100" />
        <KpiCard title={t('common.dispatched')} value={stats.dispatched} icon={Truck} color="bg-blue-100" />
        <KpiCard title={t('dashboard.completed')} value={stats.completed} icon={CheckCircle} color="bg-emerald-100" />
      </div>

      {/* Tabs */}
      <div className="flex gap-2 bg-white p-1 rounded-lg border border-slate-200 w-fit">
        <button
          onClick={() => setActiveTab('pending')}
          className={`px-4 py-2 rounded-md text-sm font-medium transition-colors ${
            activeTab === 'pending' ? 'bg-primary text-white shadow-sm' : 'text-slate-600 hover:bg-slate-50'
          }`}
        >
          {t('dashboard.pending')}
          {stats.pending > 0 && <Badge variant="warning" className="ml-2">{stats.pending}</Badge>}
        </button>
        <button
          onClick={() => setActiveTab('dispatched')}
          className={`px-4 py-2 rounded-md text-sm font-medium transition-colors ${
            activeTab === 'dispatched' ? 'bg-primary text-white shadow-sm' : 'text-slate-600 hover:bg-slate-50'
          }`}
        >
          {t('dashboard.dispatchedTab')}
          {stats.dispatched > 0 && <Badge variant="info" className="ml-2">{stats.dispatched}</Badge>}
        </button>
        <button
          onClick={() => setActiveTab('completed')}
          className={`px-4 py-2 rounded-md text-sm font-medium transition-colors ${
            activeTab === 'completed' ? 'bg-primary text-white shadow-sm' : 'text-slate-600 hover:bg-slate-50'
          }`}
        >
          {t('dashboard.completed')}
          {stats.completed > 0 && <Badge variant="success" className="ml-2">{stats.completed}</Badge>}
        </button>
      </div>

      {/* Task List */}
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
      ) : getTaskList().length === 0 ? (
        <EmptyState
          icon={Package}
          title={t('dashboard.noTasks')}
          description={t('dashboard.noTasksDesc')}
        />
      ) : (
        <div className="space-y-4">
          {getTaskList().map((task) => (
            <Card key={task.id} className="cursor-pointer hover:bg-slate-50 transition-colors" onClick={() => { setSelectedTask(task); setShowTaskDetail(true); }}>
              <div className="flex items-start justify-between">
                <div className="flex-1 min-w-0">
                  <div className="flex items-center gap-3 mb-2">
                    <h3 className="font-semibold text-slate-800">
                      {task.deliveryInstructions || t('dashboard.deliveryTask')}
                    </h3>
                    <StatusBadge status={task.status} />
                  </div>
                  <div className="grid sm:grid-cols-2 gap-3 text-sm text-slate-500">
                    <div className="flex items-center gap-2">
                      <Package size={14} />
                      <span>{task.quantity} {task.unit}</span>
                      <span className="text-slate-300">•</span>
                      <span className="text-slate-400">{t('dashboard.resourceHash', { id: task.resourceId?.slice(0, 8) })}</span>
                    </div>
                    <div className="flex items-center gap-2">
                      <Clock size={14} />
                      <span>{t('dashboard.createdLabel', { date: formatDate(task.createdAt) })}</span>
                    </div>
                  </div>
                  {task.pickupAddress && (
                    <div className="mt-2 flex items-center gap-2 text-sm">
                      <MapPin size={14} className="text-primary" />
                      <span className="text-slate-600">{t('dashboard.pickup')}</span>
                      <span className="text-slate-500">{task.pickupAddress}</span>
                    </div>
                  )}
                  {task.deliveryAddress && (
                    <div className="mt-1 flex items-center gap-2 text-sm">
                      <MapPin size={14} className="text-emerald-500" />
                      <span className="text-slate-600">{t('dashboard.delivery')}</span>
                      <span className="text-slate-500">{task.deliveryAddress}</span>
                    </div>
                  )}
                </div>
                <div className="flex items-center gap-2">
                  {task.status === 'PENDING' && (
                    <>
                      <button
                        onClick={(e) => { e.stopPropagation(); handleAcceptTask(task.id); }}
                        className="px-3 py-1.5 bg-emerald-700 text-white rounded-lg text-xs font-medium hover:bg-emerald-800 transition-colors"
                      >
                        {t('dashboard.accept')}
                      </button>
                    </>
                  )}
                  {task.status === 'ACCEPTED' && (
                    <button
                      onClick={(e) => { e.stopPropagation(); handleDispatchTask(task.id); }}
                      className="px-3 py-1.5 bg-primary text-white rounded-lg text-xs font-medium hover:bg-primary-dark transition-colors"
                    >
                      {t('dashboard.dispatch')}
                    </button>
                  )}
                  {task.status === 'DISPATCHED' && (
                    <button
                      onClick={(e) => { e.stopPropagation(); handleCompleteTask(task.id); }}
                      className="px-3 py-1.5 bg-emerald-700 text-white rounded-lg text-xs font-medium hover:bg-emerald-800 transition-colors"
                    >
                      {t('dashboard.complete')}
                    </button>
                  )}
                  <ChevronRight size={18} className="text-slate-300" />
                </div>
              </div>
            </Card>
          ))}
        </div>
      )}

      {/* Task Detail Modal */}
      <Modal
        isOpen={showTaskDetail}
        onClose={() => setShowTaskDetail(false)}
        title={t('dashboard.taskDetails')}
        size="lg"
      >
        {selectedTask && (
          <div className="space-y-6">
            <div className="flex items-center gap-3">
              <h2 className="text-xl font-semibold text-slate-800">
                {selectedTask.deliveryInstructions || t('dashboard.deliveryTask')}
              </h2>
              <StatusBadge status={selectedTask.status} />
            </div>

            <div className="grid sm:grid-cols-2 gap-4">
              <Card>
                <p className="text-xs text-slate-400 mb-1">{t('dashboard.taskId')}</p>
                <p className="text-sm font-mono">{selectedTask.id?.slice(0, 8)}...</p>
              </Card>
              <Card>
                <p className="text-xs text-slate-400 mb-1">{t('common.quantity')}</p>
                <p className="text-lg font-semibold">{selectedTask.quantity} {selectedTask.unit}</p>
              </Card>
              {selectedTask.pickupAddress && (
                <Card>
                  <p className="text-xs text-slate-400 mb-2">{t('dashboard.pickupLocation')}</p>
                  <div className="flex items-start gap-2">
                    <MapPin size={16} className="text-primary mt-0.5" />
                    <p className="text-sm">{selectedTask.pickupAddress}</p>
                  </div>
                </Card>
              )}
              {selectedTask.deliveryAddress && (
                <Card>
                  <p className="text-xs text-slate-400 mb-2">{t('dashboard.deliveryLocation')}</p>
                  <div className="flex items-start gap-2">
                    <MapPin size={16} className="text-emerald-500 mt-0.5" />
                    <p className="text-sm">{selectedTask.deliveryAddress}</p>
                  </div>
                </Card>
              )}
            </div>

            {selectedTask.deliveryInstructions && (
              <Card>
                <p className="text-xs text-slate-400 mb-2">{t('dashboard.deliveryInstructions')}</p>
                <p className="text-sm">{selectedTask.deliveryInstructions}</p>
              </Card>
            )}

            <div className="flex justify-end gap-3 pt-4 border-t border-slate-200">
              <button
                onClick={() => setShowTaskDetail(false)}
                className="px-4 py-2 border border-slate-300 rounded-lg text-sm font-medium hover:bg-slate-50 transition-colors"
              >
                {t('dashboard.close')}
              </button>
              {selectedTask.status === 'ACCEPTED' && (
                <button
                  onClick={() => handleDispatchTask(selectedTask.id)}
                  className="px-4 py-2 bg-primary text-white rounded-lg text-sm font-medium hover:bg-primary-dark transition-colors"
                >
                  {t('dashboard.dispatchTask')}
                </button>
              )}
              {selectedTask.status === 'DISPATCHED' && (
                <button
                  onClick={() => handleCompleteTask(selectedTask.id)}
                  className="px-4 py-2 bg-emerald-700 text-white rounded-lg text-sm font-medium hover:bg-emerald-800 transition-colors"
                >
                  {t('dashboard.markComplete')}
                </button>
              )}
            </div>
          </div>
        )}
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
