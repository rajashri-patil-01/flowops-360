import React, { useCallback, useEffect, useState } from 'react';
import { AlertTriangle, CheckCircle2, FileSpreadsheet, Scale, Upload } from 'lucide-react';
import { financeApi } from '../api/financeApi';
import { useOrgCurrency } from '../context/AuthContext';
import { formatCurrency } from '../utils/currency';
import KpiCard from '../components/KpiCard';
import Pagination from '../components/Pagination';
import StatusBadge from '../components/StatusBadge';

const MATCH_STATUSES = [
  'MATCHED',
  'DUPLICATE',
  'AMOUNT_MISMATCH',
  'UNMATCHED_EXTERNAL',
  'UNMATCHED_INTERNAL',
  'RESOLVED',
];

export default function ReconciliationDashboardPage() {
  const orgCurrency = useOrgCurrency();
  const [batches, setBatches] = useState([]);
  const [selectedBatchId, setSelectedBatchId] = useState('');
  const [report, setReport] = useState(null);
  const [recordsData, setRecordsData] = useState({ items: [], page: 0, totalPages: 0, totalElements: 0 });
  const [filters, setFilters] = useState({ matchStatus: '', search: '', page: 0 });
  const [selectedFile, setSelectedFile] = useState(null);
  const [resolveNotes, setResolveNotes] = useState({});
  const [loading, setLoading] = useState(true);
  const [uploading, setUploading] = useState(false);
  const [error, setError] = useState('');
  const [notice, setNotice] = useState('');

  const loadBatches = useCallback(async () => {
    try {
      const res = await financeApi.listBatches({ page: 0, size: 20 });
      const list = res.items || [];
      setBatches(list);
      if (list.length > 0 && !selectedBatchId) {
        setSelectedBatchId(String(list[0].id));
      }
    } catch (err) {
      setError(err.message);
    }
  }, [selectedBatchId]);

  const loadRecordsAndReport = useCallback(async () => {
    setLoading(true);
    setError('');
    try {
      const [recRes, repRes] = await Promise.all([
        financeApi.searchReconciliationRecords({
          batchId: selectedBatchId ? Number(selectedBatchId) : undefined,
          matchStatus: filters.matchStatus || undefined,
          search: filters.search || undefined,
          page: filters.page,
          size: 15,
        }),
        selectedBatchId ? financeApi.getBatchReport(Number(selectedBatchId)) : Promise.resolve(null),
      ]);
      setRecordsData(recRes);
      setReport(repRes);
    } catch (err) {
      setError(err.message);
    } finally {
      setLoading(false);
    }
  }, [selectedBatchId, filters]);

  useEffect(() => {
    loadBatches();
  }, [loadBatches]);

  useEffect(() => {
    loadRecordsAndReport();
  }, [loadRecordsAndReport]);

  const handleUpload = async (e) => {
    e.preventDefault();
    if (!selectedFile) {
      setError('Select a .csv bank or payment statement file before uploading.');
      return;
    }
    setUploading(true);
    setError('');
    setNotice('');
    try {
      const newReport = await financeApi.importStatementCsv(selectedFile);
      setNotice(
        `Statement reconciled (${newReport.batch.batchReference}): ${newReport.matchedCount} matched, ${newReport.batch.discrepancyCount} exceptions.`
      );
      setSelectedFile(null);
      setSelectedBatchId(String(newReport.batch.id));
      await loadBatches();
      await loadRecordsAndReport();
    } catch (err) {
      setError(err.message);
    } finally {
      setUploading(false);
    }
  };

  const handleResolve = async (recordId) => {
    const notes = (resolveNotes[recordId] || '').trim();
    if (!notes) {
      setError('Enter audit resolution notes before resolving an exception.');
      return;
    }
    setError('');
    setNotice('');
    try {
      await financeApi.resolveReconciliationRecord(recordId, notes);
      setNotice(`Exception #${recordId} marked RESOLVED.`);
      setResolveNotes((prev) => ({ ...prev, [recordId]: '' }));
      await loadRecordsAndReport();
      await loadBatches();
    } catch (err) {
      setError(err.message);
    }
  };

  const items = recordsData.items || [];

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-4">
        <div>
          <h1 className="text-2xl font-bold tracking-tight text-slate-900 dark:text-white">Financial Reconciliation &amp; Reports</h1>
          <p className="text-sm text-slate-500 dark:text-slate-400 mt-0.5">
            Bank statement CSV matching, duplicate &amp; mismatch detection, and audit exception resolution
          </p>
        </div>
      </div>

      {report && (
        <div className="grid grid-cols-1 md:grid-cols-4 gap-4">
          <KpiCard
            title="Matched Transactions"
            value={report.matchedCount}
            subtitle={`Batch ${report.batch?.batchReference}`}
            icon={CheckCircle2}
            accent="emerald"
          />
          <KpiCard
            title="Open Discrepancies"
            value={
              Number(report.duplicateCount || 0) +
              Number(report.amountMismatchCount || 0) +
              Number(report.unmatchedExternalCount || 0) +
              Number(report.unmatchedInternalCount || 0)
            }
            subtitle={`Dup: ${report.duplicateCount} | Mismatch: ${report.amountMismatchCount}`}
            icon={AlertTriangle}
            accent="rose"
          />
          <KpiCard
            title="External Statement Total"
            value={formatCurrency(report.totalExternalAmount || 0, (recordsData.items || [])[0]?.currency || orgCurrency)}
            subtitle={`Unmatched Ext: ${report.unmatchedExternalCount} | Int: ${report.unmatchedInternalCount}`}
            icon={FileSpreadsheet}
            accent="blue"
          />
          <KpiCard
            title="Matched Internal Total"
            value={formatCurrency(report.totalMatchedInternalAmount || 0, (recordsData.items || [])[0]?.currency || orgCurrency)}
            subtitle={`Resolved Exceptions: ${report.resolvedCount}`}
            icon={Scale}
            accent="amber"
          />
        </div>
      )}

      {error && <div className="p-3 rounded-lg bg-rose-50 dark:bg-rose-950/40 border border-rose-200 dark:border-rose-800/60 text-rose-700 dark:text-rose-300 text-sm">{error}</div>}
      {notice && <div className="p-3 rounded-lg bg-emerald-50 dark:bg-emerald-950/40 border border-emerald-200 dark:border-emerald-800/60 text-emerald-700 dark:text-emerald-300 text-sm">{notice}</div>}

      <div className="grid grid-cols-1 lg:grid-cols-3 gap-4">
        <form
          onSubmit={handleUpload}
          className="lg:col-span-2 erp-card p-5 flex flex-wrap gap-3 items-end"
        >
          <div className="flex-1 min-w-[240px]">
            <label className="block text-xs font-semibold text-slate-600 dark:text-slate-300 mb-1.5">
              Upload Bank / Gateway CSV Statement (external_txn_id,order_ref,amount,currency,txn_date)
            </label>
            <input
              type="file"
              accept=".csv"
              onChange={(e) => setSelectedFile(e.target.files?.[0] || null)}
              className="w-full text-sm text-slate-600 dark:text-slate-300 file:mr-3 file:py-2 file:px-3 file:rounded-lg file:border-0 file:text-xs file:font-semibold file:bg-blue-50 dark:file:bg-blue-950/50 file:text-blue-700 dark:file:text-blue-300"
            />
          </div>
          <button
            type="submit"
            disabled={uploading}
            className="erp-btn-primary inline-flex items-center gap-2 text-sm disabled:opacity-50"
          >
            <Upload className="w-4 h-4" /> {uploading ? 'Reconciling...' : 'Import & Reconcile'}
          </button>
        </form>

        <div className="erp-card p-5">
          <label className="block text-xs font-semibold text-slate-600 dark:text-slate-300 mb-1.5">Active Statement Batch</label>
          <select
            value={selectedBatchId}
            onChange={(e) => {
              setSelectedBatchId(e.target.value);
              setFilters((prev) => ({ ...prev, page: 0 }));
            }}
            className="erp-input"
          >
            <option value="">All Batches</option>
            {batches.map((b) => (
              <option key={b.id} value={b.id}>
                {b.batchReference} ({b.sourceFilename}) - {b.matchedCount}/{b.totalRecords} matched
              </option>
            ))}
          </select>
        </div>
      </div>

      <div className="erp-card overflow-hidden">
        <div className="p-4 border-b border-slate-200 dark:border-slate-800 flex flex-wrap gap-3">
          <input
            type="search"
            placeholder="Search External Txn ID or Order Ref..."
            value={filters.search}
            onChange={(e) => setFilters({ ...filters, search: e.target.value, page: 0 })}
            className="erp-input flex-1 min-w-[200px]"
          />
          <select
            value={filters.matchStatus}
            onChange={(e) => setFilters({ ...filters, matchStatus: e.target.value, page: 0 })}
            className="erp-input sm:w-52"
          >
            <option value="">All Match Statuses</option>
            {MATCH_STATUSES.map((s) => (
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
                <th className="px-4 py-3">External Txn</th>
                <th className="px-4 py-3">Order Ref</th>
                <th className="px-4 py-3 text-right">External Amt</th>
                <th className="px-4 py-3 text-right">Internal Amt</th>
                <th className="px-4 py-3">Match Status</th>
                <th className="px-4 py-3">Discrepancy / Resolution</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-slate-100 dark:divide-slate-800">
              {loading ? (
                <tr>
                  <td colSpan={6} className="px-4 py-8 text-center text-slate-400 dark:text-slate-500">
                    Loading reconciliation records...
                  </td>
                </tr>
              ) : items.length === 0 ? (
                <tr>
                  <td colSpan={6} className="px-4 py-8 text-center text-slate-400 dark:text-slate-500">
                    No reconciliation records found. Upload a CSV statement to begin.
                  </td>
                </tr>
              ) : (
                items.map((rec) => {
                  const needsResolution = !['MATCHED', 'RESOLVED'].includes(rec.matchStatus);
                  return (
                    <tr key={rec.id} className="hover:bg-slate-50/70 dark:hover:bg-slate-800/40 transition-colors">
                      <td className="px-4 py-3 font-mono text-xs font-semibold text-slate-900 dark:text-white">
                        {rec.externalTxnId}
                      </td>
                      <td className="px-4 py-3 text-slate-600 dark:text-slate-300">{rec.externalOrderRef || '-'}</td>
                      <td className="px-4 py-3 text-right tabular-nums text-slate-700 dark:text-slate-300">
                        {rec.externalCurrency} {Number(rec.externalAmount || 0).toFixed(2)}
                      </td>
                      <td className="px-4 py-3 text-right tabular-nums text-slate-700 dark:text-slate-300">
                        {rec.internalAmount != null ? `${rec.currency} ${Number(rec.internalAmount).toFixed(2)}` : '-'}
                      </td>
                      <td className="px-4 py-3">
                        <StatusBadge status={rec.matchStatus} />
                      </td>
                      <td className="px-4 py-3">
                        {needsResolution ? (
                          <div className="flex items-center gap-2">
                            <input
                              type="text"
                              placeholder={rec.discrepancyType || 'Resolution note...'}
                              value={resolveNotes[rec.id] || ''}
                              onChange={(e) =>
                                setResolveNotes((prev) => ({ ...prev, [rec.id]: e.target.value }))
                              }
                              className="erp-input px-2.5 py-1 text-xs w-48"
                            />
                            <button
                              type="button"
                              onClick={() => handleResolve(rec.id)}
                              className="px-2.5 py-1.5 rounded-md bg-slate-900 dark:bg-slate-800 hover:bg-slate-800 dark:hover:bg-slate-700 text-white text-xs font-semibold transition-colors"
                            >
                              Resolve
                            </button>
                          </div>
                        ) : (
                          <span className="text-xs text-slate-500 dark:text-slate-400">
                            {rec.resolutionNotes || 'Verified exact match'}
                          </span>
                        )}
                      </td>
                    </tr>
                  );
                })
              )}
            </tbody>
          </table>
        </div>

        <Pagination
          page={recordsData.page || 0}
          totalPages={recordsData.totalPages || 0}
          totalElements={recordsData.totalElements || 0}
          onPageChange={(next) => setFilters({ ...filters, page: next })}
        />
      </div>
    </div>
  );
}
