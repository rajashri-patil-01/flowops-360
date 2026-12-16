import React, { useCallback, useEffect, useMemo, useState } from 'react';
import { Link } from 'react-router-dom';
import {
  Activity,
  AlertTriangle,
  ArrowUpRight,
  BarChart3,
  Bell,
  Boxes,
  BrainCircuit,
  Building2,
  ClipboardList,
  CreditCard,
  FileSpreadsheet,
  FileText,
  FolderTree,
  History,
  Layers,
  Package,
  PlusCircle,
  RefreshCw,
  RotateCcw,
  Scale,
  Search,
  Settings,
  ShoppingBag,
  Store,
  Truck,
  UserCheck,
  Users,
  Warehouse,
} from 'lucide-react';
import {
  Area,
  AreaChart,
  Bar,
  BarChart,
  CartesianGrid,
  Cell,
  Pie,
  PieChart,
  ResponsiveContainer,
  Tooltip,
  XAxis,
  YAxis,
} from 'recharts';
import useCountUp from '../hooks/useCountUp';
import { useAuth, useOrgCurrency } from '../context/AuthContext';
import { formatCurrency, formatLocalizedCurrency, getCurrencySymbol } from '../utils/currency';
import { saasApi } from '../api/saasApi';
import { inventoryApi } from '../api/inventoryApi';
import { orderApi } from '../api/orderApi';
import { financeApi } from '../api/financeApi';
import { catalogApi } from '../api/catalogApi';
import { workspaceApi } from '../api/workspaceApi';
import { CardSkeleton } from '../components/ui/Skeleton';
import { ErrorState } from '../components/ui/EmptyState';
import { hasPermission } from '../components/ui/PermissionGate';
import StatusBadge from '../components/StatusBadge';
import CustomerPortalPage from './CustomerPortalPage';

const PIE_COLORS = ['#4F46E5', '#10B981', '#F59E0B', '#635BFF', '#F43F5E', '#64748B'];

