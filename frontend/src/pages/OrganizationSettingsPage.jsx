import React, { useCallback, useEffect, useState } from 'react';
import { Building2, Globe, Save } from 'lucide-react';
import { saasApi } from '../api/saasApi';
import { useAuth } from '../context/AuthContext';
import StatusBadge from '../components/StatusBadge';

export default function OrganizationSettingsPage() {
  const { user, updateOrgMeta } = useAuth();
  const isSuperAdmin = (user?.roles || []).includes('SUPER_ADMIN');
  const [profile, setProfile] = useState({ name: '', taxId: '', contactEmail: '', baseCurrency: 'INR', timezone: 'Asia/Kolkata' });
  const [config, setConfig] = useState({
    reservationTtlMinutes: 30,
    orderExpiryMinutes: 60,
    defaultTaxRate: '0.0000',
    allowBackorders: false,
    autoSplitWarehouses: true,
    invoicePrefix: 'INV',
  });
  const [platformOrgs, setPlatformOrgs] = useState([]);
  const [loading, setLoading] = useState(true);
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState('');
  const [notice, setNotice] = useState('');

  const load = useCallback(async () => {
    setLoading(true);
    setError('');
    try {
      if (user?.organizationId) {
        const overview = await saasApi.getOrgOverview();
        setProfile({
          name: overview.name || '',
          taxId: overview.taxId || '',
          contactEmail: overview.contactEmail || '',
          baseCurrency: overview.baseCurrency || 'INR',
          timezone: overview.timezone || 'Asia/Kolkata',
        });
        if (overview.configuration) {
          setConfig({
            reservationTtlMinutes: overview.configuration.reservationTtlMinutes,
            orderExpiryMinutes: overview.configuration.orderExpiryMinutes,
            defaultTaxRate: String(overview.configuration.defaultTaxRate),
            allowBackorders: overview.configuration.allowBackorders,
            autoSplitWarehouses: overview.configuration.autoSplitWarehouses,
            invoicePrefix: overview.configuration.invoicePrefix,
          });
        }
      }
      if (isSuperAdmin) {
        const plat = await saasApi.listPlatformOrgs({ page: 0, size: 50 });
        setPlatformOrgs(plat.items || []);
      }
    } catch (err) {
      setError(err.message);
    } finally {
      setLoading(false);
    }
  }, [isSuperAdmin, user?.organizationId]);

  useEffect(() => {
    load();
  }, [load]);

  const handleSaveProfile = async (e) => {
    e.preventDefault();
    setSaving(true);
    setError('');
    setNotice('');
    try {
      await saasApi.updateOrgProfile(profile);
      updateOrgMeta?.({ baseCurrency: profile.baseCurrency, organizationName: profile.name });
      setNotice('Organization profile saved.');
    } catch (err) {
      setError(err.message);
    } finally {
      setSaving(false);
    }
  };

  const handleSaveConfig = async (e) => {
    e.preventDefault();
    setSaving(true);
    setError('');
    setNotice('');
    try {
      await saasApi.updateTenantConfig({
        ...config,
        reservationTtlMinutes: Number(config.reservationTtlMinutes),
        orderExpiryMinutes: Number(config.orderExpiryMinutes),
        defaultTaxRate: Number(config.defaultTaxRate),
      });
      setNotice('Tenant configuration updated.');
    } catch (err) {
      setError(err.message);
    } finally {
      setSaving(false);
    }
  };

  return (
    <div className="space-y-6">
      <div>
        <h1 className="text-2xl font-bold tracking-tight text-slate-900 dark:text-white">Organization &amp; Workspace Settings</h1>
        <p className="text-sm text-slate-500 dark:text-slate-400 mt-0.5">
          Company profile, reservation/order rules &amp; tenant management
        </p>
      </div>

      {error && <div className="p-3 rounded-lg bg-rose-50 dark:bg-rose-950/40 border border-rose-200 dark:border-rose-800/60 text-rose-700 dark:text-rose-300 text-sm">{error}</div>}
      {notice && <div className="p-3 rounded-lg bg-emerald-50 dark:bg-emerald-950/40 border border-emerald-200 dark:border-emerald-800/60 text-emerald-700 dark:text-emerald-300 text-sm">{notice}</div>}

      {loading ? (
        <div className="p-8 text-center text-slate-400 dark:text-slate-500">Loading settings...</div>
      ) : (
        <>
          {user?.organizationId && (
            <div className="grid grid-cols-1 lg:grid-cols-2 gap-6">
              <form onSubmit={handleSaveProfile} className="erp-card p-5 space-y-4">
                <div className="flex items-center gap-2 font-semibold text-slate-900 dark:text-white">
                  <Building2 className="w-4 h-4 text-blue-600 dark:text-blue-400" /> Organization Profile
                </div>
                <div className="grid grid-cols-1 md:grid-cols-2 gap-3">
                  <div className="md:col-span-2">
                    <label className="block text-xs font-semibold text-slate-600 dark:text-slate-300 mb-1">Organization Name</label>
                    <input
                      type="text"
                      required
                      value={profile.name}
                      onChange={(e) => setProfile({ ...profile, name: e.target.value })}
                      className="erp-input"
                    />
                  </div>
                  <div>
                    <label className="block text-xs font-semibold text-slate-600 dark:text-slate-300 mb-1">GSTIN / Tax ID</label>
                    <input
                      type="text"
                      placeholder="27AABCP1234F1Z5"
                      value={profile.taxId}
                      onChange={(e) => setProfile({ ...profile, taxId: e.target.value })}
                      className="erp-input font-mono uppercase"
                    />
                  </div>
                  <div>
                    <label className="block text-xs font-semibold text-slate-600 dark:text-slate-300 mb-1">Base Currency</label>
                    <select
                      required
                      value={profile.baseCurrency}
                      onChange={(e) => setProfile({ ...profile, baseCurrency: e.target.value.toUpperCase() })}
                      className="erp-input font-mono"
                    >
                      <option value="INR">INR — Indian Rupee (₹)</option>
                      <option value="USD">USD — US Dollar ($)</option>
                      <option value="EUR">EUR — Euro (€)</option>
                      <option value="GBP">GBP — British Pound (£)</option>
                      <option value="AED">AED — UAE Dirham</option>
                      {!['INR', 'USD', 'EUR', 'GBP', 'AED'].includes(profile.baseCurrency) && profile.baseCurrency && (
                        <option value={profile.baseCurrency}>{profile.baseCurrency}</option>
                      )}
                    </select>
                  </div>
                  <div>
                    <label className="block text-xs font-semibold text-slate-600 dark:text-slate-300 mb-1">Contact Email</label>
                    <input
                      type="email"
                      required
                      value={profile.contactEmail}
                      onChange={(e) => setProfile({ ...profile, contactEmail: e.target.value })}
                      className="erp-input"
                    />
                  </div>
                  <div>
                    <label className="block text-xs font-semibold text-slate-600 dark:text-slate-300 mb-1">Timezone</label>
                    <select
                      required
                      value={profile.timezone}
                      onChange={(e) => setProfile({ ...profile, timezone: e.target.value })}
                      className="erp-input"
                    >
                      <option value="Asia/Kolkata">Asia/Kolkata (IST, UTC+05:30)</option>
                      <option value="UTC">UTC</option>
                      <option value="Asia/Dubai">Asia/Dubai (GST)</option>
                      <option value="Europe/London">Europe/London (GMT/BST)</option>
                      <option value="America/New_York">America/New_York (EST/EDT)</option>
                      {!['Asia/Kolkata', 'UTC', 'Asia/Dubai', 'Europe/London', 'America/New_York'].includes(profile.timezone) && profile.timezone && (
                        <option value={profile.timezone}>{profile.timezone}</option>
                      )}
                    </select>
                  </div>
                </div>
                <button
                  type="submit"
                  disabled={saving}
                  className="erp-btn-primary inline-flex items-center gap-2 text-sm"
                >
                  <Save className="w-4 h-4" /> Save Profile
                </button>
              </form>

              <form onSubmit={handleSaveConfig} className="erp-card p-5 space-y-4">
                <div className="font-semibold text-slate-900 dark:text-white">Operational Configuration</div>
                <div className="grid grid-cols-1 md:grid-cols-2 gap-3">
                  <div>
                    <label className="block text-xs font-semibold text-slate-600 dark:text-slate-300 mb-1">Reservation TTL (min)</label>
                    <input
                      type="number"
                      min="5"
                      max="1440"
                      value={config.reservationTtlMinutes}
                      onChange={(e) => setConfig({ ...config, reservationTtlMinutes: e.target.value })}
                      className="erp-input"
                    />
                  </div>
                  <div>
                    <label className="block text-xs font-semibold text-slate-600 dark:text-slate-300 mb-1">Order Expiry (min)</label>
                    <input
                      type="number"
                      min="5"
                      max="2880"
                      value={config.orderExpiryMinutes}
                      onChange={(e) => setConfig({ ...config, orderExpiryMinutes: e.target.value })}
                      className="erp-input"
                    />
                  </div>
                  <div>
                    <label className="block text-xs font-semibold text-slate-600 dark:text-slate-300 mb-1">Default Tax Rate</label>
                    <input
                      type="number"
                      step="0.0001"
                      min="0"
                      value={config.defaultTaxRate}
                      onChange={(e) => setConfig({ ...config, defaultTaxRate: e.target.value })}
                      className="erp-input"
                    />
                  </div>
                  <div>
                    <label className="block text-xs font-semibold text-slate-600 dark:text-slate-300 mb-1">Invoice Prefix</label>
                    <input
                      type="text"
                      maxLength={16}
                      value={config.invoicePrefix}
                      onChange={(e) => setConfig({ ...config, invoicePrefix: e.target.value.toUpperCase() })}
                      className="erp-input font-mono"
                    />
                  </div>
                </div>
                <div className="flex flex-wrap gap-4 text-xs text-slate-700 dark:text-slate-300">
                  <label className="inline-flex items-center gap-2 cursor-pointer">
                    <input
                      type="checkbox"
                      checked={config.allowBackorders}
                      onChange={(e) => setConfig({ ...config, allowBackorders: e.target.checked })}
                      className="rounded border-slate-300 dark:border-slate-600 text-blue-600 focus:ring-blue-500"
                    />
                    Allow Backorders
                  </label>
                  <label className="inline-flex items-center gap-2 cursor-pointer">
                    <input
                      type="checkbox"
                      checked={config.autoSplitWarehouses}
                      onChange={(e) => setConfig({ ...config, autoSplitWarehouses: e.target.checked })}
                      className="rounded border-slate-300 dark:border-slate-600 text-blue-600 focus:ring-blue-500"
                    />
                    Auto-Split Multi-Warehouse
                  </label>
                </div>
                <button
                  type="submit"
                  disabled={saving}
                  className="inline-flex items-center gap-2 px-4 py-2 rounded-lg bg-slate-900 dark:bg-slate-800 hover:bg-slate-800 dark:hover:bg-slate-700 text-white text-sm font-semibold transition-colors"
                >
                  <Save className="w-4 h-4" /> Save Configuration
                </button>
              </form>
            </div>
          )}

          {isSuperAdmin && (
            <div className="erp-card overflow-hidden">
              <div className="px-5 py-4 border-b border-slate-200 dark:border-slate-800 flex items-center gap-2">
                <Globe className="w-4 h-4 text-blue-600 dark:text-blue-400" />
                <h2 className="text-base font-semibold text-slate-900 dark:text-white">Platform Super-Admin — Registered Organizations</h2>
              </div>
              <div className="overflow-x-auto">
                <table className="w-full text-sm text-left">
                  <thead className="bg-slate-50/80 dark:bg-slate-900/50 text-[11px] uppercase tracking-wider text-slate-500 dark:text-slate-400 border-b border-slate-200 dark:border-slate-800">
                    <tr>
                      <th className="px-4 py-3">Code / Name</th>
                      <th className="px-4 py-3">Plan</th>
                      <th className="px-4 py-3">Sub Status</th>
                      <th className="px-4 py-3 text-right">Users</th>
                      <th className="px-4 py-3 text-right">Warehouses</th>
                      <th className="px-4 py-3 text-right">Monthly Orders</th>
                    </tr>
                  </thead>
                  <tbody className="divide-y divide-slate-100 dark:divide-slate-800">
                    {platformOrgs.map((o) => (
                      <tr key={o.organizationId} className="hover:bg-slate-50/60 dark:hover:bg-slate-800/40">
                        <td className="px-4 py-3">
                          <div className="font-semibold text-slate-900 dark:text-white">{o.name}</div>
                          <div className="text-xs font-mono text-slate-500 dark:text-slate-400">{o.code}</div>
                        </td>
                        <td className="px-4 py-3 font-mono text-xs text-slate-700 dark:text-slate-300">{o.planCode}</td>
                        <td className="px-4 py-3"><StatusBadge status={o.subscriptionStatus} /></td>
                        <td className="px-4 py-3 text-right tabular-nums text-slate-700 dark:text-slate-300">{o.activeUsersCount}</td>
                        <td className="px-4 py-3 text-right tabular-nums text-slate-700 dark:text-slate-300">{o.warehousesCount}</td>
                        <td className="px-4 py-3 text-right tabular-nums text-slate-700 dark:text-slate-300">{o.monthlyOrdersCount}</td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            </div>
          )}
        </>
      )}
      <div className="erp-card p-5 flex flex-wrap items-center justify-between gap-4">
        <div>
          <div className="text-xs font-semibold uppercase tracking-wider text-brand-600 dark:text-brand-400">
            Platform Ownership &amp; Edition
          </div>
          <div className="mt-1 text-sm font-semibold text-navy-900 dark:text-white">
            FlowOps 360 — India Order-to-Cash &amp; Fulfillment Platform
          </div>
          <p className="text-xs text-slate-500 dark:text-slate-400 mt-0.5">
            Designed &amp; built in India • Project Owner: <span className="font-semibold text-slate-700 dark:text-slate-200">Rajashri Patil</span>
          </p>
        </div>
        <div className="flex items-center gap-2 text-xs font-mono">
          <span className="px-2.5 py-1 rounded-lg bg-slate-100 dark:bg-slate-800/80 text-slate-700 dark:text-slate-300 border border-slate-200 dark:border-slate-700">
            INR (₹) • IST (UTC+05:30)
          </span>
        </div>
      </div>
    </div>
  );
}
