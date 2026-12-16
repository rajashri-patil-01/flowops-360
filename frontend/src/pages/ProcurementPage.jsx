import React, { useCallback, useEffect, useState } from 'react';
import { PackageCheck, Plus, ShoppingBag, XCircle } from 'lucide-react';
import { opsApi } from '../api/opsApi';
import { inventoryApi } from '../api/inventoryApi';
import { catalogApi } from '../api/catalogApi';
import { useAuth, useOrgCurrency } from '../context/AuthContext';
import { formatCurrency } from '../utils/currency';
import { useToast } from '../components/ui/ToastContext';
import DataTable from '../components/ui/DataTable';
import Modal from '../components/ui/Modal';
import ConfirmDialog from '../components/ui/ConfirmDialog';
import StatusBadge from '../components/StatusBadge';
import { ErrorState } from '../components/ui/EmptyState';
import { hasPermission } from '../components/ui/PermissionGate';

export default function ProcurementPage() {
  const { user } = useAuth();
  const orgCurrency = useOrgCurrency();
  const toast = useToast();
  const canAdjust = hasPermission(user, ['INVENTORY:ADJUST', 'WAREHOUSE:WRITE']);

  const [data, setData] = useState({ items: [], page: 0, totalPages: 0, totalElements: 0 });
  const [suppliers, setSuppliers] = useState([]);
  const [warehouses, setWarehouses] = useState([]);
  const [products, setProducts] = useState([]);
  const [page, setPage] = useState(0);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');

  const [modalOpen, setModalOpen] = useState(false);
  const [form, setForm] = useState({ supplierId: '', warehouseId: '', productId: '', quantity: '25', unitCost: '', expectedDate: '', notes: '' });
  const [saving, setSaving] = useState(false);
  const [actionTarget, setActionTarget] = useState(null); // { po, type: 'receive'|'cancel' }

  const load = useCallback(async () => {
    setLoading(true);
    setError('');
    try {
      const [poRes, supRes, whRes, prodRes] = await Promise.all([
        opsApi.listPurchaseOrders({ page, size: 15 }),
        opsApi.listSuppliers({ page: 0, size: 50 }).catch(() => ({ items: [] })),
        inventoryApi.listWarehouses({ page: 0, size: 50 }).catch(() => ({ items: [] })),
        catalogApi.listProducts({ page: 0, size: 100 }).catch(() => ({ items: [] })),
      ]);
      setData(poRes || { items: [], page: 0, totalPages: 0, totalElements: 0 });
      setSuppliers(supRes?.items || []);
      setWarehouses(whRes?.items || []);
      setProducts(prodRes?.items || []);
    } catch (err) {
      setError(err.message);
    } finally {
      setLoading(false);
    }
  }, [page]);

  useEffect(() => {
    load();
  }, [load]);

  const handleCreatePo = async (e) => {
    e.preventDefault();
    setSaving(true);
    try {
      await opsApi.createPurchaseOrder({
        supplierId: Number(form.supplierId),
        warehouseId: Number(form.warehouseId),
        productId: Number(form.productId),
        quantity: Number(form.quantity),
        unitCost: form.unitCost ? Number(form.unitCost) : null,
        expectedDate: form.expectedDate || null,
        notes: form.notes.trim() || null,
      });
      toast.success('Purchase Order created');
      setModalOpen(false);
      await load();
    } catch (err) {
      toast.error(err.message);
    } finally {
      setSaving(false);
    }
  };

  const handleConfirmAction = async () => {
    if (!actionTarget) return;
    setSaving(true);
    try {
      if (actionTarget.type === 'receive') {
        await opsApi.receivePurchaseOrder(actionTarget.po.id);
        toast.success(`${actionTarget.po.poNumber} received — stock added to warehouse`);
      } else {
        await opsApi.cancelPurchaseOrder(actionTarget.po.id);
        toast.success(`${actionTarget.po.poNumber} cancelled`);
      }
      setActionTarget(null);
      await load();
    } catch (err) {
      toast.error(err.message);
    } finally {
      setSaving(false);
    }
  };

  return (
    <div className="space-y-5">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <h1 className="text-2xl font-bold text-navy-900 dark:text-white flex items-center gap-2">
            <ShoppingBag className="w-6 h-6 text-brand-600" /> Procurement &amp; Replenishment
          </h1>
          <p className="text-sm text-slate-500 dark:text-slate-400">
            Create supplier purchase orders and receive inbound stock directly into warehouse inventory
          </p>
        </div>
        {canAdjust && (
          <button
            type="button"
            onClick={() => setModalOpen(true)}
            className="erp-btn-primary text-xs py-2"
          >
            <Plus className="w-4 h-4" /> New Purchase Order
          </button>
        )}
      </div>

      {error && <ErrorState message={error} onRetry={load} />}

      <DataTable
        loading={loading}
        rows={data.items || []}
        page={data.page}
        totalPages={data.totalPages}
        totalElements={data.totalElements}
        onPageChange={setPage}
        emptyTitle="No purchase orders issued"
        emptyDescription="Issue a purchase order for an approved supplier to replenish warehouse stock."
        columns={[
          { key: 'poNumber', label: 'PO Number', render: (r) => <span className="font-mono font-semibold text-navy-900 dark:text-white">{r.poNumber}</span> },
          {
            key: 'product',
            label: 'Product & Warehouse',
            render: (r) => (
              <div>
                <div className="font-medium text-navy-900 dark:text-white">{r.productSku} — {r.productName}</div>
                <div className="text-xs text-slate-500 dark:text-slate-400">{r.supplierName} -&gt; {r.warehouseName}</div>
              </div>
            ),
          },
          { key: 'quantity', label: 'Qty', align: 'right', render: (r) => r.quantity },
          { key: 'totalCost', label: 'Total Cost', align: 'right', render: (r) => formatCurrency(r.totalCost || 0, orgCurrency) },
          { key: 'status', label: 'Status', render: (r) => <StatusBadge status={r.status} /> },
          {
            key: 'actions',
            label: 'Actions',
            align: 'right',
            render: (r) => canAdjust && r.status === 'ORDERED' ? (
              <div className="inline-flex items-center gap-2">
                <button
                  type="button"
                  onClick={() => setActionTarget({ po: r, type: 'receive' })}
                  className="inline-flex items-center gap-1 text-xs font-semibold text-emerald-600 dark:text-emerald-400 hover:underline"
                >
                  <PackageCheck className="w-3.5 h-3.5" /> Receive Stock
                </button>
                <button
                  type="button"
                  onClick={() => setActionTarget({ po: r, type: 'cancel' })}
                  className="inline-flex items-center gap-1 text-xs font-semibold text-rose-600 dark:text-rose-400 hover:underline"
                >
                  <XCircle className="w-3.5 h-3.5" /> Cancel
                </button>
              </div>
            ) : (
              <span className="text-xs text-slate-400">{r.receivedAt ? new Date(r.receivedAt).toLocaleDateString() : '—'}</span>
            ),
          },
        ]}
      />

      <Modal open={modalOpen} title="Create Purchase Order" onClose={() => setModalOpen(false)}>
        <form onSubmit={handleCreatePo} className="space-y-3 text-sm">
          <div>
            <label className="block text-xs font-semibold uppercase text-slate-500 mb-1">Supplier</label>
            <select required value={form.supplierId} onChange={(e) => setForm({ ...form, supplierId: e.target.value })} className="w-full px-3 py-2 rounded-lg border border-slate-200 dark:border-slate-700 bg-white dark:bg-navy-950">
              <option value="">Select supplier...</option>
              {suppliers.filter((s) => s.status === 'ACTIVE').map((s) => (
                <option key={s.id} value={s.id}>{s.code} — {s.name}</option>
              ))}
            </select>
          </div>
          <div className="grid grid-cols-2 gap-3">
            <div>
              <label className="block text-xs font-semibold uppercase text-slate-500 mb-1">Target Warehouse</label>
              <select required value={form.warehouseId} onChange={(e) => setForm({ ...form, warehouseId: e.target.value })} className="w-full px-3 py-2 rounded-lg border border-slate-200 dark:border-slate-700 bg-white dark:bg-navy-950">
                <option value="">Select warehouse...</option>
                {warehouses.map((w) => (
                  <option key={w.id} value={w.id}>{w.code} — {w.name}</option>
                ))}
              </select>
            </div>
            <div>
              <label className="block text-xs font-semibold uppercase text-slate-500 mb-1">Product SKU</label>
              <select required value={form.productId} onChange={(e) => setForm({ ...form, productId: e.target.value })} className="w-full px-3 py-2 rounded-lg border border-slate-200 dark:border-slate-700 bg-white dark:bg-navy-950">
                <option value="">Select SKU...</option>
                {products.map((p) => (
                  <option key={p.id} value={p.id}>{p.sku} — {p.name}</option>
                ))}
              </select>
            </div>
          </div>
          <div className="grid grid-cols-3 gap-3">
            <div>
              <label className="block text-xs font-semibold uppercase text-slate-500 mb-1">Quantity</label>
              <input type="number" min="1" required value={form.quantity} onChange={(e) => setForm({ ...form, quantity: e.target.value })} className="w-full px-3 py-2 rounded-lg border border-slate-200 dark:border-slate-700 bg-white dark:bg-navy-950" />
            </div>
            <div>
              <label className="block text-xs font-semibold uppercase text-slate-500 mb-1">Unit Cost</label>
              <input type="number" step="0.01" min="0" placeholder="Auto SKU cost" value={form.unitCost} onChange={(e) => setForm({ ...form, unitCost: e.target.value })} className="w-full px-3 py-2 rounded-lg border border-slate-200 dark:border-slate-700 bg-white dark:bg-navy-950" />
            </div>
            <div>
              <label className="block text-xs font-semibold uppercase text-slate-500 mb-1">Expected Date</label>
              <input type="date" value={form.expectedDate} onChange={(e) => setForm({ ...form, expectedDate: e.target.value })} className="w-full px-3 py-2 rounded-lg border border-slate-200 dark:border-slate-700 bg-white dark:bg-navy-950" />
            </div>
          </div>
          <div>
            <label className="block text-xs font-semibold uppercase text-slate-500 mb-1">Notes</label>
            <input value={form.notes} onChange={(e) => setForm({ ...form, notes: e.target.value })} className="w-full px-3 py-2 rounded-lg border border-slate-200 dark:border-slate-700 bg-white dark:bg-navy-950" />
          </div>
          <div className="flex justify-end gap-2 pt-2">
            <button type="button" onClick={() => setModalOpen(false)} className="px-4 py-2 rounded-lg border border-slate-200 dark:border-slate-700">Cancel</button>
            <button type="submit" disabled={saving} className="px-4 py-2 rounded-lg bg-brand-600 hover:bg-brand-700 text-white font-semibold">
              {saving ? 'Issuing...' : 'Issue Purchase Order'}
            </button>
          </div>
        </form>
      </Modal>

      <ConfirmDialog
        open={Boolean(actionTarget)}
        title={actionTarget?.type === 'receive' ? 'Receive Purchase Order into Stock' : 'Cancel Purchase Order'}
        message={
          actionTarget?.type === 'receive'
            ? `Confirm receipt of ${actionTarget?.po.quantity} unit(s) for ${actionTarget?.po.poNumber}? Available inventory in ${actionTarget?.po.warehouseName} will increase immediately.`
            : `Cancel purchase order ${actionTarget?.po.poNumber}?`
        }
        confirmLabel={actionTarget?.type === 'receive' ? 'Receive & Add Stock' : 'Cancel PO'}
        tone={actionTarget?.type === 'receive' ? 'primary' : 'danger'}
        busy={saving}
        onCancel={() => setActionTarget(null)}
        onConfirm={handleConfirmAction}
      />
    </div>
  );
}