const MODULE_HUB = [
  { to: '/portal', title: 'Customer Portal', desc: 'Storefront catalog, cart checkout & order tracking', group: 'Sales', icon: Store, perms: ['ORDER:CREATE'] },
  { to: '/products', title: 'Product Catalog', desc: 'SKUs, unit pricing & stock thresholds', group: 'Catalog', icon: Package, perms: ['PRODUCT:READ'] },
  { to: '/categories', title: 'Categories', desc: 'Organize product hierarchies & lines', group: 'Catalog', icon: FolderTree, perms: ['PRODUCT:READ'] },
  { to: '/inventory', title: 'Inventory Stock', desc: 'Live warehouse stock, locks & reorder alerts', group: 'Inventory', icon: Boxes, perms: ['INVENTORY:READ'] },
  { to: '/warehouses', title: 'Warehouses', desc: 'Multi-hub network & allocation priorities', group: 'Inventory', icon: Warehouse, perms: ['WAREHOUSE:READ'] },
  { to: '/stock-movements', title: 'Stock Movements', desc: 'Inbound receipts, transfers & ledger', group: 'Inventory', icon: History, perms: ['INVENTORY:READ'] },
  { to: '/suppliers', title: 'Suppliers', desc: 'Vendor directory & lead-time SLAs', group: 'Inventory', icon: Building2, perms: ['INVENTORY:READ', 'WAREHOUSE:READ'] },
  { to: '/procurement', title: 'Procurement', desc: 'Raise purchase orders & receive stock', group: 'Inventory', icon: ShoppingBag, perms: ['INVENTORY:READ'] },
  { to: '/orders', title: 'Orders', desc: 'Confirm orders, reserve inventory & lifecycle', group: 'Sales', icon: ClipboardList, perms: ['ORDER:READ'] },
  { to: '/orders/new', title: 'New Order', desc: 'Multi-line order creation with stock check', group: 'Sales', icon: PlusCircle, perms: ['ORDER:CREATE'] },
  { to: '/fulfillment', title: 'Fulfillment & Returns', desc: 'Picking, packing, dispatch & RMA returns', group: 'Sales', icon: Truck, perms: ['SHIPMENT:READ', 'SHIPMENT:CREATE', 'ORDER:READ'] },
  { to: '/customers', title: 'Customers', desc: 'Account profiles & purchase history', group: 'Sales', icon: Users, perms: ['CUSTOMER:READ'] },
  { to: '/invoices', title: 'Invoices', desc: 'Tax invoices, credit notes & PDF downloads', group: 'Finance', icon: FileText, perms: ['INVOICE:READ'] },
  { to: '/payments', title: 'Payments', desc: 'Gateway settlements, sandbox capture & status', group: 'Finance', icon: CreditCard, perms: ['PAYMENT:READ'] },
  { to: '/refunds', title: 'Refunds', desc: 'Approve full & partial refund requests', group: 'Finance', icon: RotateCcw, perms: ['PAYMENT:READ', 'REFUND:PROCESS'] },
  { to: '/reconciliation', title: 'Bank Reconciliation', desc: 'Match statement CSVs & resolve discrepancies', group: 'Finance', icon: Scale, perms: ['RECONCILIATION:IMPORT', 'PAYMENT:READ'] },
  { to: '/bi-analytics', title: 'Business Analytics', desc: 'Revenue trends, valuation & conversion KPIs', group: 'Intelligence', icon: BarChart3, perms: ['ANALYTICS:READ'] },
  { to: '/ai-intelligence', title: 'Demand Forecasting', desc: 'ML stock depletion predictions & anomalies', group: 'Intelligence', icon: BrainCircuit, perms: ['ANALYTICS:READ'] },
  { to: '/reports', title: 'Reports & Exports', desc: 'Download CSV & PDF operational reports', group: 'Intelligence', icon: FileSpreadsheet, perms: ['REPORT:EXPORT', 'ANALYTICS:READ'] },
  { to: '/users', title: 'Users & Roles', desc: 'Team members & RBAC permission control', group: 'Admin', icon: UserCheck, perms: ['USER:MANAGE'] },
  { to: '/audit-logs', title: 'Activity Log', desc: 'Tenant-scoped security & mutation audit trail', group: 'Admin', icon: Activity, perms: ['AUDIT_LOG:READ'] },
  { to: '/subscription', title: 'Subscription & Billing', desc: 'SaaS plan usage, upgrades & invoices', group: 'Admin', icon: Layers, perms: ['ORG:READ_SELF', 'SUBSCRIPTION:MANAGE', 'BILLING:READ'] },
  { to: '/settings', title: 'Organization Settings', desc: 'INR currency, IST timezone, GSTIN & rules', group: 'Admin', icon: Settings, perms: ['ORG:READ_SELF', 'ORG:MANAGE_ALL'] },
  { to: '/notifications', title: 'Notifications', desc: 'Alerts, exceptions & workspace feed', group: 'Admin', icon: Bell, perms: [] },
];

function toIsoDate(d) {
  return d.toISOString().slice(0, 10);
}

