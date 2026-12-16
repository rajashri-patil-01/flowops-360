import React, { useCallback, useEffect, useState } from 'react';
import { LockOpen, Plus, Shield, UserCheck } from 'lucide-react';
import { opsApi } from '../api/opsApi';
import { useToast } from '../components/ui/ToastContext';
import DataTable from '../components/ui/DataTable';
import Modal from '../components/ui/Modal';
import StatusBadge from '../components/StatusBadge';
import { ErrorState } from '../components/ui/EmptyState';

const ORG_ROLES = [
  'ORGANIZATION_ADMIN',
  'SALES_MANAGER',
  'INVENTORY_MANAGER',
  'WAREHOUSE_STAFF',
  'FINANCE_MANAGER',
  'CUSTOMER',
];

export default function UserManagementPage() {
  const toast = useToast();
  const [data, setData] = useState({ items: [], page: 0, totalPages: 0, totalElements: 0 });
  const [page, setPage] = useState(0);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');

  const [modalOpen, setModalOpen] = useState(false);
  const [form, setForm] = useState({ email: '', fullName: '', password: '', roleName: 'SALES_MANAGER' });
  const [saving, setSaving] = useState(false);

  const load = useCallback(async () => {
    setLoading(true);
    setError('');
    try {
      const res = await opsApi.listUsers({ page, size: 20 });
      setData(res || { items: [], page: 0, totalPages: 0, totalElements: 0 });
    } catch (err) {
      setError(err.message);
    } finally {
      setLoading(false);
    }
  }, [page]);

  useEffect(() => {
    load();
  }, [load]);

  const handleCreate = async (e) => {
    e.preventDefault();
    setSaving(true);
    try {
      await opsApi.createUser(form);
      toast.success(`Provisioned user ${form.email}`);
      setForm({ email: '', fullName: '', password: '', roleName: 'SALES_MANAGER' });
      setModalOpen(false);
      await load();
    } catch (err) {
      toast.error(err.message);
    } finally {
      setSaving(false);
    }
  };

  const handleToggleStatus = async (u) => {
    try {
      const nextStatus = u.status === 'ACTIVE' ? 'DISABLED' : 'ACTIVE';
      await opsApi.updateUserStatus(u.id, { status: nextStatus, unlockAccount: true });
      toast.success(`${u.email} marked ${nextStatus}`);
      await load();
    } catch (err) {
      toast.error(err.message);
    }
  };

  const handleUnlock = async (u) => {
    try {
      await opsApi.updateUserStatus(u.id, { status: 'ACTIVE', unlockAccount: true });
      toast.success(`Unlocked ${u.email}`);
      await load();
    } catch (err) {
      toast.error(err.message);
    }
  };

  return (
    <div className="space-y-5">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <h1 className="text-2xl font-bold tracking-tight text-slate-900 dark:text-white flex items-center gap-2">
            <UserCheck className="w-6 h-6 text-brand-600 dark:text-brand-400" /> User &amp; Access Management
          </h1>
          <p className="text-sm text-slate-500 dark:text-slate-400 mt-0.5">
            Team provisioning, role assignments, lockout controls &amp; seat quota enforcement
          </p>
        </div>
        <button
          type="button"
          onClick={() => setModalOpen(true)}
          className="erp-btn-primary inline-flex items-center gap-1.5 text-xs"
        >
          <Plus className="w-4 h-4" /> Add Team Member
        </button>
      </div>

      {error && <ErrorState message={error} onRetry={load} />}

      <DataTable
        loading={loading}
        rows={data.items || []}
        page={data.page}
        totalPages={data.totalPages}
        totalElements={data.totalElements}
        onPageChange={setPage}
        emptyTitle="No users found"
        columns={[
          {
            key: 'fullName',
            label: 'Team Member',
            render: (u) => (
              <div>
                <div className="font-semibold text-slate-900 dark:text-white">{u.fullName}</div>
                <div className="text-xs text-slate-500 dark:text-slate-400">{u.email}</div>
              </div>
            ),
          },
          {
            key: 'roles',
            label: 'Role',
            render: (u) => (
              <div className="flex flex-wrap gap-1">
                {(u.roles || []).map((r) => (
                  <span key={r} className="inline-flex items-center gap-1 px-2 py-0.5 rounded bg-indigo-50 dark:bg-indigo-950/60 text-brand-700 dark:text-brand-300 text-[11px] font-semibold">
                    <Shield className="w-3 h-3" /> {r}
                  </span>
                ))}
              </div>
            ),
          },
          { key: 'status', label: 'Account Status', render: (u) => <StatusBadge status={u.locked ? 'EXPIRED' : u.status} label={u.locked ? 'LOCKED' : u.status} /> },
          {
            key: 'lastLoginAt',
            label: 'Last Sign-In',
            render: (u) => (
              <span className="text-xs text-slate-500 dark:text-slate-400">
                {u.lastLoginAt ? new Date(u.lastLoginAt).toLocaleString() : 'Never'}
              </span>
            ),
          },
          {
            key: 'actions',
            label: 'Controls',
            align: 'right',
            render: (u) => (
              <div className="inline-flex items-center gap-2">
                {u.locked && (
                  <button type="button" onClick={() => handleUnlock(u)} className="inline-flex items-center gap-1 text-xs font-semibold text-amber-600 dark:text-amber-400 hover:underline">
                    <LockOpen className="w-3.5 h-3.5" /> Unlock
                  </button>
                )}
                <button
                  type="button"
                  onClick={() => handleToggleStatus(u)}
                  className={`text-xs font-semibold hover:underline ${u.status === 'ACTIVE' ? 'text-rose-600 dark:text-rose-400' : 'text-emerald-600 dark:text-emerald-400'}`}
                >
                  {u.status === 'ACTIVE' ? 'Disable' : 'Activate'}
                </button>
              </div>
            ),
          },
        ]}
      />

      <Modal open={modalOpen} title="Add Organization Team Member" onClose={() => setModalOpen(false)}>
        <form onSubmit={handleCreate} className="space-y-3 text-sm">
          <div>
            <label className="block text-xs font-semibold uppercase text-slate-500 dark:text-slate-400 mb-1">Full Name</label>
            <input required value={form.fullName} onChange={(e) => setForm({ ...form, fullName: e.target.value })} className="erp-input" />
          </div>
          <div>
            <label className="block text-xs font-semibold uppercase text-slate-500 dark:text-slate-400 mb-1">Work Email</label>
            <input type="email" required value={form.email} onChange={(e) => setForm({ ...form, email: e.target.value })} className="erp-input" />
          </div>
          <div>
            <label className="block text-xs font-semibold uppercase text-slate-500 dark:text-slate-400 mb-1">Temporary Password (min 8 chars)</label>
            <input type="password" minLength={8} required value={form.password} onChange={(e) => setForm({ ...form, password: e.target.value })} className="erp-input" />
          </div>
          <div>
            <label className="block text-xs font-semibold uppercase text-slate-500 dark:text-slate-400 mb-1">RBAC Role</label>
            <select value={form.roleName} onChange={(e) => setForm({ ...form, roleName: e.target.value })} className="erp-input">
              {ORG_ROLES.map((r) => (
                <option key={r} value={r}>{r.replace(/_/g, ' ')}</option>
              ))}
            </select>
          </div>
          <div className="flex justify-end gap-2 pt-2">
            <button type="button" onClick={() => setModalOpen(false)} className="erp-btn-secondary">Cancel</button>
            <button type="submit" disabled={saving} className="erp-btn-primary">
              {saving ? 'Adding...' : 'Create User'}
            </button>
          </div>
        </form>
      </Modal>
    </div>
  );
}
