import React, { useCallback, useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { Bell, RefreshCw } from 'lucide-react';
import { workspaceApi } from '../api/workspaceApi';
import StatusBadge from '../components/StatusBadge';
import { CardSkeleton } from '../components/ui/Skeleton';
import { EmptyState, ErrorState } from '../components/ui/EmptyState';

export default function NotificationsPage() {
  const [items, setItems] = useState([]);
  const [filter, setFilter] = useState('ALL');
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');

  const load = useCallback(async () => {
    setLoading(true);
    setError('');
    try {
      const res = await workspaceApi.listNotifications();
      setItems(res || []);
    } catch (err) {
      setError(err.message);
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    load();
  }, [load]);

  const filtered = items.filter((n) => filter === 'ALL' || (n.severity || 'INFO').toUpperCase() === filter);

  return (
    <div className="space-y-5">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <h1 className="text-2xl font-bold text-navy-900 dark:text-white flex items-center gap-2">
            <Bell className="w-6 h-6 text-brand-600" /> Operational Alerts &amp; Notifications
          </h1>
          <p className="text-sm text-slate-500 dark:text-slate-400">
            Real-time low-stock alerts, payment/reconciliation exceptions, and system events
          </p>
        </div>
        <button
          type="button"
          onClick={load}
          className="inline-flex items-center gap-1.5 px-3 py-2 rounded-lg border border-slate-200 dark:border-slate-700 bg-white dark:bg-navy-900 text-xs font-medium hover:bg-slate-50 dark:hover:bg-slate-800"
        >
          <RefreshCw className="w-3.5 h-3.5" /> Refresh
        </button>
      </div>

      {error && <ErrorState message={error} onRetry={load} />}

      <div className="flex flex-wrap gap-2">
        {['ALL', 'WARNING', 'CRITICAL', 'INFO'].map((sev) => (
          <button
            key={sev}
            type="button"
            onClick={() => setFilter(sev)}
            className={`px-3 py-1.5 rounded-lg text-xs font-semibold transition ${
              filter === sev
                ? 'bg-brand-600 text-white'
                : 'bg-white dark:bg-navy-900 border border-slate-200 dark:border-slate-700 text-slate-600 dark:text-slate-300'
            }`}
          >
            {sev}
          </button>
        ))}
      </div>

      {loading ? (
        <CardSkeleton count={4} />
      ) : filtered.length === 0 ? (
        <div className="bg-white dark:bg-navy-900 rounded-xl border border-slate-200 dark:border-slate-800">
          <EmptyState title="No active notifications" description="All inventory, payment, and operational checks are clear." />
        </div>
      ) : (
        <div className="bg-white dark:bg-navy-900 rounded-xl border border-slate-200 dark:border-slate-800 divide-y divide-slate-100 dark:divide-slate-800 shadow-card">
          {filtered.map((n) => (
            <Link
              key={n.id}
              to={n.route || '/dashboard'}
              className="flex flex-wrap items-center justify-between gap-3 px-5 py-4 hover:bg-slate-50 dark:hover:bg-slate-800/50 transition"
            >
              <div>
                <div className="flex items-center gap-2">
                  <span className="font-semibold text-sm text-navy-900 dark:text-white">{n.title}</span>
                  <StatusBadge status={n.severity || 'INFO'} />
                </div>
                <p className="text-xs text-slate-500 dark:text-slate-400 mt-1">{n.detail}</p>
              </div>
              <span className="text-xs text-slate-400">
                {n.timestamp ? new Date(n.timestamp).toLocaleString() : 'Live'}
              </span>
            </Link>
          ))}
        </div>
      )}
    </div>
  );
}
