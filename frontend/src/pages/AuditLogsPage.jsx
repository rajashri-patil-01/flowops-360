import React, { useCallback, useEffect, useState } from 'react';
import { Activity, Download } from 'lucide-react';
import { opsApi } from '../api/opsApi';
import { useDebounce } from '../hooks/useDebounce';
import DataTable, { exportRowsToCsv } from '../components/ui/DataTable';
import { ErrorState } from '../components/ui/EmptyState';

export default function AuditLogsPage() {
  const [data, setData] = useState({ items: [], page: 0, totalPages: 0, totalElements: 0 });
  const [filters, setFilters] = useState({ search: '', entityType: '', page: 0 });
  const debouncedSearch = useDebounce(filters.search, 300);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');

  const load = useCallback(async () => {
    setLoading(true);
    setError('');
    try {
      const res = await opsApi.listAuditLogs({
        search: debouncedSearch || undefined,
        entityType: filters.entityType || undefined,
        page: filters.page,
        size: 25,
      });
      setData(res || { items: [], page: 0, totalPages: 0, totalElements: 0 });
    } catch (err) {
      setError(err.message);
    } finally {
      setLoading(false);
    }
  }, [debouncedSearch, filters.entityType, filters.page]);

  useEffect(() => {
    load();
  }, [load]);

  const handleExport = () => {
    exportRowsToCsv(
      'flowops360-audit-logs.csv',
      ['Timestamp', 'Action', 'Entity Type', 'Entity ID', 'Actor User ID', 'Correlation ID'],
      (data.items || []).map((a) => [a.createdAt, a.action, a.entityType, a.entityId, a.actorUserId || '', a.correlationId || ''])
    );
  };

  return (
    <div className="space-y-5 animate-enter">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <h1 className="text-2xl font-bold text-navy-900 dark:text-white flex items-center gap-2 tracking-tight">
            <Activity className="w-6 h-6 text-brand-600 dark:text-brand-400" /> Activity Log
          </h1>
          <p className="text-sm text-slate-500 dark:text-slate-400">
            Tenant-scoped log of catalog, inventory, billing &amp; security events
          </p>
        </div>
        <button
          type="button"
          onClick={handleExport}
          className="erp-btn-secondary text-xs py-2"
        >
          <Download className="w-3.5 h-3.5" /> Export CSV
        </button>
      </div>

      {error && <ErrorState message={error} onRetry={load} />}

      <div className="bg-white dark:bg-navy-900 rounded-xl border border-slate-200 dark:border-slate-800 p-4 shadow-card flex flex-wrap gap-3">
        <input
          type="search"
          aria-label="Search audit events"
          placeholder="Search action or entity ID..."
          value={filters.search}
          onChange={(e) => setFilters({ ...filters, search: e.target.value, page: 0 })}
          className="flex-1 min-w-[220px] px-3 py-2 rounded-lg border border-slate-200 dark:border-slate-700 bg-slate-50 dark:bg-navy-950 text-sm outline-none focus:ring-2 focus:ring-brand-500"
        />
        <select
          aria-label="Filter entity type"
          value={filters.entityType}
          onChange={(e) => setFilters({ ...filters, entityType: e.target.value, page: 0 })}
          className="px-3 py-2 rounded-lg border border-slate-200 dark:border-slate-700 bg-white dark:bg-navy-950 text-sm"
        >
          <option value="">All Entities</option>
          <option value="PRODUCT">PRODUCT</option>
          <option value="ORDER">ORDER</option>
          <option value="PAYMENT">PAYMENT</option>
          <option value="INVOICE">INVOICE</option>
          <option value="INVENTORY">INVENTORY</option>
          <option value="PURCHASE_ORDER">PURCHASE_ORDER</option>
          <option value="USER">USER</option>
        </select>
      </div>

      <DataTable
        loading={loading}
        rows={data.items || []}
        page={data.page}
        totalPages={data.totalPages}
        totalElements={data.totalElements}
        onPageChange={(page) => setFilters((prev) => ({ ...prev, page }))}
        emptyTitle="No audit events found"
        columns={[
          { key: 'createdAt', label: 'Timestamp', render: (a) => <span className="text-xs tabular-nums">{new Date(a.createdAt).toLocaleString()}</span> },
          { key: 'action', label: 'Action', render: (a) => <span className="font-mono text-xs font-semibold text-navy-900 dark:text-white">{a.action}</span> },
          { key: 'entityType', label: 'Entity', render: (a) => <span className="text-xs">{a.entityType} #{a.entityId}</span> },
          { key: 'actorUserId', label: 'Actor', render: (a) => <span className="text-xs text-slate-500">{a.actorUserId ? `User #${a.actorUserId}` : 'System'}</span> },
          { key: 'newValues', label: 'Payload', render: (a) => <span className="font-mono text-[11px] text-slate-500 dark:text-slate-400 truncate max-w-xs block">{a.newValues || '—'}</span> },
        ]}
      />
    </div>
  );
}
