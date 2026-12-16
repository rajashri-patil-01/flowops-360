import React, { useCallback, useEffect, useState } from 'react';
import { Link, useParams } from 'react-router-dom';
import { ArrowLeft } from 'lucide-react';
import { inventoryApi } from '../api/inventoryApi';
import KpiCard from '../components/KpiCard';
import StatusBadge from '../components/StatusBadge';

export default function StockDetailsPage() {
  const { warehouseId, productId } = useParams();
  const [stock, setStock] = useState(null);
  const [movements, setMovements] = useState([]);
  const [adjForm, setAdjForm] = useState({ mode: 'SELLABLE_DELTA', quantityDelta: 1, reasonCode: 'CYCLE_COUNT', notes: '', autoApprove: true });
  const [error, setError] = useState('');
  const [success, setSuccess] = useState('');

  const load = useCallback(async () => {
    setError('');
    try {
      const [detail, movRes] = await Promise.all([
        inventoryApi.getStockDetails(warehouseId, productId),
        inventoryApi.searchMovements({ warehouseId, productId, page: 0, size: 10 }),
      ]);
      setStock(detail);
      setMovements(movRes.items || []);
    } catch (err) {
      setError(err.message);
    }
  }, [warehouseId, productId]);

  useEffect(() => {
    load();
  }, [load]);

  const handleAdjust = async (e) => {
    e.preventDefault();
    setError('');
    setSuccess('');
    try {
      await inventoryApi.requestAdjustment({
        warehouseId: Number(warehouseId),
        productId: Number(productId),
        mode: adjForm.mode,
        quantityDelta: Number(adjForm.quantityDelta),
        reasonCode: adjForm.reasonCode,
        notes: adjForm.notes,
        autoApprove: adjForm.autoApprove,
      });
      setSuccess('Stock adjustment processed.');
      load();
    } catch (err) {
      setError(err.message);
    }
  };

  if (!stock && !error) {
    return <div className="p-8 text-center text-slate-500 dark:text-slate-400">Loading stock details...</div>;
  }

  return (
    <div className="space-y-6">
      <div className="flex items-center gap-3">
        <Link to="/inventory" className="erp-btn-secondary p-2">
          <ArrowLeft className="w-4 h-4" />
        </Link>
        <div>
          <h1 className="text-2xl font-bold tracking-tight text-slate-900 dark:text-white">
            {stock ? `${stock.sku} — ${stock.productName}` : 'Stock Details'}
          </h1>
          <p className="text-sm text-slate-500 dark:text-slate-400">
            Warehouse: {stock?.warehouseCode} ({stock?.warehouseName})
          </p>
        </div>
      </div>

      {error && <div className="p-3 rounded-lg bg-rose-50 dark:bg-rose-950/40 border border-rose-200 dark:border-rose-800/60 text-rose-700 dark:text-rose-300 text-sm">{error}</div>}
      {success && <div className="p-3 rounded-lg bg-emerald-50 dark:bg-emerald-950/40 border border-emerald-200 dark:border-emerald-800/60 text-emerald-700 dark:text-emerald-300 text-sm">{success}</div>}

      {stock && (
        <>
          <div className="grid grid-cols-2 md:grid-cols-4 gap-4">
            <KpiCard title="Total Sellable" value={stock.totalStock} subtitle="On-hand units" accent="blue" />
            <KpiCard title="Reserved" value={stock.reservedStock} subtitle="Active order holds" accent="amber" />
            <KpiCard title="Available" value={stock.availableStock} subtitle="Total - Reserved" accent="emerald" />
            <KpiCard title="Damaged" value={stock.damagedStock} subtitle={`Reorder <= ${stock.effectiveReorderLevel}`} accent="rose" />
          </div>

          <form onSubmit={handleAdjust} className="erp-card p-5 space-y-4">
            <div className="flex items-center justify-between">
              <h2 className="text-base font-semibold text-slate-900 dark:text-white">Stock Adjustment &amp; Damage Control</h2>
              <StatusBadge status={stock.lowStock ? 'LOW_STOCK' : 'HEALTHY'} />
            </div>
            <div className="grid grid-cols-1 md:grid-cols-5 gap-3">
              <select value={adjForm.mode} onChange={(e) => setAdjForm({ ...adjForm, mode: e.target.value })} className="erp-input">
                <option value="SELLABLE_DELTA">Sellable Adjustment (+/-)</option>
                <option value="MARK_DAMAGED">Quarantine Damaged</option>
                <option value="WRITE_OFF_DAMAGED">Write-Off Damaged</option>
              </select>
              <input type="number" required value={adjForm.quantityDelta} onChange={(e) => setAdjForm({ ...adjForm, quantityDelta: e.target.value })} className="erp-input" />
              <input required placeholder="Reason code" value={adjForm.reasonCode} onChange={(e) => setAdjForm({ ...adjForm, reasonCode: e.target.value })} className="erp-input" />
              <input placeholder="Audit notes" value={adjForm.notes} onChange={(e) => setAdjForm({ ...adjForm, notes: e.target.value })} className="erp-input" />
              <button type="submit" className="erp-btn-primary text-sm">
                Apply Adjustment
              </button>
            </div>
          </form>

          <div className="erp-card overflow-hidden">
            <div className="px-5 py-3.5 border-b border-slate-200 dark:border-slate-800 font-semibold text-slate-900 dark:text-white text-sm">
              Recent Stock Movements for {stock.sku}
            </div>
            <div className="overflow-x-auto">
              <table className="w-full text-sm text-left">
                <thead className="bg-slate-50/80 dark:bg-slate-900/50 text-slate-500 dark:text-slate-400 text-[11px] uppercase tracking-wider border-b border-slate-200 dark:border-slate-800">
                  <tr>
                    <th className="px-4 py-2.5">Type</th>
                    <th className="px-4 py-2.5 text-right">Delta</th>
                    <th className="px-4 py-2.5 text-right">Available After</th>
                    <th className="px-4 py-2.5">Reason</th>
                    <th className="px-4 py-2.5">Timestamp</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-slate-100 dark:divide-slate-800">
                  {movements.map((m) => (
                    <tr key={m.id} className="hover:bg-slate-50/60 dark:hover:bg-slate-800/40">
                      <td className="px-4 py-2.5 font-medium text-slate-900 dark:text-white">{m.movementType}</td>
                      <td className={`px-4 py-2.5 text-right tabular-nums font-semibold ${m.quantityDelta >= 0 ? 'text-emerald-600 dark:text-emerald-400' : 'text-rose-600 dark:text-rose-400'}`}>
                        {m.quantityDelta > 0 ? `+${m.quantityDelta}` : m.quantityDelta}
                      </td>
                      <td className="px-4 py-2.5 text-right tabular-nums text-slate-700 dark:text-slate-300">{m.balanceAfter}</td>
                      <td className="px-4 py-2.5 text-slate-600 dark:text-slate-300">{m.reason}</td>
                      <td className="px-4 py-2.5 text-xs text-slate-500 dark:text-slate-400">{new Date(m.createdAt).toLocaleString()}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          </div>
        </>
      )}
    </div>
  );
}
