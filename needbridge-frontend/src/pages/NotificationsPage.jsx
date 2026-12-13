import { useState, useEffect, useCallback } from 'react';
import { useNavigate } from 'react-router-dom';
import { Bell, CheckCheck, Package, Truck, Shield, Clock } from 'lucide-react';
import { useTranslation } from 'react-i18next';
import { notificationAPI } from '../services/api';
import { useRealtimeEvent } from '../context/RealtimeContext';
import { useToast } from '../components/Toast';
import { PageHeader, Card, Badge, EmptyState } from '../components/Common';
import { formatDate } from '../utils/helpers';

const CATEGORY_ICONS = {
  REQUEST: Package,
  ALLOCATION: Truck,
  DELIVERY: Truck,
  VERIFICATION: Shield,
  SYSTEM: Bell,
};

/** Full notification list. Also used for the /dashboard/notifications route. */
export const NotificationsPage = () => {
  const [notifications, setNotifications] = useState([]);
  const [unreadCount, setUnreadCount] = useState(0);
  const [loading, setLoading] = useState(true);
  const [filter, setFilter] = useState('');
  const toast = useToast();
  const { t } = useTranslation();
  const navigate = useNavigate();

  const load = useCallback(async () => {
    try {
      const response = await notificationAPI.getAll({ page: 0, size: 50 });
      setNotifications(response.data.content || []);
      setUnreadCount(response.data.unread_count || 0);
    } catch (err) {
      console.error('Failed to load notifications:', err);
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    load();
  }, [load]);

  useRealtimeEvent((event) => {
    if (event?.eventType === 'NOTIFICATION_CREATED') load();
  });

  const markAsRead = async (notification) => {
    if (notification.read) return;
    try {
      await notificationAPI.markAsRead(notification.id);
      setNotifications((list) =>
        list.map((item) => (item.id === notification.id ? { ...item, read: true } : item))
      );
      setUnreadCount((count) => Math.max(0, count - 1));
    } catch (err) {
      console.error('Failed to mark notification as read:', err);
    }
  };

  const markAllAsRead = async () => {
    try {
      await notificationAPI.markAllAsRead();
      setNotifications((list) => list.map((item) => ({ ...item, read: true })));
      setUnreadCount(0);
      toast.success(t('common.markedAllRead', { defaultValue: 'All notifications marked as read' }));
    } catch (err) {
      toast.error(err.response?.data?.error || t('common.loadingError'));
    }
  };

  const openNotification = async (notification) => {
    await markAsRead(notification);
    if (notification.referenceId && notification.referenceType === 'REQUEST') {
      navigate('/dashboard');
    } else if (notification.referenceId && notification.referenceType === 'ALLOCATION') {
      navigate('/dashboard');
    }
  };

  const filtered = notifications.filter((notification) => {
    if (!filter) return true;
    if (filter === 'UNREAD') return !notification.read;
    return notification.referenceType === filter;
  });

  return (
    <div className="space-y-6">
      <PageHeader
        title={t('common.notifications')}
        description={t('common.notificationsDesc', { defaultValue: 'Updates about your requests, deliveries and verification' })}
        actions={
          <button
            onClick={markAllAsRead}
            disabled={unreadCount === 0}
            className="inline-flex items-center gap-2 px-4 py-2 bg-primary text-white rounded-lg text-sm font-medium hover:bg-primary-dark disabled:opacity-50"
          >
            <CheckCheck size={16} />
            {t('common.markAllRead', { defaultValue: 'Mark all as read' })}
          </button>
        }
      />

      <div className="flex flex-wrap gap-2">
        {[
          { value: '', label: t('common.all') },
          { value: 'UNREAD', label: t('common.unread') },
          { value: 'REQUEST', label: t('dashboard.requests', { defaultValue: 'Requests' }) },
          { value: 'ALLOCATION', label: t('dashboard.allocations') },
        ].map((option) => (
          <button
            key={option.value}
            onClick={() => setFilter(option.value)}
            className={`px-3 py-1.5 rounded-lg text-sm font-medium border transition-colors ${
              filter === option.value
                ? 'bg-primary text-white border-primary'
                : 'bg-white text-slate-600 border-slate-200 hover:bg-slate-50'
            }`}
          >
            {option.label}
          </button>
        ))}
      </div>

      {loading ? (
        <Card>
          <p className="text-sm text-slate-400">{t('common.loading')}</p>
        </Card>
      ) : filtered.length === 0 ? (
        <EmptyState
          icon={Bell}
          title={t('common.noNotifications')}
          description={t('common.noNotificationsDesc', { defaultValue: 'New updates will appear here' })}
        />
      ) : (
        <div className="space-y-3">
          {filtered.map((notification) => {
            const Icon = CATEGORY_ICONS[notification.referenceType] || Clock;
            return (
              <Card
                key={notification.id}
                className={`cursor-pointer ${!notification.read ? 'border-l-4 border-l-primary' : ''}`}
                onClick={() => openNotification(notification)}
              >
                <div className="flex items-start gap-3">
                  <div className="w-9 h-9 rounded-lg bg-primary/10 text-primary flex items-center justify-center shrink-0">
                    <Icon size={18} />
                  </div>
                  <div className="flex-1 min-w-0">
                    <div className="flex items-center gap-2 flex-wrap">
                      <p className="font-medium text-slate-800">{notification.title}</p>
                      {!notification.read && <Badge variant="primary">{t('common.unread')}</Badge>}
                    </div>
                    <p className="text-sm text-slate-500 mt-1">{notification.message}</p>
                    <p className="text-xs text-slate-400 mt-2">{formatDate(notification.createdAt)}</p>
                  </div>
                </div>
              </Card>
            );
          })}
        </div>
      )}
    </div>
  );
};
