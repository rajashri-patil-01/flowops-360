import React from 'react';

const STATUS_DOTS = {
  DRAFT: { dot: 'bg-slate-400', pill: 'bg-slate-100/90 text-slate-700 dark:bg-slate-800 dark:text-slate-300' },
  CONFIRMED: { dot: 'bg-blue-500', pill: 'bg-blue-50/90 text-blue-700 dark:bg-blue-950/60 dark:text-blue-300' },
  PROCESSING: { dot: 'bg-amber-500', pill: 'bg-amber-50/90 text-amber-700 dark:bg-amber-950/60 dark:text-amber-300' },
  PARTIALLY_SHIPPED: { dot: 'bg-indigo-500', pill: 'bg-indigo-50/90 text-indigo-700 dark:bg-indigo-950/60 dark:text-indigo-300' },
  SHIPPED: { dot: 'bg-sky-500', pill: 'bg-sky-50/90 text-sky-700 dark:bg-sky-950/60 dark:text-sky-300' },
  DELIVERED: { dot: 'bg-emerald-500', pill: 'bg-emerald-50/90 text-emerald-700 dark:bg-emerald-950/60 dark:text-emerald-300' },
  CANCELLED: { dot: 'bg-rose-500', pill: 'bg-rose-50/90 text-rose-700 dark:bg-rose-950/60 dark:text-rose-300' },
  RETURNED: { dot: 'bg-purple-500', pill: 'bg-purple-50/90 text-purple-700 dark:bg-purple-950/60 dark:text-purple-300' },
  ACTIVE: { dot: 'bg-emerald-500', pill: 'bg-emerald-50/90 text-emerald-700 dark:bg-emerald-950/60 dark:text-emerald-300' },
  INACTIVE: { dot: 'bg-slate-400', pill: 'bg-slate-100/90 text-slate-600 dark:bg-slate-800 dark:text-slate-400' },
  DISABLED: { dot: 'bg-rose-500', pill: 'bg-rose-50/90 text-rose-700 dark:bg-rose-950/60 dark:text-rose-300' },
  ORDERED: { dot: 'bg-blue-500', pill: 'bg-blue-50/90 text-blue-700 dark:bg-blue-950/60 dark:text-blue-300' },
  RECEIVED: { dot: 'bg-emerald-500', pill: 'bg-emerald-50/90 text-emerald-700 dark:bg-emerald-950/60 dark:text-emerald-300' },
  LOW_STOCK: { dot: 'bg-rose-500', pill: 'bg-rose-50/90 text-rose-700 dark:bg-rose-950/60 dark:text-rose-300' },
  OUT_OF_STOCK: { dot: 'bg-rose-600', pill: 'bg-rose-100/90 text-rose-800 dark:bg-rose-950/80 dark:text-rose-200' },
  IN_STOCK: { dot: 'bg-emerald-500', pill: 'bg-emerald-50/90 text-emerald-700 dark:bg-emerald-950/60 dark:text-emerald-300' },
  HEALTHY: { dot: 'bg-emerald-500', pill: 'bg-emerald-50/90 text-emerald-700 dark:bg-emerald-950/60 dark:text-emerald-300' },
  APPROVED: { dot: 'bg-emerald-500', pill: 'bg-emerald-50/90 text-emerald-700 dark:bg-emerald-950/60 dark:text-emerald-300' },
  PENDING_APPROVAL: { dot: 'bg-amber-500', pill: 'bg-amber-50/90 text-amber-700 dark:bg-amber-950/60 dark:text-amber-300' },
  REJECTED: { dot: 'bg-rose-500', pill: 'bg-rose-50/90 text-rose-700 dark:bg-rose-950/60 dark:text-rose-300' },
  PENDING: { dot: 'bg-amber-500', pill: 'bg-amber-50/90 text-amber-700 dark:bg-amber-950/60 dark:text-amber-300' },
  SUCCESS: { dot: 'bg-emerald-500', pill: 'bg-emerald-50/90 text-emerald-700 dark:bg-emerald-950/60 dark:text-emerald-300' },
  FAILED: { dot: 'bg-rose-500', pill: 'bg-rose-50/90 text-rose-700 dark:bg-rose-950/60 dark:text-rose-300' },
  REFUNDED: { dot: 'bg-purple-500', pill: 'bg-purple-50/90 text-purple-700 dark:bg-purple-950/60 dark:text-purple-300' },
  PARTIALLY_REFUNDED: { dot: 'bg-indigo-500', pill: 'bg-indigo-50/90 text-indigo-700 dark:bg-indigo-950/60 dark:text-indigo-300' },
  COMPLETED: { dot: 'bg-emerald-500', pill: 'bg-emerald-50/90 text-emerald-700 dark:bg-emerald-950/60 dark:text-emerald-300' },
  PAID: { dot: 'bg-emerald-500', pill: 'bg-emerald-50/90 text-emerald-700 dark:bg-emerald-950/60 dark:text-emerald-300' },
  UNPAID: { dot: 'bg-slate-400', pill: 'bg-slate-100/90 text-slate-700 dark:bg-slate-800 dark:text-slate-300' },
  ISSUED: { dot: 'bg-blue-500', pill: 'bg-blue-50/90 text-blue-700 dark:bg-blue-950/60 dark:text-blue-300' },
  PARTIALLY_CREDITED: { dot: 'bg-indigo-500', pill: 'bg-indigo-50/90 text-indigo-700 dark:bg-indigo-950/60 dark:text-indigo-300' },
  MATCHED: { dot: 'bg-emerald-500', pill: 'bg-emerald-50/90 text-emerald-700 dark:bg-emerald-950/60 dark:text-emerald-300' },
  RESOLVED: { dot: 'bg-sky-500', pill: 'bg-sky-50/90 text-sky-700 dark:bg-sky-950/60 dark:text-sky-300' },
  DUPLICATE: { dot: 'bg-amber-500', pill: 'bg-amber-50/90 text-amber-700 dark:bg-amber-950/60 dark:text-amber-300' },
  AMOUNT_MISMATCH: { dot: 'bg-rose-500', pill: 'bg-rose-50/90 text-rose-700 dark:bg-rose-950/60 dark:text-rose-300' },
  UNMATCHED_EXTERNAL: { dot: 'bg-orange-500', pill: 'bg-orange-50/90 text-orange-700 dark:bg-orange-950/60 dark:text-orange-300' },
  UNMATCHED_INTERNAL: { dot: 'bg-purple-500', pill: 'bg-purple-50/90 text-purple-700 dark:bg-purple-950/60 dark:text-purple-300' },
  TRIALING: { dot: 'bg-sky-500', pill: 'bg-sky-50/90 text-sky-700 dark:bg-sky-950/60 dark:text-sky-300' },
  PAST_DUE: { dot: 'bg-amber-500', pill: 'bg-amber-50/90 text-amber-700 dark:bg-amber-950/60 dark:text-amber-300' },
  EXPIRED: { dot: 'bg-rose-500', pill: 'bg-rose-50/90 text-rose-700 dark:bg-rose-950/60 dark:text-rose-300' },
  OPEN: { dot: 'bg-amber-500', pill: 'bg-amber-50/90 text-amber-700 dark:bg-amber-950/60 dark:text-amber-300' },
  PO_REQUESTED: { dot: 'bg-emerald-500', pill: 'bg-emerald-50/90 text-emerald-700 dark:bg-emerald-950/60 dark:text-emerald-300' },
  DISMISSED: { dot: 'bg-slate-400', pill: 'bg-slate-100/90 text-slate-600 dark:bg-slate-800 dark:text-slate-400' },
  PENDING_REVIEW: { dot: 'bg-amber-500', pill: 'bg-amber-50/90 text-amber-700 dark:bg-amber-950/60 dark:text-amber-300' },
  CONFIRMED_ISSUE: { dot: 'bg-rose-500', pill: 'bg-rose-50/90 text-rose-700 dark:bg-rose-950/60 dark:text-rose-300' },
  REVIEWED_FALSE_POSITIVE: { dot: 'bg-emerald-500', pill: 'bg-emerald-50/90 text-emerald-700 dark:bg-emerald-950/60 dark:text-emerald-300' },
  WARNING: { dot: 'bg-amber-500', pill: 'bg-amber-50/90 text-amber-700 dark:bg-amber-950/60 dark:text-amber-300' },
  CRITICAL: { dot: 'bg-rose-500', pill: 'bg-rose-50/90 text-rose-700 dark:bg-rose-950/60 dark:text-rose-300' },
};

export default function StatusBadge({ status, label }) {
  const normalized = String(status || '').toUpperCase();
  const style = STATUS_DOTS[normalized] || {
    dot: 'bg-slate-400',
    pill: 'bg-slate-100/90 text-slate-700 dark:bg-slate-800 dark:text-slate-300',
  };
  return (
    <span className={`inline-flex items-center gap-1.5 px-2.5 py-0.5 rounded-md text-[11px] font-medium ${style.pill}`}>
      <span className={`w-1.5 h-1.5 rounded-full shrink-0 ${style.dot}`} />
      {label || normalized.replace(/_/g, ' ')}
    </span>
  );
}
