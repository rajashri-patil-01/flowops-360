import React, { useCallback, useEffect, useState } from 'react';
import { BarChart3, CheckCircle2, DollarSign, Package, TrendingUp } from 'lucide-react';
import {
  Area,
  AreaChart,
  Bar,
  BarChart,
  CartesianGrid,
  ResponsiveContainer,
  Tooltip,
  XAxis,
  YAxis,
} from 'recharts';
import { saasApi } from '../api/saasApi';
import { inventoryApi } from '../api/inventoryApi';
import { useOrgCurrency } from '../context/AuthContext';
import { formatCurrency, getCurrencySymbol } from '../utils/currency';
import KpiCard from '../components/KpiCard';
import { CardSkeleton } from '../components/ui/Skeleton';
import { ErrorState } from '../components/ui/EmptyState';

export default function BiAnalyticsDashboardPage() {
  const orgCurrency = useOrgCurrency();
  const [data, setData] = useState(null);
  const [warehouses, setWarehouses] = useState([]);
  const [filters, setFilters] = useState({ startDate: '', endDate: '', warehouseId: '' });
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');

  const load = useCallback(async () => {
    setLoading(true);
    setError('');
    try {
      const [biRes, whRes] = await Promise.all([
        saasApi.getBiDashboard({
          startDate: filters.startDate || undefined,
          endDate: filters.endDate || undefined,
          warehouseId: filters.warehouseId ? Number(filters.warehouseId) : undefined,
        }),
        inventoryApi.listWarehouses({ page: 0, size: 50 }).catch(() => ({ items: [] })),
      ]);
      setData(biRes);
      setWarehouses(whRes.items || []);
    } catch (err) {
      setError(err.message);
    } finally {
      setLoading(false);
    }
  }, [filters]);

  useEffect(() => {
    load();
  }, [load]);

  const trends = data?.monthlyRevenueTrends || [];
  const whChartData = (data?.warehousePerformance || []).map((w) => ({
    name: w.warehouseCode,
    available: Number(w.availableUnits || 0),
    valuation: Number(w.inventoryCostValuation || 0),
  }));

  return (
    <div className="space-y-6 animate-enter">
      <div className="flex flex-wrap items-center justify-between gap-4">
        <div>
          <h1 className="text-2xl font-bold text-navy-900 dark:text-white tracking-tight">Business Analytics</h1>
          <p className="text-sm text-slate-500 dark:text-slate-400">
            Revenue, net sales, warehouse valuation, product performance &amp; payment conversion
          </p>
        </div>

        <div className="flex flex-wrap gap-2 items-center">
          <input
            type="date"
            aria-label="Start Date"
            value={filters.startDate}
            onChange={(e) => setFilters({ ...filters, startDate: e.target.value })}
            className="erp-input w-auto text-sm py-1.5"
          />
          <input
            type="date"
            aria-label="End Date"
            value={filters.endDate}
            onChange={(e) => setFilters({ ...filters, endDate: e.target.value })}
            className="erp-input w-auto text-sm py-1.5"
          />
          <select
            aria-label="Warehouse Filter"
            value={filters.warehouseId}
            onChange={(e) => setFilters({ ...filters, warehouseId: e.target.value })}
            className="erp-input w-auto text-sm py-1.5"
          >
            <option value="">All Warehouses</option>
            {warehouses.map((w) => (
              <option key={w.id} value={w.id}>
                {w.code} — {w.name}
              </option>
            ))}
          </select>
        </div>
      </div>

      {error && <ErrorState message={error} onRetry={load} />}

      {loading ? (
        <CardSkeleton count={4} />
      ) : data ? (
        <>
          <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-4">
            <KpiCard
              title="Total Revenue"
              value={formatCurrency(data.totalRevenue || 0, data.baseCurrency || orgCurrency)}
              subtitle={`Net Sales: ${formatCurrency(data.netSales || 0, data.baseCurrency || orgCurrency)}`}
              icon={DollarSign}
              accent="emerald"
            />
            <KpiCard
              title="Orders Summary"
              value={data.totalOrders}
              subtitle={`Pending: ${data.pendingOrders} | Completed: ${data.completedOrders}`}
              icon={TrendingUp}
              accent="blue"
            />
            <KpiCard
              title="Inventory Valuation"
              value={formatCurrency(data.inventoryValuation || 0, data.baseCurrency || orgCurrency)}
              subtitle={`Low-Stock SKUs: ${data.lowStockProducts}`}
              icon={Package}
              accent={data.lowStockProducts > 0 ? 'rose' : 'blue'}
            />
            <KpiCard
              title="Payment Success Rate"
              value={`${Number(data.paymentSuccessRatePct || 0).toFixed(1)}%`}
              subtitle={`${data.totalPayments} payments | ${data.completedRefundCount} refunds (${formatCurrency(data.totalRefunded || 0, data.baseCurrency || orgCurrency)})`}
              icon={CheckCircle2}
              accent="amber"
            />
          </div>

          <div className="grid grid-cols-1 lg:grid-cols-2 gap-6">
            <div className="erp-card p-5">
              <div className="flex items-center gap-2 mb-4">
                <BarChart3 className="w-4 h-4 text-brand-600 dark:text-brand-400" />
                <h2 className="text-base font-semibold text-navy-900 dark:text-white">Monthly Revenue Trends</h2>
              </div>
              {trends.length === 0 ? (
                <p className="text-sm text-slate-400 dark:text-slate-500">No monthly order data matches the selected filter range.</p>
              ) : (
                <div className="h-64 w-full min-w-0">
                  <ResponsiveContainer width="100%" height={240} minWidth={200}>
                    <AreaChart data={trends}>
                      <defs>
                        <linearGradient id="biRevFill" x1="0" y1="0" x2="0" y2="1">
                          <stop offset="5%" stopColor="#635BFF" stopOpacity={0.28} />
                          <stop offset="95%" stopColor="#635BFF" stopOpacity={0.02} />
                        </linearGradient>
                      </defs>
                      <CartesianGrid strokeDasharray="3 3" stroke="#94A3B8" strokeOpacity={0.22} vertical={false} />
                      <XAxis dataKey="monthYm" tick={{ fontSize: 11, fill: '#94A3B8' }} axisLine={false} tickLine={false} />
                      <YAxis tick={{ fontSize: 11, fill: '#94A3B8' }} axisLine={false} tickLine={false} />
                      <Tooltip />
                      <Area type="monotone" dataKey="revenueAmount" stroke="#635BFF" strokeWidth={2.2} fill="url(#biRevFill)" name={`Revenue (${getCurrencySymbol(data.baseCurrency || orgCurrency).trim()})`} />
                    </AreaChart>
                  </ResponsiveContainer>
                </div>
              )}
            </div>

            <div className="erp-card p-5">
              <div className="flex items-center gap-2 mb-4">
                <Package className="w-4 h-4 text-brand-600 dark:text-brand-400" />
                <h2 className="text-base font-semibold text-navy-900 dark:text-white">Warehouse Inventory Valuation</h2>
              </div>
              {whChartData.length === 0 ? (
                <p className="text-sm text-slate-400 dark:text-slate-500">No warehouse inventory snapshot available.</p>
              ) : (
                <div className="h-64 w-full min-w-0">
                  <ResponsiveContainer width="100%" height={240} minWidth={200}>
                    <BarChart data={whChartData}>
                      <CartesianGrid strokeDasharray="3 3" stroke="#94A3B8" strokeOpacity={0.22} vertical={false} />
                      <XAxis dataKey="name" tick={{ fontSize: 11, fill: '#94A3B8' }} axisLine={false} tickLine={false} />
                      <YAxis tick={{ fontSize: 11, fill: '#94A3B8' }} axisLine={false} tickLine={false} />
                      <Tooltip />
                      <Bar dataKey="valuation" fill="#4F46E5" name={`Valuation (${getCurrencySymbol(data.baseCurrency || orgCurrency).trim()})`} radius={[5, 5, 0, 0]} />
                    </BarChart>
                  </ResponsiveContainer>
                </div>
              )}
            </div>
          </div>

          <div className="grid grid-cols-1 lg:grid-cols-2 gap-6">
            <div className="erp-card overflow-hidden">
              <div className="px-5 py-4 border-b border-slate-200 dark:border-slate-800">
                <h2 className="text-base font-semibold text-navy-900 dark:text-white">Top-Selling Products</h2>
              </div>
              <table className="w-full text-sm text-left">
                <thead className="bg-slate-50/80 dark:bg-slate-900/50 text-[11px] uppercase tracking-wider text-slate-500 dark:text-slate-400 border-b border-slate-200 dark:border-slate-800">
                  <tr>
                    <th className="px-4 py-2.5">SKU</th>
                    <th className="px-4 py-2.5">Product</th>
                    <th className="px-4 py-2.5 text-right">Units</th>
                    <th className="px-4 py-2.5 text-right">Gross Revenue</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-slate-100 dark:divide-slate-800">
                  {(data.topSellingProducts || []).length === 0 ? (
                    <tr><td colSpan={4} className="px-4 py-6 text-center text-slate-400 dark:text-slate-500">No sales yet.</td></tr>
                  ) : (
                    data.topSellingProducts.map((p) => (
                      <tr key={p.productId} className="hover:bg-slate-50/60 dark:hover:bg-slate-800/40">
                        <td className="px-4 py-2.5 font-mono text-xs text-slate-700 dark:text-slate-300">{p.sku}</td>
                        <td className="px-4 py-2.5 font-medium text-navy-900 dark:text-white">{p.productName}</td>
                        <td className="px-4 py-2.5 text-right tabular-nums text-slate-700 dark:text-slate-300">{p.unitsSold}</td>
                        <td className="px-4 py-2.5 text-right font-semibold tabular-nums text-slate-900 dark:text-white">{formatCurrency(p.grossRevenue, data.baseCurrency || orgCurrency)}</td>
                      </tr>
                    ))
                  )}
                </tbody>
              </table>
            </div>

            <div className="erp-card overflow-hidden">
              <div className="px-5 py-4 border-b border-slate-200 dark:border-slate-800">
                <h2 className="text-base font-semibold text-slate-900 dark:text-white">Warehouse Performance &amp; Valuation</h2>
              </div>
              <div className="overflow-x-auto">
                <table className="w-full text-sm text-left">
                  <thead className="bg-slate-50/80 dark:bg-slate-900/50 text-[11px] uppercase tracking-wider text-slate-500 dark:text-slate-400 border-b border-slate-200 dark:border-slate-800">
                    <tr>
                      <th className="px-4 py-2.5">Warehouse</th>
                      <th className="px-4 py-2.5 text-right">Available</th>
                      <th className="px-4 py-2.5 text-right">Low SKUs</th>
                      <th className="px-4 py-2.5 text-right">Valuation</th>
                    </tr>
                  </thead>
                  <tbody className="divide-y divide-slate-100 dark:divide-slate-800">
                    {(data.warehousePerformance || []).length === 0 ? (
                      <tr><td colSpan={4} className="px-4 py-6 text-center text-slate-400 dark:text-slate-500">No warehouses yet.</td></tr>
                    ) : (
                      data.warehousePerformance.map((w) => (
                        <tr key={w.warehouseId} className="hover:bg-slate-50/60 dark:hover:bg-slate-800/40">
                          <td className="px-4 py-2.5 font-medium text-slate-900 dark:text-white">{w.warehouseCode} — {w.warehouseName}</td>
                          <td className="px-4 py-2.5 text-right tabular-nums text-slate-700 dark:text-slate-300">{w.availableUnits}</td>
                          <td className="px-4 py-2.5 text-right tabular-nums text-rose-600 dark:text-rose-400">{w.lowStockSkus}</td>
                          <td className="px-4 py-2.5 text-right font-semibold tabular-nums text-slate-900 dark:text-white">{formatCurrency(w.inventoryCostValuation, data.baseCurrency || orgCurrency)}</td>
                        </tr>
                      ))
                    )}
                  </tbody>
                </table>
              </div>
            </div>
          </div>
        </>
      ) : null}
    </div>
  );
}
