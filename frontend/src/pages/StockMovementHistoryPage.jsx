import React, { useCallback, useEffect, useState } from 'react';
import { inventoryApi } from '../api/inventoryApi';
import Pagination from '../components/Pagination';

const MOVEMENT_TYPES = [
  'INBOUND',
  'ADJUSTMENT',
  'DAMAGE_QUARANTINE',
  'DAMAGE_WRITE_OFF',
  'TRANSFER_OUT',
  'TRANSFER_IN',
  'RESERVE',
  'RELEASE',
  'DEDUCT',
  'RETURN_RESTOCK',
];

export default function StockMovementHistoryPage() {
  const [data, setData] = useState({ items: [], page: 0, totalPages: 0, totalElements: 0 });
  const [warehouses, setWarehouses] = useState([]);
  const [filters, setFilters] = useState({ warehouseId: '', movementType: '', page: 0 });
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');

  const load = useCallback(async () => {
    setLoading(true);
    setError('');
    try {
      const [movData, whData] = await Promise.all([
        inventoryApi.searchMovements({
          warehouseId: filters.warehouseId || undefined,
          movementType: filters.movementType || undefined,
          page: filters.page,
          size: 20,
        }),
        inventoryApi.listWarehouses({ page: 0, size: 100 }),
      ]);
      setData(movData);
      setWarehouses(whData.items || []);
    } catch (err) {
      setError(err.message);
    } finally {
      setLoading(false);
    }
  }, [filters]);

  useEffect(() => {
    load();
  }, [load]);

  return (
    <div className="space-y-6">
      <div>
        <h1 className="text-2xl font-bold tracking-tight text-slate-900 dark:text-white">Stock Movement History</h1>
        <p className="text-sm text-slate-500 dark:text-slate-400 mt-0.5">Complete ledger of inbound receipts, order reservations, transfers &amp; deductions</p>
      </div>

      {error && <div className="p-3 rounded-lg bg-rose-50 dark:bg-rose-950/40 border border-rose-200 dark:border-rose-800/60 text-rose-700 dark:text-rose-300 text-sm">{error}</div>}

      <div className="erp-card overflow-hidden">
        <div className="p-4 border-b border-slate-200 dark:border-slate-800 flex flex-wrap gap-3">
          <select
            value={filters.warehouseId}
            onChange={(e) => setFilters({ ...filters, warehouseId: e.target.value, page: 0 })}
            className="erp-input sm:w-56"
          >
            <option value="">All Warehouses</option>
            {warehouses.map((w) => <option key={w.id} value={w.id}>{w.code} — {w.name}</option>)}
          </select>

          <select
            value={filters.movementType}
            onChange={(e) => setFilters({ ...filters, movementType: e.target.value, page: 0 })}
            className="erp-input sm:w-56"
          >
            <option value="">All Movement Types</option>
            {MOVEMENT_TYPES.map((type) => <option key={type} value={type}>{type}</option>)}
          </select>
        </div>

        <div className="overflow-x-auto">
          <table className="w-full text-sm text-left">
            <thead className="bg-slate-50/80 dark:bg-slate-900/50 text-slate-500 dark:text-slate-400 text-[11px] uppercase tracking-wider border-b border-slate-200 dark:border-slate-800">
              <tr>
                <th className="px-4 py-3">Timestamp</th>
                <th className="px-4 py-3">Warehouse</th>
                <th className="px-4 py-3">SKU</th>
                <th className="px-4 py-3">Type</th>
                <th className="px-4 py-3 text-right">Delta</th>
                <th className="px-4 py-3 text-right">Available After</th>
                <th className="px-4 py-3">Reference</th>
                <th className="px-4 py-3">Reason</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-slate-100 dark:divide-slate-800">
              {loading ? (
                <tr><td colSpan={8} className="px-4 py-8 text-center text-slate-500 dark:text-slate-400">Loading movement history...</td></tr>
              ) : data.items.length === 0 ? (
                <tr><td colSpan={8} className="px-4 py-8 text-center text-slate-500 dark:text-slate-400">No stock movements recorded yet.</td></tr>
              ) : (
                data.items.map((m) => (
                  <tr key={m.id} className="hover:bg-slate-50/70 dark:hover:bg-slate-800/40 transition-colors">
                    <td className="px-4 py-3 text-xs text-slate-500 dark:text-slate-400">{new Date(m.createdAt).toLocaleString()}</td>
                    <td className="px-4 py-3 font-medium text-slate-800 dark:text-slate-200">{m.warehouseCode}</td>
                    <td className="px-4 py-3 font-mono font-semibold text-slate-900 dark:text-white">{m.sku}</td>
                    <td className="px-4 py-3 text-xs font-semibold text-slate-700 dark:text-slate-300">{m.movementType}</td>
                    <td className={`px-4 py-3 text-right tabular-nums font-bold ${m.quantityDelta >= 0 ? 'text-emerald-600 dark:text-emerald-400' : 'text-rose-600 dark:text-rose-400'}`}>
                      {m.quantityDelta > 0 ? `+${m.quantityDelta}` : m.quantityDelta}
                    </td>
                    <td className="px-4 py-3 text-right tabular-nums text-slate-700 dark:text-slate-300">{m.balanceAfter}</td>
                    <td className="px-4 py-3 text-xs text-slate-500 dark:text-slate-400">{m.referenceType} #{m.referenceId}</td>
                    <td className="px-4 py-3 text-slate-600 dark:text-slate-300">{m.reason}</td>
                  </tr>
                ))
              )}
            </tbody>
          </table>
        </div>

        <Pagination page={data.page} totalPages={data.totalPages} totalElements={data.totalElements} onPageChange={(next) => setFilters({ ...filters, page: next })} />
      </div>
    </div>
  );
}
