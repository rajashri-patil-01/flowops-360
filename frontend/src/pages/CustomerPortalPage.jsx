import React, { useCallback, useEffect, useMemo, useState } from 'react';
import { Link } from 'react-router-dom';
import {
  CheckCircle2,
  CreditCard,
  Download,
  FileText,
  Package,
  RefreshCw,
  RotateCcw,
  Search,
  ShoppingBag,
  ShoppingCart,
  Store,
  Trash2,
  Truck,
  XCircle,
} from 'lucide-react';
import { workspaceApi } from '../api/workspaceApi';
import { catalogApi } from '../api/catalogApi';
import { orderApi } from '../api/orderApi';
import { financeApi } from '../api/financeApi';
import { useAuth } from '../context/AuthContext';
import { useToast } from '../components/ui/ToastContext';
import { hasPermission } from '../components/ui/PermissionGate';
import StatusBadge from '../components/StatusBadge';
import Modal from '../components/ui/Modal';
import { EmptyState, ErrorState } from '../components/ui/EmptyState';
import { CardSkeleton } from '../components/ui/Skeleton';
import { formatLocalizedCurrency as formatAmount } from '../utils/currency';

const TRACKER_STAGES = [
  { key: 'DRAFT', label: 'Draft' },
  { key: 'CONFIRMED', label: 'Confirmed' },
  { key: 'PROCESSING', label: 'Processing' },
  { key: 'SHIPPED', label: 'Shipped' },
  { key: 'DELIVERED', label: 'Delivered' },
];

const STAGE_INDEX = {
  DRAFT: 0,
  CONFIRMED: 1,
  PROCESSING: 2,
  PARTIALLY_SHIPPED: 2,
  SHIPPED: 3,
  DELIVERED: 4,
};

