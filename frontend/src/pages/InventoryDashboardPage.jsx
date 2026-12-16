import React, { useCallback, useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { AlertTriangle, ArrowLeftRight, Boxes, Lock, PackagePlus, ShieldAlert } from 'lucide-react';
import { inventoryApi } from '../api/inventoryApi';
import KpiCard from '../components/KpiCard';
import Pagination from '../components/Pagination';
import StatusBadge from '../components/StatusBadge';

export default function InventoryDashboardPage() {
  const [inventoryPage, setInventoryPage] = useState({ items: [], page: 0, totalPages: 0, totalElements: 0 });
  const [warehouses, setWarehouses] = useState([]);
  const [products, setProducts] = useState([]);
  const [alerts, setAlerts] = useState([]);
  const [filters, setFilters] = useState({ warehouseId: '', lowStockOnly: false, search: '', page: 0 });
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [actionMsg, setActionMsg] = useState('');

  const [inbound, setInbound] = useState({ warehouseId: '', productId: '', quantity: 10, reason: '' });
  const [transfer, setTransfer] = useState({ sourceWarehouseId: '', targetWarehouseId: '', productId: '', quantity: 1, reason: '' });
  const [newProduct, setNewProduct] = useState({ sku: '', name: '', costPrice: '20.00', sellingPrice: '45.00', taxRate: '0.10', reorderLevel: 5 });

  const loadData = useCallback(async () => {
    setLoading(true);
    setError('');
    try {
      const [invData, whData, prodData, alertData] = await Promise.all([
        inventoryApi.searchInventory({
          warehouseId: filters.warehouseId || undefined,
          lowStockOnly: filters.lowStockOnly,
          search: filters.search || undefined,
          page: filters.page,
          size: 15,
        }),
        inventoryApi.listWarehouses({ page: 0, size: 100 }),
        inventoryApi.listProducts({ page: 0, size: 100 }),
        inventoryApi.getLowStockAlerts(),
      ]);
      setInventoryPage(invData);
      setWarehouses(whData.items || []);
      setProducts(prodData.items || []);
      setAlerts(alertData || []);
    } catch (err) {
      setError(err.message);
    } finally {
      setLoading(false);
    }
  }, [filters]);

  useEffect(() => {
    loadData();
  }, [loadData]);

  const totals = inventoryPage.items.reduce(
    (acc, item) => ({
      total: acc.total + item.totalStock,
      reserved: acc.reserved + item.reservedStock,
      available: acc.available + item.availableStock,
      damaged: acc.damaged + item.damagedStock,
    }),
    { total: 0, reserved: 0, available: 0, damaged: 0 }
  );

  const handleCreateProduct = async (e) => {
    e.preventDefault();
    setError('');
    setActionMsg('');
    try {
      await inventoryApi.createProduct({
        ...newProduct,
        costPrice: Number(newProduct.costPrice),
        sellingPrice: Number(newProduct.sellingPrice),
        taxRate: Number(newProduct.taxRate),
        reorderLevel: Number(newProduct.reorderLevel),
      });
      setNewProduct({ sku: '', name: '', costPrice: '20.00', sellingPrice: '45.00', taxRate: '0.10', reorderLevel: 5 });
      setActionMsg('Product SKU added to catalog.');
      loadData();
    } catch (err) {
      setError(err.message);
    }
  };

  const handleInbound = async (e) => {
    e.preventDefault();
    setError('');
    setActionMsg('');
    try {
      await inventoryApi.receiveInbound({
        warehouseId: Number(inbound.warehouseId),
        productId: Number(inbound.productId),
        quantity: Number(inbound.quantity),
        reason: inbound.reason || 'Dashboard inbound receipt',
      });
      setActionMsg('Inbound stock received successfully.');
      loadData();
    } catch (err) {
      setError(err.message);
    }
  };

  const handleTransfer = async (e) => {
    e.preventDefault();
    setError('');
    setActionMsg('');
    try {
      await inventoryApi.transferStock({
        sourceWarehouseId: Number(transfer.sourceWarehouseId),
        targetWarehouseId: Number(transfer.targetWarehouseId),
        productId: Number(transfer.productId),
        quantity: Number(transfer.quantity),
        reason: transfer.reason || 'Inter-warehouse rebalance',
      });
      setActionMsg('Stock transferred between warehouses.');
      loadData();
    } catch (err) {
      setError(err.message);
    }
  };

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-4">
        <div>
          <h1 className="text-2xl font-bold tracking-tight text-slate-900 dark:text-white">Inventory Dashboard</h1>
          <p className="text-sm text-slate-500 dark:text-slate-400 mt-0.5">
            Multi-warehouse stock availability, order reservations &amp; reorder alerts
          </p>
        </div>
        <Link
          to="/stock-movements"
          className="erp-btn-secondary text-xs"
        >
          View Movement Ledger
        </Link>
      </div>

      {error && <div className="p-3 rounded-lg bg-rose-50 dark:bg-rose-950/40 border border-rose-200 dark:border-rose-800/60 text-rose-700 dark:text-rose-300 text-sm">{error}</div>}
      {actionMsg && <div className="p-3 rounded-lg bg-emerald-50 dark:bg-emerald-950/40 border border-emerald-200 dark:border-emerald-800/60 text-emerald-700 dark:text-emerald-300 text-sm">{actionMsg}</div>}

      <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-4">
        <KpiCard title="Available Stock" value={totals.available} subtitle="Ready for allocation" icon={Boxes} accent="blue" />
        <KpiCard title="Reserved Stock" value={totals.reserved} subtitle="Held by active orders" icon={Lock} accent="amber" />
        <KpiCard title="Damaged Stock" value={totals.damaged} subtitle="Quarantined / non-sellable" icon={ShieldAlert} accent="rose" />
        <KpiCard title="Low-Stock Alerts" value={alerts.length} subtitle="At or below reorder threshold" icon={AlertTriangle} accent="rose" />
      </div>

      {alerts.length > 0 && (
        <div className="bg-amber-50/90 dark:bg-amber-950/30 border border-amber-200/80 dark:border-amber-800/60 rounded-xl p-4">
          <div className="text-sm font-semibold text-amber-900 dark:text-amber-300 mb-2.5 flex items-center gap-2">
            <AlertTriangle className="w-4 h-4 text-amber-600 dark:text-amber-400" /> Low-Stock Replenishment Alerts ({alerts.length})
          </div>
          <div className="grid grid-cols-1 md:grid-cols-3 gap-2.5 text-xs">
            {alerts.slice(0, 6).map((a) => (
              <Link
                key={a.inventoryId}
                to={`/inventory/${a.warehouseId}/${a.productId}`}
                className="bg-white dark:bg-[#111726] border border-amber-200/90 dark:border-amber-800/60 rounded-lg px-3 py-2 flex items-center justify-between hover:border-amber-400 dark:hover:border-amber-600 transition-colors"
              >
                <span className="font-medium text-slate-900 dark:text-slate-100">{a.sku} @ {a.warehouseCode}</span>
                <span className="text-rose-600 dark:text-rose-400 font-semibold tabular-nums">{a.availableStock} / {a.reorderLevel}</span>
              </Link>
            ))}
          </div>
        </div>
      )}

      {/* Operational Quick Forms */}
      <div className="grid grid-cols-1 lg:grid-cols-3 gap-4">
        <form onSubmit={handleCreateProduct} className="erp-card p-4 space-y-3">
          <div className="text-sm font-semibold text-slate-900 dark:text-white">Quick Add Product SKU</div>
          <div className="grid grid-cols-2 gap-2">
            <input required placeholder="SKU-100" value={newProduct.sku} onChange={(e) => setNewProduct({ ...newProduct, sku: e.target.value })} className="erp-input px-2.5 py-1.5" />
            <input required placeholder="Product Name" value={newProduct.name} onChange={(e) => setNewProduct({ ...newProduct, name: e.target.value })} className="erp-input px-2.5 py-1.5" />
            <input type="number" step="0.01" required placeholder="Cost" value={newProduct.costPrice} onChange={(e) => setNewProduct({ ...newProduct, costPrice: e.target.value })} className="erp-input px-2.5 py-1.5" />
            <input type="number" step="0.01" required placeholder="Price" value={newProduct.sellingPrice} onChange={(e) => setNewProduct({ ...newProduct, sellingPrice: e.target.value })} className="erp-input px-2.5 py-1.5" />
          </div>
          <button type="submit" className="w-full py-2 px-3 rounded-lg bg-slate-900 dark:bg-slate-800 text-white text-xs font-semibold hover:bg-slate-800 dark:hover:bg-slate-700 transition-colors">
            Save Product SKU
          </button>
        </form>

        <form onSubmit={handleInbound} className="erp-card p-4 space-y-3">
          <div className="text-sm font-semibold text-slate-900 dark:text-white flex items-center gap-1.5">
            <PackagePlus className="w-4 h-4 text-blue-600 dark:text-blue-400" /> Receive Inbound Stock
          </div>
          <div className="grid grid-cols-2 gap-2">
            <select required value={inbound.warehouseId} onChange={(e) => setInbound({ ...inbound, warehouseId: e.target.value })} className="erp-input px-2.5 py-1.5">
              <option value="">Select Warehouse</option>
              {warehouses.map((w) => <option key={w.id} value={w.id}>{w.code} — {w.name}</option>)}
            </select>
            <select required value={inbound.productId} onChange={(e) => setInbound({ ...inbound, productId: e.target.value })} className="erp-input px-2.5 py-1.5">
              <option value="">Select SKU</option>
              {products.map((p) => <option key={p.id} value={p.id}>{p.sku} — {p.name}</option>)}
            </select>
            <input type="number" min={1} required value={inbound.quantity} onChange={(e) => setInbound({ ...inbound, quantity: e.target.value })} className="erp-input px-2.5 py-1.5" />
            <input placeholder="PO / Reason" value={inbound.reason} onChange={(e) => setInbound({ ...inbound, reason: e.target.value })} className="erp-input px-2.5 py-1.5" />
          </div>
          <button type="submit" className="erp-btn-primary w-full py-2 text-xs">
            Add Inbound Stock
          </button>
        </form>

        <form onSubmit={handleTransfer} className="erp-card p-4 space-y-3">
          <div className="text-sm font-semibold text-slate-900 dark:text-white flex items-center gap-1.5">
            <ArrowLeftRight className="w-4 h-4 text-blue-600 dark:text-blue-400" /> Inter-Warehouse Transfer
          </div>
          <div className="grid grid-cols-2 gap-2">
            <select required value={transfer.sourceWarehouseId} onChange={(e) => setTransfer({ ...transfer, sourceWarehouseId: e.target.value })} className="erp-input px-2.5 py-1.5">
              <option value="">From Warehouse</option>
              {warehouses.map((w) => <option key={w.id} value={w.id}>{w.code}</option>)}
            </select>
            <select required value={transfer.targetWarehouseId} onChange={(e) => setTransfer({ ...transfer, targetWarehouseId: e.target.value })} className="erp-input px-2.5 py-1.5">
              <option value="">To Warehouse</option>
              {warehouses.map((w) => <option key={w.id} value={w.id}>{w.code}</option>)}
            </select>
            <select required value={transfer.productId} onChange={(e) => setTransfer({ ...transfer, productId: e.target.value })} className="erp-input px-2.5 py-1.5">
              <option value="">Select SKU</option>
              {products.map((p) => <option key={p.id} value={p.id}>{p.sku}</option>)}
            </select>
            <input type="number" min={1} required value={transfer.quantity} onChange={(e) => setTransfer({ ...transfer, quantity: e.target.value })} className="erp-input px-2.5 py-1.5" />
          </div>
          <button type="submit" className="w-full py-2 px-3 rounded-lg bg-slate-900 dark:bg-slate-800 text-white text-xs font-semibold hover:bg-slate-800 dark:hover:bg-slate-700 transition-colors">
            Execute Transfer
          </button>
        </form>
      </div>

      {/* Filters + Inventory Table */}
      <div className="erp-card overflow-hidden">
        <div className="p-4 border-b border-slate-200 dark:border-slate-800 flex flex-wrap items-center gap-3">
          <input
            type="search"
            placeholder="Search SKU, product, or warehouse..."
            value={filters.search}
            onChange={(e) => setFilters({ ...filters, search: e.target.value, page: 0 })}
            className="erp-input flex-1 min-w-[200px]"
          />
          <select
            value={filters.warehouseId}
            onChange={(e) => setFilters({ ...filters, warehouseId: e.target.value, page: 0 })}
            className="erp-input sm:w-56"
          >
            <option value="">All Warehouses</option>
            {warehouses.map((w) => <option key={w.id} value={w.id}>{w.code} — {w.name}</option>)}
          </select>
          <label className="inline-flex items-center gap-2 text-sm text-slate-700 dark:text-slate-300 cursor-pointer">
            <input
              type="checkbox"
              checked={filters.lowStockOnly}
              onChange={(e) => setFilters({ ...filters, lowStockOnly: e.target.checked, page: 0 })}
              className="rounded border-slate-300 dark:border-slate-600 text-blue-600 focus:ring-blue-500"
            />
            Low Stock Only
          </label>
        </div>

        <div className="overflow-x-auto">
          <table className="w-full text-sm text-left">
            <thead className="bg-slate-50/80 dark:bg-slate-900/50 text-slate-500 dark:text-slate-400 text-[11px] uppercase tracking-wider">
              <tr>
                <th className="px-4 py-3">SKU</th>
                <th className="px-4 py-3">Product</th>
                <th className="px-4 py-3">Warehouse</th>
                <th className="px-4 py-3 text-right">Total</th>
                <th className="px-4 py-3 text-right">Reserved</th>
                <th className="px-4 py-3 text-right">Available</th>
                <th className="px-4 py-3 text-right">Damaged</th>
                <th className="px-4 py-3">Status</th>
                <th className="px-4 py-3 text-right">Actions</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-slate-100 dark:divide-slate-800">
              {loading ? (
                <tr><td colSpan={9} className="px-4 py-8 text-center text-slate-500 dark:text-slate-400">Loading inventory...</td></tr>
              ) : inventoryPage.items.length === 0 ? (
                <tr><td colSpan={9} className="px-4 py-8 text-center text-slate-500 dark:text-slate-400">No inventory records match the filters.</td></tr>
              ) : (
                inventoryPage.items.map((item) => (
                  <tr key={item.id} className="hover:bg-slate-50/70 dark:hover:bg-slate-800/40 transition-colors">
                    <td className="px-4 py-3 font-mono font-semibold text-slate-900 dark:text-white">{item.sku}</td>
                    <td className="px-4 py-3 text-slate-700 dark:text-slate-300">{item.productName}</td>
                    <td className="px-4 py-3 text-slate-500 dark:text-slate-400">{item.warehouseCode}</td>
                    <td className="px-4 py-3 text-right tabular-nums text-slate-700 dark:text-slate-300">{item.totalStock}</td>
                    <td className="px-4 py-3 text-right tabular-nums text-amber-600 dark:text-amber-400">{item.reservedStock}</td>
                    <td className="px-4 py-3 text-right tabular-nums font-bold text-slate-900 dark:text-white">{item.availableStock}</td>
                    <td className="px-4 py-3 text-right tabular-nums text-rose-600 dark:text-rose-400">{item.damagedStock}</td>
                    <td className="px-4 py-3">
                      <StatusBadge status={item.lowStock ? 'LOW_STOCK' : 'HEALTHY'} />
                    </td>
                    <td className="px-4 py-3 text-right">
                      <Link
                        to={`/inventory/${item.warehouseId}/${item.productId}`}
                        className="text-blue-600 dark:text-blue-400 hover:underline font-medium text-xs"
                      >
                        Manage Stock
                      </Link>
                    </td>
                  </tr>
                ))
              )}
            </tbody>
          </table>
        </div>

        <Pagination
          page={inventoryPage.page}
          totalPages={inventoryPage.totalPages}
          totalElements={inventoryPage.totalElements}
          onPageChange={(next) => setFilters({ ...filters, page: next })}
        />
      </div>
    </div>
  );
}
