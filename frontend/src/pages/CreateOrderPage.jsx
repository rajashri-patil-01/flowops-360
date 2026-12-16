import React, { useEffect, useMemo, useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { ArrowLeft, AlertCircle, CheckCircle2, Plus, Trash2, UserPlus } from 'lucide-react';
import { inventoryApi } from '../api/inventoryApi';
import { orderApi } from '../api/orderApi';
import { workspaceApi } from '../api/workspaceApi';
import { useAuth, useOrgCurrency } from '../context/AuthContext';
import { hasPermission } from '../components/ui/PermissionGate';
import { formatCurrency, getCurrencySymbol } from '../utils/currency';
import { useToast } from '../components/ui/ToastContext';
import Modal from '../components/ui/Modal';

export default function CreateOrderPage() {
  const { user } = useAuth();
  const orgCurrency = useOrgCurrency();
  const navigate = useNavigate();
  const toast = useToast();
  const [customers, setCustomers] = useState([]);
  const [products, setProducts] = useState([]);
  const [warehouses, setWarehouses] = useState([]);
  const [stockIndex, setStockIndex] = useState({}); // key: `${warehouseId}:${productId}` -> availableStock

  const [customerId, setCustomerId] = useState('');
  const [orderDiscountAmount, setOrderDiscountAmount] = useState('0.00');
  const [notes, setNotes] = useState('');
  const [lines, setLines] = useState([{ productId: '', warehouseId: '', quantity: 1, discountAmount: '0.00' }]);
  const [idempotencyKey] = useState(() => (crypto.randomUUID ? crypto.randomUUID() : `ord-${Date.now()}`));

  const [customerModalOpen, setCustomerModalOpen] = useState(false);
  const [newCustomer, setNewCustomer] = useState({ customerCode: '', fullName: '', email: '', companyName: '' });
  const [error, setError] = useState('');
  const [submitting, setSubmitting] = useState(false);

  const loadLookups = async () => {
    try {
      const canReadCustomers = hasPermission(user, ['CUSTOMER:READ']);
      const canReadWarehouses = hasPermission(user, ['WAREHOUSE:READ']);

      if (!canReadCustomers || !canReadWarehouses) {
        const boot = await workspaceApi.getPortalBootstrap();
        const selfCust = boot?.selfCustomer ? [boot.selfCustomer] : [];
        const whItems = boot?.warehouses || [];
        const prodItems = boot?.products || [];
        setCustomers(selfCust);
        setProducts(prodItems);
        setWarehouses(whItems);

        const map = {};
        for (const p of prodItems) {
          for (const ws of p.warehouseStock || []) {
            map[`${ws.warehouseId}:${p.id}`] = Number(ws.availableQuantity ?? 0);
          }
        }
        setStockIndex(map);
        if (!customerId && selfCust.length > 0) {
          setCustomerId(String(selfCust[0].id));
        }
        if (whItems.length === 1) {
          setLines((prev) =>
            prev.map((l) => (l.warehouseId ? l : { ...l, warehouseId: String(whItems[0].id) }))
          );
        }
        return;
      }

      const [custRes, prodRes, whRes, invRes] = await Promise.all([
        orderApi.listCustomers({ page: 0, size: 100 }),
        inventoryApi.listProducts({ page: 0, size: 100 }),
        inventoryApi.listWarehouses({ active: true, page: 0, size: 100 }),
        inventoryApi.searchInventory({ page: 0, size: 200 }).catch(() => ({ items: [] })),
      ]);
      setCustomers(custRes?.items || []);
      setProducts(prodRes?.items || []);
      const whItems = whRes?.items || [];
      setWarehouses(whItems);

      const map = {};
      for (const inv of invRes?.items || []) {
        map[`${inv.warehouseId}:${inv.productId}`] = Number(inv.availableStock ?? 0);
      }
      setStockIndex(map);

      if (!customerId && custRes?.items?.length > 0) {
        setCustomerId(String(custRes.items[0].id));
      }
      if (whItems.length === 1) {
        setLines((prev) =>
          prev.map((l) => (l.warehouseId ? l : { ...l, warehouseId: String(whItems[0].id) }))
        );
      }
    } catch (err) {
      setError(err.message);
    }
  };

  useEffect(() => {
    loadLookups();
  }, []);

  const productMap = useMemo(() => new Map(products.map((p) => [String(p.id), p])), [products]);

  const estimate = useMemo(() => {
    let subtotal = 0;
    let itemDiscount = 0;
    let tax = 0;
    for (const line of lines) {
      const p = productMap.get(String(line.productId));
      if (!p) continue;
      const qty = Math.max(Number(line.quantity) || 0, 0);
      const gross = Number(p.sellingPrice) * qty;
      const disc = Math.min(Math.max(Number(line.discountAmount) || 0, 0), gross);
      const taxable = gross - disc;
      const lineTax = taxable * Number(p.taxRate || 0);
      subtotal += gross;
      itemDiscount += disc;
      tax += lineTax;
    }
    const orderDisc = Math.max(Number(orderDiscountAmount) || 0, 0);
    const total = Math.max(subtotal - itemDiscount - orderDisc + tax, 0);
    return { subtotal, discount: itemDiscount + orderDisc, tax, total };
  }, [lines, orderDiscountAmount, productMap]);

  const handleQuickCustomer = async (e) => {
    e.preventDefault();
    setError('');
    try {
      const created = await orderApi.createCustomer(newCustomer);
      toast.success(`Customer ${created.customerCode} added`);
      setNewCustomer({ customerCode: '', fullName: '', email: '', companyName: '' });
      setCustomerModalOpen(false);
      await loadLookups();
      setCustomerId(String(created.id));
    } catch (err) {
      toast.error(err.message);
    }
  };

  const handleSubmit = async (e) => {
    e.preventDefault();
    setError('');
    setSubmitting(true);
    try {
      const payload = {
        customerId: Number(customerId),
        currency: orgCurrency,
        orderDiscountAmount: Number(orderDiscountAmount || 0),
        notes,
        items: lines.map((l) => ({
          productId: Number(l.productId),
          warehouseId: Number(l.warehouseId),
          quantity: Number(l.quantity),
          discountAmount: Number(l.discountAmount || 0),
        })),
      };
      const created = await orderApi.createOrder(payload, idempotencyKey);
      toast.success(`Order ${created.orderNumber} created`);
      navigate(`/orders/${created.id}`);
    } catch (err) {
      setError(err.message);
      toast.error(err.message);
    } finally {
      setSubmitting(false);
    }
  };

  const updateLine = (idx, field, val) => {
    setLines((prev) => {
      const next = [...prev];
      next[idx] = { ...next[idx], [field]: val };
      return next;
    });
  };

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div className="flex items-center gap-3">
          <Link to="/orders" className="erp-btn-secondary !p-2" aria-label="Back to orders">
            <ArrowLeft className="w-4 h-4" />
          </Link>
          <div>
            <h1 className="text-2xl font-bold text-navy-900 dark:text-white tracking-tight">New order</h1>
            <p className="text-xs text-slate-500 dark:text-slate-400">Select customer, products, and fulfillment warehouses</p>
          </div>
        </div>
        <button type="button" onClick={() => setCustomerModalOpen(true)} className="erp-btn-secondary">
          <UserPlus className="w-3.5 h-3.5" /> New customer
        </button>
      </div>

      {error && (
        <div role="alert" className="p-3.5 rounded-xl bg-rose-50 dark:bg-rose-950/40 border border-rose-200 dark:border-rose-900 text-rose-700 dark:text-rose-200 text-xs font-medium">
          {error}
        </div>
      )}

      <form onSubmit={handleSubmit} className="grid grid-cols-1 lg:grid-cols-3 gap-6 items-start">
        {/* Left Column: Customer & Line Items Builder */}
        <div className="lg:col-span-2 space-y-5">
          <div className="erp-card p-5 space-y-4">
            <h2 className="text-sm font-semibold text-navy-900 dark:text-white">Customer &amp; notes</h2>
            <div className="grid grid-cols-1 sm:grid-cols-2 gap-4">
              <div>
                <label htmlFor="order-customer" className="block text-xs font-medium text-slate-600 dark:text-slate-300 mb-1">
                  Customer *
                </label>
                <select
                  id="order-customer"
                  required
                  value={customerId}
                  onChange={(e) => setCustomerId(e.target.value)}
                  className="erp-input"
                >
                  <option value="">Select customer...</option>
                  {customers.map((c) => (
                    <option key={c.id} value={c.id}>
                      {c.customerCode} — {c.fullName}
                    </option>
                  ))}
                </select>
              </div>
              <div>
                <label htmlFor="order-notes" className="block text-xs font-medium text-slate-600 dark:text-slate-300 mb-1">
                  Order notes
                </label>
                <input
                  id="order-notes"
                  value={notes}
                  onChange={(e) => setNotes(e.target.value)}
                  placeholder="Optional shipping or PO notes"
                  className="erp-input"
                />
              </div>
            </div>
          </div>

          <div className="erp-card p-5 space-y-4">
            <div className="flex items-center justify-between">
              <h2 className="text-sm font-semibold text-navy-900 dark:text-white">Items</h2>
              <button
                type="button"
                onClick={() =>
                  setLines((prev) => [
                    ...prev,
                    { productId: '', warehouseId: warehouses[0]?.id ? String(warehouses[0].id) : '', quantity: 1, discountAmount: '0.00' },
                  ])
                }
                className="inline-flex items-center gap-1 text-xs font-semibold text-brand-600 dark:text-blue-400 hover:underline"
              >
                <Plus className="w-3.5 h-3.5" /> Add item
              </button>
            </div>

            <div className="space-y-3">
              {lines.map((line, idx) => {
                const prod = productMap.get(String(line.productId));
                const qty = Math.max(Number(line.quantity) || 0, 0);
                const stockKey = line.warehouseId && line.productId ? `${line.warehouseId}:${line.productId}` : null;
                const avail = stockKey && stockIndex[stockKey] !== undefined ? stockIndex[stockKey] : null;
                const lineSubtotal = prod ? Math.max(Number(prod.sellingPrice) * qty - Number(line.discountAmount || 0), 0) : 0;
                const overStock = avail !== null && qty > avail;

                return (
                  <div
                    key={idx}
                    className="p-3.5 rounded-xl border border-slate-200/80 dark:border-slate-800 bg-slate-50/70 dark:bg-[#0B0F1A] space-y-2.5"
                  >
                    <div className="grid grid-cols-1 md:grid-cols-12 gap-2.5 items-center">
                      <div className="md:col-span-4">
                        <select
                          required
                          aria-label={`Product for item ${idx + 1}`}
                          value={line.productId}
                          onChange={(e) => updateLine(idx, 'productId', e.target.value)}
                          className="erp-input"
                        >
                          <option value="">Select product...</option>
                          {products.map((p) => (
                            <option key={p.id} value={p.id}>
                              {p.sku} — {p.name} ({formatCurrency(p.sellingPrice, orgCurrency)})
                            </option>
                          ))}
                        </select>
                      </div>

                      <div className="md:col-span-3">
                        <select
                          required
                          aria-label={`Warehouse for item ${idx + 1}`}
                          value={line.warehouseId}
                          onChange={(e) => updateLine(idx, 'warehouseId', e.target.value)}
                          className="erp-input"
                        >
                          <option value="">Warehouse...</option>
                          {warehouses.map((w) => (
                            <option key={w.id} value={w.id}>
                              {w.code} — {w.name}
                            </option>
                          ))}
                        </select>
                      </div>

                      <div className="md:col-span-2">
                        <input
                          type="number"
                          min={1}
                          required
                          aria-label={`Quantity for item ${idx + 1}`}
                          value={line.quantity}
                          onChange={(e) => updateLine(idx, 'quantity', e.target.value)}
                          placeholder="Qty"
                          className="erp-input tabular-nums"
                        />
                      </div>

                      <div className="md:col-span-2">
                        <input
                          type="number"
                          step="0.01"
                          min={0}
                          aria-label={`Discount for item ${idx + 1}`}
                          value={line.discountAmount}
                          onChange={(e) => updateLine(idx, 'discountAmount', e.target.value)}
                          placeholder="Discount"
                          className="erp-input tabular-nums"
                        />
                      </div>

                      <div className="md:col-span-1 flex items-center justify-end gap-2">
                        <button
                          type="button"
                          disabled={lines.length === 1}
                          onClick={() => setLines(lines.filter((_, i) => i !== idx))}
                          aria-label="Remove item"
                          className="p-2 text-slate-400 hover:text-rose-600 disabled:opacity-30 transition"
                        >
                          <Trash2 className="w-4 h-4" />
                        </button>
                      </div>
                    </div>

                    <div className="flex flex-wrap items-center justify-between gap-2 text-xs px-1">
                      <div>
                        {avail !== null ? (
                          overStock ? (
                            <span className="inline-flex items-center gap-1 text-rose-600 dark:text-rose-400 font-medium">
                              <AlertCircle className="w-3.5 h-3.5" /> Only {avail} available in selected warehouse
                            </span>
                          ) : (
                            <span className="inline-flex items-center gap-1 text-emerald-600 dark:text-emerald-400 font-medium">
                              <CheckCircle2 className="w-3.5 h-3.5" /> {avail} available in stock
                            </span>
                          )
                        ) : (
                          <span className="text-slate-400">Select product &amp; warehouse to check live stock</span>
                        )}
                      </div>
                      <span className="font-semibold tabular-nums text-navy-900 dark:text-white">
                        Line: {formatCurrency(lineSubtotal, orgCurrency)}
                      </span>
                    </div>
                  </div>
                );
              })}
            </div>
          </div>
        </div>

        {/* Right Column: Sticky Order Summary */}
        <div className="lg:sticky lg:top-20 erp-card p-5 space-y-4">
          <h2 className="text-sm font-semibold text-navy-900 dark:text-white">Summary</h2>

          <div>
            <label htmlFor="order-discount" className="block text-xs font-medium text-slate-600 dark:text-slate-300 mb-1">
              Order discount ({getCurrencySymbol(orgCurrency).trim()})
            </label>
            <input
              id="order-discount"
              type="number"
              step="0.01"
              min="0"
              value={orderDiscountAmount}
              onChange={(e) => setOrderDiscountAmount(e.target.value)}
              className="erp-input tabular-nums"
            />
          </div>

          <div className="pt-2 space-y-2 text-xs border-t border-slate-100 dark:border-slate-800">
            <div className="flex justify-between text-slate-500 dark:text-slate-400">
              <span>Subtotal</span>
              <span className="tabular-nums font-medium text-navy-900 dark:text-slate-200">{formatCurrency(estimate.subtotal, orgCurrency)}</span>
            </div>
            <div className="flex justify-between text-slate-500 dark:text-slate-400">
              <span>Discounts</span>
              <span className="tabular-nums font-medium text-emerald-600 dark:text-emerald-400">-{formatCurrency(estimate.discount, orgCurrency)}</span>
            </div>
            <div className="flex justify-between text-slate-500 dark:text-slate-400">
              <span>Estimated tax</span>
              <span className="tabular-nums font-medium text-navy-900 dark:text-slate-200">{formatCurrency(estimate.tax, orgCurrency)}</span>
            </div>
            <div className="pt-2 border-t border-slate-200/80 dark:border-slate-800 flex justify-between items-baseline">
              <span className="text-sm font-semibold text-navy-900 dark:text-white">Total ({orgCurrency})</span>
              <span className="text-xl font-bold tabular-nums text-navy-900 dark:text-white">{formatCurrency(estimate.total, orgCurrency)}</span>
            </div>
          </div>

          <button type="submit" disabled={submitting} className="w-full erp-btn-primary py-2.5 text-sm">
            {submitting ? 'Creating order...' : 'Create draft order'}
          </button>
          <p className="text-[11px] text-center text-slate-400">
            Stock is reserved when you confirm the order on the next screen.
          </p>
        </div>
      </form>

      <Modal open={customerModalOpen} title="New customer" onClose={() => setCustomerModalOpen(false)}>
        <form onSubmit={handleQuickCustomer} className="space-y-3 text-sm">
          <div>
            <label className="block text-xs font-medium text-slate-600 dark:text-slate-300 mb-1">Customer code</label>
            <input required placeholder="CUST-102" value={newCustomer.customerCode} onChange={(e) => setNewCustomer({ ...newCustomer, customerCode: e.target.value })} className="erp-input" />
          </div>
          <div>
            <label className="block text-xs font-medium text-slate-600 dark:text-slate-300 mb-1">Full name</label>
            <input required placeholder="Aarav Deshmukh" value={newCustomer.fullName} onChange={(e) => setNewCustomer({ ...newCustomer, fullName: e.target.value })} className="erp-input" />
          </div>
          <div>
            <label className="block text-xs font-medium text-slate-600 dark:text-slate-300 mb-1">Email</label>
            <input type="email" required placeholder="orders@deshmukhtraders.in" value={newCustomer.email} onChange={(e) => setNewCustomer({ ...newCustomer, email: e.target.value })} className="erp-input" />
          </div>
          <div>
            <label className="block text-xs font-medium text-slate-600 dark:text-slate-300 mb-1">Company</label>
            <input placeholder="Optional" value={newCustomer.companyName} onChange={(e) => setNewCustomer({ ...newCustomer, companyName: e.target.value })} className="erp-input" />
          </div>
          <div className="flex justify-end gap-2 pt-2">
            <button type="button" onClick={() => setCustomerModalOpen(false)} className="erp-btn-secondary">Cancel</button>
            <button type="submit" className="erp-btn-primary">Save customer</button>
          </div>
        </form>
      </Modal>
    </div>
  );
}
