import React, { useCallback, useEffect, useState } from 'react';
import { AlertTriangle, BrainCircuit, Check, PackageSearch, Sparkles, X } from 'lucide-react';
import { saasApi } from '../api/saasApi';
import { inventoryApi } from '../api/inventoryApi';
import StatusBadge from '../components/StatusBadge';

export default function AiIntelligencePage() {
  const [products, setProducts] = useState([]);
  const [forecasts, setForecasts] = useState([]);
  const [recommendations, setRecommendations] = useState([]);
  const [anomalies, setAnomalies] = useState([]);
  const [forecastForm, setForecastForm] = useState({ productId: '', horizonDays: 30, frequency: 'WEEKLY' });
  const [loading, setLoading] = useState(true);
  const [busyAction, setBusyAction] = useState('');
  const [error, setError] = useState('');
  const [notice, setNotice] = useState('');

  const loadAll = useCallback(async () => {
    setLoading(true);
    setError('');
    try {
      const [prodRes, fcRes, recRes, anomRes] = await Promise.all([
        inventoryApi.listProducts({ page: 0, size: 50 }).catch(() => ({ items: [] })),
        saasApi.listForecasts().catch(() => []),
        saasApi.listRecommendations({ page: 0, size: 20 }).catch(() => ({ items: [] })),
        saasApi.listAnomalies({ page: 0, size: 20 }).catch(() => ({ items: [] })),
      ]);
      const pList = prodRes.items || [];
      setProducts(pList);
      setForecasts(fcRes || []);
      setRecommendations(recRes.items || []);
      setAnomalies(anomRes.items || []);
      setForecastForm((prev) => ({ ...prev, productId: prev.productId || (pList[0]?.id ? String(pList[0].id) : '') }));
    } catch (err) {
      setError(err.message);
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    loadAll();
  }, [loadAll]);

  const handleForecast = async (e) => {
    e.preventDefault();
    if (!forecastForm.productId) return;
    setBusyAction('forecast');
    setError('');
    setNotice('');
    try {
      const res = await saasApi.generateForecast({
        productId: Number(forecastForm.productId),
        horizonDays: Number(forecastForm.horizonDays),
        frequency: forecastForm.frequency,
      });
      setNotice(`Forecast model ${res.modelName} completed (confidence=${res.confidenceLevel}).`);
      await loadAll();
    } catch (err) {
      setError(err.message);
    } finally {
      setBusyAction('');
    }
  };

  const handleInventoryScan = async () => {
    setBusyAction('inventory');
    setError('');
    setNotice('');
    try {
      const res = await saasApi.generateInventoryIntel(7);
      setNotice(`Generated ${res.length} warehouse inventory recommendations (advisory only; requires approval).`);
      await loadAll();
    } catch (err) {
      setError(err.message);
    } finally {
      setBusyAction('');
    }
  };

  const handleAnomalyScan = async () => {
    setBusyAction('anomaly');
    setError('');
    setNotice('');
    try {
      const res = await saasApi.scanAnomalies();
      setNotice(`Scanned tenant transactions; flagged ${res.length} review signal(s).`);
      await loadAll();
    } catch (err) {
      setError(err.message);
    } finally {
      setBusyAction('');
    }
  };

  const handleRecReview = async (id, status) => {
    setError('');
    try {
      await saasApi.reviewRecommendation(id, status, `Operator marked ${status}`);
      await loadAll();
    } catch (err) {
      setError(err.message);
    }
  };

  const handleAnomalyReview = async (id, status) => {
    setError('');
    try {
      await saasApi.reviewAnomaly(id, status, `Finance team marked ${status}`);
      await loadAll();
    } catch (err) {
      setError(err.message);
    }
  };

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-4">
        <div>
          <h1 className="text-2xl font-bold tracking-tight text-slate-900 dark:text-white">Demand Forecasting &amp; Risk Signals</h1>
          <p className="text-sm text-slate-500 dark:text-slate-400 mt-0.5">
            Historical sales forecasts benchmarked against baselines, depletion advisories &amp; payment anomaly flags
          </p>
        </div>
        <div className="flex flex-wrap gap-2">
          <button
            type="button"
            disabled={!!busyAction}
            onClick={handleInventoryScan}
            className="inline-flex items-center gap-2 px-3.5 py-2 rounded-lg bg-slate-900 dark:bg-slate-800 hover:bg-slate-800 dark:hover:bg-slate-700 text-white text-sm font-semibold disabled:opacity-50 transition-colors"
          >
            <PackageSearch className="w-4 h-4" />
            {busyAction === 'inventory' ? 'Analyzing...' : 'Run Inventory Intelligence'}
          </button>
          <button
            type="button"
            disabled={!!busyAction}
            onClick={handleAnomalyScan}
            className="inline-flex items-center gap-2 px-3.5 py-2 rounded-lg border border-rose-300 dark:border-rose-700/60 text-rose-700 dark:text-rose-300 hover:bg-rose-50 dark:hover:bg-rose-950/40 text-sm font-semibold disabled:opacity-50 transition-colors"
          >
            <AlertTriangle className="w-4 h-4" />
            {busyAction === 'anomaly' ? 'Scanning...' : 'Scan Payment Anomalies'}
          </button>
        </div>
      </div>

      {error && <div className="p-3 rounded-lg bg-rose-50 dark:bg-rose-950/40 border border-rose-200 dark:border-rose-800/60 text-rose-700 dark:text-rose-300 text-sm">{error}</div>}
      {notice && <div className="p-3 rounded-lg bg-emerald-50 dark:bg-emerald-950/40 border border-emerald-200 dark:border-emerald-800/60 text-emerald-700 dark:text-emerald-300 text-sm">{notice}</div>}

      {/* Forecast Generator */}
      <form
        onSubmit={handleForecast}
        className="erp-card p-5 grid grid-cols-1 md:grid-cols-4 gap-3 items-end"
      >
        <div>
          <label className="block text-xs font-semibold text-slate-600 dark:text-slate-300 mb-1">Product</label>
          <select
            value={forecastForm.productId}
            onChange={(e) => setForecastForm({ ...forecastForm, productId: e.target.value })}
            className="erp-input"
          >
            {products.map((p) => (
              <option key={p.id} value={p.id}>
                {p.sku} — {p.name}
              </option>
            ))}
          </select>
        </div>
        <div>
          <label className="block text-xs font-semibold text-slate-600 dark:text-slate-300 mb-1">Frequency</label>
          <select
            value={forecastForm.frequency}
            onChange={(e) => setForecastForm({ ...forecastForm, frequency: e.target.value })}
            className="erp-input"
          >
            <option value="WEEKLY">WEEKLY</option>
            <option value="MONTHLY">MONTHLY</option>
            <option value="DAILY">DAILY</option>
          </select>
        </div>
        <div>
          <label className="block text-xs font-semibold text-slate-600 dark:text-slate-300 mb-1">Horizon (Days)</label>
          <input
            type="number"
            min="7"
            max="180"
            value={forecastForm.horizonDays}
            onChange={(e) => setForecastForm({ ...forecastForm, horizonDays: e.target.value })}
            className="erp-input"
          />
        </div>
        <button
          type="submit"
          disabled={!!busyAction || !forecastForm.productId}
          className="erp-btn-primary inline-flex items-center justify-center gap-2 text-sm disabled:opacity-50"
        >
          <Sparkles className="w-4 h-4" />
          {busyAction === 'forecast' ? 'Training...' : 'Run Demand Forecast'}
        </button>
      </form>

      {/* Forecast Evaluation Cards */}
      <div className="erp-card overflow-hidden">
        <div className="px-5 py-4 border-b border-slate-200 dark:border-slate-800 flex items-center gap-2">
          <BrainCircuit className="w-4 h-4 text-blue-600 dark:text-blue-400" />
          <h2 className="text-base font-semibold text-slate-900 dark:text-white">Demand Forecasts &amp; Model Evaluation</h2>
        </div>
        {loading ? (
          <div className="p-6 text-center text-slate-400 dark:text-slate-500">Loading forecast models...</div>
        ) : forecasts.length === 0 ? (
          <div className="p-6 text-center text-slate-400 dark:text-slate-500">No demand forecasts generated yet.</div>
        ) : (
          <div className="divide-y divide-slate-100 dark:divide-slate-800">
            {forecasts.map((fc) => (
              <div key={fc.modelVersionId} className="p-5 space-y-3">
                <div className="flex flex-wrap items-center justify-between gap-2">
                  <div>
                    <span className="font-mono font-bold text-slate-900 dark:text-white">{fc.sku}</span>
                    <span className="ml-3 text-xs text-slate-500 dark:text-slate-400">
                      Model: {fc.modelName} ({fc.modelVersion}) • Confidence: <strong className="text-slate-700 dark:text-slate-200">{fc.confidenceLevel}</strong>
                    </span>
                  </div>
                  <div className="text-xs text-slate-600 dark:text-slate-300">
                    {fc.sufficientData
                      ? `Train: ${fc.trainObservations}d | Test: ${fc.testObservations}d | Baseline MAE: ${fc.baselineMae} | Selected MAE: ${fc.selectedMae} | WAPE: ${fc.wape}`
                      : 'Insufficient history — baseline heuristic'}
                  </div>
                </div>
                <p className="text-xs text-slate-500 dark:text-slate-400">{fc.notes}</p>
                <div className="grid grid-cols-2 sm:grid-cols-4 gap-2">
                  {(fc.predictions || []).slice(0, 4).map((b, i) => (
                    <div key={i} className="rounded-lg bg-slate-50 dark:bg-slate-900/50 border border-slate-200 dark:border-slate-800 p-2.5 text-xs">
                      <div className="text-slate-500 dark:text-slate-400">{b.periodStart} → {b.periodEnd}</div>
                      <div className="mt-1 font-bold text-slate-900 dark:text-white text-sm">{b.predictedQuantity} units</div>
                      <div className="text-[11px] text-slate-500 dark:text-slate-400">Range: {b.lowerBound} – {b.upperBound}</div>
                    </div>
                  ))}
                </div>
              </div>
            ))}
          </div>
        )}
      </div>

      {/* Inventory Intelligence */}
      <div className="erp-card overflow-hidden">
        <div className="px-5 py-4 border-b border-slate-200 dark:border-slate-800">
          <h2 className="text-base font-semibold text-slate-900 dark:text-white">
            Inventory Reorder &amp; Depletion Advisories (Requires Approval)
          </h2>
        </div>
        <div className="overflow-x-auto">
          <table className="w-full text-sm text-left">
            <thead className="bg-slate-50/80 dark:bg-slate-900/50 text-[11px] uppercase tracking-wider text-slate-500 dark:text-slate-400 border-b border-slate-200 dark:border-slate-800">
              <tr>
                <th className="px-4 py-3">Warehouse / SKU</th>
                <th className="px-4 py-3">Signal</th>
                <th className="px-4 py-3 text-right">Depletion Est.</th>
                <th className="px-4 py-3 text-right">Suggested Reorder</th>
                <th className="px-4 py-3">Status</th>
                <th className="px-4 py-3 text-right">Review</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-slate-100 dark:divide-slate-800">
              {recommendations.length === 0 ? (
                <tr><td colSpan={6} className="px-4 py-6 text-center text-slate-400 dark:text-slate-500">No inventory recommendations yet.</td></tr>
              ) : (
                recommendations.map((r) => (
                  <tr key={r.id} className="hover:bg-slate-50/60 dark:hover:bg-slate-800/40">
                    <td className="px-4 py-3">
                      <div className="font-mono font-semibold text-slate-900 dark:text-white">{r.sku}</div>
                      <div className="text-xs text-slate-500 dark:text-slate-400">{r.warehouseCode} • {r.reason}</div>
                    </td>
                    <td className="px-4 py-3 text-xs font-semibold text-slate-900 dark:text-white">{r.recommendationType}</td>
                    <td className="px-4 py-3 text-right text-xs tabular-nums text-slate-700 dark:text-slate-300">
                      {r.estimatedDaysToDepletion != null ? `${r.estimatedDaysToDepletion}d (${r.estimatedDepletionDate})` : 'Low velocity'}
                    </td>
                    <td className="px-4 py-3 text-right font-semibold tabular-nums text-slate-900 dark:text-white">
                      {r.recommendedReorderQty} units (ROP {r.suggestedReorderPoint})
                    </td>
                    <td className="px-4 py-3"><StatusBadge status={r.status} /></td>
                    <td className="px-4 py-3 text-right">
                      {r.status === 'OPEN' ? (
                        <div className="inline-flex gap-2">
                          <button
                            type="button"
                            onClick={() => handleRecReview(r.id, 'PO_REQUESTED')}
                            className="p-1.5 rounded bg-emerald-600 text-white hover:bg-emerald-700 transition-colors"
                            title="Approve Reorder Request"
                          >
                            <Check className="w-3.5 h-3.5" />
                          </button>
                          <button
                            type="button"
                            onClick={() => handleRecReview(r.id, 'DISMISSED')}
                            className="p-1.5 rounded border border-slate-300 dark:border-slate-700 text-slate-600 dark:text-slate-300 hover:bg-slate-50 dark:hover:bg-slate-800 transition-colors"
                            title="Dismiss"
                          >
                            <X className="w-3.5 h-3.5" />
                          </button>
                        </div>
                      ) : (
                        <span className="text-xs text-slate-400 dark:text-slate-500">Reviewed</span>
                      )}
                    </td>
                  </tr>
                ))
              )}
            </tbody>
          </table>
        </div>
      </div>

      {/* Payment Anomalies */}
      <div className="erp-card overflow-hidden">
        <div className="px-5 py-4 border-b border-slate-200 dark:border-slate-800">
          <h2 className="text-base font-semibold text-slate-900 dark:text-white">
            Payment &amp; Reconciliation Anomaly Signals (Review Signals Only)
          </h2>
        </div>
        <div className="overflow-x-auto">
          <table className="w-full text-sm text-left">
            <thead className="bg-slate-50/80 dark:bg-slate-900/50 text-[11px] uppercase tracking-wider text-slate-500 dark:text-slate-400 border-b border-slate-200 dark:border-slate-800">
              <tr>
                <th className="px-4 py-3">Source</th>
                <th className="px-4 py-3">Type / Severity</th>
                <th className="px-4 py-3">Reason</th>
                <th className="px-4 py-3">Status</th>
                <th className="px-4 py-3 text-right">Action</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-slate-100 dark:divide-slate-800">
              {anomalies.length === 0 ? (
                <tr><td colSpan={5} className="px-4 py-6 text-center text-slate-400 dark:text-slate-500">No anomalies flagged.</td></tr>
              ) : (
                anomalies.map((a) => (
                  <tr key={a.id} className="hover:bg-slate-50/60 dark:hover:bg-slate-800/40">
                    <td className="px-4 py-3 font-mono text-xs text-slate-600 dark:text-slate-400">{a.sourceType} #{a.sourceId}</td>
                    <td className="px-4 py-3">
                      <div className="font-semibold text-xs text-slate-900 dark:text-white">{a.anomalyType}</div>
                      <div className="text-xs text-rose-600 dark:text-rose-400">{a.severity} (score {a.score})</div>
                    </td>
                    <td className="px-4 py-3 text-xs text-slate-600 dark:text-slate-300">{a.reason}</td>
                    <td className="px-4 py-3"><StatusBadge status={a.status} /></td>
                    <td className="px-4 py-3 text-right">
                      {a.status === 'PENDING_REVIEW' ? (
                        <div className="inline-flex gap-2">
                          <button
                            type="button"
                            onClick={() => handleAnomalyReview(a.id, 'CONFIRMED_ISSUE')}
                            className="px-2.5 py-1 rounded-md bg-rose-600 hover:bg-rose-700 text-white text-xs font-semibold transition-colors"
                          >
                            Confirm Issue
                          </button>
                          <button
                            type="button"
                            onClick={() => handleAnomalyReview(a.id, 'REVIEWED_FALSE_POSITIVE')}
                            className="px-2.5 py-1 rounded-md border border-slate-300 dark:border-slate-700 text-slate-700 dark:text-slate-300 hover:bg-slate-50 dark:hover:bg-slate-800 text-xs font-semibold transition-colors"
                          >
                            False Positive
                          </button>
                        </div>
                      ) : (
                        <span className="text-xs text-slate-400 dark:text-slate-500">{a.reviewNotes || 'Reviewed'}</span>
                      )}
                    </td>
                  </tr>
                ))
              )}
            </tbody>
          </table>
        </div>
      </div>
    </div>
  );
}
