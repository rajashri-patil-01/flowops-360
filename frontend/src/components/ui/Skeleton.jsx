import React from 'react';

export function TableSkeleton({ rows = 5, columns = 5 }) {
  return (
    <div className="p-4 space-y-3 animate-pulse" aria-busy="true" aria-label="Loading table data">
      {Array.from({ length: rows }).map((_, rIdx) => (
        <div key={rIdx} className="grid gap-3" style={{ gridTemplateColumns: `repeat(${columns}, minmax(0, 1fr))` }}>
          {Array.from({ length: columns }).map((__, cIdx) => (
            <div key={cIdx} className="h-4 bg-slate-200 dark:bg-slate-800 rounded" />
          ))}
        </div>
      ))}
    </div>
  );
}

export function CardSkeleton({ count = 4 }) {
  return (
    <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-4 animate-pulse" aria-busy="true">
      {Array.from({ length: count }).map((_, i) => (
        <div key={i} className="bg-white dark:bg-navy-900 rounded-xl border border-slate-200 dark:border-slate-800 p-5 space-y-3">
          <div className="h-3 w-24 bg-slate-200 dark:bg-slate-800 rounded" />
          <div className="h-7 w-28 bg-slate-200 dark:bg-slate-800 rounded" />
          <div className="h-3 w-36 bg-slate-100 dark:bg-slate-800/70 rounded" />
        </div>
      ))}
    </div>
  );
}
