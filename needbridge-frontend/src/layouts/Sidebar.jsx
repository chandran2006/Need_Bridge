import { NavLink } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import {
  Home, Package, Box, Users, Settings, AlertTriangle,
  Map, BarChart3, MessageSquare, FileText, LayoutDashboard, Truck, MapPin
} from 'lucide-react';

const roleNavigation = {
  ADMIN: [
    { path: '/dashboard', labelKey: 'admin.tabDashboard', icon: LayoutDashboard, end: true },
    { path: '/dashboard/users', labelKey: 'admin.tabUsers', icon: Users },
    { path: '/dashboard/requests', labelKey: 'admin.tabRequests', icon: Package },
    { path: '/dashboard/resources', labelKey: 'admin.tabResources', icon: Box },
    { path: '/dashboard/incidents', labelKey: 'admin.tabIncidents', icon: AlertTriangle },
    { path: '/dashboard/escalations', labelKey: 'admin.tabEscalations', icon: AlertTriangle },
    { path: '/dashboard/analytics', labelKey: 'admin.tabAnalytics', icon: BarChart3 },
    { path: '/dashboard/audit', labelKey: 'admin.tabAudit', icon: FileText },
    { path: '/dashboard/notifications', labelKey: 'common.notifications', icon: MessageSquare },
    { path: '/dashboard/map', labelKey: 'nav.map', icon: Map },
    { path: '/dashboard/profile', labelKey: 'common.profileSettings', icon: Settings },
  ],
  REQUESTER: [
    { path: '/dashboard', labelKey: 'dashboard.myRequests', icon: LayoutDashboard, end: true },
    { path: '/dashboard/new', labelKey: 'dashboard.newRequest', icon: Home },
    { path: '/dashboard/tracking', label: 'Delivery Tracking', icon: Truck },
    { path: '/dashboard/history', labelKey: 'dashboard.history', icon: FileText },
    { path: '/dashboard/notifications', labelKey: 'common.notifications', icon: MessageSquare },
    { path: '/dashboard/profile', labelKey: 'dashboard.profile', icon: Settings },
  ],
  RESOURCE_PROVIDER: [
    { path: '/dashboard/provider', labelKey: 'dashboard.myResources', icon: Box, end: true },
    { path: '/dashboard/provider/available', label: 'Available Requests', icon: MapPin },
    { path: '/dashboard/provider/allocations', labelKey: 'dashboard.allocations', icon: Users },
    { path: '/dashboard/provider/inventory', labelKey: 'dashboard.inventory', icon: Package },
    { path: '/dashboard/provider/history', labelKey: 'dashboard.history', icon: FileText },
    { path: '/dashboard/provider/notifications', labelKey: 'common.notifications', icon: MessageSquare },
    { path: '/dashboard/provider/profile', labelKey: 'dashboard.profile', icon: Settings },
  ],
  VOLUNTEER: [
    { path: '/dashboard/volunteer', labelKey: 'dashboard.myTasks', icon: Package, end: true },
    { path: '/dashboard/volunteer/assignments', labelKey: 'dashboard.assignments', icon: Users },
    { path: '/dashboard/volunteer/history', labelKey: 'dashboard.history', icon: FileText },
    { path: '/dashboard/volunteer/notifications', labelKey: 'common.notifications', icon: MessageSquare },
    { path: '/dashboard/volunteer/profile', labelKey: 'dashboard.profile', icon: Settings },
  ],
};

export const Sidebar = ({ user, currentPath, onNavigate }) => {
  const { t } = useTranslation();
  const navItems = roleNavigation[user.role] || [];

  return (
    <div className="h-full flex flex-col">
      {/* Logo */}
      <div className="px-5 py-5 border-b border-slate-200">
        <NavLink
          to="/dashboard"
          className="flex items-center gap-2.5 hover:opacity-90 transition-opacity"
        >
          <div className="w-8 h-8 bg-primary rounded-lg flex items-center justify-center">
            <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round">
              <path d="M20.84 4.61a5.5 5.5 0 0 0-7.78 0L12 5.67l-1.06-1.06a5.5 5.5 0 0 0-7.78 7.78l1.06 1.06L12 21.23l7.78-7.78 1.06-1.06a5.5 5.5 0 0 0 0-7.78z" />
            </svg>
          </div>
          <span className="font-bold text-lg text-slate-800">NeedBridge</span>
        </NavLink>
        <p className="text-xs text-slate-400 mt-1 ml-1">{t('common.tagline')}</p>
      </div>

      {/* Navigation */}
      <nav className="flex-1 px-3 py-4 space-y-1 overflow-y-auto">
        {navItems.map((item) => {
          const Icon = item.icon;
          const isActive = item.end ? currentPath === item.path : currentPath.startsWith(item.path);

          return (
            <NavLink
              key={item.path}
              to={item.path}
              onClick={() => onNavigate(item.path)}
              className={`flex items-center gap-3 px-3 py-2.5 rounded-lg transition-colors ${
                isActive
                  ? 'bg-primary/10 text-primary font-medium'
                  : 'text-slate-600 hover:bg-slate-100 hover:text-slate-800'
              }`}
            >
              <Icon size={20} className={isActive ? 'text-primary' : 'text-slate-400'} />
              <span className="text-sm">{item.labelKey ? t(item.labelKey) : item.label}</span>
            </NavLink>
          );
        })}
      </nav>

      {/* Footer */}
      <div className="px-4 py-4 border-t border-slate-200">
        <div className="flex items-center gap-3">
          <div className="w-8 h-8 rounded-full bg-slate-200 flex items-center justify-center text-sm font-medium text-slate-600">
            {user.username?.[0]?.toUpperCase() || 'U'}
          </div>
          <div className="flex-1 min-w-0">
            <p className="text-sm font-medium text-slate-700 truncate">{user.username}</p>
            <p className="text-xs text-slate-400 capitalize">
              {t(`role.${user.role}`, { defaultValue: user.role?.replace('_', ' ') })}
            </p>
          </div>
        </div>
      </div>
    </div>
  );
};
