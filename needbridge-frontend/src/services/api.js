import axios from 'axios';

export const API_BASE = import.meta.env.VITE_API_BASE_URL || 'http://localhost:8080';

const api = axios.create({
  baseURL: API_BASE + '/api/v1',
  headers: {
    'Content-Type': 'application/json',
  },
  withCredentials: true,
});

// Request interceptor to add auth token
api.interceptors.request.use(
  (config) => {
    const token = localStorage.getItem('token');
    if (token) {
      config.headers.Authorization = `Bearer ${token}`;
    }
    return config;
  },
  (error) => Promise.reject(error)
);

// Response interceptor for error handling
api.interceptors.response.use(
  (response) => response,
  (error) => {
    const url = error.config?.url || '';
    const isSignInCall = url.includes('/auth/login') || url.includes('/auth/register')
      || url.includes('/admin-auth/login') || url.includes('/admin-auth/register');

    if (error.response?.status === 401 && !isSignInCall) {
      localStorage.removeItem('token');
      localStorage.removeItem('user');
      window.location.href = window.location.pathname.startsWith('/admin') ? '/admin/login' : '/login';
    }
    return Promise.reject(error);
  }
);

export default api;

// Auth API
export const authAPI = {
  register: (data) => api.post('/auth/register', data),
  adminRegister: (data) => api.post('/admin-auth/register', data),
  login: (data) => api.post('/auth/login', data),
  logout: () => api.post('/auth/logout'),
  me: () => api.get('/auth/me'),
  updateProfile: (data) => api.put('/auth/profile', data),
};

// Administrator authentication API
export const adminAuthAPI = {
  login: (data) => api.post('/admin-auth/login', data),
  register: (data) => api.post('/admin-auth/register', data),
  setupStatus: () => api.get('/admin-auth/setup-status'),
  createAdmin: (data) => api.post('/admin-auth/administrators', data),
};

// Public API (landing page)
export const publicAPI = {
  getStats: () => api.get('/public/stats'),
};

// Request API
export const requestAPI = {
  create: (data) => api.post('/requests', data),
  getAll: (params) => api.get('/requests', { params }),
  getById: (id) => api.get(`/requests/${id}`),
  update: (id, data) => api.put(`/requests/${id}`, data),
  updateStatus: (id, status) => api.patch(`/requests/${id}/status`, { status }),
  getUrgent: (params) => api.get('/requests/urgent', { params }),
  getUnfulfilled: (params) => api.get('/requests/unfulfilled', { params }),
  getHistory: (id) => api.get(`/requests/${id}/history`),
  getAvailable: (params) => api.get('/requests/available', { params }),
  getDeliveries: (id) => api.get(`/requests/${id}/deliveries`),
};

// Resource API
export const resourceAPI = {
  create: (data) => api.post('/resources', data),
  getAll: (params) => api.get('/resources', { params }),
  getById: (id) => api.get(`/resources/${id}`),
  update: (id, data) => api.put(`/resources/${id}`, data),
  updateAvailability: (id, status) => api.patch(`/resources/${id}/availability`, { status }),
  getNearby: (params) => api.get('/resources/nearby', { params }),
  getAvailable: (params) => api.get('/resources/available', { params }),
};

// Matching API
export const matchingAPI = {
  run: (requestId, requirementId) => api.post(`/matching/run/${requestId}`, { requirementId }),
  getCandidates: (requestId) => api.get(`/matching/${requestId}/candidates`),
  createAllocation: (data) => api.post('/matching/allocations', data),
  getProviderAllocations: (params) => api.get('/matching/allocations', { params }),
};

// Allocation API
export const allocationAPI = {
  getMine: (params) => api.get('/allocations', { params }),
  get: (id) => api.get(`/allocations/${id}`),
  accept: (id, volunteerId) => api.patch(`/allocations/${id}/accept`, { volunteerId }),
  reject: (id, reason) => api.patch(`/allocations/${id}/reject`, { rejectionReason: reason }),
  dispatch: (id) => api.patch(`/allocations/${id}/dispatch`),
  complete: (id) => api.patch(`/allocations/${id}/complete`),
  // PICKED_UP and IN_TRANSIT use the same delivery record, with a checked
  // transition table on the server.
  updateStatus: (id, status) => api.patch(`/allocations/${id}/status`, { status }),
  reportProblem: (id, problem) => api.patch(`/allocations/${id}/problem`, { problem }),
  uploadProof: (id, file) => {
    const data = new FormData();
    data.append('file', file);
    return api.post(`/allocations/${id}/proof`, data, {
      headers: { 'Content-Type': 'multipart/form-data' },
    });
  },
  getProof: (id) => api.get(`/allocations/${id}/proof`, { responseType: 'blob' }),
};

// Provider availability settings
export const providerAPI = {
  getSettings: () => api.get('/provider/settings'),
  updateSettings: (data) => api.put('/provider/settings', data),
};

// Fulfilment API
export const fulfilmentAPI = {
  getByRequest: (requestId, params) => api.get('/fulfilments', { params: { ...params, requestId } }),
  getUnfulfilled: () => api.get('/fulfilments/unfulfilled'),
  getOverdue: () => api.get('/fulfilments/overdue'),
  confirm: (id, data) => api.post(`/fulfilments/${id}/confirm`, data),
};

// Admin API
export const adminAPI = {
  getDashboard: () => api.get('/admin/dashboard'),
  getUsers: (params) => api.get('/admin/users', { params }),
  getIncidents: (params) => api.get('/admin/incidents', { params }),
  getRequests: (params) => api.get('/admin/requests', { params }),
  getResources: (params) => api.get('/admin/resources', { params }),
  getAnalytics: () => api.get('/admin/analytics'),
  getAuditLogs: (params) => api.get('/admin/audit-logs', { params }),
  getEscalations: () => api.get('/admin/escalations'),
  verifyRequest: (id, verified, reason) =>
    api.patch(`/admin/requests/${id}/verify`, reason ? { verified, reason } : { verified }),
  setUserVerification: (id, verified) => api.patch(`/admin/users/${id}/verification`, { verified }),
  reviewDuplicate: (id, decision, notes) => api.patch(`/admin/duplicates/${id}/review`, { decision, notes }),
  getAllocations: (params) => api.get('/admin/allocations', { params }),
  getFulfilments: (params) => api.get('/admin/fulfilments', { params }),
  getDuplicates: (params) => api.get('/admin/duplicates', { params }),
  dismissDuplicate: (id) => api.post(`/admin/duplicates/${id}/dismiss`),
  getSettings: () => api.get('/admin/settings'),
  exportCsv: (resource) => api.get('/admin/export', { params: { resource }, responseType: 'blob' }),
};

// Notification API
export const notificationAPI = {
  getAll: (params) => api.get('/notifications', { params }),
  markAsRead: (id) => api.patch(`/notifications/${id}/read`),
  markAllAsRead: () => api.patch('/notifications/read-all'),
  getUnreadCount: () => api.get('/notifications/unread-count'),
};

// Incident API
export const incidentAPI = {
  create: (data) => api.post('/incidents', data),
  getById: (id) => api.get(`/incidents/${id}`),
  getAll: () => api.get('/incidents'),
  updateStatus: (id, status) => api.patch(`/incidents/${id}/status`, { status }),
};