export default function RoleDashboardPage() {
  const { user } = useAuth();
  const orgCurrency = useOrgCurrency();
  const roles = user?.roles || [];
  const primaryRole = roles[0] || 'ORGANIZATION_ADMIN';

  const [dateRange, setDateRange] = useState({ startDate: '', endDate: '' });
  const [activePreset, setActivePreset] = useState(0);
  const [bi, setBi] = useState(null);
  const [lowStock, setLowStock] = useState([]);
  const [recentOrders, setRecentOrders] = useState([]);
  const [recentPayments, setRecentPayments] = useState([]);
  const [notifications, setNotifications] = useState([]);
  const [totalProducts, setTotalProducts] = useState(0);
  const [pendingPaymentsCount, setPendingPaymentsCount] = useState(0);
  const [outstandingInvoicesCount, setOutstandingInvoicesCount] = useState(0);
  const [platformOrgs, setPlatformOrgs] = useState([]);
  const [hubSearch, setHubSearch] = useState('');
  const [hubGroup, setHubGroup] = useState('All');
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');

  const isCustomerOnly = roles.length > 0 && roles.every((r) => r === 'CUSTOMER');

  const load = useCallback(async () => {
    if (isCustomerOnly) {
      setLoading(false);
      return;
    }
    setLoading(true);
    setError('');
    try {
      const tasks = [];
      const rangeParams = {
        startDate: dateRange.startDate || undefined,
        endDate: dateRange.endDate || undefined,
      };
      if (hasPermission(user, ['ANALYTICS:READ'])) {
        tasks.push(saasApi.getBiDashboard(rangeParams).then(setBi).catch(() => setBi(null)));
      }
      if (hasPermission(user, ['PRODUCT:READ']) && typeof catalogApi.listProducts === 'function') {
        tasks.push(
          catalogApi.listProducts({ page: 0, size: 1 })
            .then((r) => setTotalProducts(r?.totalElements ?? (r?.items?.length || 0)))
            .catch(() => setTotalProducts(0))
        );
      }
      if (hasPermission(user, ['INVENTORY:READ'])) {
        tasks.push(inventoryApi.getLowStockAlerts().then((r) => setLowStock(r || [])).catch(() => setLowStock([])));
      }
      if (hasPermission(user, ['ORDER:READ'])) {
        tasks.push(orderApi.listOrders({ page: 0, size: 25 }).then((r) => setRecentOrders(r?.items || [])).catch(() => setRecentOrders([])));
      }
      if (hasPermission(user, ['PAYMENT:READ'])) {
        tasks.push(
          financeApi.listPayments({ page: 0, size: 10 })
            .then((r) => {
              const items = r?.items || [];
              setRecentPayments(items);
              setPendingPaymentsCount(items.filter((p) => p.status === 'PENDING' || p.status === 'PROCESSING').length);
            })
            .catch(() => {
              setRecentPayments([]);
              setPendingPaymentsCount(0);
            })
        );
      }
      if (hasPermission(user, ['INVOICE:READ']) && typeof financeApi.listInvoices === 'function') {
        tasks.push(
          financeApi.listInvoices({ status: 'ISSUED', page: 0, size: 1 })
            .then((r) => setOutstandingInvoicesCount(r?.totalElements ?? (r?.items?.length || 0)))
            .catch(() => setOutstandingInvoicesCount(0))
        );
      }
      if (typeof workspaceApi.listNotifications === 'function') {
        tasks.push(workspaceApi.listNotifications().then((r) => setNotifications(r || [])).catch(() => setNotifications([])));
      }
      if (roles.includes('SUPER_ADMIN')) {
        tasks.push(saasApi.listPlatformOrgs({ page: 0, size: 10 }).then((r) => setPlatformOrgs(r?.items || [])).catch(() => setPlatformOrgs([])));
      }
      await Promise.all(tasks);
    } catch (err) {
      setError(err.message);
    } finally {
      setLoading(false);
    }
  }, [user, roles, dateRange.startDate, dateRange.endDate, isCustomerOnly]);

  useEffect(() => {
    load();
  }, [load]);

  const applyPreset = (days) => {
    setActivePreset(days);
    if (!days) {
      setDateRange({ startDate: '', endDate: '' });
      return;
    }
    const end = new Date();
    const start = new Date();
    start.setDate(end.getDate() - days);
    setDateRange({ startDate: toIsoDate(start), endDate: toIsoDate(end) });
  };

  const roleHeadline = {
    SUPER_ADMIN: 'Platform Overview',
    ORGANIZATION_ADMIN: 'Overview',
    SALES_MANAGER: 'Sales Overview',
    INVENTORY_MANAGER: 'Inventory Overview',
    FINANCE_MANAGER: 'Finance Overview',
    WAREHOUSE_STAFF: 'Warehouse Picking, Packing & Fulfillment Desk',
    CUSTOMER: 'Customer Self-Service Workspace',
  }[primaryRole] || 'Overview';

  const visibleModules = useMemo(() => {
    return MODULE_HUB.filter((m) => {
      if (m.perms.length > 0 && !hasPermission(user, m.perms)) return false;
      if (hubGroup !== 'All' && m.group !== hubGroup) return false;
      if (hubSearch.trim()) {
        const q = hubSearch.trim().toLowerCase();
        return `${m.title} ${m.desc} ${m.group}`.toLowerCase().includes(q);
      }
      return true;
    });
  }, [user, hubGroup, hubSearch]);

  if (isCustomerOnly) {
    return <CustomerPortalPage embedded />;
  }

  const orderStatusData = useMemo(() => {
    const counts = {};
    for (const o of recentOrders) {
      counts[o.status] = (counts[o.status] || 0) + 1;
    }
    const entries = Object.entries(counts).map(([name, value]) => ({ name: name.replace(/_/g, ' '), value }));
    if (entries.length > 0) return entries;
    if (bi) {
      return [
        { name: 'Pending', value: Number(bi.pendingOrders || 0) },
        { name: 'Completed', value: Number(bi.completedOrders || 0) },
      ].filter((x) => x.value > 0);
    }
    return [];
  }, [recentOrders, bi]);

  const revenueTrends = bi?.monthlyRevenueTrends || [];
  const topProducts = bi?.topSellingProducts || [];
  const warehouseHealth = (bi?.warehousePerformance || []).map((w) => ({
    warehouse: w.warehouseCode,
    available: Number(w.availableUnits || 0),
  }));

  const animatedRevenue = useCountUp(Number(bi?.totalRevenue || 0));
  const animatedOrders = useCountUp(bi ? Number(bi.totalOrders || 0) : recentOrders.length);
  const animatedValuation = useCountUp(Number(bi?.inventoryValuation || 0));
  const animatedReceivables = useCountUp(outstandingInvoicesCount);

  return (
    <div className="space-y-6 animate-enter">
      {/* Clean Stripe/Linear Header */}
      <div className="flex flex-wrap items-center justify-between gap-4">
        <div>
          <h1 className="text-2xl font-bold text-navy-900 dark:text-white tracking-tight">{roleHeadline}</h1>
          <p className="text-xs text-slate-500 dark:text-slate-400 mt-0.5 flex items-center gap-2">
            <span className="inline-block w-1.5 h-1.5 rounded-full bg-emerald-500 animate-pulse" />
            <span>
              {user?.fullName || user?.email}
              {roles.includes('SUPER_ADMIN') ? ` • ${platformOrgs.length} organizations` : ''}
            </span>
          </p>
        </div>

        <div className="flex flex-wrap items-center gap-2">
          <div className="hidden md:flex items-center rounded-lg border border-slate-200 dark:border-slate-700/80 bg-white dark:bg-[#10121A] p-0.5 text-xs">
            {[
              { label: 'All time', days: 0 },
              { label: '7d', days: 7 },
              { label: '30d', days: 30 },
              { label: '90d', days: 90 },
            ].map((p) => (
              <button
                key={p.label}
                type="button"
                onClick={() => applyPreset(p.days)}
                className={`px-2.5 py-1 rounded-md font-medium transition ${
                  activePreset === p.days
                    ? 'bg-brand-600 text-white shadow-sm'
                    : 'text-slate-600 dark:text-slate-300 hover:text-navy-900 dark:hover:text-white'
                }`}
              >
                {p.label}
              </button>
            ))}
          </div>
          <input
            type="date"
            aria-label="Dashboard start date"
            value={dateRange.startDate}
            onChange={(e) => setDateRange((prev) => ({ ...prev, startDate: e.target.value }))}
            className="px-2.5 py-1.5 rounded-lg border border-slate-200 dark:border-slate-700 bg-white dark:bg-[#111726] text-xs"
          />
          <input
            type="date"
            aria-label="Dashboard end date"
            value={dateRange.endDate}
            onChange={(e) => setDateRange((prev) => ({ ...prev, endDate: e.target.value }))}
            className="px-2.5 py-1.5 rounded-lg border border-slate-200 dark:border-slate-700 bg-white dark:bg-[#111726] text-xs"
          />
          <button type="button" onClick={load} className="erp-btn-secondary">
            <RefreshCw className="w-3.5 h-3.5" /> Refresh
          </button>
          {hasPermission(user, ['ORDER:CREATE']) && (
            <Link to="/orders/new" className="erp-btn-primary">
              + New order
            </Link>
          )}
        </div>
      </div>

      {error && <ErrorState message={error} onRetry={load} />}

      {/* Unified Hairline Metric Bar (Replaces AI-looking 8-card grid) */}
      {loading ? (
        <CardSkeleton count={4} />
      ) : (
        <div className="erp-card overflow-hidden animate-enter stagger-1">
          <div className="grid grid-cols-2 lg:grid-cols-4 divide-y lg:divide-y-0 lg:divide-x divide-slate-200/80 dark:divide-slate-800">
            <div className="p-5">
              <div className="text-xs font-medium text-slate-500 dark:text-slate-400">Gross revenue</div>
              <div className="mt-1.5 text-2xl font-semibold tracking-tight text-navy-900 dark:text-white tabular-nums">
                {formatLocalizedCurrency(animatedRevenue, orgCurrency)}
              </div>
              <div className="mt-1 text-xs text-slate-400">
                Net {formatCurrency(bi?.netSales || 0, orgCurrency)} • {Number(bi?.paymentSuccessRatePct || 0).toFixed(0)}% capture
              </div>
            </div>

            <div className="p-5">
              <div className="text-xs font-medium text-slate-500 dark:text-slate-400">Orders</div>
              <div className="mt-1.5 text-2xl font-semibold tracking-tight text-navy-900 dark:text-white tabular-nums">
                {Math.round(animatedOrders)}
              </div>
              <div className="mt-1 text-xs text-slate-400">
                {bi ? `${bi.pendingOrders} pending • ${bi.completedOrders} completed` : 'Order pipeline'}
              </div>
            </div>

            <div className="p-5">
              <div className="text-xs font-medium text-slate-500 dark:text-slate-400">Stock valuation</div>
              <div className="mt-1.5 text-2xl font-semibold tracking-tight text-navy-900 dark:text-white tabular-nums">
                {formatLocalizedCurrency(animatedValuation, orgCurrency)}
              </div>
              <div className="mt-1 text-xs text-slate-400">
                {totalProducts} SKUs •{' '}
                <span className={lowStock.length > 0 ? 'text-rose-600 dark:text-rose-400 font-medium' : ''}>
                  {lowStock.length} low stock
                </span>
              </div>
            </div>

            <div className="p-5">
              <div className="text-xs font-medium text-slate-500 dark:text-slate-400">Open receivables</div>
              <div className="mt-1.5 text-2xl font-semibold tracking-tight text-navy-900 dark:text-white tabular-nums">
                {Math.round(animatedReceivables)}
              </div>
              <div className="mt-1 text-xs text-slate-400">
                Issued invoices • {pendingPaymentsCount} pending payments
              </div>
            </div>
          </div>
        </div>
      )}

      {/* 2:1 Asymmetric Hero Chart Split */}
      {hasPermission(user, ['ANALYTICS:READ']) && (
        <div className="grid grid-cols-1 lg:grid-cols-3 gap-6">
          <div className="erp-card p-5 lg:col-span-2">
            <div className="flex items-center justify-between mb-4">
              <div>
                <h2 className="text-sm font-semibold text-navy-900 dark:text-white">Revenue trend</h2>
                <p className="text-xs text-slate-500 dark:text-slate-400">Settled monthly volume</p>
              </div>
              <Link to="/bi-analytics" className="inline-flex items-center gap-1 text-xs font-medium text-brand-600 dark:text-blue-400 hover:underline">
                Full analytics <ArrowUpRight className="w-3.5 h-3.5" />
              </Link>
            </div>
            {revenueTrends.length === 0 ? (
              <p className="py-16 text-center text-xs text-slate-400">No monthly revenue data for this window.</p>
            ) : (
              <div className="h-60 w-full min-w-0">
                <ResponsiveContainer width="100%" height={240} minWidth={200}>
                  <AreaChart data={revenueTrends}>
                    <defs>
                      <linearGradient id="revFill" x1="0" y1="0" x2="0" y2="1">
                        <stop offset="5%" stopColor="#635BFF" stopOpacity={0.28} />
                        <stop offset="95%" stopColor="#635BFF" stopOpacity={0.01} />
                      </linearGradient>
                    </defs>
                    <CartesianGrid strokeDasharray="3 3" stroke="#94A3B8" strokeOpacity={0.2} vertical={false} />
                    <XAxis dataKey="monthYm" tick={{ fontSize: 11, fill: '#94A3B8' }} axisLine={false} tickLine={false} />
                    <YAxis tick={{ fontSize: 11, fill: '#94A3B8' }} axisLine={false} tickLine={false} tickFormatter={(v) => `${getCurrencySymbol(orgCurrency)}${v}`} />
                    <Tooltip formatter={(val) => [formatCurrency(val, orgCurrency), 'Revenue']} />
                    <Area type="monotone" dataKey="revenueAmount" stroke="#635BFF" strokeWidth={2.2} fill="url(#revFill)" name="Revenue" />
                  </AreaChart>
                </ResponsiveContainer>
              </div>
            )}
          </div>

          <div className="erp-card p-5 flex flex-col">
            <div className="mb-3">
              <h2 className="text-sm font-semibold text-navy-900 dark:text-white">Order pipeline</h2>
              <p className="text-xs text-slate-500 dark:text-slate-400">By fulfillment status</p>
            </div>
            {orderStatusData.length === 0 ? (
              <p className="py-16 text-center text-xs text-slate-400">No orders recorded yet.</p>
            ) : (
              <div className="flex-1 flex flex-col justify-between gap-3">
                <div className="h-44 w-full min-w-0">
                  <ResponsiveContainer width="100%" height={176} minWidth={160}>
                    <PieChart>
                      <Pie data={orderStatusData} dataKey="value" nameKey="name" cx="50%" cy="50%" innerRadius={42} outerRadius={68} paddingAngle={3}>
                        {orderStatusData.map((_, idx) => (
                          <Cell key={idx} fill={PIE_COLORS[idx % PIE_COLORS.length]} />
                        ))}
                      </Pie>
                      <Tooltip />
                    </PieChart>
                  </ResponsiveContainer>
                </div>
                <div className="space-y-1.5">
                  {orderStatusData.map((entry, idx) => (
                    <div key={entry.name} className="flex items-center justify-between text-xs px-2.5 py-1 rounded-md bg-slate-50 dark:bg-[#0B0F1A]">
                      <span className="flex items-center gap-2 text-slate-700 dark:text-slate-200">
                        <span className="w-2 h-2 rounded-full" style={{ backgroundColor: PIE_COLORS[idx % PIE_COLORS.length] }} />
                        {entry.name}
                      </span>
                      <span className="font-semibold tabular-nums">{entry.value}</span>
                    </div>
                  ))}
                </div>
              </div>
            )}
          </div>
        </div>
      )}

      {/* Secondary Operational Row */}
      {hasPermission(user, ['ANALYTICS:READ']) && (
        <div className="grid grid-cols-1 lg:grid-cols-2 gap-6">
          <div className="erp-card p-5">
            <h2 className="text-sm font-semibold text-navy-900 dark:text-white mb-4">Top products by sales</h2>
            {topProducts.length === 0 ? (
              <p className="py-10 text-center text-xs text-slate-400">No SKU sales recorded yet.</p>
            ) : (
              <div className="h-48 w-full min-w-0">
                <ResponsiveContainer width="100%" height={192} minWidth={180}>
                  <BarChart data={topProducts.slice(0, 6)}>
                    <CartesianGrid strokeDasharray="3 3" stroke="#94A3B8" strokeOpacity={0.2} vertical={false} />
                    <XAxis dataKey="sku" tick={{ fontSize: 11, fill: '#94A3B8' }} axisLine={false} tickLine={false} />
                    <YAxis tick={{ fontSize: 11, fill: '#94A3B8' }} axisLine={false} tickLine={false} tickFormatter={(v) => `${getCurrencySymbol(orgCurrency)}${v}`} />
                    <Tooltip formatter={(val) => [formatCurrency(val, orgCurrency), 'Sales']} />
                    <Bar dataKey="grossRevenue" fill="#10B981" radius={[5, 5, 0, 0]} maxBarSize={38} />
                  </BarChart>
                </ResponsiveContainer>
              </div>
            )}
          </div>

          <div className="erp-card p-5">
            <h2 className="text-sm font-semibold text-navy-900 dark:text-white mb-4">Warehouse available units</h2>
            {warehouseHealth.length === 0 ? (
              <p className="py-10 text-center text-xs text-slate-400">No warehouse inventory yet.</p>
            ) : (
              <div className="h-48 w-full min-w-0">
                <ResponsiveContainer width="100%" height={192} minWidth={180}>
                  <BarChart data={warehouseHealth}>
                    <CartesianGrid strokeDasharray="3 3" stroke="#94A3B8" strokeOpacity={0.2} vertical={false} />
                    <XAxis dataKey="warehouse" tick={{ fontSize: 11, fill: '#94A3B8' }} axisLine={false} tickLine={false} />
                    <YAxis tick={{ fontSize: 11, fill: '#94A3B8' }} axisLine={false} tickLine={false} />
                    <Tooltip />
                    <Bar dataKey="available" fill="#4F46E5" radius={[5, 5, 0, 0]} maxBarSize={38} />
                  </BarChart>
                </ResponsiveContainer>
              </div>
            )}
          </div>
        </div>
      )}

      {/* Clean Activity Tables */}
      <div className="grid grid-cols-1 lg:grid-cols-2 gap-6">
        {hasPermission(user, ['ORDER:READ']) && (
          <div className="erp-card overflow-hidden">
            <div className="px-5 py-3.5 border-b border-slate-200/80 dark:border-slate-800 flex items-center justify-between">
              <span className="flex items-center gap-2 font-semibold text-sm text-navy-900 dark:text-white">
                <Truck className="w-4 h-4 text-slate-400" /> Recent orders
              </span>
              <Link to="/orders" className="text-xs font-medium text-brand-600 dark:text-blue-400 hover:underline">
                View all
              </Link>
            </div>
            <div className="divide-y divide-slate-100 dark:divide-slate-800/80">
              {recentOrders.length === 0 ? (
                <div className="p-6 text-center text-xs text-slate-400">No orders yet.</div>
              ) : (
                recentOrders.slice(0, 5).map((o) => (
                  <Link key={o.id} to={`/orders/${o.id}`} className="flex items-center justify-between px-5 py-3 hover:bg-slate-50 dark:hover:bg-slate-800/40 text-sm transition">
                    <div>
                      <div className="font-mono font-semibold text-xs text-navy-900 dark:text-white">{o.orderNumber}</div>
                      <div className="text-xs text-slate-500 dark:text-slate-400">{o.customerName}</div>
                    </div>
                    <div className="flex items-center gap-3">
                      <span className="font-semibold tabular-nums text-xs text-navy-900 dark:text-slate-100">
                        {o.currency} {Number(o.totalAmount).toFixed(2)}
                      </span>
                      <StatusBadge status={o.status} />
                    </div>
                  </Link>
                ))
              )}
            </div>
          </div>
        )}

        {hasPermission(user, ['PAYMENT:READ']) && (
          <div className="erp-card overflow-hidden">
            <div className="px-5 py-3.5 border-b border-slate-200/80 dark:border-slate-800 flex items-center justify-between">
              <span className="flex items-center gap-2 font-semibold text-sm text-navy-900 dark:text-white">
                <CreditCard className="w-4 h-4 text-slate-400" /> Recent payments
              </span>
              <Link to="/payments" className="text-xs font-medium text-brand-600 dark:text-blue-400 hover:underline">
                View all
              </Link>
            </div>
            <div className="divide-y divide-slate-100 dark:divide-slate-800/80">
              {recentPayments.length === 0 ? (
                <div className="p-6 text-center text-xs text-slate-400">No payments recorded yet.</div>
              ) : (
                recentPayments.slice(0, 5).map((p) => (
                  <Link key={p.id} to={`/payments/${p.id}`} className="flex items-center justify-between px-5 py-3 hover:bg-slate-50 dark:hover:bg-slate-800/40 text-sm transition">
                    <div>
                      <div className="font-mono font-semibold text-xs text-navy-900 dark:text-white">{p.gatewayTxnId || `PAY-${p.id}`}</div>
                      <div className="text-xs text-slate-500 dark:text-slate-400">Order #{p.orderId} • {p.paymentMethodType}</div>
                    </div>
                    <div className="flex items-center gap-3">
                      <span className="font-semibold tabular-nums text-xs text-navy-900 dark:text-slate-100">
                        {p.currency} {Number(p.requestedAmount || 0).toFixed(2)}
                      </span>
                      <StatusBadge status={p.status} />
                    </div>
                  </Link>
                ))
              )}
            </div>
          </div>
        )}

        {hasPermission(user, ['INVENTORY:READ']) && (
          <div className="erp-card overflow-hidden">
            <div className="px-5 py-3.5 border-b border-slate-200/80 dark:border-slate-800 flex items-center justify-between">
              <span className="flex items-center gap-2 font-semibold text-sm text-navy-900 dark:text-white">
                <AlertTriangle className="w-4 h-4 text-rose-500" /> Low stock items
              </span>
              <Link to="/inventory" className="text-xs font-medium text-brand-600 dark:text-blue-400 hover:underline">
                Inventory
              </Link>
            </div>
            <div className="divide-y divide-slate-100 dark:divide-slate-800/80">
              {lowStock.length === 0 ? (
                <div className="p-6 text-center text-xs text-slate-400">All SKUs are above reorder level.</div>
              ) : (
                lowStock.slice(0, 5).map((item) => (
                  <Link
                    key={item.inventoryId}
                    to={`/inventory/${item.warehouseId}/${item.productId}`}
                    className="flex items-center justify-between px-5 py-3 hover:bg-slate-50 dark:hover:bg-slate-800/40 text-sm transition"
                  >
                    <div>
                      <div className="font-mono font-semibold text-xs text-navy-900 dark:text-white">{item.sku}</div>
                      <div className="text-xs text-slate-500 dark:text-slate-400">{item.warehouseCode} • {item.productName}</div>
                    </div>
                    <span className="text-xs font-semibold text-rose-600 dark:text-rose-400 tabular-nums">
                      {item.availableStock} / {item.reorderLevel}
                    </span>
                  </Link>
                ))
              )}
            </div>
          </div>
        )}

        <div className="erp-card overflow-hidden">
          <div className="px-5 py-3.5 border-b border-slate-200/80 dark:border-slate-800 flex items-center justify-between">
            <span className="flex items-center gap-2 font-semibold text-sm text-navy-900 dark:text-white">
              <Package className="w-4 h-4 text-slate-400" /> Alerts &amp; activity
            </span>
            <Link to="/notifications" className="text-xs font-medium text-brand-600 dark:text-blue-400 hover:underline">
              All alerts
            </Link>
          </div>
          <div className="divide-y divide-slate-100 dark:divide-slate-800/80">
            {notifications.length === 0 ? (
              <div className="p-6 text-center text-xs text-slate-400">No active alerts.</div>
            ) : (
              notifications.slice(0, 5).map((n) => (
                <Link key={n.id} to={n.route || '/notifications'} className="flex items-center justify-between px-5 py-3 hover:bg-slate-50 dark:hover:bg-slate-800/40 text-sm transition">
                  <div className="min-w-0 pr-3">
                    <div className="font-medium text-xs text-navy-900 dark:text-white truncate">{n.title}</div>
                    <div className="text-xs text-slate-500 dark:text-slate-400 truncate">{n.detail}</div>
                  </div>
                  <StatusBadge status={n.severity || 'OPEN'} />
                </Link>
              ))
            )}
          </div>
        </div>
      </div>

      {/* Unified All-In-One Platform Operations Hub */}
      <div className="erp-card p-5 space-y-4">
        <div className="flex flex-wrap items-center justify-between gap-3">
          <div>
            <h2 className="text-base font-semibold text-navy-900 dark:text-white tracking-tight">
              All Modules &amp; Workflows
            </h2>
            <p className="text-xs text-slate-500 dark:text-slate-400">
              Jump directly to any workspace screen enabled for your role
            </p>
          </div>
          <div className="flex flex-wrap items-center gap-2">
            <div className="relative">
              <Search className="w-3.5 h-3.5 text-slate-400 absolute left-2.5 top-2" />
              <input
                type="search"
                value={hubSearch}
                onChange={(e) => setHubSearch(e.target.value)}
                placeholder="Filter modules..."
                className="erp-input pl-8 py-1 text-xs w-44"
              />
            </div>
            <div className="flex flex-wrap gap-1">
              {['All', 'Sales', 'Catalog', 'Inventory', 'Finance', 'Intelligence', 'Admin'].map((g) => (
                <button
                  key={g}
                  type="button"
                  onClick={() => setHubGroup(g)}
                  className={`px-2.5 py-1 rounded-md text-xs font-medium transition ${
                    hubGroup === g
                      ? 'bg-brand-600 text-white'
                      : 'bg-slate-100 dark:bg-slate-800 text-slate-600 dark:text-slate-300 hover:text-navy-900 dark:hover:text-white'
                  }`}
                >
                  {g}
                </button>
              ))}
            </div>
          </div>
        </div>

        <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-3">
          {visibleModules.map((mod) => {
            const Icon = mod.icon;
            return (
              <Link
                key={mod.to}
                to={mod.to}
                className="group p-3.5 rounded-xl border border-slate-200/80 dark:border-slate-800 bg-slate-50/50 dark:bg-slate-900/40 hover:border-brand-500/60 dark:hover:border-brand-500/60 hover:bg-white dark:hover:bg-slate-800/60 transition flex items-start gap-3"
              >
                <div className="p-2 rounded-lg bg-indigo-50 dark:bg-indigo-950/60 text-brand-600 dark:text-brand-400 shrink-0 group-hover:scale-105 transition-transform">
                  <Icon className="w-4 h-4" />
                </div>
                <div className="min-w-0">
                  <div className="text-sm font-semibold text-navy-900 dark:text-white group-hover:text-brand-600 dark:group-hover:text-brand-400 truncate">
                    {mod.title}
                  </div>
                  <div className="text-[11px] text-slate-500 dark:text-slate-400 line-clamp-2 mt-0.5">
                    {mod.desc}
                  </div>
                </div>
              </Link>
            );
          })}
        </div>
      </div>
    </div>
  );
}
