import { useTranslation } from 'react-i18next';
import { Package } from 'lucide-react';

export const Card = ({ children, className = '', hover = false, ...props }) => {
  return (
    <div
      className={`bg-white rounded-xl shadow-sm border border-slate-200 p-5 ${
        hover ? 'hover:shadow-md hover:border-slate-300 transition-all duration-200' : ''
      } ${className}`}
      {...props}
    >
      {children}
    </div>
  );
};

export const Badge = ({ children, variant = 'default', className = '' }) => {
  const variantClasses = {
    default: 'bg-slate-100 text-slate-700',
    primary: 'bg-primary text-white',
    success: 'bg-emerald-100 text-emerald-700',
    warning: 'bg-amber-100 text-amber-700',
    danger: 'bg-red-100 text-red-700',
    info: 'bg-blue-100 text-blue-700',
  };

  return (
    <span className={`inline-flex items-center px-2.5 py-0.5 rounded-full text-xs font-medium ${variantClasses[variant]} ${className}`}>
      {children}
    </span>
  );
};

export const StatusBadge = ({ status }) => {
  const { t } = useTranslation();
  const statusLower = status?.toLowerCase() || '';

  let variant = 'default';
  if (statusLower.includes('critical')) variant = 'danger';
  else if (statusLower.includes('high')) variant = 'warning';
  else if (statusLower.includes('medium')) variant = 'info';
  else if (statusLower.includes('low')) variant = 'default';
  else if (statusLower.includes('pending')) variant = 'warning';
  else if (statusLower.includes('active') || statusLower.includes('verified')) variant = 'success';
  else if (statusLower.includes('fulfilled') || statusLower.includes('completed')) variant = 'success';
  else if (statusLower.includes('rejected') || statusLower.includes('cancelled')) variant = 'danger';
  else if (statusLower.includes('partial')) variant = 'info';

  const label = t(`status.${status?.toUpperCase()}`, { defaultValue: status });

  return (
    <Badge variant={variant}>{label}</Badge>
  );
};

export const EmptyState = ({ icon: Icon, title, description, action }) => {
  return (
    <div className="text-center py-12 px-4">
      <div className="inline-flex items-center justify-center w-16 h-16 rounded-full bg-slate-100 mb-4">
        {Icon && <Icon size={32} className="text-slate-400" />}
      </div>
      <h3 className="text-lg font-medium text-slate-700 mb-2">{title}</h3>
      <p className="text-slate-500 mb-4 max-w-sm mx-auto">{description}</p>
      {action}
    </div>
  );
};

export const LoadingSkeleton = ({ className = '' }) => {
  return (
    <div className={`animate-pulse bg-slate-200 rounded ${className}`}>
      <div className="h-4 bg-slate-200 rounded w-3/4 mb-2"></div>
      <div className="h-4 bg-slate-200 rounded w-1/2"></div>
    </div>
  );
};

export const KpiCard = ({ title, value, subtitle, icon: Icon, color }) => {
  return (
    <Card className="p-5">
      <div className="flex items-start justify-between gap-2">
        <div className="min-w-0">
          <p className="text-sm text-slate-500 font-medium">{title}</p>
          <p className="text-3xl font-bold text-slate-800 mt-1">{value}</p>
          {subtitle && <p className="text-xs text-slate-400 mt-1">{subtitle}</p>}
        </div>
        {Icon && (
          <div className={`p-3 rounded-full flex-shrink-0 ${color || 'bg-slate-100'}`}>
            <Icon size={24} className="text-slate-600" />
          </div>
        )}
      </div>
    </Card>
  );
};

export const PageHeader = ({ title, description, actions }) => {
  return (
    <div className="flex flex-col sm:flex-row sm:items-center sm:justify-between gap-4 mb-6">
      <div>
        <h1 className="text-2xl font-bold text-slate-800">{title}</h1>
        {description && <p className="text-slate-500 mt-1">{description}</p>}
      </div>
      {actions && <div className="flex gap-2">{actions}</div>}
    </div>
  );
};

export const DataTable = ({ columns, data, onRowClick, emptyMessage }) => {
  const { t } = useTranslation();

  if (!data || data.length === 0) {
    return (
      <EmptyState
        icon={Package}
        title={t('common.noData')}
        description={emptyMessage || t('common.noDataFound')}
      />
    );
  }

  return (
    <div className="overflow-x-auto">
      <table className="w-full">
        <thead>
          <tr className="border-b border-slate-200 bg-slate-50">
            {columns.map((col) => (
              <th
                key={col.key}
                className="px-4 py-3 text-left text-sm font-medium text-slate-600"
                style={{ width: col.width }}
              >
                {col.header}
              </th>
            ))}
          </tr>
        </thead>
        <tbody className="divide-y divide-slate-100">
          {data.map((row, index) => (
            <tr
              key={row.id || index}
              className={onRowClick ? 'cursor-pointer hover:bg-slate-50' : ''}
              onClick={() => onRowClick?.(row)}
            >
              {columns.map((col) => (
                <td key={col.key} className="px-4 py-3 text-sm text-slate-700">
                  {col.render ? col.render(row) : row[col.key]}
                </td>
              ))}
            </tr>
          ))}
        </tbody>
      </table>
    </div>
  );
};
