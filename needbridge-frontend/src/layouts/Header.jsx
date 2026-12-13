import { useState, useEffect, useRef } from 'react';
import { Menu, Bell, User, LogOut, Settings, Search } from 'lucide-react';
import { useTranslation } from 'react-i18next';
import { useAuth } from '../context/AuthContext';
import { notificationAPI } from '../services/api';
import { LanguageSelector } from '../components/LanguageSelector';
import { ThemeToggle } from '../components/ThemeToggle';
import { formatDate } from '../utils/helpers';
import { useRealtime, useRealtimeEvent } from '../context/RealtimeContext';

export const Header = ({ user, onMenuClick, onNavigate }) => {
  const [showUserMenu, setShowUserMenu] = useState(false);
  const [showNotifications, setShowNotifications] = useState(false);
  const [notifications, setNotifications] = useState([]);
  const [unreadCount, setUnreadCount] = useState(0);
  const { logout } = useAuth();
  const { t } = useTranslation();
  const { status } = useRealtime();

  const userMenuRef = useRef(null);
  const notifMenuRef = useRef(null);

  useEffect(() => {
    loadNotifications();
  }, []);

  // Live unread count: the backend pushes NOTIFICATION_CREATED to this user only.
  useRealtimeEvent((event) => {
    if (event?.eventType === 'NOTIFICATION_CREATED') loadNotifications();
  });

  const loadNotifications = async () => {
    try {
      const response = await notificationAPI.getAll({ page: 0, size: 10 });
      setNotifications(response.data.content || []);
      setUnreadCount(response.data.unread_count || 0);
    } catch (err) {
      console.error('Failed to load notifications:', err);
    }
  };

  const markAsRead = async (id) => {
    try {
      await notificationAPI.markAsRead(id);
      setNotifications((prev) =>
        prev.map((n) => (n.id === id ? { ...n, read: true } : n))
      );
      setUnreadCount((prev) => Math.max(0, prev - 1));
    } catch (err) {
      console.error('Failed to mark notification as read:', err);
    }
  };

  const markAllAsRead = async () => {
    try {
      await notificationAPI.markAllAsRead();
      setNotifications((prev) => prev.map((n) => ({ ...n, read: true })));
      setUnreadCount(0);
    } catch (err) {
      console.error('Failed to mark all notifications as read:', err);
    }
  };

  const connectionLabel = {
    connected: t('common.liveConnected', { defaultValue: 'Live' }),
    connecting: t('common.liveConnecting', { defaultValue: 'Connecting' }),
    reconnecting: t('common.liveReconnecting', { defaultValue: 'Reconnecting' }),
    error: t('common.liveOffline', { defaultValue: 'Offline' }),
    disconnected: t('common.liveOffline', { defaultValue: 'Offline' }),
  }[status] || t('common.liveOffline', { defaultValue: 'Offline' });

  const connectionColor = status === 'connected'
    ? 'bg-emerald-500'
    : status === 'connecting' || status === 'reconnecting'
      ? 'bg-amber-500'
      : 'bg-slate-400';

  // Close dropdowns when clicking outside
  useEffect(() => {
    const handleClickOutside = (event) => {
      if (userMenuRef.current && !userMenuRef.current.contains(event.target)) {
        setShowUserMenu(false);
      }
      if (notifMenuRef.current && !notifMenuRef.current.contains(event.target)) {
        setShowNotifications(false);
      }
    };
    document.addEventListener('mousedown', handleClickOutside);
    return () => document.removeEventListener('mousedown', handleClickOutside);
  }, []);

  // Close dropdowns on Escape
  useEffect(() => {
    const handleKey = (e) => {
      if (e.key === 'Escape') {
        setShowUserMenu(false);
        setShowNotifications(false);
      }
    };
    document.addEventListener('keydown', handleKey);
    return () => document.removeEventListener('keydown', handleKey);
  }, []);

  // Close user menu when navigating
  useEffect(() => {
    setShowUserMenu(false);
    setShowNotifications(false);
  }, [onNavigate]);

  return (
    <header className="sticky top-0 z-30 bg-white border-b border-slate-200 shadow-sm">
      <div className="flex items-center justify-between h-16 px-4 sm:px-6">
        {/* Mobile menu button */}
        <button
          onClick={onMenuClick}
          className="lg:hidden p-2 -ml-2 rounded-lg hover:bg-slate-100 text-slate-600"
          aria-label={t('common.menu')}
        >
          <Menu size={20} />
        </button>

        {/* Search */}
        <div className="hidden sm:flex flex-1 max-w-md mx-4">
          <div className="relative w-full">
            <Search size={16} className="absolute left-3 top-1/2 -translate-y-1/2 text-slate-400" />
            <input
              type="text"
              placeholder={t('common.search')}
              className="w-full pl-9 pr-4 py-2 bg-slate-50 border border-slate-200 rounded-lg text-sm placeholder:text-slate-400 focus:outline-none focus:border-primary focus:ring-1 focus:ring-primary/20"
            />
          </div>
        </div>

        {/* Right side */}
        <div className="flex items-center gap-1.5 sm:gap-2">
          {/* Live connection status */}
          <span
            className="hidden sm:flex items-center gap-1.5 px-2 py-1 rounded-md bg-slate-50 border border-slate-200 text-xs text-slate-500"
            title={connectionLabel}
          >
            <span className={`w-2 h-2 rounded-full ${connectionColor}`} />
            {connectionLabel}
          </span>
          {/* Language selector - hidden on very small screens, shown with compact on small+ */}
          <div className="hidden xs:block sm:block">
            <LanguageSelector compact />
          </div>

          {/* Theme toggle - hidden on very small screens, shown with compact on small+ */}
          <div className="hidden xs:block sm:block">
            <ThemeToggle compact />
          </div>

          {/* Notifications */}
          <div className="relative" ref={notifMenuRef}>
            <button
              onClick={() => {
                setShowNotifications(!showNotifications);
                setShowUserMenu(false);
              }}
              className="relative p-2 rounded-lg hover:bg-slate-100 text-slate-600"
              aria-label={t('common.notifications')}
              aria-expanded={showNotifications}
            >
              <Bell size={18} />
              {unreadCount > 0 && (
                <span className="absolute top-1 right-1 w-4.5 h-4.5 bg-red-700 text-white text-[10px] font-bold rounded-full flex items-center justify-center leading-none">
                  {unreadCount > 9 ? '9+' : unreadCount}
                </span>
              )}
            </button>

            {showNotifications && (
              <div
                className="absolute right-0 mt-2 w-80 bg-white rounded-xl shadow-lg border border-slate-200 overflow-hidden z-40"
                role="menu"
                aria-label={t('common.notifications')}
              >
                <div className="px-4 py-3 border-b border-slate-100 flex justify-between items-center">
                  <h3 className="font-medium text-slate-700 text-sm">{t('common.notifications')}</h3>
                  <button
                    onClick={markAllAsRead}
                    className="text-xs text-primary hover:underline font-medium mr-2"
                    disabled={unreadCount === 0}
                  >
                    {t('common.markAllRead', { defaultValue: 'Mark all read' })}
                  </button>
                  <button
                    onClick={() => setShowNotifications(false)}
                    className="text-slate-400 hover:text-slate-600 text-sm"
                    aria-label={t('common.close')}
                  >
                    <svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2">
                      <path d="M18 6L6 18M6 6l12 12" />
                    </svg>
                  </button>
                </div>
                <div className="max-h-80 overflow-y-auto">
                  {notifications.length === 0 ? (
                    <div className="px-4 py-8 text-center text-slate-400 text-sm">
                      {t('common.noNotifications')}
                    </div>
                  ) : (
                    <div className="divide-y divide-slate-100">
                      {notifications.slice(0, 10).map((notification) => (
                        <div
                          key={notification.id}
                          className={`px-4 py-3 hover:bg-slate-50 cursor-pointer ${
                            !notification.read ? 'bg-primary/5' : ''
                          }`}
                          onClick={() => {
                            markAsRead(notification.id);
                            if (notification.referenceId) {
                              setShowNotifications(false);
                              onNavigate('/dashboard/notifications');
                            }
                          }}
                          role="menuitem"
                        >
                          <div className="flex items-start gap-3">
                            {!notification.read && (
                              <div className="w-2 h-2 bg-primary rounded-full mt-2 flex-shrink-0" />
                            )}
                            <div className="flex-1 min-w-0">
                              <p className="text-sm font-medium text-slate-700 truncate">
                                {notification.title}
                              </p>
                              <p className="text-xs text-slate-500 mt-0.5 truncate">
                                {notification.message}
                              </p>
                              <p className="text-xs text-slate-400 mt-1">
                                {formatDate(notification.createdAt)}
                              </p>
                            </div>
                          </div>
                        </div>
                      ))}
                    </div>
                  )}
                </div>
                {notifications.length > 0 && (
                  <div className="px-4 py-2 border-t border-slate-100">
                    <button
                      onClick={() => {
                        setShowNotifications(false);
                        onNavigate('/dashboard/notifications');
                      }}
                      className="text-sm text-primary hover:text-primary-dark font-medium w-full text-center"
                    >
                      {t('dashboard.viewAllNotifications')}
                    </button>
                  </div>
                )}
              </div>
            )}
          </div>

          {/* User menu */}
          <div className="relative" ref={userMenuRef}>
            <button
              onClick={() => {
                setShowUserMenu(!showUserMenu);
                setShowNotifications(false);
              }}
              className="flex items-center gap-2 p-1.5 rounded-lg hover:bg-slate-100"
              aria-label={t('common.profileSettings')}
              aria-expanded={showUserMenu}
            >
              <div className="w-8 h-8 rounded-full bg-slate-200 flex items-center justify-center text-sm font-medium text-slate-600">
                {user?.username?.[0]?.toUpperCase() || 'U'}
              </div>
              <User size={14} className="text-slate-400 hidden sm:block" />
            </button>

            {showUserMenu && (
              <div
                className="absolute right-0 mt-2 w-56 bg-white rounded-xl shadow-lg border border-slate-200 overflow-hidden z-40"
                role="menu"
                aria-label={t('common.profileSettings')}
              >
                <div className="px-4 py-3 border-b border-slate-100">
                  <p className="font-medium text-slate-700 text-sm">{user.username}</p>
                  <p className="text-xs text-slate-400 capitalize mt-0.5">
                    {t(`role.${user.role}`, { defaultValue: user.role?.replace('_', ' ') })}
                  </p>
                </div>
                <div className="py-1">
                  <button
                    onClick={async () => {
                      setShowUserMenu(false);
                      await logout();
                      window.location.href = '/login';
                    }}
                    className="w-full flex items-center gap-3 px-4 py-2 text-sm text-red-600 hover:bg-red-50"
                  >
                    <LogOut size={15} className="text-red-500" />
                    {t('common.logout')}
                  </button>
                </div>
              </div>
            )}
          </div>
        </div>
      </div>
    </header>
  );
};
