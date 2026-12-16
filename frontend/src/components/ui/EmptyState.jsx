import React from 'react';
import { AlertTriangle, RefreshCw } from 'lucide-react';
import { EmptyBoxSvg } from './BrandIllustrations';

export function EmptyState({ title = 'No records yet', description, action }) {
  return (
    <div className="py-12 px-6 text-center flex flex-col items-center animate-enter">
      <EmptyBoxSvg />
      <h3 className="mt-2 text-sm font-semibold text-navy-900 dark:text-slate-100">{title}</h3>
      {description && <p className="mt-1 text-xs text-slate-500 dark:text-slate-400 max-w-sm">{description}</p>}
      {action && <div className="mt-4">{action}</div>}
    </div>
  );
}

export function ErrorState({ message, onRetry }) {
  return (
    <div
      role="alert"
      className="p-4 rounded-xl bg-rose-50/90 dark:bg-rose-950/40 border border-rose-200 dark:border-rose-900/70 text-rose-800 dark:text-rose-200 text-sm flex flex-wrap items-center justify-between gap-3"
    >
      <div className="flex items-center gap-2.5">
        <AlertTriangle className="w-4 h-4 shrink-0 text-rose-600 dark:text-rose-400" />
        <span>{message || 'Unable to load data right now.'}</span>
      </div>
      {onRetry && (
        <button
          type="button"
          onClick={onRetry}
          className="inline-flex items-center gap-1.5 px-3 py-1.5 rounded-lg bg-white dark:bg-[#161D2F] border border-rose-200 dark:border-rose-800 text-rose-700 dark:text-rose-200 hover:bg-rose-50 dark:hover:bg-rose-900/40 text-xs font-semibold transition"
        >
          <RefreshCw className="w-3.5 h-3.5" /> Retry
        </button>
      )}
    </div>
  );
}
