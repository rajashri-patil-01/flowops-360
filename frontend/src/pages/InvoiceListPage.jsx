import React, { useCallback, useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { Download, FileText } from 'lucide-react';
import { financeApi } from '../api/financeApi';
import { useOrgCurrency } from '../context/AuthContext';
import { formatCurrency } from '../utils/currency';
import KpiCard from '../components/KpiCard';
import Pagination from '../components/Pagination';
import StatusBadge from '../components/StatusBadge';

const INVOICE_STATUSES = ['ISSUED', 'PAID', 'PARTIALLY_CREDITED', 'CANCELLED'];

export default function InvoiceListPage() {
  const orgCurrency = useOrgCurrency();
  const [data, setData] = useState({ items: [], page: 0, totalPages: 0, totalElements: 0 });
  const [filters, setFilters] = useState({ status: '', search: '', page: 0 });
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');

  const load = useCallback(async () => {
    setLoading(true);
    setError('');
    try {
      const res = await financeApi.listInvoices({
        status: filters.status || undefined,
        search: filters.search || undefined,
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

  const handleDownloadPdf = async (inv) => {
    try {
      const blob = await financeApi.downloadInvoicePdf(inv.id);
      const url = window.URL.createObjectURL(new Blob([blob], { type: 'application/pdf' }));
      const a = document.createElement('a');
      a.href = url;
      a.download = `${inv.invoiceNumber}.pdf`;
      document.body.appendChild(a);
      a.click();
      a.remove();
      window.URL.revokeObjectURL(url);
    } catch (err) {
      setError(err.message);
    }
  };

  const items = data.items || [];
  const totalInvoiced = items.reduce((sum, i) => sum + Number(i.totalAmount || 0), 0);

  const pageCurrency = items[0]?.currency || orgCurrency;

  return (
    <div className="space-y-6 animate-enter">
      <div>
        <h1 className="text-2xl font-bold text-navy-900 dark:text-white tracking-tight">Invoices</h1>
        <p className="text-sm text-slate-500 dark:text-slate-400">Customer tax invoices, credit notes &amp; downloadable PDFs</p>
      </div>

      <div className="grid grid-cols-1 md:grid-cols-2 gap-4">
        <KpiCard
          title="Total Invoices"
          value={data.totalElements ?? items.length}
          subtitle="Generated invoices"
          icon={FileText}
          accent="blue"
        />
        <KpiCard
          title="Invoiced Total (Page)"
          value={formatCurrency(totalInvoiced, pageCurrency)}
          subtitle="Gross subtotal + taxes - discounts"
          icon={FileText}
          accent="emerald"
        />
      </div>

      {error && <div className="p-3 rounded-lg bg-rose-50 dark:bg-rose-950/40 border border-rose-200 dark:border-rose-800/60 text-rose-700 dark:text-rose-300 text-sm">{error}</div>}

      <div className="erp-card overflow-hidden">
        <div className="p-4 border-b border-slate-200 dark:border-slate-800 flex flex-wrap gap-3">
          <input
            type="search"
            placeholder="Search by Invoice Number or Order ID..."
            value={filters.search}
            onChange={(e) => setFilters({ ...filters, search: e.target.value, page: 0 })}
            className="erp-input flex-1 min-w-[200px]"
          />
          <select
            value={filters.status}
            onChange={(e) => setFilters({ ...filters, status: e.target.value, page: 0 })}
            className="erp-input sm:w-48"
          >
            <option value="">All Statuses</option>
            {INVOICE_STATUSES.map((s) => (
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
                <th className="px-4 py-3">Invoice Number</th>
                <th className="px-4 py-3">Order</th>
                <th className="px-4 py-3 text-right">Tax</th>
                <th className="px-4 py-3 text-right">Total</th>
                <th className="px-4 py-3">Issued At</th>
                <th className="px-4 py-3">Status</th>
                <th className="px-4 py-3 text-right">Actions</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-slate-100 dark:divide-slate-800">
              {loading ? (
                <tr>
                  <td colSpan={7} className="px-4 py-8 text-center text-slate-400 dark:text-slate-500">
                    Loading invoices...
                  </td>
                </tr>
              ) : items.length === 0 ? (
                <tr>
                  <td colSpan={7} className="px-4 py-8 text-center text-slate-400 dark:text-slate-500">
                    No invoices generated yet.
                  </td>
                </tr>
              ) : (
                items.map((inv) => (
                  <tr key={inv.id} className="hover:bg-slate-50/70 dark:hover:bg-slate-800/40 transition-colors">
                    <td className="px-4 py-3 font-mono font-semibold text-slate-900 dark:text-white">{inv.invoiceNumber}</td>
                    <td className="px-4 py-3">
                      <Link to={`/orders/${inv.orderId}`} className="text-blue-600 dark:text-blue-400 hover:underline font-medium">
                        Order #{inv.orderId}
                      </Link>
                    </td>
                    <td className="px-4 py-3 text-right tabular-nums text-slate-600 dark:text-slate-400">
                      {inv.currency} {Number(inv.taxAmount).toFixed(2)}
                    </td>
                    <td className="px-4 py-3 text-right font-semibold tabular-nums text-slate-900 dark:text-white">
                      {inv.currency} {Number(inv.totalAmount).toFixed(2)}
                    </td>
                    <td className="px-4 py-3 text-xs text-slate-500 dark:text-slate-400">
                      {inv.issuedAt ? new Date(inv.issuedAt).toLocaleDateString() : '-'}
                    </td>
                    <td className="px-4 py-3">
                      <StatusBadge status={inv.status} />
                    </td>
                    <td className="px-4 py-3 text-right">
                      <div className="inline-flex items-center gap-3">
                        <button
                          type="button"
                          onClick={() => handleDownloadPdf(inv)}
                          className="inline-flex items-center gap-1 text-slate-700 dark:text-slate-300 hover:text-slate-900 dark:hover:text-white font-medium text-xs"
                        >
                          <Download className="w-3.5 h-3.5" /> PDF
                        </button>
                        <Link to={`/invoices/${inv.id}`} className="text-blue-600 dark:text-blue-400 hover:underline font-medium text-xs">
                          View
                        </Link>
                      </div>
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
