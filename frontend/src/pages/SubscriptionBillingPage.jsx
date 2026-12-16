import React, { useCallback, useEffect, useState } from 'react';
import { CreditCard, Layers, Receipt, ShieldAlert } from 'lucide-react';
import { saasApi } from '../api/saasApi';
import { useOrgCurrency } from '../context/AuthContext';
import { formatLocalizedCurrency } from '../utils/currency';
import Pagination from '../components/Pagination';
import StatusBadge from '../components/StatusBadge';

function UsageBar({ label, used, limit }) {
  const pct = limit > 0 ? Math.min(100, Math.round((used / limit) * 100)) : 0;
  return (
    <div className="space-y-1.5">
      <div className="flex justify-between text-xs">
        <span className="font-medium text-slate-600 dark:text-slate-300">{label}</span>
        <span className="font-semibold text-slate-900 dark:text-white tabular-nums">
          {used} / {limit} ({pct}%)
        </span>
      </div>
      <div className="h-2 rounded-full bg-slate-100 dark:bg-slate-800 overflow-hidden">
        <div
          className={`h-full rounded-full transition-all duration-500 ${pct >= 90 ? 'bg-rose-600' : 'bg-brand-600'}`}
          style={{ width: `${pct}%` }}
        />
      </div>
    </div>
  );
}

