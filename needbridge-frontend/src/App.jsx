import { BrowserRouter, Routes, Route, Navigate } from 'react-router-dom';
import { AuthProvider, useAuth } from './context/AuthContext';
import { RealtimeProvider } from './context/RealtimeContext';
import { ToastProvider } from './components/Toast';
import { LoadingScreen } from './components/LoadingScreen';
import { PublicLayout } from './layouts/PublicLayout';
import { DashboardLayout } from './layouts/DashboardLayout';
import { PublicPage } from './pages/PublicPage';
import { LoginPage } from './pages/LoginPage';
import { RegisterPage } from './pages/RegisterPage';
import { RequesterDashboard } from './pages/RequesterDashboard';
import { ProviderDashboard } from './pages/ProviderDashboard';
import { VolunteerDashboard } from './pages/VolunteerDashboard';
import { AdminDashboard } from './pages/AdminDashboard';
import { AdminLoginPage } from './pages/AdminLoginPage';
import { AdminSetupPage } from './pages/AdminSetupPage';
import { NotificationsPage } from './pages/NotificationsPage';
import { RequestDetailPage } from './pages/RequestDetailPage';
import { ProfilePage } from './pages/ProfilePage';

function ProtectedRoute({ children, allowedRoles }) {
  const { user, loading } = useAuth();

  if (loading) {
    return <LoadingScreen />;
  }

  if (!user) {
    return <Navigate to="/login" replace />;
  }

  if (allowedRoles && !allowedRoles.includes(user.role)) {
    return <Navigate to="/" replace />;
  }

  return children;
}

function RoleDashboard() {
  const { user } = useAuth();

  switch (user?.role) {
    case 'ADMIN':
      return <AdminDashboard />;
    case 'RESOURCE_PROVIDER':
      return <ProviderDashboard />;
    case 'VOLUNTEER':
      return <VolunteerDashboard />;
    default:
      return <RequesterDashboard />;
  }
}

function AppRoutes() {
  const { loading } = useAuth();

  if (loading) {
    return <LoadingScreen />;
  }

  return (
    <Routes>
      <Route path="/" element={<PublicLayout />}>
        <Route index element={<PublicPage />} />
        <Route path="how-it-works" element={<PublicPage />} />
        <Route path="map" element={<PublicPage />} />
        <Route path="about" element={<PublicPage />} />
      </Route>

      <Route path="/login" element={<LoginPage />} />
      <Route path="/register" element={<RegisterPage />} />
      <Route path="/admin/login" element={<AdminLoginPage />} />
      <Route path="/admin/setup" element={<AdminSetupPage />} />

      <Route path="/admin" element={<DashboardLayout />}>
        <Route
          index
          element={
            <ProtectedRoute allowedRoles={['ADMIN']}>
              <AdminDashboard />
            </ProtectedRoute>
          }
        />
      </Route>

      <Route path="/dashboard" element={<DashboardLayout />}>
        <Route
          index
          element={
            <ProtectedRoute>
              <RoleDashboard />
            </ProtectedRoute>
          }
        />
        {['new', 'tracking', 'history'].map((segment) => (
          <Route
            key={segment}
            path={segment}
            element={
              <ProtectedRoute allowedRoles={['REQUESTER']}>
                <RequesterDashboard />
              </ProtectedRoute>
            }
          />
        ))}
        <Route
          path="requests/:id"
          element={
            <ProtectedRoute>
              <RequestDetailPage />
            </ProtectedRoute>
          }
        />
        <Route
          path="notifications"
          element={
            <ProtectedRoute>
              <NotificationsPage />
            </ProtectedRoute>
          }
        />
        {['', 'provider/', 'volunteer/'].map((prefix) => (
          <Route
            key={`profile-${prefix}`}
            path={`${prefix}profile`}
            element={
              <ProtectedRoute>
                <ProfilePage />
              </ProtectedRoute>
            }
          />
        ))}

        {['', 'provider/', 'volunteer/'].map((prefix) => (
          <Route
            key={`notifications-${prefix}`}
            path={`${prefix}notifications`}
            element={
              <ProtectedRoute>
                <NotificationsPage />
              </ProtectedRoute>
            }
          />
        ))}
        {['provider', 'provider/available', 'provider/allocations', 'provider/inventory', 'provider/history'].map((segment) => (
          <Route
            key={segment}
            path={segment}
            element={
              <ProtectedRoute allowedRoles={['RESOURCE_PROVIDER']}>
                <ProviderDashboard />
              </ProtectedRoute>
            }
          />
        ))}
        {['volunteer', 'volunteer/assignments', 'volunteer/history'].map((segment) => (
          <Route
            key={segment}
            path={segment}
            element={
              <ProtectedRoute allowedRoles={['VOLUNTEER']}>
                <VolunteerDashboard />
              </ProtectedRoute>
            }
          />
        ))}
        {['users', 'requests', 'resources', 'incidents', 'escalations', 'analytics', 'audit', 'map'].map((segment) => (
          <Route
            key={segment}
            path={segment}
            element={
              <ProtectedRoute allowedRoles={['ADMIN']}>
                <AdminDashboard />
              </ProtectedRoute>
            }
          />
        ))}
      </Route>

      <Route path="*" element={<Navigate to="/" replace />} />
    </Routes>
  );
}

function App() {
  return (
    <BrowserRouter>
      <AuthProvider>
        <RealtimeProvider>
          <ToastProvider>
            <AppRoutes />
          </ToastProvider>
        </RealtimeProvider>
      </AuthProvider>
    </BrowserRouter>
  );
}

export default App;
