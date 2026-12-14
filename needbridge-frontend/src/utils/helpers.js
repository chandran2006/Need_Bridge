import i18n from '../i18n';

const LOCALE_BY_LANGUAGE = {
  en: 'en-IN',
  ta: 'ta-IN',
  hi: 'hi-IN',
};

const currentLocale = () => {
  const language = (i18n.language || 'en').split('-')[0];
  return LOCALE_BY_LANGUAGE[language] || 'en-IN';
};

export const formatDate = (date) => {
  if (!date) return '';
  const d = new Date(date);
  if (Number.isNaN(d.getTime())) return '';
  return d.toLocaleDateString(currentLocale(), {
    year: 'numeric',
    month: 'short',
    day: 'numeric',
    hour: '2-digit',
    minute: '2-digit',
  });
};

export const formatDistance = (meters) => {
  if (!meters || meters < 1) return '< 1 m';
  if (meters < 1000) return `${Math.round(meters)} m`;
  return `${(meters / 1000).toFixed(1)} km`;
};

export const statusKey = (status) => `status.${status}`;
export const priorityKey = (priority) => `priority.${priority}`;
export const roleKey = (role) => `role.${role}`;
export const categoryKey = (category) => `category.${category}`;
export const unitKey = (unit) => {
  const map = {
    kits: 'dashboard.unitKits',
    units: 'dashboard.unitUnits',
    bottles: 'dashboard.unitBottles',
    packs: 'dashboard.unitPacks',
    items: 'dashboard.unitItems',
  };
  return map[unit] || null;
};

export const formatStatus = (status) => {
  const statusMap = {
    PENDING: 'Pending',
    ACTIVE: 'Active',
    IN_PROGRESS: 'In Progress',
    PARTIALLY_FULFILLED: 'Partially Fulfilled',
    FULFILLED: 'Fulfilled',
    CANCELLED: 'Cancelled',
    AVAILABLE: 'Available',
    RESERVED: 'Reserved',
    DISPATCHED: 'Dispatched',
    OUT_OF_STOCK: 'Out of Stock',
    DEACTIVATED: 'Deactivated',
    VERIFIED: 'Verified',
    UNVERIFIED: 'Unverified',
    DELIVERED: 'Delivered',
    CONFIRMED: 'Confirmed',
    DISPUTED: 'Disputed',
    PENDING_DELIVERY: 'Pending Delivery',
    ACCEPTED: 'Accepted',
    REJECTED: 'Rejected',
    COMPLETED: 'Completed',
    PENDING_REVIEW: 'Pending Review',
  };

  return statusMap[status] || status;
};

export const getStatusColor = (status) => {
  const colorMap = {
    CRITICAL: 'status-critical',
    HIGH: 'status-high',
    MEDIUM: 'status-medium',
    LOW: 'status-low',
    PENDING: 'status-pending',
    ACTIVE: 'status-active',
    FULFILLED: 'status-fulfilled',
    PARTIALLY_FULFILLED: 'status-partially',
    CANCELLED: 'status-cancelled',
    VERIFIED: 'status-verified',
    UNVERIFIED: 'status-unverified',
    AVAILABLE: 'status-verified',
    RESERVED: 'status-pending',
    DISPATCHED: 'status-active',
    OUT_OF_STOCK: 'status-cancelled',
    DEACTIVATED: 'status-cancelled',
    DELIVERED: 'status-fulfilled',
    CONFIRMED: 'status-verified',
    DISPUTED: 'status-cancelled',
    PENDING_DELIVERY: 'status-pending',
    ACCEPTED: 'status-active',
    REJECTED: 'status-cancelled',
    COMPLETED: 'status-fulfilled',
    PENDING_REVIEW: 'status-pending',
  };

  return colorMap[status] || 'status-low';
};

/**
 * Route for the record a notification points at.
 * Request notifications open the related request; anything else falls back
 * to the notification list.
 */
export const notificationLink = (notification) => {
  if (notification?.referenceId && notification.referenceType === 'REQUEST') {
    return `/dashboard/requests/${notification.referenceId}`;
  }
  return '/dashboard/notifications';
};

export const truncateText = (text, maxLength) => {
  if (!text) return '';
  if (text.length <= maxLength) return text;
  return text.substring(0, maxLength) + '...';
};

export const isValidEmail = (email) => {
  const emailRegex = /^[^\s@]+@[^\s@]+\.[^\s@]+$/;
  return emailRegex.test(email);
};

export const isValidPhone = (phone) => {
  const phoneRegex = /^[\d\s\-+()]{10,}$/;
  return phoneRegex.test(phone);
};

export const ROLE_LABELS = {
  ADMIN: 'Administrator',
  REQUESTER: 'Requester',
  RESOURCE_PROVIDER: 'Resource Provider',
  VOLUNTEER: 'Volunteer',
};

export const PRIORITY_LABELS = {
  CRITICAL: 'Critical',
  HIGH: 'High',
  MEDIUM: 'Medium',
  LOW: 'Low',
};

export const CATEGORY_LABELS = {
  Food: 'Food',
  Water: 'Drinking Water',
  Medicine: 'Medicine',
  Shelter: 'Shelter',
  Transportation: 'Transportation',
  Other: 'Other Assistance',
};

export const CATEGORIES = [
  { value: 'Food' },
  { value: 'Water' },
  { value: 'Medicine' },
  { value: 'Shelter' },
  { value: 'Transportation' },
  { value: 'Other' },
];

export const STATUS_OPTIONS = [
  { value: 'PENDING' },
  { value: 'ACTIVE' },
  { value: 'IN_PROGRESS' },
  { value: 'PARTIALLY_FULFILLED' },
  { value: 'FULFILLED' },
  { value: 'CANCELLED' },
];
