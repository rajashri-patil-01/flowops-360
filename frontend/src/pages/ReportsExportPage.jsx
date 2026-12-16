import React, { useCallback, useEffect, useState } from 'react';
import { Download, FileSpreadsheet } from 'lucide-react';
import { saasApi } from '../api/saasApi';
import Pagination from '../components/Pagination';

const REPORT_TYPES = [
  'SALES',
  'REVENUE',
  'INVENTORY',
  'WAREHOUSE',
  'PAYMENTS',
  'REFUNDS',
  'PRODUCT_PERFORMANCE',
  'FORECAST',
];

export default function ReportsExportPage() {
  const [form, setForm] = useState({
    reportType: 'SALES',
    format: 'CSV',
    startDate: '',
    endDate: '',
  });
  const [history, setHistory] = useState({ items: [], page: 0, totalPages: 0, totalElements: 0 });
  const [page, setPage] = useState(0);
  const [exporting, setExporting] = useState(false);
  const [error, setError] = useState('');

  const loadHistory = useCallback(async () => {
    try {
      const res = await saasApi.listReportHistory({ page, size: 15 });
      setHistory(res);
    } catch (err) {
      setError(err.message);
    }
  }, [page]);

  useEffect(() => {
    loadHistory();
  }, [loadHistory]);

  const handleExport = async (e) => {
    e.preventDefault();
    setExporting(true);
    setError('');
    try {
      const blob = await saasApi.downloadReport({
        reportType: form.reportType,
        format: form.format,
        startDate: form.startDate || undefined,
        endDate: form.endDate || undefined,
      });
      const mime = form.format === 'PDF' ? 'application/pdf' : 'text/csv;charset=utf-8';
      const url = window.URL.createObjectURL(new Blob([blob], { type: mime }));
      const a = document.createElement('a');
      a.href = url;
      a.download = `flowops-${form.reportType.toLowerCase()}.${form.format.toLowerCase()}`;
      document.body.appendChild(a);
      a.click();
      a.remove();
      window.URL.revokeObjectURL(url);
      await loadHistory();
    } catch (err) {
      setError(err.message);
    } finally {
      setExporting(false);
    }
  };

  return (
    <div className="space-y-6">
      <div>
        <h1 className="text-2xl font-bold tracking-tight text-slate-900 dark:text-white">Reports &amp; Exports</h1>
        <p className="text-sm text-slate-500 dark:text-slate-400 mt-0.5">
          Download CSV and PDF reports across sales, inventory, payments, refunds &amp; forecasts
        </p>
      </div>

      {error && <div className="p-3 rounded-lg bg-rose-50 dark:bg-rose-950/40 border border-rose-200 dark:border-rose-800/60 text-rose-700 dark:text-rose-300 text-sm">{error}</div>}

      <form
        onSubmit={handleExport}
        className="erp-card p-5 grid grid-cols-1 md:grid-cols-5 gap-3 items-end"
      >
        <div>
          <label className="block text-xs font-semibold text-slate-600 dark:text-slate-300 mb-1">Report Dataset</label>
          <select
            value={form.reportType}
            onChange={(e) => setForm({ ...form, reportType: e.target.value })}
            className="erp-input"
          >
            {REPORT_TYPES.map((t) => (
              <option key={t} value={t}>
                {t.replace(/_/g, ' ')}
              </option>
            ))}
          </select>
        </div>
        <div>
          <label className="block text-xs font-semibold text-slate-600 dark:text-slate-300 mb-1">Format</label>
          <select
            value={form.format}
            onChange={(e) => setForm({ ...form, format: e.target.value })}
            className="erp-input"
          >
            <option value="CSV">CSV</option>
            <option value="PDF">PDF</option>
          </select>
        </div>
        <div>
          <label className="block text-xs font-semibold text-slate-600 dark:text-slate-300 mb-1">Start Date</label>
          <input
            type="date"
            value={form.startDate}
            onChange={(e) => setForm({ ...form, startDate: e.target.value })}
            className="erp-input"
          />
        </div>
        <div>
          <label className="block text-xs font-semibold text-slate-600 dark:text-slate-300 mb-1">End Date</label>
          <input
            type="date"
            value={form.endDate}
            onChange={(e) => setForm({ ...form, endDate: e.target.value })}
            className="erp-input"
          />
        </div>
        <button
          type="submit"
          disabled={exporting}
          className="erp-btn-primary inline-flex items-center justify-center gap-2 text-sm disabled:opacity-50"
        >
          <Download className="w-4 h-4" />
          {exporting ? 'Exporting...' : 'Generate & Download'}
        </button>
      </form>

      <div className="erp-card overflow-hidden">
        <div className="px-5 py-4 border-b border-slate-200 dark:border-slate-800 flex items-center gap-2">
          <FileSpreadsheet className="w-4 h-4 text-blue-600 dark:text-blue-400" />
          <h2 className="text-base font-semibold text-slate-900 dark:text-white">Export Audit History</h2>
        </div>
        <div className="overflow-x-auto">
          <table className="w-full text-sm text-left">
            <thead className="bg-slate-50/80 dark:bg-slate-900/50 text-[11px] uppercase tracking-wider text-slate-500 dark:text-slate-400 border-b border-slate-200 dark:border-slate-800">
              <tr>
                <th className="px-4 py-3">Filename</th>
                <th className="px-4 py-3">Type</th>
                <th className="px-4 py-3">Format</th>
                <th className="px-4 py-3 text-right">Rows</th>
                <th className="px-4 py-3">Generated At</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-slate-100 dark:divide-slate-800">
              {(history.items || []).length === 0 ? (
                <tr><td colSpan={5} className="px-4 py-6 text-center text-slate-400 dark:text-slate-500">No exports generated yet.</td></tr>
              ) : (
                history.items.map((e) => (
                  <tr key={e.id} className="hover:bg-slate-50/60 dark:hover:bg-slate-800/40">
                    <td className="px-4 py-3 font-mono text-xs font-semibold text-slate-900 dark:text-white">{e.filename}</td>
                    <td className="px-4 py-3 text-slate-700 dark:text-slate-300">{e.reportType}</td>
                    <td className="px-4 py-3 font-semibold text-slate-800 dark:text-slate-200">{e.exportFormat}</td>
                    <td className="px-4 py-3 text-right tabular-nums text-slate-700 dark:text-slate-300">{e.rowCount}</td>
                    <td className="px-4 py-3 text-xs text-slate-500 dark:text-slate-400">{e.createdAt ? new Date(e.createdAt).toLocaleString() : '-'}</td>
                  </tr>
                ))
              )}
            </tbody>
          </table>
        </div>
        <Pagination
          page={history.page || 0}
          totalPages={history.totalPages || 0}
          totalElements={history.totalElements || 0}
          onPageChange={setPage}
        />
      </div>
    </div>
  );
}
