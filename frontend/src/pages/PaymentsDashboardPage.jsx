import React, { useCallback, useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { AlertCircle, CheckCircle2, CreditCard, RefreshCw } from 'lucide-react';
import { financeApi } from '../api/financeApi';
import { orderApi } from '../api/orderApi';
import { useOrgCurrency } from '../context/AuthContext';
import { formatCurrency } from '../utils/currency';
import KpiCard from '../components/KpiCard';
import Pagination from '../components/Pagination';
import StatusBadge from '../components/StatusBadge';

const PAYMENT_STATUSES = [
  'PENDING',
  'PROCESSING',
  'SUCCESS',
  'FAILED',
  'CANCELLED',
  'PARTIALLY_REFUNDED',
  'REFUNDED',
];

export default function PaymentsDashboardPage() {
  const orgCurrency = useOrgCurrency();
  const [data, setData] = useState({ items: [], page: 0, totalPages: 0, totalElements: 0 });
  const [filters, setFilters] = useState({ status: '', search: '', page: 0 });
  const [confirmedOrders, setConfirmedOrders] = useState([]);
  const [form, setForm] = useState({
    orderId: '',
    paymentMethodType: 'CARD',
    paymentToken: 'tok_visa_sandbox_4242',
    gatewayProvider: 'SANDBOX',
  });
  const [loading, setLoading] = useState(true);
  const [submitting, setSubmitting] = useState(false);
  const [error, setError] = useState('');
  const [successMsg, setSuccessMsg] = useState('');

  const load = useCallback(async () => {
    setLoading(true);
    setError('');
    try {
      const [payRes, ordRes] = await Promise.all([
        financeApi.listPayments({
          status: filters.status || undefined,
          search: filters.search || undefined,
          page: filters.page,
          size: 15,
        }),
        orderApi.listOrders({ status: 'CONFIRMED', page: 0, size: 50 }).catch(() => ({ items: [] })),
      ]);
      setData(payRes);
      const unpaid = (ordRes.items || []).filter((o) => o.paymentStatus !== 'PAID');
      setConfirmedOrders(unpaid);
      setForm((prev) => ({
        ...prev,
        orderId: prev.orderId || (unpaid[0]?.id ? String(unpaid[0].id) : ''),
      }));
    } catch (err) {
      setError(err.message);
    } finally {
      setLoading(false);
    }
  }, [filters]);

  useEffect(() => {
    load();
  }, [load]);

  const handleInitiate = async (e) => {
    e.preventDefault();
    setError('');
    setSuccessMsg('');
    if (!form.orderId) {
      setError('Select or enter a confirmed Order ID to initiate payment.');
      return;
    }
    if (/^\d{13,19}$/.test(form.paymentToken.trim())) {
      setError('Raw card numbers (PAN) are prohibited; enter a tokenized gateway reference (e.g., tok_visa_sandbox_4242).');
      return;
    }
    setSubmitting(true);
    try {
      const idemKey = `ui-pay-${form.orderId}-${Date.now()}`;
      const created = await financeApi.initiatePayment(
        {
          orderId: Number(form.orderId),
          paymentMethodType: form.paymentMethodType,
          paymentToken: form.paymentToken.trim(),
          gatewayProvider: form.gatewayProvider,
        },
        idemKey
      );
      setSuccessMsg(`Payment #${created.id} (${created.gatewayTxnId || 'N/A'}) recorded with status ${created.status}.`);
      await load();
    } catch (err) {
      setError(err.message);
    } finally {
      setSubmitting(false);
    }
  };

  const items = data.items || [];
  const totalCaptured = items.reduce((sum, p) => sum + Number(p.capturedAmount || 0), 0);
  const totalRefunded = items.reduce((sum, p) => sum + Number(p.refundedAmount || 0), 0);
  const failedCount = items.filter((p) => p.status === 'FAILED').length;

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-4">
        <div>
          <h1 className="text-2xl font-bold tracking-tight text-slate-900 dark:text-white">Payments</h1>
          <p className="text-sm text-slate-500 dark:text-slate-400 mt-0.5">
            Gateway capture, token-based payment processing &amp; status tracking
          </p>
        </div>
        <button
          type="button"
          onClick={load}
          className="erp-btn-secondary inline-flex items-center gap-2 text-sm"
        >
          <RefreshCw className="w-4 h-4" /> Refresh
        </button>
      </div>

      <div className="grid grid-cols-1 md:grid-cols-3 gap-4">
        <KpiCard
          title="Total Payments"
          value={data.totalElements ?? items.length}
          subtitle="Across current filter"
          icon={CreditCard}
          accent="blue"
        />
        <KpiCard
          title="Captured Volume (Page)"
          value={formatCurrency(totalCaptured, items[0]?.currency || orgCurrency)}
          subtitle={`Refunded: ${formatCurrency(totalRefunded, items[0]?.currency || orgCurrency)}`}
          icon={CheckCircle2}
          accent="emerald"
        />
        <KpiCard
          title="Failed Payments (Page)"
          value={failedCount}
          subtitle="Eligible for operator retry"
          icon={AlertCircle}
          accent="rose"
        />
      </div>

      {error && <div className="p-3 rounded-lg bg-rose-50 dark:bg-rose-950/40 border border-rose-200 dark:border-rose-800/60 text-rose-700 dark:text-rose-300 text-sm">{error}</div>}
      {successMsg && (
        <div className="p-3 rounded-lg bg-emerald-50 dark:bg-emerald-950/40 border border-emerald-200 dark:border-emerald-800/60 text-emerald-700 dark:text-emerald-300 text-sm">{successMsg}</div>
      )}

      <form
        onSubmit={handleInitiate}
        className="erp-card p-5 grid grid-cols-1 md:grid-cols-5 gap-3 items-end"
      >
        <div>
          <label className="block text-xs font-semibold text-slate-600 dark:text-slate-300 mb-1">Confirmed Order</label>
          {confirmedOrders.length > 0 ? (
            <select
              value={form.orderId}
              onChange={(e) => setForm({ ...form, orderId: e.target.value })}
              className="erp-input"
            >
              {confirmedOrders.map((o) => (
                <option key={o.id} value={o.id}>
                  {o.orderNumber} ({formatCurrency(o.totalAmount, o.currency || orgCurrency)})
                </option>
              ))}
            </select>
          ) : (
            <input
              type="number"
              min="1"
              placeholder="Order ID"
              value={form.orderId}
              onChange={(e) => setForm({ ...form, orderId: e.target.value })}
              className="erp-input"
            />
          )}
        </div>
        <div>
          <label className="block text-xs font-semibold text-slate-600 dark:text-slate-300 mb-1">Method</label>
          <select
            value={form.paymentMethodType}
            onChange={(e) => setForm({ ...form, paymentMethodType: e.target.value })}
            className="erp-input"
          >
            <option value="CARD">CARD</option>
            <option value="BANK_ACH">BANK ACH</option>
            <option value="WIRE">WIRE</option>
          </select>
        </div>
        <div className="md:col-span-2">
          <label className="block text-xs font-semibold text-slate-600 dark:text-slate-300 mb-1">
            Gateway Payment Token (never raw PAN)
          </label>
          <input
            type="text"
            required
            value={form.paymentToken}
            onChange={(e) => setForm({ ...form, paymentToken: e.target.value })}
            placeholder="tok_visa_sandbox_4242 | tok_fail_card | tok_async_3ds"
            className="erp-input font-mono"
          />
        </div>
        <button
          type="submit"
          disabled={submitting}
          className="erp-btn-primary text-sm disabled:opacity-50"
        >
          {submitting ? 'Processing...' : 'Initiate Payment'}
        </button>
      </form>

      <div className="erp-card overflow-hidden">
        <div className="p-4 border-b border-slate-200 dark:border-slate-800 flex flex-wrap gap-3">
          <input
            type="search"
            placeholder="Search by Gateway Txn ID or Idempotency Key..."
            value={filters.search}
            onChange={(e) => setFilters({ ...filters, search: e.target.value, page: 0 })}
            className="erp-input flex-1 min-w-[220px]"
          />
          <select
            value={filters.status}
            onChange={(e) => setFilters({ ...filters, status: e.target.value, page: 0 })}
            className="erp-input sm:w-52"
          >
            <option value="">All Statuses</option>
            {PAYMENT_STATUSES.map((s) => (
              <option key={s} value={s}>
                {s.replace(/_/g, ' ')}
              </option>
            ))}
          </select>
        </div>

        <div className="overflow-x-auto">
          <table className="w-full text-sm text-left">
            <thead className="bg-slate-50/80 dark:bg-slate-900/50 text-[11px] uppercase tracking-wider text-slate-500 dark:text-slate-400 border-b border-slate-200 dark:border-slate-800">
              <tr>
                <th className="px-4 py-3">Payment / Txn</th>
                <th className="px-4 py-3">Order</th>
                <th className="px-4 py-3">Method &amp; Token</th>
                <th className="px-4 py-3 text-right">Requested</th>
                <th className="px-4 py-3 text-right">Captured</th>
                <th className="px-4 py-3 text-right">Refunded</th>
                <th className="px-4 py-3">Status</th>
                <th className="px-4 py-3 text-right">Actions</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-slate-100 dark:divide-slate-800">
              {loading ? (
                <tr>
                  <td colSpan={8} className="px-4 py-8 text-center text-slate-400 dark:text-slate-500">
                    Loading payments...
                  </td>
                </tr>
              ) : items.length === 0 ? (
                <tr>
                  <td colSpan={8} className="px-4 py-8 text-center text-slate-400 dark:text-slate-500">
                    No payment records match the current filters.
                  </td>
                </tr>
              ) : (
                items.map((p) => (
                  <tr key={p.id} className="hover:bg-slate-50/70 dark:hover:bg-slate-800/40 transition-colors">
                    <td className="px-4 py-3">
                      <div className="font-semibold text-slate-900 dark:text-white">PAY-{p.id}</div>
                      <div className="text-xs font-mono text-slate-500 dark:text-slate-400">{p.gatewayTxnId || 'PENDING'}</div>
                    </td>
                    <td className="px-4 py-3">
                      <Link to={`/orders/${p.orderId}`} className="text-blue-600 dark:text-blue-400 hover:underline font-medium">
                        Order #{p.orderId}
                      </Link>
                    </td>
                    <td className="px-4 py-3 text-slate-600 dark:text-slate-300">
                      {p.paymentMethodType} <span className="font-mono text-xs text-slate-500 dark:text-slate-400">({p.paymentTokenMasked})</span>
                    </td>
                    <td className="px-4 py-3 text-right tabular-nums text-slate-700 dark:text-slate-300">
                      {p.currency} {Number(p.requestedAmount).toFixed(2)}
                    </td>
                    <td className="px-4 py-3 text-right tabular-nums font-semibold text-slate-900 dark:text-white">
                      {p.currency} {Number(p.capturedAmount).toFixed(2)}
                    </td>
                    <td className="px-4 py-3 text-right tabular-nums text-slate-600 dark:text-slate-400">
                      {p.currency} {Number(p.refundedAmount).toFixed(2)}
                    </td>
                    <td className="px-4 py-3">
                      <StatusBadge status={p.status} />
                    </td>
                    <td className="px-4 py-3 text-right">
                      <Link to={`/payments/${p.id}`} className="text-blue-600 dark:text-blue-400 hover:underline font-medium text-xs">
                        Details
                      </Link>
                    </td>
                  </tr>
                ))
              )}
            </tbody>
          </table>
        </div>

        <Pagination
          page={data.page || 0}
          totalPages={data.totalPages || 0}
          totalElements={data.totalElements || 0}
          onPageChange={(next) => setFilters({ ...filters, page: next })}
        />
      </div>
    </div>
  );
}
