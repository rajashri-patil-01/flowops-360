import React, { useCallback, useEffect, useState } from 'react';
import { Link, useParams } from 'react-router-dom';
import { ArrowLeft } from 'lucide-react';
import { catalogApi } from '../api/catalogApi';
import { inventoryApi } from '../api/inventoryApi';
import { useOrgCurrency } from '../context/AuthContext';
import { formatCurrency } from '../utils/currency';
import { ErrorState } from '../components/ui/EmptyState';
import StatusBadge from '../components/StatusBadge';

export default function ProductDetailsPage() {
  const { productId } = useParams();
  const orgCurrency = useOrgCurrency();
  const [product, setProduct] = useState(null);
  const [stockRows, setStockRows] = useState([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');

  const load = useCallback(async () => {
    setLoading(true);
    setError('');
    try {
      const [pRes, invRes] = await Promise.all([
        catalogApi.getProduct(productId),
        inventoryApi.listInventory({ productId: Number(productId), page: 0, size: 50 }).catch(() => ({ items: [] })),
      ]);
      setProduct(pRes);
      setStockRows(invRes.items || []);
    } catch (err) {
      setError(err.message);
    } finally {
      setLoading(false);
    }
  }, [productId]);

  useEffect(() => {
    load();
  }, [load]);

  if (loading) return <div className="p-8 text-center text-slate-400 dark:text-slate-500">Loading SKU details...</div>;
  if (error) return <ErrorState message={error} onRetry={load} />;
  if (!product) return null;

  return (
    <div className="space-y-6">
      <div className="flex items-center gap-3">
        <Link to="/products" className="erp-btn-secondary p-2">
          <ArrowLeft className="w-4 h-4" />
        </Link>
        <div>
          <div className="flex items-center gap-2.5">
            <h1 className="text-2xl font-bold tracking-tight text-slate-900 dark:text-white font-mono">{product.sku}</h1>
            <StatusBadge status={product.active ? 'ACTIVE' : 'INACTIVE'} />
          </div>
          <p className="text-sm text-slate-500 dark:text-slate-400">{product.name}</p>
        </div>
      </div>

      <div className="grid grid-cols-1 md:grid-cols-4 gap-4">
        <div className="erp-card p-4">
          <div className="text-xs uppercase tracking-wider text-slate-500 dark:text-slate-400 font-semibold">Cost Price</div>
          <div className="mt-1 text-xl font-bold text-slate-900 dark:text-white tabular-nums">{formatCurrency(product.costPrice, orgCurrency)}</div>
        </div>
        <div className="erp-card p-4">
          <div className="text-xs uppercase tracking-wider text-slate-500 dark:text-slate-400 font-semibold">Selling Price</div>
          <div className="mt-1 text-xl font-bold text-brand-600 dark:text-brand-400 tabular-nums">{formatCurrency(product.sellingPrice, orgCurrency)}</div>
        </div>
        <div className="erp-card p-4">
          <div className="text-xs uppercase tracking-wider text-slate-500 dark:text-slate-400 font-semibold">Tax Rate</div>
          <div className="mt-1 text-xl font-bold text-slate-900 dark:text-white tabular-nums">{(Number(product.taxRate) * 100).toFixed(2)}%</div>
        </div>
        <div className="erp-card p-4">
          <div className="text-xs uppercase tracking-wider text-slate-500 dark:text-slate-400 font-semibold">Default Reorder Level</div>
          <div className="mt-1 text-xl font-bold text-slate-900 dark:text-white tabular-nums">{product.reorderLevel} {product.unitOfMeasure}</div>
        </div>
      </div>

      <div className="erp-card overflow-hidden">
        <div className="px-5 py-4 border-b border-slate-200 dark:border-slate-800">
          <h2 className="text-base font-semibold text-slate-900 dark:text-white">Warehouse Stock Distribution</h2>
        </div>
        <div className="overflow-x-auto">
          <table className="w-full text-sm text-left">
            <thead className="bg-slate-50/80 dark:bg-slate-900/50 text-[11px] uppercase tracking-wider text-slate-500 dark:text-slate-400 border-b border-slate-200 dark:border-slate-800">
              <tr>
                <th className="px-4 py-3">Warehouse</th>
                <th className="px-4 py-3 text-right">On Hand</th>
                <th className="px-4 py-3 text-right">Reserved</th>
                <th className="px-4 py-3 text-right">Available</th>
                <th className="px-4 py-3">Health</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-slate-100 dark:divide-slate-800">
              {stockRows.length === 0 ? (
                <tr><td colSpan={5} className="px-4 py-6 text-center text-slate-400 dark:text-slate-500">No warehouse inventory recorded for this SKU.</td></tr>
              ) : (
                stockRows.map((s) => (
                  <tr key={s.inventoryId} className="hover:bg-slate-50/60 dark:hover:bg-slate-800/40">
                    <td className="px-4 py-3 font-medium text-slate-900 dark:text-white">{s.warehouseCode} — {s.warehouseName}</td>
                    <td className="px-4 py-3 text-right tabular-nums text-slate-700 dark:text-slate-300">{s.onHandQuantity}</td>
                    <td className="px-4 py-3 text-right tabular-nums text-slate-700 dark:text-slate-300">{s.reservedQuantity}</td>
                    <td className="px-4 py-3 text-right font-semibold tabular-nums text-slate-900 dark:text-white">{s.availableStock}</td>
                    <td className="px-4 py-3"><StatusBadge status={s.lowStock ? 'LOW_STOCK' : 'HEALTHY'} /></td>
                  </tr>
                ))
              )}
            </tbody>
          </table>
        </div>
      </div>
    </div>
  );
}
