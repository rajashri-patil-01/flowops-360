import React, { useCallback, useEffect, useState } from 'react';
import { Building2, Plus } from 'lucide-react';
import { opsApi } from '../api/opsApi';
import { useAuth } from '../context/AuthContext';
import { useDebounce } from '../hooks/useDebounce';
import { useToast } from '../components/ui/ToastContext';
import DataTable from '../components/ui/DataTable';
import Modal from '../components/ui/Modal';
import ConfirmDialog from '../components/ui/ConfirmDialog';
import StatusBadge from '../components/StatusBadge';
import { ErrorState } from '../components/ui/EmptyState';
import { hasPermission } from '../components/ui/PermissionGate';

export default function SuppliersPage() {
  const { user } = useAuth();
  const toast = useToast();
  const canWrite = hasPermission(user, ['WAREHOUSE:WRITE', 'INVENTORY:ADJUST']);

  const [data, setData] = useState({ items: [], page: 0, totalPages: 0, totalElements: 0 });
  const [search, setSearch] = useState('');
  const debounced = useDebounce(search, 280);
  const [page, setPage] = useState(0);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');

  const [modalOpen, setModalOpen] = useState(false);
  const [editing, setEditing] = useState(null);
  const [form, setForm] = useState({ code: '', name: '', contactName: '', email: '', phone: '', leadTimeDays: '7', status: 'ACTIVE' });
  const [saving, setSaving] = useState(false);
  const [deactivateTarget, setDeactivateTarget] = useState(null);

  const load = useCallback(async () => {
    setLoading(true);
    setError('');
    try {
      const res = await opsApi.listSuppliers({ search: debounced || undefined, page, size: 15 });
      setData(res || { items: [], page: 0, totalPages: 0, totalElements: 0 });
    } catch (err) {
      setError(err.message);
    } finally {
      setLoading(false);
    }
  }, [debounced, page]);

  useEffect(() => {
    load();
  }, [load]);

  const openCreate = () => {
    setEditing(null);
    setForm({ code: '', name: '', contactName: '', email: '', phone: '', leadTimeDays: '7', status: 'ACTIVE' });
    setModalOpen(true);
  };

  const openEdit = (s) => {
    setEditing(s);
    setForm({
      code: s.code,
      name: s.name,
      contactName: s.contactName || '',
      email: s.email,
      phone: s.phone || '',
      leadTimeDays: String(s.leadTimeDays || 7),
      status: s.status || 'ACTIVE',
    });
    setModalOpen(true);
  };

  const handleSave = async (e) => {
    e.preventDefault();
    setSaving(true);
    try {
      if (editing) {
        await opsApi.updateSupplier(editing.id, {
          name: form.name,
          contactName: form.contactName || null,
          email: form.email,
          phone: form.phone || null,
          leadTimeDays: Number(form.leadTimeDays || 7),
          status: form.status,
        });
        toast.success(`Supplier ${editing.code} updated`);
      } else {
        await opsApi.createSupplier({
          code: form.code,
          name: form.name,
          contactName: form.contactName || null,
          email: form.email,
          phone: form.phone || null,
          leadTimeDays: Number(form.leadTimeDays || 7),
        });
        toast.success(`Supplier ${form.code.toUpperCase()} added`);
      }
      setModalOpen(false);
      await load();
    } catch (err) {
      toast.error(err.message);
    } finally {
      setSaving(false);
    }
  };

  const handleDeactivate = async () => {
    if (!deactivateTarget) return;
    setSaving(true);
    try {
      await opsApi.deactivateSupplier(deactivateTarget.id);
      toast.success(`Archived supplier ${deactivateTarget.name}`);
      setDeactivateTarget(null);
      await load();
    } catch (err) {
      toast.error(err.message);
    } finally {
      setSaving(false);
    }
  };

  return (
    <div className="space-y-5">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <h1 className="text-2xl font-bold text-navy-900 dark:text-white flex items-center gap-2">
            <Building2 className="w-6 h-6 text-brand-600" /> Suppliers &amp; Vendors
          </h1>
          <p className="text-sm text-slate-500 dark:text-slate-400">
            Vendor profiles, lead-time SLAs, and procurement contacts
          </p>
        </div>
        {canWrite && (
          <button
            type="button"
            onClick={openCreate}
            className="inline-flex items-center gap-1.5 px-4 py-2 rounded-lg bg-brand-600 hover:bg-brand-700 text-white text-xs font-semibold shadow-sm"
          >
            <Plus className="w-4 h-4" /> Add Supplier
          </button>
        )}
      </div>

      {error && <ErrorState message={error} onRetry={load} />}

      <div className="bg-white dark:bg-navy-900 rounded-xl border border-slate-200 dark:border-slate-800 p-4 shadow-card">
        <input
          type="search"
          aria-label="Search suppliers"
          placeholder="Search vendor code, name, or email..."
          value={search}
          onChange={(e) => { setSearch(e.target.value); setPage(0); }}
          className="w-full sm:w-80 px-3 py-2 rounded-lg border border-slate-200 dark:border-slate-700 bg-slate-50 dark:bg-navy-950 text-sm outline-none focus:ring-2 focus:ring-brand-500"
        />
      </div>

      <DataTable
        loading={loading}
        rows={data.items || []}
        page={data.page}
        totalPages={data.totalPages}
        totalElements={data.totalElements}
        onPageChange={setPage}
        emptyTitle="No suppliers configured"
        emptyDescription="Add approved vendors to issue purchase orders and replenish warehouses."
        columns={[
          { key: 'code', label: 'Code', render: (s) => <span className="font-mono font-semibold text-navy-900 dark:text-white">{s.code}</span> },
          {
            key: 'name',
            label: 'Supplier',
            render: (s) => (
              <div>
                <div className="font-semibold text-navy-900 dark:text-white">{s.name}</div>
                <div className="text-xs text-slate-500 dark:text-slate-400">{s.contactName || 'Primary Desk'}</div>
              </div>
            ),
          },
          { key: 'email', label: 'Contact Email', render: (s) => <span className="text-xs">{s.email}</span> },
          { key: 'leadTimeDays', label: 'Lead Time', align: 'right', render: (s) => `${s.leadTimeDays} days` },
          { key: 'status', label: 'Status', render: (s) => <StatusBadge status={s.status} /> },
          {
            key: 'actions',
            label: 'Actions',
            align: 'right',
            render: (s) => canWrite ? (
              <div className="inline-flex items-center gap-2">
                <button type="button" onClick={() => openEdit(s)} className="text-xs font-semibold text-brand-600 dark:text-blue-400 hover:underline">Edit</button>
                {s.status === 'ACTIVE' && (
                  <button type="button" onClick={() => setDeactivateTarget(s)} className="text-xs font-semibold text-rose-600 dark:text-rose-400 hover:underline">Archive</button>
                )}
              </div>
            ) : '—',
          },
        ]}
      />

      <Modal open={modalOpen} title={editing ? `Edit Supplier — ${editing.code}` : 'Add Supplier'} onClose={() => setModalOpen(false)}>
        <form onSubmit={handleSave} className="space-y-3 text-sm">
          {!editing && (
            <div>
              <label className="block text-xs font-semibold uppercase text-slate-500 mb-1">Supplier Code</label>
              <input required value={form.code} onChange={(e) => setForm({ ...form, code: e.target.value })} placeholder="SUP-PUNE-01" className="w-full px-3 py-2 rounded-lg border border-slate-200 dark:border-slate-700 bg-white dark:bg-navy-950" />
            </div>
          )}
          <div>
            <label className="block text-xs font-semibold uppercase text-slate-500 mb-1">Company Name</label>
            <input required value={form.name} onChange={(e) => setForm({ ...form, name: e.target.value })} className="w-full px-3 py-2 rounded-lg border border-slate-200 dark:border-slate-700 bg-white dark:bg-navy-950" />
          </div>
          <div className="grid grid-cols-2 gap-3">
            <div>
              <label className="block text-xs font-semibold uppercase text-slate-500 mb-1">Contact Name</label>
              <input value={form.contactName} onChange={(e) => setForm({ ...form, contactName: e.target.value })} className="w-full px-3 py-2 rounded-lg border border-slate-200 dark:border-slate-700 bg-white dark:bg-navy-950" />
            </div>
            <div>
              <label className="block text-xs font-semibold uppercase text-slate-500 mb-1">Lead Time (Days)</label>
              <input type="number" min="1" required value={form.leadTimeDays} onChange={(e) => setForm({ ...form, leadTimeDays: e.target.value })} className="w-full px-3 py-2 rounded-lg border border-slate-200 dark:border-slate-700 bg-white dark:bg-navy-950" />
            </div>
          </div>
          <div className="grid grid-cols-2 gap-3">
            <div>
              <label className="block text-xs font-semibold uppercase text-slate-500 mb-1">Email</label>
              <input type="email" required value={form.email} onChange={(e) => setForm({ ...form, email: e.target.value })} className="w-full px-3 py-2 rounded-lg border border-slate-200 dark:border-slate-700 bg-white dark:bg-navy-950" />
            </div>
            <div>
              <label className="block text-xs font-semibold uppercase text-slate-500 mb-1">Phone</label>
              <input value={form.phone} onChange={(e) => setForm({ ...form, phone: e.target.value })} className="w-full px-3 py-2 rounded-lg border border-slate-200 dark:border-slate-700 bg-white dark:bg-navy-950" />
            </div>
          </div>
          <div className="flex justify-end gap-2 pt-2">
            <button type="button" onClick={() => setModalOpen(false)} className="px-4 py-2 rounded-lg border border-slate-200 dark:border-slate-700">Cancel</button>
            <button type="submit" disabled={saving} className="px-4 py-2 rounded-lg bg-brand-600 hover:bg-brand-700 text-white font-semibold">
              {saving ? 'Saving...' : 'Save Supplier'}
            </button>
          </div>
        </form>
      </Modal>

      <ConfirmDialog
        open={Boolean(deactivateTarget)}
        title="Archive Supplier"
        message={`Archive vendor "${deactivateTarget?.name}"?`}
        confirmLabel="Archive"
        tone="danger"
        busy={saving}
        onCancel={() => setDeactivateTarget(null)}
        onConfirm={handleDeactivate}
      />
    </div>
  );
}