export default function CustomerPortalPage({ embedded = false }) {
  const { user } = useAuth();
  const toast = useToast();
  const [activeTab, setActiveTab] = useState('shop');
  const [bootstrap, setBootstrap] = useState(null);
  const [categories, setCategories] = useState([]);
  const [orders, setOrders] = useState([]);
  const [invoices, setInvoices] = useState([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');

  const [search, setSearch] = useState('');
  const [categoryFilter, setCategoryFilter] = useState('');
  const [inStockOnly, setInStockOnly] = useState(false);

  const [cart, setCart] = useState([]); // [{ product, warehouseId, warehouseCode, quantity }]
  const [notes, setNotes] = useState('');
  const [placingOrder, setPlacingOrder] = useState(false);
  const [busyOrderId, setBusyOrderId] = useState(null);
  const [returnTarget, setReturnTarget] = useState(null);
  const [returnReason, setReturnReason] = useState('Item mismatch or damaged in transit');

  const canConfirm = hasPermission(user, ['ORDER:CONFIRM']);
  const canCreateOrder = hasPermission(user, ['ORDER:CREATE']);
  const canPay = hasPermission(user, ['PAYMENT:INITIATE']);
  const canCancel = hasPermission(user, ['ORDER:CANCEL']);
  const canRequestReturn = hasPermission(user, ['RETURN:REQUEST', 'RETURN:APPROVE']);

  const loadAll = useCallback(async () => {
    setLoading(true);
    setError('');
    try {
      const boot = await workspaceApi.getPortalBootstrap();
      setBootstrap(boot);

      const tasks = [];
      if (hasPermission(user, ['PRODUCT:READ'])) {
        tasks.push(catalogApi.listCategories().then((r) => setCategories(r || [])).catch(() => setCategories([])));
      }
      if (hasPermission(user, ['ORDER:READ'])) {
        const custFilter =
          (user?.roles || []).includes('CUSTOMER') && boot?.selfCustomer?.id
            ? { customerId: boot.selfCustomer.id, page: 0, size: 30 }
            : { page: 0, size: 30 };
        tasks.push(orderApi.listOrders(custFilter).then((r) => setOrders(r?.items || [])).catch(() => setOrders([])));
      }
      if (hasPermission(user, ['INVOICE:READ'])) {
        tasks.push(financeApi.listInvoices({ page: 0, size: 30 }).then((r) => setInvoices(r?.items || [])).catch(() => setInvoices([])));
      }
      await Promise.all(tasks);
    } catch (err) {
      setError(err.message);
    } finally {
      setLoading(false);
    }
  }, [user]);

  useEffect(() => {
    loadAll();
  }, [loadAll]);

  const orgCurrency = bootstrap?.organization?.baseCurrency || 'INR';

  const filteredProducts = useMemo(() => {
    const items = bootstrap?.products || [];
    return items.filter((p) => {
      if (inStockOnly && p.totalAvailable <= 0) return false;
      if (categoryFilter && String(p.categoryId) !== String(categoryFilter)) return false;
      if (search.trim()) {
        const q = search.trim().toLowerCase();
        const hay = `${p.sku} ${p.name} ${p.description || ''}`.toLowerCase();
        if (!hay.includes(q)) return false;
      }
      return true;
    });
  }, [bootstrap?.products, inStockOnly, categoryFilter, search]);

  const addToCart = (product) => {
    const bestWh = product.warehouseStock?.[0] || bootstrap?.warehouses?.[0];
    if (!bestWh) {
      toast.error('No active warehouse available for fulfillment yet.');
      return;
    }
    setCart((prev) => {
      const existing = prev.find((c) => c.product.id === product.id && c.warehouseId === bestWh.id);
      if (existing) {
        return prev.map((c) =>
          c.product.id === product.id && c.warehouseId === bestWh.id
            ? { ...c, quantity: c.quantity + 1 }
            : c
        );
      }
      return [
        ...prev,
        {
          product,
          warehouseId: bestWh.warehouseId || bestWh.id,
          warehouseCode: bestWh.warehouseCode || bestWh.code,
          quantity: 1,
        },
      ];
    });
    toast.success(`Added ${product.name} to order cart`);
  };

  const updateCartQty = (productId, warehouseId, qty) => {
    const parsed = Math.max(1, Number(qty) || 1);
    setCart((prev) =>
      prev.map((c) =>
        c.product.id === productId && c.warehouseId === warehouseId ? { ...c, quantity: parsed } : c
      )
    );
  };

  const updateCartWarehouse = (productId, oldWhId, newWhId) => {
    const wh = (bootstrap?.warehouses || []).find((w) => String(w.id) === String(newWhId));
    if (!wh) return;
    setCart((prev) =>
      prev.map((c) =>
        c.product.id === productId && c.warehouseId === oldWhId
          ? { ...c, warehouseId: wh.id, warehouseCode: wh.code }
          : c
      )
    );
  };

  const removeFromCart = (productId, warehouseId) => {
    setCart((prev) => prev.filter((c) => !(c.product.id === productId && c.warehouseId === warehouseId)));
  };

  const cartSummary = useMemo(() => {
    let subtotal = 0;
    let tax = 0;
    for (const item of cart) {
      const lineSub = Number(item.product.sellingPrice || 0) * item.quantity;
      const lineTax = lineSub * Number(item.product.taxRate || 0);
      subtotal += lineSub;
      tax += lineTax;
    }
    return { subtotal, tax, total: subtotal + tax };
  }, [cart]);

  const handleCheckout = async () => {
    if (!bootstrap?.selfCustomer?.id) {
      toast.error('Customer profile could not be linked. Contact workspace admin.');
      return;
    }
    if (cart.length === 0) return;
    setPlacingOrder(true);
    try {
      const key = crypto.randomUUID ? crypto.randomUUID() : `portal-${Date.now()}`;
      const payload = {
        customerId: bootstrap.selfCustomer.id,
        currency: orgCurrency,
        orderDiscountAmount: 0,
        notes: notes.trim() || 'Placed via Self-Service Customer Portal',
        items: cart.map((c) => ({
          productId: c.product.id,
          warehouseId: Number(c.warehouseId),
          quantity: Number(c.quantity),
          discountAmount: 0,
        })),
      };
      const created = await orderApi.createOrder(payload, key);
      toast.success(`Order ${created.orderNumber} placed!`);
      setCart([]);
      setNotes('');
      setActiveTab('orders');
      await loadAll();
    } catch (err) {
      toast.error(err.message);
    } finally {
      setPlacingOrder(false);
    }
  };

  const handleConfirmOrder = async (orderId) => {
    setBusyOrderId(orderId);
    try {
      await orderApi.confirmOrder(orderId);
      toast.success('Order confirmed and stock reserved.');
      await loadAll();
    } catch (err) {
      toast.error(err.message);
    } finally {
      setBusyOrderId(null);
    }
  };

  const handlePayOrder = async (order) => {
    setBusyOrderId(order.id);
    try {
      const key = crypto.randomUUID ? crypto.randomUUID() : `pay-${order.id}-${Date.now()}`;
      await financeApi.initiatePayment(
        {
          orderId: order.id,
          paymentMethodType: 'CARD',
          paymentToken: 'tok_visa_sandbox_4242',
          gatewayProvider: 'SANDBOX',
        },
        key
      );
      toast.success(`Payment settled & GST invoice issued for ${order.orderNumber}`);
      await loadAll();
    } catch (err) {
      toast.error(err.message);
    } finally {
      setBusyOrderId(null);
    }
  };

  const handleCancelOrder = async (order) => {
    setBusyOrderId(order.id);
    try {
      await orderApi.cancelOrder(order.id, 'Cancelled from Customer Portal');
      toast.success(`Order ${order.orderNumber} cancelled`);
      await loadAll();
    } catch (err) {
      toast.error(err.message);
    } finally {
      setBusyOrderId(null);
    }
  };

  const handleSubmitReturn = async (e) => {
    e.preventDefault();
    if (!returnTarget) return;
    setBusyOrderId(returnTarget.id);
    try {
      await workspaceApi.requestOrderReturn(returnTarget.id, returnReason);
      toast.success(`Return requested for ${returnTarget.orderNumber}`);
      setReturnTarget(null);
      await loadAll();
    } catch (err) {
      toast.error(err.message);
    } finally {
      setBusyOrderId(null);
    }
  };

  const handleDownloadPdf = async (invoice) => {
    try {
      const blob = await financeApi.downloadInvoicePdf(invoice.id);
      const url = URL.createObjectURL(blob);
      const a = document.createElement('a');
      a.href = url;
      a.download = `${invoice.invoiceNumber || `invoice-${invoice.id}`}.pdf`;
      a.click();
      URL.revokeObjectURL(url);
    } catch (err) {
      toast.error(err.message);
    }
  };

  return (
    <div className="space-y-6 animate-enter">
      {/* Header Banner */}
      <div className="erp-card p-5 sm:p-6 flex flex-wrap items-center justify-between gap-4">
        <div className="flex items-start gap-3.5">
          <div className="w-11 h-11 rounded-xl bg-indigo-50 dark:bg-indigo-950/60 text-brand-600 dark:text-brand-400 flex items-center justify-center shrink-0">
            <Store className="w-5 h-5" />
          </div>
          <div>
            <div className="flex flex-wrap items-center gap-2">
              <h1 className="text-2xl font-bold text-navy-900 dark:text-white tracking-tight">
                {embedded ? 'Self-Service Customer Workspace' : 'Storefront & Customer Portal'}
              </h1>
              {bootstrap?.organization?.name && (
                <span className="px-2 py-0.5 rounded-full text-[11px] font-medium bg-indigo-50 dark:bg-indigo-950/70 text-brand-700 dark:text-brand-300 border border-indigo-200 dark:border-indigo-800/70">
                  {bootstrap.organization.name} ({orgCurrency})
                </span>
              )}
            </div>
            <p className="text-sm text-slate-500 dark:text-slate-400 mt-0.5">
              Browse live warehouse stock, place orders, track shipments, pay online &amp; download GST invoices.
            </p>
          </div>
        </div>

        <div className="flex items-center gap-2">
          <button type="button" onClick={loadAll} className="erp-btn-secondary text-xs py-2">
            <RefreshCw className="w-3.5 h-3.5" /> Refresh
          </button>
          <button
            type="button"
            onClick={() => setActiveTab('shop')}
            className={`px-3 py-2 rounded-lg text-xs font-semibold inline-flex items-center gap-1.5 transition ${
              activeTab === 'shop'
                ? 'bg-brand-600 text-white shadow-sm'
                : 'border border-slate-200 dark:border-slate-700 text-slate-600 dark:text-slate-300'
            }`}
          >
            <ShoppingCart className="w-3.5 h-3.5" />
            Cart ({cart.reduce((s, c) => s + c.quantity, 0)})
          </button>
        </div>
      </div>

      {/* Unified Summary Strip */}
      <div className="erp-card overflow-hidden">
        <div className="grid grid-cols-2 lg:grid-cols-4 divide-y lg:divide-y-0 lg:divide-x divide-slate-200/80 dark:divide-slate-800">
          <div className="p-4 sm:p-5">
            <div className="text-xs font-medium text-slate-500 dark:text-slate-400">Available Products</div>
            <div className="mt-1 text-2xl font-semibold text-navy-900 dark:text-white tabular-nums">
              {bootstrap?.products?.length || 0}
            </div>
            <div className="text-xs text-slate-400 mt-0.5">Across {bootstrap?.warehouses?.length || 0} warehouses</div>
          </div>
          <div className="p-4 sm:p-5">
            <div className="text-xs font-medium text-slate-500 dark:text-slate-400">My Orders</div>
            <div className="mt-1 text-2xl font-semibold text-navy-900 dark:text-white tabular-nums">
              {orders.length}
            </div>
            <div className="text-xs text-slate-400 mt-0.5">
              {orders.filter((o) => o.status !== 'DELIVERED' && o.status !== 'CANCELLED').length} active
            </div>
          </div>
          <div className="p-4 sm:p-5">
            <div className="text-xs font-medium text-slate-500 dark:text-slate-400">GST Invoices</div>
            <div className="mt-1 text-2xl font-semibold text-navy-900 dark:text-white tabular-nums">
              {invoices.length}
            </div>
            <div className="text-xs text-slate-400 mt-0.5">Ready for PDF download</div>
          </div>
          <div className="p-4 sm:p-5">
            <div className="text-xs font-medium text-slate-500 dark:text-slate-400">Account Profile</div>
            <div className="mt-1 text-sm font-semibold text-navy-900 dark:text-white truncate">
              {bootstrap?.selfCustomer?.fullName || user?.fullName || user?.email}
            </div>
            <div className="text-xs font-mono text-slate-400 mt-0.5 truncate">
              {bootstrap?.selfCustomer?.customerCode || 'SELF-PORTAL'}
            </div>
          </div>
        </div>
      </div>

      {/* Unified Tab Switcher */}
      <div className="flex flex-wrap items-center gap-2 border-b border-slate-200 dark:border-slate-800 pb-1">
        {[
          { id: 'shop', label: 'Catalog & Order Cart', icon: ShoppingBag },
          { id: 'orders', label: `Orders & Tracking (${orders.length})`, icon: Truck },
          { id: 'invoices', label: `Invoices & Payments (${invoices.length})`, icon: FileText },
        ].map((t) => {
          const Icon = t.icon;
          const active = activeTab === t.id;
          return (
            <button
              key={t.id}
              type="button"
              onClick={() => setActiveTab(t.id)}
              className={`inline-flex items-center gap-2 px-4 py-2 text-sm font-medium border-b-2 -mb-[5px] transition ${
                active
                  ? 'border-brand-600 text-brand-600 dark:text-brand-400 font-semibold'
                  : 'border-transparent text-slate-500 hover:text-navy-900 dark:hover:text-white'
              }`}
            >
              <Icon className="w-4 h-4" />
              {t.label}
            </button>
          );
        })}
      </div>

      {error && <ErrorState message={error} onRetry={loadAll} />}
      {loading && <CardSkeleton count={4} />}

      {/* TAB 1: Catalog + Checkout Cart */}
      {!loading && activeTab === 'shop' && (
        <div className="grid grid-cols-1 lg:grid-cols-3 gap-6 items-start">
          <div className="lg:col-span-2 space-y-4">
            <div className="erp-card p-3.5 flex flex-wrap gap-3 items-center">
              <div className="relative flex-1 min-w-[200px]">
                <Search className="w-4 h-4 text-slate-400 absolute left-3 top-2.5" />
                <input
                  type="search"
                  value={search}
                  onChange={(e) => setSearch(e.target.value)}
                  placeholder="Search SKU or product name..."
                  className="erp-input pl-9"
                />
              </div>
              <select
                value={categoryFilter}
                onChange={(e) => setCategoryFilter(e.target.value)}
                className="erp-input w-auto min-w-[150px]"
              >
                <option value="">All Categories</option>
                {categories.map((c) => (
                  <option key={c.id} value={c.id}>
                    {c.name}
                  </option>
                ))}
              </select>
              <label className="inline-flex items-center gap-2 text-xs font-medium text-slate-600 dark:text-slate-300 cursor-pointer">
                <input
                  type="checkbox"
                  checked={inStockOnly}
                  onChange={(e) => setInStockOnly(e.target.checked)}
                  className="rounded border-slate-300 dark:border-slate-700 text-brand-600"
                />
                In stock only
              </label>
            </div>

            {filteredProducts.length === 0 ? (
              <EmptyState
                title="No products available"
                description="Products added by your organization with active stock will appear here."
              />
            ) : (
              <div className="grid grid-cols-1 sm:grid-cols-2 gap-4">
                {filteredProducts.map((p) => {
                  const available = Number(p.totalAvailable || 0);
                  return (
                    <div key={p.id} className="erp-card-hover p-4 flex flex-col justify-between gap-3">
                      <div>
                        <div className="flex items-start justify-between gap-2">
                          <span className="font-mono text-[11px] font-semibold px-2 py-0.5 rounded bg-slate-100 dark:bg-slate-800 text-slate-700 dark:text-slate-300">
                            {p.sku}
                          </span>
                          <span
                            className={`text-[11px] font-semibold px-2 py-0.5 rounded-full ${
                              available > 0
                                ? 'bg-emerald-50 text-emerald-700 dark:bg-emerald-950/60 dark:text-emerald-300'
                                : 'bg-rose-50 text-rose-700 dark:bg-rose-950/60 dark:text-rose-300'
                            }`}
                          >
                            {available > 0 ? `${available} available` : 'Out of stock'}
                          </span>
                        </div>
                        <h3 className="mt-2.5 font-semibold text-navy-900 dark:text-white text-base leading-snug">
                          {p.name}
                        </h3>
                        {p.description && (
                          <p className="mt-1 text-xs text-slate-500 dark:text-slate-400 line-clamp-2">
                            {p.description}
                          </p>
                        )}
                      </div>

                      <div className="pt-3 border-t border-slate-100 dark:border-slate-800 flex items-center justify-between gap-3">
                        <div>
                          <div className="text-lg font-bold text-navy-900 dark:text-white tabular-nums">
                            {formatAmount(p.sellingPrice, orgCurrency)}
                          </div>
                          <div className="text-[11px] text-slate-400">
                            GST / Tax {(Number(p.taxRate || 0) * 100).toFixed(0)}% • per {p.unitOfMeasure || 'UNIT'}
                          </div>
                        </div>
                        {canCreateOrder && (
                          <button
                            type="button"
                            disabled={available <= 0 && (bootstrap?.warehouses || []).length === 0}
                            onClick={() => addToCart(p)}
                            className="erp-btn-primary text-xs py-2 px-3 disabled:opacity-40"
                          >
                            + Add
                          </button>
                        )}
                      </div>
                    </div>
                  );
                })}
              </div>
            )}
          </div>

          {/* Right Cart Sidebar */}
          <div className="erp-card p-5 space-y-4 lg:sticky lg:top-20">
            <div className="flex items-center justify-between border-b border-slate-200 dark:border-slate-800 pb-3">
              <h2 className="font-semibold text-navy-900 dark:text-white flex items-center gap-2 text-sm">
                <ShoppingCart className="w-4 h-4 text-brand-600 dark:text-brand-400" />
                Order Cart
              </h2>
              <span className="text-xs font-mono text-slate-400">{cart.length} items</span>
            </div>

            {cart.length === 0 ? (
              <div className="py-8 text-center text-xs text-slate-400 dark:text-slate-500">
                <Package className="w-8 h-8 mx-auto mb-2 opacity-40" />
                Add items from the catalog to build an order.
              </div>
            ) : (
              <div className="space-y-3">
                {cart.map((c) => (
                  <div
                    key={`${c.product.id}-${c.warehouseId}`}
                    className="p-3 rounded-xl bg-slate-50 dark:bg-slate-900/50 border border-slate-200/80 dark:border-slate-800 space-y-2"
                  >
                    <div className="flex items-start justify-between gap-2">
                      <div className="min-w-0">
                        <div className="text-xs font-semibold text-navy-900 dark:text-white truncate">
                          {c.product.name}
                        </div>
                        <div className="text-[11px] font-mono text-slate-400">
                          {c.product.sku} • {formatAmount(c.product.sellingPrice, orgCurrency)}
                        </div>
                      </div>
                      <button
                        type="button"
                        onClick={() => removeFromCart(c.product.id, c.warehouseId)}
                        aria-label="Remove item"
                        className="p-1 text-slate-400 hover:text-rose-500 transition"
                      >
                        <Trash2 className="w-3.5 h-3.5" />
                      </button>
                    </div>
                    <div className="grid grid-cols-2 gap-2">
                      <select
                        value={c.warehouseId}
                        onChange={(e) => updateCartWarehouse(c.product.id, c.warehouseId, e.target.value)}
                        className="erp-input text-xs py-1"
                      >
                        {(bootstrap?.warehouses || []).map((w) => (
                          <option key={w.id} value={w.id}>
                            {w.code}
                          </option>
                        ))}
                      </select>
                      <input
                        type="number"
                        min={1}
                        value={c.quantity}
                        onChange={(e) => updateCartQty(c.product.id, c.warehouseId, e.target.value)}
                        className="erp-input text-xs py-1 tabular-nums"
                      />
                    </div>
                  </div>
                ))}

                <div>
                  <label className="block text-xs font-medium text-slate-600 dark:text-slate-300 mb-1">
                    Delivery / PO Notes
                  </label>
                  <input
                    value={notes}
                    onChange={(e) => setNotes(e.target.value)}
                    placeholder="Delivery window or GST instructions"
                    className="erp-input text-xs"
                  />
                </div>

                <div className="pt-3 border-t border-slate-200 dark:border-slate-800 space-y-1.5 text-xs">
                  <div className="flex justify-between text-slate-500 dark:text-slate-400">
                    <span>Subtotal</span>
                    <span className="tabular-nums">{formatAmount(cartSummary.subtotal, orgCurrency)}</span>
                  </div>
                  <div className="flex justify-between text-slate-500 dark:text-slate-400">
                    <span>Estimated Tax / GST</span>
                    <span className="tabular-nums">{formatAmount(cartSummary.tax, orgCurrency)}</span>
                  </div>
                  <div className="flex justify-between text-sm font-bold text-navy-900 dark:text-white pt-1.5 border-t border-slate-200 dark:border-slate-800">
                    <span>Total Payable</span>
                    <span className="tabular-nums">{formatAmount(cartSummary.total, orgCurrency)}</span>
                  </div>
                </div>

                <button
                  type="button"
                  disabled={placingOrder}
                  onClick={handleCheckout}
                  className="w-full erp-btn-primary justify-center py-2.5 text-sm"
                >
                  {placingOrder ? 'Submitting order...' : 'Place Order'}
                </button>
              </div>
            )}
          </div>
        </div>
      )}

      {/* TAB 2: Orders + Tracking + Pay + Return */}
      {!loading && activeTab === 'orders' && (
        <div className="space-y-4">
          {orders.length === 0 ? (
            <EmptyState
              title="No orders placed yet"
              description="Switch to Catalog & Order Cart to create your first order."
            />
          ) : (
            orders.map((o) => {
              const stepIdx = STAGE_INDEX[o.status] ?? 0;
              const isTerminal = o.status === 'CANCELLED' || o.status === 'RETURNED';
              const pct = isTerminal ? 100 : (stepIdx / (TRACKER_STAGES.length - 1)) * 100;
              return (
                <div key={o.id} className="erp-card p-5 space-y-4">
                  <div className="flex flex-wrap items-center justify-between gap-3">
                    <div>
                      <div className="flex items-center gap-2.5">
                        <Link
                          to={`/orders/${o.id}`}
                          className="font-mono font-bold text-base text-brand-600 dark:text-brand-400 hover:underline"
                        >
                          {o.orderNumber}
                        </Link>
                        <StatusBadge status={o.status} />
                      </div>
                      <p className="text-xs text-slate-500 dark:text-slate-400 mt-0.5">
                        Total: <span className="font-semibold text-navy-900 dark:text-white">{formatAmount(o.totalAmount, o.currency)}</span>
                        {o.customerName ? ` • ${o.customerName}` : ''}
                      </p>
                    </div>

                    <div className="flex flex-wrap items-center gap-2">
                      {canConfirm && o.status === 'DRAFT' && (
                        <button
                          type="button"
                          disabled={busyOrderId === o.id}
                          onClick={() => handleConfirmOrder(o.id)}
                          className="erp-btn-primary text-xs py-1.5 px-3"
                        >
                          <CheckCircle2 className="w-3.5 h-3.5" /> Confirm &amp; Reserve
                        </button>
                      )}
                      {canPay && o.status === 'CONFIRMED' && (
                        <button
                          type="button"
                          disabled={busyOrderId === o.id}
                          onClick={() => handlePayOrder(o)}
                          className="px-3 py-1.5 rounded-lg bg-emerald-600 hover:bg-emerald-700 text-white text-xs font-semibold inline-flex items-center gap-1.5 transition"
                        >
                          <CreditCard className="w-3.5 h-3.5" /> Pay Now (Sandbox)
                        </button>
                      )}
                      {canCancel && (o.status === 'DRAFT' || o.status === 'CONFIRMED' || o.status === 'PROCESSING') && (
                        <button
                          type="button"
                          disabled={busyOrderId === o.id}
                          onClick={() => handleCancelOrder(o)}
                          className="px-3 py-1.5 rounded-lg border border-rose-200 dark:border-rose-800/70 text-rose-600 dark:text-rose-400 hover:bg-rose-50 dark:hover:bg-rose-950/40 text-xs font-semibold inline-flex items-center gap-1.5 transition"
                        >
                          <XCircle className="w-3.5 h-3.5" /> Cancel
                        </button>
                      )}
                      {canRequestReturn && o.status === 'DELIVERED' && (
                        <button
                          type="button"
                          onClick={() => setReturnTarget(o)}
                          className="erp-btn-secondary text-xs py-1.5 px-3"
                        >
                          <RotateCcw className="w-3.5 h-3.5" /> Request Return
                        </button>
                      )}
                      <Link to={`/orders/${o.id}`} className="erp-btn-secondary text-xs py-1.5 px-3">
                        Details
                      </Link>
                    </div>
                  </div>

                  {/* Embedded Progress Rail */}
                  <div>
                    <div className="h-1.5 w-full rounded-full bg-slate-100 dark:bg-slate-800 overflow-hidden">
                      <div
                        className={`h-full rounded-full transition-all duration-500 ${
                          isTerminal ? 'bg-rose-500' : 'bg-brand-600'
                        }`}
                        style={{ width: `${pct}%` }}
                      />
                    </div>
                    <div className="mt-2 flex justify-between text-[11px] text-slate-400">
                      {TRACKER_STAGES.map((st, idx) => (
                        <span
                          key={st.key}
                          className={
                            !isTerminal && idx <= stepIdx
                              ? 'text-navy-900 dark:text-white font-medium'
                              : ''
                          }
                        >
                          {st.label}
                        </span>
                      ))}
                    </div>
                  </div>
                </div>
              );
            })
          )}
        </div>
      )}

      {/* TAB 3: Invoices & PDFs */}
      {!loading && activeTab === 'invoices' && (
        <div className="erp-card overflow-hidden">
          {invoices.length === 0 ? (
            <EmptyState
              title="No GST invoices yet"
              description="Invoices are automatically issued as soon as a payment succeeds."
            />
          ) : (
            <div className="overflow-x-auto">
              <table className="w-full text-sm text-left">
                <thead className="bg-slate-50/80 dark:bg-slate-900/50 text-[11px] uppercase tracking-wider text-slate-500 dark:text-slate-400 border-b border-slate-200 dark:border-slate-800">
                  <tr>
                    <th className="px-4 py-3">Invoice #</th>
                    <th className="px-4 py-3">Status</th>
                    <th className="px-4 py-3 text-right">Amount</th>
                    <th className="px-4 py-3 text-right">Actions</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-slate-100 dark:divide-slate-800">
                  {invoices.map((inv) => (
                    <tr key={inv.id} className="hover:bg-slate-50/60 dark:hover:bg-slate-800/40">
                      <td className="px-4 py-3 font-mono font-semibold text-navy-900 dark:text-white">
                        <Link to={`/invoices/${inv.id}`} className="hover:underline">
                          {inv.invoiceNumber}
                        </Link>
                      </td>
                      <td className="px-4 py-3"><StatusBadge status={inv.status} /></td>
                      <td className="px-4 py-3 text-right font-semibold tabular-nums text-navy-900 dark:text-white">
                        {formatAmount(inv.totalAmount, inv.currency)}
                      </td>
                      <td className="px-4 py-3 text-right">
                        <button
                          type="button"
                          onClick={() => handleDownloadPdf(inv)}
                          className="erp-btn-secondary text-xs py-1 px-2.5"
                        >
                          <Download className="w-3.5 h-3.5" /> PDF
                        </button>
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          )}
        </div>
      )}

      <Modal open={Boolean(returnTarget)} title={`Request Return — ${returnTarget?.orderNumber || ''}`} onClose={() => setReturnTarget(null)}>
        <form onSubmit={handleSubmitReturn} className="space-y-4 text-sm">
          <div>
            <label className="block text-xs font-medium text-slate-600 dark:text-slate-300 mb-1">Reason for Return</label>
            <textarea
              required
              rows={3}
              value={returnReason}
              onChange={(e) => setReturnReason(e.target.value)}
              className="erp-input"
            />
          </div>
          <div className="flex justify-end gap-2">
            <button type="button" onClick={() => setReturnTarget(null)} className="erp-btn-secondary">Cancel</button>
            <button type="submit" disabled={busyOrderId === returnTarget?.id} className="erp-btn-primary">
              Submit Return
            </button>
          </div>
        </form>
      </Modal>
    </div>
  );
}
