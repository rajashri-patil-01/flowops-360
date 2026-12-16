import React, { useCallback, useEffect, useState } from 'react';
import { FolderPlus, Pencil, Power } from 'lucide-react';
import { catalogApi } from '../api/catalogApi';
import { useAuth } from '../context/AuthContext';
import { useToast } from '../components/ui/ToastContext';
import DataTable from '../components/ui/DataTable';
import Modal from '../components/ui/Modal';
import ConfirmDialog from '../components/ui/ConfirmDialog';
import StatusBadge from '../components/StatusBadge';
import { ErrorState } from '../components/ui/EmptyState';
import { hasPermission } from '../components/ui/PermissionGate';

export default function CategoriesPage() {
  const { user } = useAuth();
  const toast = useToast();
  const canWrite = hasPermission(user, ['PRODUCT:WRITE']);

  const [categories, setCategories] = useState([]);
  const [search, setSearch] = useState('');
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');

  const [modalOpen, setModalOpen] = useState(false);
  const [editing, setEditing] = useState(null);
  const [form, setForm] = useState({ name: '', description: '', parentId: '', active: true });
  const [saving, setSaving] = useState(false);
  const [deactivateTarget, setDeactivateTarget] = useState(null);

  const load = useCallback(async () => {
    setLoading(true);
    setError('');
    try {
      const list = await catalogApi.listCategories();
      setCategories(list || []);
    } catch (err) {
      setError(err.message);
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    load();
  }, [load]);

  const openCreate = () => {
    setEditing(null);
    setForm({ name: '', description: '', parentId: '', active: true });
    setModalOpen(true);
  };

  const openEdit = (cat) => {
    setEditing(cat);
    setForm({
      name: cat.name || '',
      description: cat.description || '',
      parentId: cat.parentId ? String(cat.parentId) : '',
      active: Boolean(cat.active),
    });
    setModalOpen(true);
  };

  const handleSave = async (e) => {
    e.preventDefault();
    setSaving(true);
    try {
      const payload = {
        name: form.name.trim(),
        description: form.description.trim() || null,
        parentId: form.parentId ? Number(form.parentId) : null,
        active: form.active,
      };
      if (editing) {
        await catalogApi.updateCategory(editing.id, payload);
        toast.success(`Category "${payload.name}" updated`);
      } else {
        await catalogApi.createCategory(payload);
        toast.success(`Category "${payload.name}" created`);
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
      await catalogApi.deactivateCategory(deactivateTarget.id);
      toast.success(`Category "${deactivateTarget.name}" deactivated`);
      setDeactivateTarget(null);
      await load();
    } catch (err) {
      toast.error(err.message);
    } finally {
      setSaving(false);
    }
  };

  const filtered = categories.filter((c) => {
    const q = search.trim().toLowerCase();
    if (!q) return true;
    return c.name.toLowerCase().includes(q) || c.slug.toLowerCase().includes(q);
  });

  const parentMap = Object.fromEntries(categories.map((c) => [c.id, c.name]));

  return (
    <div className="space-y-5">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <h1 className="text-2xl font-bold text-navy-900 dark:text-white">Category Hierarchy</h1>
          <p className="text-sm text-slate-500 dark:text-slate-400">
            Organize product lines, parent categories, and catalog visibility
          </p>
        </div>
        {canWrite && (
          <button
            type="button"
            onClick={openCreate}
            className="inline-flex items-center gap-1.5 px-4 py-2 rounded-lg bg-brand-600 hover:bg-brand-700 text-white text-xs font-semibold shadow-sm transition"
          >
            <FolderPlus className="w-4 h-4" /> New Category
          </button>
        )}
      </div>

      {error && <ErrorState message={error} onRetry={load} />}

      <div className="bg-white dark:bg-navy-900 rounded-xl border border-slate-200 dark:border-slate-800 p-4 shadow-card">
        <input
          type="search"
          aria-label="Filter categories"
          placeholder="Search category name or slug..."
          value={search}
          onChange={(e) => setSearch(e.target.value)}
          className="w-full sm:w-80 px-3 py-2 rounded-lg border border-slate-200 dark:border-slate-700 bg-slate-50 dark:bg-navy-950 text-sm text-slate-900 dark:text-slate-100 outline-none focus:ring-2 focus:ring-brand-500"
        />
      </div>

      <DataTable
        loading={loading}
        rows={filtered}
        emptyTitle="No categories configured"
        emptyDescription="Create categories to segment catalog items and pricing analytics."
        columns={[
          { key: 'name', label: 'Category Name', render: (r) => <span className="font-semibold text-navy-900 dark:text-white">{r.name}</span> },
          { key: 'slug', label: 'Slug', render: (r) => <span className="font-mono text-xs text-slate-500 dark:text-slate-400">{r.slug}</span> },
          { key: 'parentId', label: 'Parent', render: (r) => r.parentId ? (parentMap[r.parentId] || `#${r.parentId}`) : 'Root' },
          { key: 'description', label: 'Description', render: (r) => <span className="text-xs text-slate-500 dark:text-slate-400">{r.description || '—'}</span> },
          { key: 'active', label: 'Status', render: (r) => <StatusBadge status={r.active ? 'ACTIVE' : 'INACTIVE'} /> },
          {
            key: 'actions',
            label: 'Actions',
            align: 'right',
            render: (r) => canWrite ? (
              <div className="inline-flex items-center gap-2">
                <button
                  type="button"
                  onClick={() => openEdit(r)}
                  className="inline-flex items-center gap-1 text-xs font-semibold text-brand-600 dark:text-blue-400 hover:underline"
                >
                  <Pencil className="w-3.5 h-3.5" /> Edit
                </button>
                {r.active && (
                  <button
                    type="button"
                    onClick={() => setDeactivateTarget(r)}
                    className="inline-flex items-center gap-1 text-xs font-semibold text-rose-600 dark:text-rose-400 hover:underline"
                  >
                    <Power className="w-3.5 h-3.5" /> Archive
                  </button>
                )}
              </div>
            ) : '—',
          },
        ]}
      />

      <Modal open={modalOpen} title={editing ? `Edit ${editing.name}` : 'Create Category'} onClose={() => setModalOpen(false)}>
        <form onSubmit={handleSave} className="space-y-4">
          <div>
            <label htmlFor="cat-name-input" className="block text-xs font-semibold uppercase text-slate-600 dark:text-slate-300 mb-1">
              Category Name
            </label>
            <input
              id="cat-name-input"
              required
              value={form.name}
              onChange={(e) => setForm({ ...form, name: e.target.value })}
              className="w-full px-3 py-2 rounded-lg border border-slate-200 dark:border-slate-700 bg-white dark:bg-navy-950 text-sm"
            />
          </div>
          <div>
            <label htmlFor="cat-parent-input" className="block text-xs font-semibold uppercase text-slate-600 dark:text-slate-300 mb-1">
              Parent Category
            </label>
            <select
              id="cat-parent-input"
              value={form.parentId}
              onChange={(e) => setForm({ ...form, parentId: e.target.value })}
              className="w-full px-3 py-2 rounded-lg border border-slate-200 dark:border-slate-700 bg-white dark:bg-navy-950 text-sm"
            >
              <option value="">None (Root Category)</option>
              {categories.filter((c) => !editing || c.id !== editing.id).map((c) => (
                <option key={c.id} value={c.id}>{c.name}</option>
              ))}
            </select>
          </div>
          <div>
            <label htmlFor="cat-desc-input" className="block text-xs font-semibold uppercase text-slate-600 dark:text-slate-300 mb-1">
              Description
            </label>
            <textarea
              id="cat-desc-input"
              rows={3}
              value={form.description}
              onChange={(e) => setForm({ ...form, description: e.target.value })}
              className="w-full px-3 py-2 rounded-lg border border-slate-200 dark:border-slate-700 bg-white dark:bg-navy-950 text-sm"
            />
          </div>
          {editing && (
            <label className="flex items-center gap-2 text-xs font-medium text-slate-700 dark:text-slate-300">
              <input
                type="checkbox"
                checked={form.active}
                onChange={(e) => setForm({ ...form, active: e.target.checked })}
              />
              Category Active
            </label>
          )}
          <div className="flex justify-end gap-2 pt-2">
            <button type="button" onClick={() => setModalOpen(false)} className="px-4 py-2 rounded-lg border border-slate-200 dark:border-slate-700 text-sm">
              Cancel
            </button>
            <button type="submit" disabled={saving} className="px-4 py-2 rounded-lg bg-brand-600 hover:bg-brand-700 text-white text-sm font-semibold">
              {saving ? 'Saving...' : 'Save Category'}
            </button>
          </div>
        </form>
      </Modal>

      <ConfirmDialog
        open={Boolean(deactivateTarget)}
        title="Archive Category"
        message={`Archive "${deactivateTarget?.name}"? Existing products retain their historical category assignment.`}
        confirmLabel="Archive Category"
        tone="danger"
        busy={saving}
        onCancel={() => setDeactivateTarget(null)}
        onConfirm={handleDeactivate}
      />
    </div>
  );
}
