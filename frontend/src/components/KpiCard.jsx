import React from 'react';
import useCountUp from '../hooks/useCountUp';

export default function KpiCard({ title, value, subtitle, icon: Icon, accent = 'blue', trend }) {
  const isNumeric = typeof value === 'number' && !Number.isNaN(value);
  const animated = useCountUp(isNumeric ? value : 0, { duration: 420 });
  const displayValue = isNumeric ? Math.round(animated) : value;

  const iconStyle = {
    blue: 'bg-indigo-50 text-indigo-600 dark:bg-indigo-950/60 dark:text-indigo-400',
    emerald: 'bg-emerald-50/80 text-emerald-600 dark:bg-emerald-950/50 dark:text-emerald-400',
    amber: 'bg-amber-50/80 text-amber-600 dark:bg-amber-950/50 dark:text-amber-400',
    rose: 'bg-rose-50/80 text-rose-600 dark:bg-rose-950/50 dark:text-rose-400',
    indigo: 'bg-indigo-50/80 text-indigo-600 dark:bg-indigo-950/50 dark:text-indigo-400',
  }[accent] || 'bg-slate-100 text-slate-600 dark:bg-slate-800 dark:text-slate-300';

  return (
    <div className="erp-card-hover p-4 sm:p-5">
      <div className="flex items-start justify-between gap-3">
        <div className="min-w-0">
          <p className="text-xs font-medium text-slate-500 dark:text-slate-400 truncate">{title}</p>
          <p className="mt-1.5 text-2xl font-semibold tracking-tight text-navy-900 dark:text-white tabular-nums truncate">
            {displayValue}
          </p>
          <div className="mt-1 flex items-center gap-2 flex-wrap">
            {trend && (
              <span className="text-[11px] font-semibold px-1.5 py-0.5 rounded bg-slate-100 dark:bg-slate-800 text-slate-700 dark:text-slate-300">
                {trend}
              </span>
            )}
            {subtitle && (
              <p className="text-xs text-slate-400 dark:text-slate-500 truncate">{subtitle}</p>
            )}
          </div>
        </div>
        {Icon && (
          <div className={`p-2 rounded-lg shrink-0 ${iconStyle}`}>
            <Icon className="w-4 h-4" />
          </div>
        )}
      </div>
    </div>
  );
}
