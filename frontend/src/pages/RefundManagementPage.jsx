import React, { useCallback, useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { Check, RotateCcw, X } from 'lucide-react';
import { financeApi } from '../api/financeApi';
import Pagination from '../components/Pagination';
import StatusBadge from '../components/StatusBadge';

const REFUND_STATUSES = ['PENDING_APPROVAL', 'APPROVED', 'COMPLETED', 'REJECTED', 'FAILED'];

export default function RefundManagementPage() {
  const [data, setData] = useState({ items: [], page: 0, totalPages: 0, totalElements: 0 });
  const [filters, setFilters] = useState({ status: '', paymentId: '', page: 0 });
  const [loading, setLoading] = useState(true);
  const [busyId, setBusyId] = useState(null);
  const [error, setError] = useState('');
  const [notice, setNotice] = useState('');

  const load = useCallback(async () => {
    setLoading(true);
    setError('');
    try {
      const res = await financeApi.listRefunds({
        status: filters.status || undefined,
        paymentId: filters.paymentId ? Number(filters.paymentId) : undefined,
        page: filters.page,
        size: 15,
      });
      setData(res);
    } catch (err) {
      setError(err.message);
    } finally {
      setLoading(false);
    }
  }, [filters]);

  useEffect(() => {
    load();
  }, [load]);

  const handleApprove = async (id) => {
    setBusyId(id);
    setError('');
    setNotice('');
    try {
      const updated = await financeApi.approveRefund(id);
      setNotice(`Refund #${id} approved (${updated.status}).`);
      await load();
    } catch (err) {
      setError(err.message);
    } finally {
      setBusyId(null);
    }
  };

  const handleReject = async (id) => {
    setBusyId(id);
    setError('');
    setNotice('');
    try {
      await financeApi.rejectRefund(id, 'Rejected by finance manager');
      setNotice(`Refund #${id} rejected.`);
      await load();
    } catch (err) {
      setError(err.message);
    } finally {
      setBusyId(null);
    }
  };

  const items = data.items || [];

  return (
    <div className="space-y-6">
      <div className="flex items-center justify-between">
        <div>
          <h1 className="text-2xl font-bold tracking-tight text-slate-900 dark:text-white">Refund Management</h1>
          <p className="text-sm text-slate-500 dark:text-slate-400 mt-0.5">Approval queue, partial &amp; full refunds, and credit note issuance</p>
        </div>
        <button
          type="button"
          onClick={load}
          className="erp-btn-secondary inline-flex items-center gap-2 text-sm"
        >
          <RotateCcw className="w-4 h-4" /> Refresh
        </button>
      </div>

      {error && <div className="p-3 rounded-lg bg-rose-50 dark:bg-rose-950/40 border border-rose-200 dark:border-rose-800/60 text-rose-700 dark:text-rose-300 text-sm">{error}</div>}
      {notice && <div className="p-3 rounded-lg bg-emerald-50 dark:bg-emerald-950/40 border border-emerald-200 dark:border-emerald-800/60 text-emerald-700 dark:text-emerald-300 text-sm">{notice}</div>}

      <div className="erp-card overflow-hidden">
        <div className="p-4 border-b border-slate-200 dark:border-slate-800 flex flex-wrap gap-3">
          <input
            type="number"
            min="1"
            placeholder="Filter by Payment ID..."
            value={filters.paymentId}
            onChange={(e) => setFilters({ ...filters, paymentId: e.target.value, page: 0 })}
            className="erp-input sm:w-56"
          />
          <select
            value={filters.status}
            onChange={(e) => setFilters({ ...filters, status: e.target.value, page: 0 })}
            className="erp-input sm:w-52"
          >
            <option value="">All Statuses</option>
            {REFUND_STATUSES.map((s) => (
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
                <th className="px-4 py-3">Refund ID</th>
                <th className="px-4 py-3">Payment</th>
                <th className="px-4 py-3 text-right">Amount</th>
                <th className="px-4 py-3">Reason</th>
                <th className="px-4 py-3">Gateway Ref</th>
                <th className="px-4 py-3">Status</th>
                <th className="px-4 py-3 text-right">Actions</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-slate-100 dark:divide-slate-800">
              {loading ? (
                <tr>
                  <td colSpan={7} className="px-4 py-8 text-center text-slate-400 dark:text-slate-500">
                    Loading refunds...
                  </td>
                </tr>
              ) : items.length === 0 ? (
                <tr>
                  <td colSpan={7} className="px-4 py-8 text-center text-slate-400 dark:text-slate-500">
                    No refunds found.
                  </td>
                </tr>
              ) : (
                items.map((rf) => (
                  <tr key={rf.id} className="hover:bg-slate-50/70 dark:hover:bg-slate-800/40 transition-colors">
                    <td className="px-4 py-3 font-semibold text-slate-900 dark:text-white">RF-{rf.id}</td>
                    <td className="px-4 py-3">
                      <Link to={`/payments/${rf.paymentId}`} className="text-blue-600 dark:text-blue-400 hover:underline font-medium">
                        PAY-{rf.paymentId}
                      </Link>
                    </td>
                    <td className="px-4 py-3 text-right font-semibold tabular-nums text-slate-900 dark:text-white">
                      {rf.currency} {Number(rf.amount).toFixed(2)}
                    </td>
                    <td className="px-4 py-3 text-slate-600 dark:text-slate-300">{rf.reason}</td>
                    <td className="px-4 py-3 font-mono text-xs text-slate-500 dark:text-slate-400">{rf.gatewayRefundId || '-'}</td>
                    <td className="px-4 py-3">
                      <StatusBadge status={rf.status} />
                    </td>
                    <td className="px-4 py-3 text-right">
                      {rf.status === 'PENDING_APPROVAL' ? (
                        <div className="inline-flex items-center gap-2">
                          <button
                            type="button"
                            disabled={busyId === rf.id}
                            onClick={() => handleApprove(rf.id)}
                            className="inline-flex items-center gap-1 px-2.5 py-1 rounded-md bg-emerald-600 hover:bg-emerald-700 text-white text-xs font-semibold transition-colors"
                          >
                            <Check className="w-3.5 h-3.5" /> Approve
                          </button>
                          <button
                            type="button"
                            disabled={busyId === rf.id}
                            onClick={() => handleReject(rf.id)}
                            className="inline-flex items-center gap-1 px-2.5 py-1 rounded-md border border-rose-300 dark:border-rose-700/60 text-rose-700 dark:text-rose-300 hover:bg-rose-50 dark:hover:bg-rose-950/40 text-xs font-semibold transition-colors"
                          >
                            <X className="w-3.5 h-3.5" /> Reject
                          </button>
                        </div>
                      ) : (
                        <span className="text-xs text-slate-400 dark:text-slate-500">Finalized</span>
                      )}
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
