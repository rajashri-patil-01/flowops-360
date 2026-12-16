import React, { useCallback, useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { Download } from 'lucide-react';
import { orderApi } from '../api/orderApi';
import { useDebounce } from '../hooks/useDebounce';
import { useToast } from '../components/ui/ToastContext';
import DataTable, { exportRowsToCsv } from '../components/ui/DataTable';
import ConfirmDialog from '../components/ui/ConfirmDialog';
import { ErrorState } from '../components/ui/EmptyState';
import StatusBadge from '../components/StatusBadge';

const ORDER_STATUSES = [
  'DRAFT',
  'CONFIRMED',
  'PROCESSING',
  'PARTIALLY_SHIPPED',
  'SHIPPED',
  'DELIVERED',
  'CANCELLED',
  'RETURNED',
];

export default function OrderListPage() {
  const toast = useToast();
  const [data, setData] = useState({ items: [], page: 0, totalPages: 0, totalElements: 0 });
  const [filters, setFilters] = useState({ status: '', search: '', page: 0 });
  const debouncedSearch = useDebounce(filters.search, 300);
  const [sortBy, setSortBy] = useState('createdAt');
  const [sortDir, setSortDir] = useState('desc');
  const [selectedIds, setSelectedIds] = useState([]);
  const [confirmOpen, setConfirmOpen] = useState(false);
  const [bulkBusy, setBulkBusy] = useState(false);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');

  const load = useCallback(async () => {
    setLoading(true);
    setError('');
    try {
      const res = await orderApi.listOrders({
        status: filters.status || undefined,
        search: debouncedSearch || undefined,
        page: filters.page,
        size: 15,
      });
      setData(res);
    } catch (err) {
      setError(err.message);
    } finally {
      setLoading(false);
    }
  }, [filters.status, filters.page, debouncedSearch]);

  useEffect(() => {
    load();
  }, [load]);

  const handleSort = (colKey) => {
    setSortDir((prev) => (sortBy === colKey && prev === 'asc' ? 'desc' : 'asc'));
    setSortBy(colKey);
  };

  const sortedRows = [...(data.items || [])].sort((a, b) => {
    const dir = sortDir === 'asc' ? 1 : -1;
    if (sortBy === 'totalAmount') return (Number(a.totalAmount) - Number(b.totalAmount)) * dir;
    if (sortBy === 'orderNumber') return String(a.orderNumber).localeCompare(String(b.orderNumber)) * dir;
    return String(a.createdAt || '').localeCompare(String(b.createdAt || '')) * dir;
  });

  const handleBulkConfirmOrders = async () => {
    setBulkBusy(true);
    let ok = 0;
    let failed = 0;
    const rowsById = Object.fromEntries((data.items || []).map((r) => [r.id, r]));
    for (const id of selectedIds) {
      if (rowsById[id]?.status !== 'DRAFT') continue;
      try {
        await orderApi.confirmOrder(id);
        ok++;
      } catch {
        failed++;
      }
    }
    setBulkBusy(false);
    setConfirmOpen(false);
    setSelectedIds([]);
    if (ok > 0) toast.success(`Confirmed ${ok} draft order(s)`);
    if (failed > 0) toast.error(`${failed} order(s) failed stock reservation`);
    await load();
  };

  const columns = [
    {
      key: 'orderNumber',
      label: 'Order #',
      sortable: true,
      sortKey: 'orderNumber',
      render: (o) => (
        <Link to={`/orders/${o.id}`} className="font-mono font-semibold text-blue-600 dark:text-blue-400 hover:underline">
          {o.orderNumber}
        </Link>
      ),
    },
    { key: 'customerName', label: 'Customer', render: (o) => <span className="font-medium text-slate-900 dark:text-slate-100">{o.customerName || `Customer #${o.customerId}`}</span> },
    { key: 'status', label: 'Status', render: (o) => <StatusBadge status={o.status} /> },
    { key: 'paymentStatus', label: 'Payment', render: (o) => <StatusBadge status={o.paymentStatus || 'UNPAID'} /> },
    {
      key: 'totalAmount',
      label: 'Total',
      align: 'right',
      sortable: true,
      sortKey: 'totalAmount',
      render: (o) => <span className="font-semibold tabular-nums text-slate-900 dark:text-white">{o.currency} {Number(o.totalAmount).toFixed(2)}</span>,
    },
    {
      key: 'actions',
      label: 'Action',
      align: 'right',
      render: (o) => (
        <Link to={`/orders/${o.id}`} className="text-xs font-semibold text-blue-600 dark:text-blue-400 hover:underline">
          Manage →
        </Link>
      ),
    },
  ];

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-4">
        <div>
          <h1 className="text-2xl font-bold tracking-tight text-slate-900 dark:text-white">Orders</h1>
          <p className="text-sm text-slate-500 dark:text-slate-400 mt-0.5">Manage customer orders, stock reservations &amp; fulfillment status</p>
        </div>
        <div className="flex items-center gap-2.5">
          <button
            type="button"
            onClick={() =>
              exportRowsToCsv(
                'flowops-orders.csv',
                ['Order #', 'Customer', 'Status', 'Payment', 'Currency', 'Total'],
                sortedRows.map((o) => [o.orderNumber, o.customerName, o.status, o.paymentStatus, o.currency, o.totalAmount])
              )
            }
            className="erp-btn-secondary inline-flex items-center gap-1.5 text-xs"
          >
            <Download className="w-3.5 h-3.5" /> Export CSV
          </button>
          <Link to="/orders/new" className="erp-btn-primary text-sm">
            Create Order
          </Link>
        </div>
      </div>

      {error && <ErrorState message={error} onRetry={load} />}

      <div className="erp-card p-4 flex flex-wrap gap-3">
        <input
          type="search"
          aria-label="Search orders by Order Number"
          placeholder="Search by order number..."
          value={filters.search}
          onChange={(e) => setFilters({ ...filters, search: e.target.value, page: 0 })}
          className="erp-input flex-1 min-w-[220px]"
        />
        <select
          aria-label="Filter by order status"
          value={filters.status}
          onChange={(e) => setFilters({ ...filters, status: e.target.value, page: 0 })}
          className="erp-input sm:w-52"
        >
          <option value="">All Statuses</option>
          {ORDER_STATUSES.map((s) => (
            <option key={s} value={s}>{s.replace(/_/g, ' ')}</option>
          ))}
        </select>
      </div>

      <DataTable
        columns={columns}
        rows={sortedRows}
        loading={loading}
        emptyTitle="No orders match filters"
        emptyDescription="Create a new order or clear your status and search filters."
        sortBy={sortBy}
        sortDir={sortDir}
        onSort={handleSort}
        selectable
        selectedIds={selectedIds}
        onSelectionChange={setSelectedIds}
        bulkActions={
          <button
            type="button"
            onClick={() => setConfirmOpen(true)}
            className="px-3 py-1 rounded-md bg-blue-600 hover:bg-blue-700 text-white text-xs font-semibold transition-colors"
          >
            Confirm Selected Drafts
          </button>
        }
        page={data.page || 0}
        totalPages={data.totalPages || 0}
        totalElements={data.totalElements || 0}
        onPageChange={(next) => setFilters({ ...filters, page: next })}
      />

      <ConfirmDialog
        open={confirmOpen}
        title="Confirm Selected Draft Orders"
        message={`Reserve inventory and confirm eligible DRAFT orders in your ${selectedIds.length} selected row(s)?`}
        confirmLabel="Confirm Orders"
        busy={bulkBusy}
        onConfirm={handleBulkConfirmOrders}
        onCancel={() => setConfirmOpen(false)}
      />
    </div>
  );
}
