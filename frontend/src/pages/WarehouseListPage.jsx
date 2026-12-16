import React, { useCallback, useEffect, useState } from 'react';
import { inventoryApi } from '../api/inventoryApi';
import Pagination from '../components/Pagination';
import StatusBadge from '../components/StatusBadge';

export default function WarehouseListPage() {
  const [data, setData] = useState({ items: [], page: 0, totalPages: 0, totalElements: 0 });
  const [search, setSearch] = useState('');
  const [activeFilter, setActiveFilter] = useState('');
  const [page, setPage] = useState(0);
  const [form, setForm] = useState({ code: '', name: '', fulfillmentPriority: 100 });
  const [error, setError] = useState('');
  const [loading, setLoading] = useState(true);

  const loadWarehouses = useCallback(async () => {
    setLoading(true);
    try {
      const res = await inventoryApi.listWarehouses({
        search: search || undefined,
        active: activeFilter === '' ? undefined : activeFilter === 'true',
        page,
        size: 15,
      });
      setData(res);
    } catch (err) {
      setError(err.message);
    } finally {
      setLoading(false);
    }
  }, [search, activeFilter, page]);

  useEffect(() => {
    loadWarehouses();
  }, [loadWarehouses]);

  const handleCreate = async (e) => {
    e.preventDefault();
    setError('');
    try {
      await inventoryApi.createWarehouse({
        code: form.code,
        name: form.name,
        fulfillmentPriority: Number(form.fulfillmentPriority),
      });
      setForm({ code: '', name: '', fulfillmentPriority: 100 });
      loadWarehouses();
    } catch (err) {
      setError(err.message);
    }
  };

  return (
    <div className="space-y-6">
      <div>
        <h1 className="text-2xl font-bold tracking-tight text-slate-900 dark:text-white">Warehouses</h1>
        <p className="text-sm text-slate-500 dark:text-slate-400 mt-0.5">Manage storage hubs and fulfillment allocation priorities</p>
      </div>

      {error && <div className="p-3 rounded-lg bg-rose-50 dark:bg-rose-950/40 border border-rose-200 dark:border-rose-800/60 text-rose-700 dark:text-rose-300 text-sm">{error}</div>}

      <form onSubmit={handleCreate} className="erp-card p-4 grid grid-cols-1 md:grid-cols-4 gap-3 items-end">
        <div>
          <label className="block text-xs font-semibold text-slate-600 dark:text-slate-300 mb-1">Warehouse Code</label>
          <input required placeholder="WH-MUM-01" value={form.code} onChange={(e) => setForm({ ...form, code: e.target.value })} className="erp-input" />
        </div>
        <div>
          <label className="block text-xs font-semibold text-slate-600 dark:text-slate-300 mb-1">Warehouse Name</label>
          <input required placeholder="Mumbai Bhiwandi Hub" value={form.name} onChange={(e) => setForm({ ...form, name: e.target.value })} className="erp-input" />
        </div>
        <div>
          <label className="block text-xs font-semibold text-slate-600 dark:text-slate-300 mb-1">Fulfillment Priority</label>
          <input type="number" min={1} required value={form.fulfillmentPriority} onChange={(e) => setForm({ ...form, fulfillmentPriority: e.target.value })} className="erp-input" />
        </div>
        <button type="submit" className="erp-btn-primary text-sm">
          Add Warehouse
        </button>
      </form>

      <div className="erp-card overflow-hidden">
        <div className="p-4 border-b border-slate-200 dark:border-slate-800 flex flex-wrap gap-3">
          <input
            type="search"
            placeholder="Search by code or name..."
            value={search}
            onChange={(e) => { setSearch(e.target.value); setPage(0); }}
            className="erp-input flex-1 min-w-[200px]"
          />
          <select
            value={activeFilter}
            onChange={(e) => { setActiveFilter(e.target.value); setPage(0); }}
            className="erp-input sm:w-44"
          >
            <option value="">All Statuses</option>
            <option value="true">Active</option>
            <option value="false">Inactive</option>
          </select>
        </div>

        <div className="overflow-x-auto">
          <table className="w-full text-sm text-left">
            <thead className="bg-slate-50/80 dark:bg-slate-900/50 text-slate-500 dark:text-slate-400 text-[11px] uppercase tracking-wider border-b border-slate-200 dark:border-slate-800">
              <tr>
                <th className="px-4 py-3">Code</th>
                <th className="px-4 py-3">Name</th>
                <th className="px-4 py-3 text-right">Priority</th>
                <th className="px-4 py-3">Status</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-slate-100 dark:divide-slate-800">
              {loading ? (
                <tr><td colSpan={4} className="px-4 py-8 text-center text-slate-500 dark:text-slate-400">Loading warehouses...</td></tr>
              ) : data.items.length === 0 ? (
                <tr><td colSpan={4} className="px-4 py-8 text-center text-slate-500 dark:text-slate-400">No warehouses found.</td></tr>
              ) : (
                data.items.map((w) => (
                  <tr key={w.id} className="hover:bg-slate-50/70 dark:hover:bg-slate-800/40 transition-colors">
                    <td className="px-4 py-3 font-mono font-semibold text-slate-900 dark:text-white">{w.code}</td>
                    <td className="px-4 py-3 text-slate-700 dark:text-slate-300">{w.name}</td>
                    <td className="px-4 py-3 text-right tabular-nums text-slate-700 dark:text-slate-300">{w.fulfillmentPriority}</td>
                    <td className="px-4 py-3"><StatusBadge status={w.active ? 'ACTIVE' : 'INACTIVE'} /></td>
                  </tr>
                ))
              )}
            </tbody>
          </table>
        </div>

        <Pagination page={data.page} totalPages={data.totalPages} totalElements={data.totalElements} onPageChange={setPage} />
      </div>
    </div>
  );
}
