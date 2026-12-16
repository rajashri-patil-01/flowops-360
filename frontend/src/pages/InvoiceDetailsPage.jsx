import React, { useCallback, useEffect, useState } from 'react';
import { Link, useParams } from 'react-router-dom';
import { ArrowLeft, Download, XCircle } from 'lucide-react';
import { financeApi } from '../api/financeApi';
import StatusBadge from '../components/StatusBadge';

export default function InvoiceDetailsPage() {
  const { invoiceId } = useParams();
  const [invoice, setInvoice] = useState(null);
  const [cancelReason, setCancelReason] = useState('');
  const [showCancel, setShowCancel] = useState(false);
  const [loading, setLoading] = useState(true);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  const [notice, setNotice] = useState('');

  const load = useCallback(async () => {
    setLoading(true);
    setError('');
    try {
      const inv = await financeApi.getInvoice(invoiceId);
      setInvoice(inv);
    } catch (err) {
      setError(err.message);
    } finally {
      setLoading(false);
    }
  }, [invoiceId]);

  useEffect(() => {
    load();
  }, [load]);

  const handleDownloadPdf = async () => {
    if (!invoice) return;
    setError('');
    try {
      const blob = await financeApi.downloadInvoicePdf(invoice.id);
      const url = window.URL.createObjectURL(new Blob([blob], { type: 'application/pdf' }));
      const a = document.createElement('a');
      a.href = url;
      a.download = `${invoice.invoiceNumber}.pdf`;
      document.body.appendChild(a);
      a.click();
      a.remove();
      window.URL.revokeObjectURL(url);
    } catch (err) {
      setError(err.message);
    }
  };

  const handleCancel = async (e) => {
    e.preventDefault();
    if (!cancelReason.trim()) return;
    setBusy(true);
    setError('');
    setNotice('');
    try {
      const updated = await financeApi.cancelInvoice(invoiceId, cancelReason.trim());
      setInvoice(updated);
      setShowCancel(false);
      setCancelReason('');
      setNotice('Invoice cancelled and Credit Note issued.');
    } catch (err) {
      setError(err.message);
    } finally {
      setBusy(false);
    }
  };

  if (loading) {
    return <div className="p-8 text-center text-slate-500 dark:text-slate-400">Loading invoice...</div>;
  }

  if (!invoice) {
    return <div className="p-4 rounded-lg bg-rose-50 dark:bg-rose-950/40 border border-rose-200 dark:border-rose-800/60 text-rose-700 dark:text-rose-300 text-sm">{error || 'Invoice not found'}</div>;
  }

  let billing = {};
  try {
    billing = invoice.billingSnapshot ? JSON.parse(invoice.billingSnapshot) : {};
  } catch {
    billing = {};
  }

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-4">
        <div className="flex items-center gap-3">
          <Link to="/invoices" className="erp-btn-secondary p-2">
            <ArrowLeft className="w-4 h-4" />
          </Link>
          <div>
            <div className="flex items-center gap-3">
              <h1 className="text-2xl font-bold tracking-tight text-slate-900 dark:text-white font-mono">{invoice.invoiceNumber}</h1>
              <StatusBadge status={invoice.status} />
            </div>
            <p className="text-xs text-slate-500 dark:text-slate-400 mt-0.5">
              Order #{invoice.orderId} {invoice.paymentId ? `• Payment PAY-${invoice.paymentId}` : ''}
            </p>
          </div>
        </div>

        <div className="flex items-center gap-3">
          <button
            type="button"
            onClick={handleDownloadPdf}
            className="erp-btn-primary inline-flex items-center gap-2 text-sm"
          >
            <Download className="w-4 h-4" /> Download PDF
          </button>
          {invoice.status !== 'CANCELLED' && (
            <button
              type="button"
              onClick={() => setShowCancel(!showCancel)}
              className="inline-flex items-center gap-2 px-4 py-2 rounded-lg border border-rose-300 dark:border-rose-700/60 text-rose-700 dark:text-rose-300 hover:bg-rose-50 dark:hover:bg-rose-950/40 text-sm font-semibold transition-colors"
            >
              <XCircle className="w-4 h-4" /> Cancel &amp; Issue Credit Note
            </button>
          )}
        </div>
      </div>

      {error && <div className="p-3 rounded-lg bg-rose-50 dark:bg-rose-950/40 border border-rose-200 dark:border-rose-800/60 text-rose-700 dark:text-rose-300 text-sm">{error}</div>}
      {notice && <div className="p-3 rounded-lg bg-emerald-50 dark:bg-emerald-950/40 border border-emerald-200 dark:border-emerald-800/60 text-emerald-700 dark:text-emerald-300 text-sm">{notice}</div>}

      {showCancel && (
        <form onSubmit={handleCancel} className="erp-card border-rose-200 dark:border-rose-800/60 p-4 flex flex-wrap gap-3 items-end">
          <div className="flex-1 min-w-[260px]">
            <label className="block text-xs font-semibold text-slate-700 dark:text-slate-300 mb-1">
              Cancellation / Credit Note Reason
            </label>
            <input
              type="text"
              required
              placeholder="Explain why this finalized invoice is being credited..."
              value={cancelReason}
              onChange={(e) => setCancelReason(e.target.value)}
              className="erp-input"
            />
          </div>
          <button
            type="submit"
            disabled={busy}
            className="px-4 py-2 rounded-lg bg-rose-600 hover:bg-rose-700 text-white text-sm font-semibold disabled:opacity-50 transition-colors"
          >
            Confirm Credit Note
          </button>
        </form>
      )}

      <div className="grid grid-cols-1 md:grid-cols-2 gap-4">
        <div className="erp-card p-5">
          <h2 className="text-xs font-semibold uppercase tracking-wider text-slate-500 dark:text-slate-400 mb-2">Billed To</h2>
          <p className="font-semibold text-slate-900 dark:text-white">{billing.customerName || 'Organization Customer'}</p>
          <p className="text-sm text-slate-600 dark:text-slate-300">{billing.customerEmail || '-'}</p>
          <p className="text-xs text-slate-500 dark:text-slate-400 mt-1">Order Ref: {billing.orderNumber || `#${invoice.orderId}`}</p>
        </div>

        <div className="erp-card p-5 space-y-1.5 text-sm">
          <div className="flex justify-between">
            <span className="text-slate-500 dark:text-slate-400">Subtotal</span>
            <span className="tabular-nums font-medium text-slate-800 dark:text-slate-200">{invoice.currency} {Number(invoice.subtotalAmount).toFixed(2)}</span>
          </div>
          <div className="flex justify-between">
            <span className="text-slate-500 dark:text-slate-400">Discounts</span>
            <span className="tabular-nums text-emerald-600 dark:text-emerald-400">-{invoice.currency} {Number(invoice.discountAmount).toFixed(2)}</span>
          </div>
          <div className="flex justify-between">
            <span className="text-slate-500 dark:text-slate-400">Taxes</span>
            <span className="tabular-nums text-slate-800 dark:text-slate-200">{invoice.currency} {Number(invoice.taxAmount).toFixed(2)}</span>
          </div>
          <div className="flex justify-between pt-2.5 border-t border-slate-200 dark:border-slate-800 font-bold text-base text-slate-900 dark:text-white">
            <span>Total</span>
            <span className="tabular-nums">{invoice.currency} {Number(invoice.totalAmount).toFixed(2)}</span>
          </div>
        </div>
      </div>

      <div className="erp-card overflow-hidden">
        <div className="px-5 py-4 border-b border-slate-200 dark:border-slate-800">
          <h2 className="text-base font-semibold text-slate-900 dark:text-white">Line Items</h2>
        </div>
        <div className="overflow-x-auto">
          <table className="w-full text-sm text-left">
            <thead className="bg-slate-50/80 dark:bg-slate-900/50 text-[11px] uppercase tracking-wider text-slate-500 dark:text-slate-400 border-b border-slate-200 dark:border-slate-800">
              <tr>
                <th className="px-4 py-3">SKU</th>
                <th className="px-4 py-3">Description</th>
                <th className="px-4 py-3 text-right">Qty</th>
                <th className="px-4 py-3 text-right">Unit Price</th>
                <th className="px-4 py-3 text-right">Tax</th>
                <th className="px-4 py-3 text-right">Line Total</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-slate-100 dark:divide-slate-800">
              {(invoice.items || []).map((item) => (
                <tr key={item.id} className="hover:bg-slate-50/60 dark:hover:bg-slate-800/40">
                  <td className="px-4 py-3 font-mono text-xs text-slate-600 dark:text-slate-400">{item.sku}</td>
                  <td className="px-4 py-3 font-medium text-slate-900 dark:text-white">{item.description}</td>
                  <td className="px-4 py-3 text-right tabular-nums text-slate-700 dark:text-slate-300">{item.quantity}</td>
                  <td className="px-4 py-3 text-right tabular-nums text-slate-700 dark:text-slate-300">{Number(item.unitPrice).toFixed(2)}</td>
                  <td className="px-4 py-3 text-right tabular-nums text-slate-700 dark:text-slate-300">{Number(item.taxAmount).toFixed(2)}</td>
                  <td className="px-4 py-3 text-right font-semibold tabular-nums text-slate-900 dark:text-white">{Number(item.lineTotal).toFixed(2)}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      </div>

      {(invoice.creditNotes || []).length > 0 && (
        <div className="erp-card overflow-hidden">
          <div className="px-5 py-4 border-b border-slate-200 dark:border-slate-800">
            <h2 className="text-base font-semibold text-slate-900 dark:text-white">Credit Notes</h2>
          </div>
          <div className="overflow-x-auto">
            <table className="w-full text-sm text-left">
              <thead className="bg-slate-50/80 dark:bg-slate-900/50 text-[11px] uppercase tracking-wider text-slate-500 dark:text-slate-400 border-b border-slate-200 dark:border-slate-800">
                <tr>
                  <th className="px-4 py-3">Credit Note #</th>
                  <th className="px-4 py-3 text-right">Amount</th>
                  <th className="px-4 py-3">Reason</th>
                  <th className="px-4 py-3">Issued At</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-slate-100 dark:divide-slate-800">
                {invoice.creditNotes.map((cn) => (
                  <tr key={cn.id} className="hover:bg-slate-50/60 dark:hover:bg-slate-800/40">
                    <td className="px-4 py-3 font-mono font-semibold text-slate-900 dark:text-white">{cn.creditNoteNumber}</td>
                    <td className="px-4 py-3 text-right font-semibold text-rose-600 dark:text-rose-400 tabular-nums">
                      {cn.currency} {Number(cn.amount).toFixed(2)}
                    </td>
                    <td className="px-4 py-3 text-slate-600 dark:text-slate-300">{cn.reason}</td>
                    <td className="px-4 py-3 text-xs text-slate-500 dark:text-slate-400">
                      {cn.issuedAt ? new Date(cn.issuedAt).toLocaleString() : '-'}
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </div>
      )}
    </div>
  );
}
