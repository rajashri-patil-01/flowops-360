import React, { useCallback, useEffect, useState } from 'react';
import { Link, useParams } from 'react-router-dom';
import { ArrowLeft } from 'lucide-react';
import { financeApi } from '../api/financeApi';
import StatusBadge from '../components/StatusBadge';

export default function PaymentDetailsPage() {
  const { paymentId } = useParams();
  const [payment, setPayment] = useState(null);
  const [retryToken, setRetryToken] = useState('tok_visa_retry_4242');
  const [refundForm, setRefundForm] = useState({ amount: '', reason: '', autoApprove: true });
  const [loading, setLoading] = useState(true);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  const [notice, setNotice] = useState('');

  const load = useCallback(async () => {
    setLoading(true);
    setError('');
    try {
      const p = await financeApi.getPayment(paymentId);
      setPayment(p);
      setRefundForm((prev) => ({
        ...prev,
        amount: prev.amount || (p.remainingRefundableAmount ? String(p.remainingRefundableAmount) : ''),
      }));
    } catch (err) {
      setError(err.message);
    } finally {
      setLoading(false);
    }
  }, [paymentId]);

  useEffect(() => {
    load();
  }, [load]);

  const handleRetry = async (e) => {
    e.preventDefault();
    setBusy(true);
    setError('');
    setNotice('');
    try {
      const updated = await financeApi.retryPayment(paymentId, retryToken.trim());
      setPayment(updated);
      setNotice(`Retry attempt finished with status ${updated.status}.`);
    } catch (err) {
      setError(err.message);
    } finally {
      setBusy(false);
    }
  };

  const handleCancel = async () => {
    setBusy(true);
    setError('');
    setNotice('');
    try {
      const updated = await financeApi.cancelPayment(paymentId, 'Cancelled by finance operator');
      setPayment(updated);
      setNotice('Payment cancelled.');
    } catch (err) {
      setError(err.message);
    } finally {
      setBusy(false);
    }
  };

  const handleRefund = async (e) => {
    e.preventDefault();
    setBusy(true);
    setError('');
    setNotice('');
    try {
      const rf = await financeApi.createRefund(
        {
          paymentId: Number(paymentId),
          amount: Number(refundForm.amount),
          reason: refundForm.reason.trim(),
          autoApprove: refundForm.autoApprove,
        },
        `ui-rf-${paymentId}-${Date.now()}`
      );
      setNotice(`Refund #${rf.id} created with status ${rf.status}.`);
      setRefundForm({ amount: '', reason: '', autoApprove: refundForm.autoApprove });
      await load();
    } catch (err) {
      setError(err.message);
    } finally {
      setBusy(false);
    }
  };

  if (loading) {
    return <div className="p-8 text-center text-slate-500 dark:text-slate-400">Loading payment details...</div>;
  }

  if (!payment) {
    return <div className="p-4 rounded-lg bg-rose-50 dark:bg-rose-950/40 border border-rose-200 dark:border-rose-800/60 text-rose-700 dark:text-rose-300 text-sm">{error || 'Payment not found'}</div>;
  }

  const canRetryOrCancel = ['FAILED', 'PENDING', 'PROCESSING'].includes(payment.status);
  const canRefund =
    ['SUCCESS', 'PARTIALLY_REFUNDED'].includes(payment.status) &&
    Number(payment.remainingRefundableAmount || 0) > 0;

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-4">
        <div className="flex items-center gap-3">
          <Link to="/payments" className="erp-btn-secondary p-2">
            <ArrowLeft className="w-4 h-4" />
          </Link>
          <div>
            <div className="flex items-center gap-3">
              <h1 className="text-2xl font-bold tracking-tight text-slate-900 dark:text-white">Payment PAY-{payment.id}</h1>
              <StatusBadge status={payment.status} />
            </div>
            <p className="text-xs font-mono text-slate-500 dark:text-slate-400 mt-0.5">
              Gateway Txn: {payment.gatewayTxnId || 'N/A'} | Key: {payment.idempotencyKey}
            </p>
          </div>
        </div>
        <Link to={`/orders/${payment.orderId}`} className="erp-btn-secondary text-sm text-blue-600 dark:text-blue-400">
          View Order #{payment.orderId}
        </Link>
      </div>

      {error && <div className="p-3 rounded-lg bg-rose-50 dark:bg-rose-950/40 border border-rose-200 dark:border-rose-800/60 text-rose-700 dark:text-rose-300 text-sm">{error}</div>}
      {notice && <div className="p-3 rounded-lg bg-emerald-50 dark:bg-emerald-950/40 border border-emerald-200 dark:border-emerald-800/60 text-emerald-700 dark:text-emerald-300 text-sm">{notice}</div>}

      <div className="grid grid-cols-1 md:grid-cols-4 gap-4">
        <div className="erp-card p-4">
          <div className="text-xs uppercase tracking-wider text-slate-500 dark:text-slate-400 font-semibold">Requested</div>
          <div className="mt-1 text-xl font-bold text-slate-900 dark:text-white tabular-nums">
            {payment.currency} {Number(payment.requestedAmount).toFixed(2)}
          </div>
        </div>
        <div className="erp-card p-4">
          <div className="text-xs uppercase tracking-wider text-slate-500 dark:text-slate-400 font-semibold">Captured</div>
          <div className="mt-1 text-xl font-bold text-emerald-600 dark:text-emerald-400 tabular-nums">
            {payment.currency} {Number(payment.capturedAmount).toFixed(2)}
          </div>
        </div>
        <div className="erp-card p-4">
          <div className="text-xs uppercase tracking-wider text-slate-500 dark:text-slate-400 font-semibold">Refunded</div>
          <div className="mt-1 text-xl font-bold text-slate-700 dark:text-slate-300 tabular-nums">
            {payment.currency} {Number(payment.refundedAmount).toFixed(2)}
          </div>
        </div>
        <div className="erp-card p-4">
          <div className="text-xs uppercase tracking-wider text-slate-500 dark:text-slate-400 font-semibold">Remaining Refundable</div>
          <div className="mt-1 text-xl font-bold text-blue-600 dark:text-blue-400 tabular-nums">
            {payment.currency} {Number(payment.remainingRefundableAmount).toFixed(2)}
          </div>
        </div>
      </div>

      {canRetryOrCancel && (
        <div className="erp-card p-5 space-y-4">
          <h2 className="text-base font-semibold text-slate-900 dark:text-white">Retry or Cancel Payment</h2>
          <div className="flex flex-wrap gap-3 items-end">
            <form onSubmit={handleRetry} className="flex flex-wrap gap-3 items-end flex-1">
              <div className="flex-1 min-w-[240px]">
                <label className="block text-xs font-semibold text-slate-600 dark:text-slate-300 mb-1">Replacement Gateway Token</label>
                <input
                  type="text"
                  required
                  value={retryToken}
                  onChange={(e) => setRetryToken(e.target.value)}
                  className="erp-input font-mono"
                />
              </div>
              <button
                type="submit"
                disabled={busy}
                className="erp-btn-primary text-sm disabled:opacity-50"
              >
                Retry Charge
              </button>
            </form>
            <button
              type="button"
              disabled={busy}
              onClick={handleCancel}
              className="px-4 py-2 rounded-lg border border-rose-300 dark:border-rose-700/60 text-rose-700 dark:text-rose-300 hover:bg-rose-50 dark:hover:bg-rose-950/40 text-sm font-semibold disabled:opacity-50 transition-colors"
            >
              Cancel Payment
            </button>
          </div>
        </div>
      )}

      {canRefund && (
        <form onSubmit={handleRefund} className="erp-card p-5 space-y-4">
          <h2 className="text-base font-semibold text-slate-900 dark:text-white">Issue Full or Partial Refund</h2>
          <div className="grid grid-cols-1 md:grid-cols-4 gap-3 items-end">
            <div>
              <label className="block text-xs font-semibold text-slate-600 dark:text-slate-300 mb-1">
                Refund Amount (max {Number(payment.remainingRefundableAmount).toFixed(2)})
              </label>
              <input
                type="number"
                step="0.01"
                min="0.01"
                max={payment.remainingRefundableAmount}
                required
                value={refundForm.amount}
                onChange={(e) => setRefundForm({ ...refundForm, amount: e.target.value })}
                className="erp-input"
              />
            </div>
            <div className="md:col-span-2">
              <label className="block text-xs font-semibold text-slate-600 dark:text-slate-300 mb-1">Reason</label>
              <input
                type="text"
                required
                placeholder="Customer return, partial damage adjustment, etc."
                value={refundForm.reason}
                onChange={(e) => setRefundForm({ ...refundForm, reason: e.target.value })}
                className="erp-input"
              />
            </div>
            <div className="flex items-center justify-between gap-3">
              <label className="inline-flex items-center gap-2 text-xs text-slate-700 dark:text-slate-300">
                <input
                  type="checkbox"
                  checked={refundForm.autoApprove}
                  onChange={(e) => setRefundForm({ ...refundForm, autoApprove: e.target.checked })}
                  className="rounded border-slate-300 dark:border-slate-600 text-blue-600 focus:ring-blue-500"
                />
                Auto-approve
              </label>
              <button
                type="submit"
                disabled={busy}
                className="px-4 py-2 rounded-lg bg-slate-900 dark:bg-slate-800 hover:bg-slate-800 dark:hover:bg-slate-700 text-white text-sm font-semibold disabled:opacity-50 transition-colors"
              >
                Submit Refund
              </button>
            </div>
          </div>
        </form>
      )}

      <div className="erp-card overflow-hidden">
        <div className="px-5 py-4 border-b border-slate-200 dark:border-slate-800">
          <h2 className="text-base font-semibold text-slate-900 dark:text-white">Payment Attempts History</h2>
        </div>
        <div className="overflow-x-auto">
          <table className="w-full text-sm text-left">
            <thead className="bg-slate-50/80 dark:bg-slate-900/50 text-[11px] uppercase tracking-wider text-slate-500 dark:text-slate-400 border-b border-slate-200 dark:border-slate-800">
              <tr>
                <th className="px-4 py-3">Attempt #</th>
                <th className="px-4 py-3">Provider</th>
                <th className="px-4 py-3">Gateway Reference</th>
                <th className="px-4 py-3">Status</th>
                <th className="px-4 py-3">Failure Info</th>
                <th className="px-4 py-3">Created</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-slate-100 dark:divide-slate-800">
              {(payment.attempts || []).map((a) => (
                <tr key={a.id} className="hover:bg-slate-50/60 dark:hover:bg-slate-800/40">
                  <td className="px-4 py-3 font-semibold text-slate-900 dark:text-white">#{a.attemptNumber}</td>
                  <td className="px-4 py-3 text-slate-700 dark:text-slate-300">{a.gatewayProvider}</td>
                  <td className="px-4 py-3 font-mono text-xs text-slate-600 dark:text-slate-400">{a.gatewayReference || '-'}</td>
                  <td className="px-4 py-3">
                    <StatusBadge status={a.status} />
                  </td>
                  <td className="px-4 py-3 text-xs text-rose-600 dark:text-rose-400">
                    {a.failureCode ? `${a.failureCode}: ${a.failureReason}` : '-'}
                  </td>
                  <td className="px-4 py-3 text-xs text-slate-500 dark:text-slate-400">
                    {a.createdAt ? new Date(a.createdAt).toLocaleString() : '-'}
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      </div>
    </div>
  );
}