export default function SubscriptionBillingPage() {
  const orgCurrency = useOrgCurrency();
  const [plans, setPlans] = useState([]);
  const [sub, setSub] = useState(null);
  const [billingData, setBillingData] = useState({ items: [], page: 0, totalPages: 0, totalElements: 0 });
  const [billingCycle, setBillingCycle] = useState('MONTHLY');
  const [page, setPage] = useState(0);
  const [loading, setLoading] = useState(true);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  const [notice, setNotice] = useState('');

  const load = useCallback(async () => {
    setLoading(true);
    setError('');
    try {
      const [plansRes, curRes, billRes] = await Promise.all([
        saasApi.listPlans(),
        saasApi.getCurrentSubscription(),
        saasApi.listBillingHistory({ page, size: 10 }).catch(() => ({ items: [], page: 0, totalPages: 0, totalElements: 0 })),
      ]);
      setPlans(plansRes || []);
      setSub(curRes);
      setBillingData(billRes);
    } catch (err) {
      setError(err.message);
    } finally {
      setLoading(false);
    }
  }, [page]);

  useEffect(() => {
    load();
  }, [load]);

  const handleSwitch = async (planCode) => {
    setBusy(true);
    setError('');
    setNotice('');
    try {
      const updated = await saasApi.switchPlan(planCode, billingCycle);
      setSub(updated);
      setNotice(`Subscription updated to ${updated.plan?.name} (${billingCycle}).`);
      await load();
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
      const updated = await saasApi.cancelSubscription('Cancelled by organization admin');
      setSub(updated);
      setNotice('Subscription cancelled.');
      await load();
    } catch (err) {
      setError(err.message);
    } finally {
      setBusy(false);
    }
  };

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-4">
        <div>
          <h1 className="text-2xl font-bold tracking-tight text-slate-900 dark:text-white">Subscription &amp; Billing</h1>
          <p className="text-sm text-slate-500 dark:text-slate-400 mt-0.5">
            Plan tiers, feature access, monthly usage limits &amp; billing ledger
          </p>
        </div>
        <div className="inline-flex rounded-lg border border-slate-200 dark:border-slate-700 bg-white dark:bg-[#10121A] p-1 text-xs font-semibold">
          {['MONTHLY', 'ANNUAL'].map((c) => (
            <button
              key={c}
              type="button"
              onClick={() => setBillingCycle(c)}
              className={`px-3 py-1.5 rounded-md transition-colors ${billingCycle === c ? 'bg-brand-600 text-white shadow-sm' : 'text-slate-600 dark:text-slate-300 hover:text-navy-900 dark:hover:text-white'}`}
            >
              {c}
            </button>
          ))}
        </div>
      </div>

      {error && <div className="p-3 rounded-lg bg-rose-50 dark:bg-rose-950/40 border border-rose-200 dark:border-rose-800/60 text-rose-700 dark:text-rose-300 text-sm">{error}</div>}
      {notice && <div className="p-3 rounded-lg bg-emerald-50 dark:bg-emerald-950/40 border border-emerald-200 dark:border-emerald-800/60 text-emerald-700 dark:text-emerald-300 text-sm">{notice}</div>}

      {loading ? (
        <div className="p-8 text-center text-slate-400 dark:text-slate-500">Loading subscription details...</div>
      ) : sub ? (
        <div className="grid grid-cols-1 lg:grid-cols-3 gap-6">
          <div className="erp-card p-5 space-y-3">
            <div className="flex items-center justify-between">
              <div className="flex items-center gap-2 text-slate-900 dark:text-white font-semibold">
                <CreditCard className="w-4 h-4 text-brand-600 dark:text-brand-400" /> Current Plan
              </div>
              <StatusBadge status={sub.status} />
            </div>
            <div className="text-2xl font-bold text-slate-900 dark:text-white">{sub.plan?.name}</div>
            <p className="text-xs text-slate-500 dark:text-slate-400">{sub.plan?.description}</p>
            <div className="text-xs text-slate-600 dark:text-slate-300 pt-2 border-t border-slate-100 dark:border-slate-800 space-y-1">
              <div>Cycle: <strong className="text-slate-900 dark:text-white">{sub.billingCycle}</strong></div>
              <div>Period Ends: {sub.currentPeriodEnd ? new Date(sub.currentPeriodEnd).toLocaleDateString() : '-'}</div>
              <div>Forecast Calls This Month: <strong className="text-slate-900 dark:text-white">{sub.usage?.aiCallsCount ?? 0}</strong></div>
            </div>
            {sub.status !== 'CANCELLED' && sub.status !== 'EXPIRED' && (
              <button
                type="button"
                disabled={busy}
                onClick={handleCancel}
                className="w-full mt-2 inline-flex items-center justify-center gap-1.5 px-3 py-2 rounded-lg border border-rose-300 dark:border-rose-700/60 text-rose-700 dark:text-rose-300 hover:bg-rose-50 dark:hover:bg-rose-950/40 text-xs font-semibold transition-colors"
              >
                <ShieldAlert className="w-3.5 h-3.5" /> Cancel Subscription
              </button>
            )}
          </div>

          <div className="lg:col-span-2 erp-card p-5 space-y-4">
            <h2 className="text-base font-semibold text-slate-900 dark:text-white">Plan Usage Limits ({sub.usage?.periodYm})</h2>
            <UsageBar label="Active Users" used={sub.usage?.activeUsersCount || 0} limit={sub.usage?.maxUsers || 1} />
            <UsageBar label="Active Warehouses" used={sub.usage?.warehousesCount || 0} limit={sub.usage?.maxWarehouses || 1} />
            <UsageBar label="Monthly Orders" used={sub.usage?.ordersCount || 0} limit={sub.usage?.maxMonthlyOrders || 1} />
            <div className="pt-2 flex flex-wrap gap-1.5">
              {(sub.plan?.enabledFeatures || []).map((f) => (
                <span key={f} className="px-2 py-0.5 rounded bg-indigo-50 dark:bg-indigo-950/60 text-brand-700 dark:text-brand-300 text-[11px] font-mono">
                  {f}
                </span>
              ))}
            </div>
          </div>
        </div>
      ) : null}

      {/* Available Upgrade Plans (balanced grid without duplicate or orphan cards) */}
      {(() => {
        const hasPro = plans.some((p) => p.code === 'PROFESSIONAL');
        const visiblePlans = plans.filter((p) => {
          if (p.code === 'TRIAL') return false;
          if (hasPro && p.code === 'GROWTH') return false;
          return true;
        });
        const gridCols = visiblePlans.length >= 4 ? 'lg:grid-cols-4' : visiblePlans.length === 2 ? 'md:grid-cols-2' : 'md:grid-cols-3';
        return (
          <div className={`grid grid-cols-1 ${gridCols} gap-4`}>
            {visiblePlans.map((p) => {
              const isCurrent = sub?.plan?.code === p.code && sub?.effective;
              const price = billingCycle === 'ANNUAL' ? p.annualPrice : p.monthlyPrice;
              return (
                <div
                  key={p.id}
                  className={`erp-card-hover p-5 flex flex-col justify-between ${
                    isCurrent ? 'border-brand-600 ring-1 ring-brand-600 dark:border-brand-500 dark:ring-brand-500' : ''
                  }`}
                >
                  <div className="space-y-2.5">
                    <div className="flex items-center justify-between gap-2">
                      <div className="flex items-center gap-2 text-xs font-semibold uppercase text-brand-600 dark:text-brand-400">
                        <Layers className="w-3.5 h-3.5" /> {p.code}
                      </div>
                      {p.code === 'PROFESSIONAL' && !isCurrent && (
                        <span className="px-2 py-0.5 rounded-full bg-indigo-50 dark:bg-indigo-950/70 text-brand-700 dark:text-brand-300 text-[10px] font-semibold">
                          Recommended
                        </span>
                      )}
                    </div>
                    <h3 className="text-lg font-bold text-slate-900 dark:text-white">{p.name}</h3>
                    <div className="text-2xl font-bold text-slate-900 dark:text-white tabular-nums">
                      {formatLocalizedCurrency(price, sub?.subscription?.currency || orgCurrency, 0)}
                      <span className="text-xs font-normal text-slate-500 dark:text-slate-400">/{billingCycle === 'ANNUAL' ? 'yr' : 'mo'}</span>
                    </div>
                    <p className="text-xs text-slate-500 dark:text-slate-400">{p.description}</p>
                    <ul className="text-xs text-slate-600 dark:text-slate-300 space-y-1.5 pt-3 border-t border-slate-100 dark:border-slate-800">
                      <li>Up to {p.maxUsers} users</li>
                      <li>Up to {p.maxWarehouses} warehouses</li>
                      <li>Up to {p.maxMonthlyOrders.toLocaleString('en-IN')} orders/mo</li>
                    </ul>
                  </div>
                  <button
                    type="button"
                    disabled={busy || isCurrent}
                    onClick={() => handleSwitch(p.code)}
                    className={`mt-5 w-full py-2 rounded-lg text-xs font-semibold transition ${
                      isCurrent
                        ? 'bg-indigo-50 dark:bg-indigo-950/60 text-brand-700 dark:text-brand-300 border border-indigo-200 dark:border-indigo-800 cursor-default'
                        : 'erp-btn-primary'
                    }`}
                  >
                    {isCurrent ? 'Current Plan' : `Select ${p.name}`}
                  </button>
                </div>
              );
            })}
          </div>
        );
      })()}

      {/* Billing History */}
      <div className="erp-card overflow-hidden">
        <div className="px-5 py-4 border-b border-slate-200 dark:border-slate-800 flex items-center gap-2">
          <Receipt className="w-4 h-4 text-brand-600 dark:text-brand-400" />
          <h2 className="text-base font-semibold text-slate-900 dark:text-white">Billing History</h2>
        </div>
        <div className="overflow-x-auto">
          <table className="w-full text-sm text-left">
            <thead className="bg-slate-50/80 dark:bg-slate-900/50 text-[11px] uppercase tracking-wider text-slate-500 dark:text-slate-400 border-b border-slate-200 dark:border-slate-800">
              <tr>
                <th className="px-4 py-3">Invoice Ref</th>
                <th className="px-4 py-3">Description</th>
                <th className="px-4 py-3">Provider</th>
                <th className="px-4 py-3 text-right">Amount</th>
                <th className="px-4 py-3">Status</th>
                <th className="px-4 py-3">Billed At</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-slate-100 dark:divide-slate-800">
              {(billingData.items || []).length === 0 ? (
                <tr><td colSpan={6} className="px-4 py-6 text-center text-slate-400 dark:text-slate-500">No billing charges yet.</td></tr>
              ) : (
                billingData.items.map((b) => (
                  <tr key={b.id} className="hover:bg-slate-50/60 dark:hover:bg-slate-800/40">
                    <td className="px-4 py-3 font-mono text-xs font-semibold text-slate-900 dark:text-white">{b.invoiceReference}</td>
                    <td className="px-4 py-3 text-slate-600 dark:text-slate-300">{b.description}</td>
                    <td className="px-4 py-3 text-xs text-slate-600 dark:text-slate-400">{b.billingProvider}</td>
                    <td className="px-4 py-3 text-right font-semibold tabular-nums text-slate-900 dark:text-white">{b.currency} {Number(b.amount).toFixed(2)}</td>
                    <td className="px-4 py-3"><StatusBadge status={b.status} /></td>
                    <td className="px-4 py-3 text-xs text-slate-500 dark:text-slate-400">{b.billedAt ? new Date(b.billedAt).toLocaleString() : '-'}</td>
                  </tr>
                ))
              )}
            </tbody>
          </table>
        </div>
        <Pagination
          page={billingData.page || 0}
          totalPages={billingData.totalPages || 0}
          totalElements={billingData.totalElements || 0}
          onPageChange={setPage}
        />
      </div>
    </div>
  );
}
