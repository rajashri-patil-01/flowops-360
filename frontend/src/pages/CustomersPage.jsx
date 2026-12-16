import React, { useCallback, useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { Eye, Plus, Users } from 'lucide-react';
import { opsApi } from '../api/opsApi';
import { useAuth } from '../context/AuthContext';
import { useDebounce } from '../hooks/useDebounce';
import { useToast } from '../components/ui/ToastContext';
import DataTable from '../components/ui/DataTable';
import Modal from '../components/ui/Modal';
import Drawer from '../components/ui/Drawer';
import ConfirmDialog from '../components/ui/ConfirmDialog';
import StatusBadge from '../components/StatusBadge';
import { ErrorState } from '../components/ui/EmptyState';
import { hasPermission } from '../components/ui/PermissionGate';

export default function CustomersPage() {
  const { user } = useAuth();
  const toast = useToast();
  const canCreate = hasPermission(user, ['CUSTOMER:CREATE']);
  const canUpdate = hasPermission(user, ['CUSTOMER:UPDATE']);

  const [data, setData] = useState({ items: [], page: 0, totalPages: 0, totalElements: 0 });
  const [search, setSearch] = useState('');
  const debounced = useDebounce(search, 280);
  const [page, setPage] = useState(0);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');

  const [modalOpen, setModalOpen] = useState(false);
  const [editing, setEditing] = useState(null);
  const [form, setForm] = useState({ customerCode: '', fullName: '', email: '', companyName: '', phone: '', status: 'ACTIVE' });
  const [saving, setSaving] = useState(false);

  const [drawerCustomer, setDrawerCustomer] = useState(null);
  const [custOrders, setCustOrders] = useState([]);
  const [ordersLoading, setOrdersLoading] = useState(false);
  const [deactivateTarget, setDeactivateTarget] = useState(null);

  const load = useCallback(async () => {
    setLoading(true);
    setError('');
    try {
      const res = await opsApi.listCustomers({ search: debounced || undefined, page, size: 15 });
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

  const openCustomerHistory = async (cust) => {
    setDrawerCustomer(cust);
    setOrdersLoading(true);
    try {
      const res = await opsApi.getCustomerOrders(cust.id, { page: 0, size: 10 });
      setCustOrders(res?.items || []);
    } catch {
      setCustOrders([]);
    } finally {
      setOrdersLoading(false);
    }
  };

  const openCreate = () => {
    setEditing(null);
    setForm({ customerCode: '', fullName: '', email: '', companyName: '', phone: '', status: 'ACTIVE' });
    setModalOpen(true);
  };

  const openEdit = (c) => {
    setEditing(c);
    setForm({
      customerCode: c.customerCode,
      fullName: c.fullName,
      email: c.email,
      companyName: c.companyName || '',
      phone: c.phone || '',
      status: c.status || 'ACTIVE',
    });
    setModalOpen(true);
  };

  const handleSave = async (e) => {
    e.preventDefault();
    setSaving(true);
    try {
      if (editing) {
        await opsApi.updateCustomer(editing.id, {
          fullName: form.fullName,
          email: form.email,
          companyName: form.companyName || null,
          phone: form.phone || null,
          status: form.status,
        });
        toast.success(`Updated customer ${editing.customerCode}`);
      } else {
        await opsApi.createCustomer({
          customerCode: form.customerCode,
          fullName: form.fullName,
          email: form.email,
          companyName: form.companyName || null,
          phone: form.phone || null,
        });
        toast.success(`Created customer ${form.customerCode.toUpperCase()}`);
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
      await opsApi.deactivateCustomer(deactivateTarget.id);
      toast.success(`Deactivated ${deactivateTarget.fullName}`);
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
            <Users className="w-6 h-6 text-brand-600" /> Customers Directory
          </h1>
          <p className="text-sm text-slate-500 dark:text-slate-400">
            Account profiles, contact directory, and live customer order history
          </p>
        </div>
        {canCreate && (
          <button
            type="button"
            onClick={openCreate}
            className="inline-flex items-center gap-1.5 px-4 py-2 rounded-lg bg-brand-600 hover:bg-brand-700 text-white text-xs font-semibold shadow-sm"
          >
            <Plus className="w-4 h-4" /> Add Customer
          </button>
        )}
      </div>

      {error && <ErrorState message={error} onRetry={load} />}

      <div className="bg-white dark:bg-navy-900 rounded-xl border border-slate-200 dark:border-slate-800 p-4 shadow-card">
        <input
          type="search"
          aria-label="Search customers"
          placeholder="Search customer code, name, company, or email..."
          value={search}
          onChange={(e) => { setSearch(e.target.value); setPage(0); }}
          className="w-full sm:w-96 px-3 py-2 rounded-lg border border-slate-200 dark:border-slate-700 bg-slate-50 dark:bg-navy-950 text-sm outline-none focus:ring-2 focus:ring-brand-500"
        />
      </div>

      <DataTable
        loading={loading}
        rows={data.items || []}
        page={data.page}
        totalPages={data.totalPages}
        totalElements={data.totalElements}
        onPageChange={setPage}
        emptyTitle="No customers yet"
        columns={[
          { key: 'customerCode', label: 'Code', render: (c) => <span className="font-mono font-semibold text-navy-900 dark:text-white">{c.customerCode}</span> },
          {
            key: 'fullName',
            label: 'Customer & Company',
            render: (c) => (
              <div>
                <div className="font-semibold text-navy-900 dark:text-white">{c.fullName}</div>
                <div className="text-xs text-slate-500 dark:text-slate-400">{c.companyName || 'Individual Account'}</div>
              </div>
            ),
          },
          {
            key: 'email',
            label: 'Contact',
            render: (c) => (
              <div className="text-xs">
                <div>{c.email}</div>
                <div className="text-slate-500 dark:text-slate-400">{c.phone || '—'}</div>
              </div>
            ),
          },
          { key: 'status', label: 'Status', render: (c) => <StatusBadge status={c.status} /> },
          {
            key: 'actions',
            label: 'Actions',
            align: 'right',
            render: (c) => (
              <div className="inline-flex items-center gap-2">
                <button
                  type="button"
                  onClick={() => openCustomerHistory(c)}
                  className="inline-flex items-center gap-1 text-xs font-semibold text-slate-600 dark:text-slate-300 hover:text-brand-600"
                >
                  <Eye className="w-3.5 h-3.5" /> History
                </button>
                {canUpdate && (
                  <>
                    <button type="button" onClick={() => openEdit(c)} className="text-xs font-semibold text-brand-600 dark:text-blue-400 hover:underline">
                      Edit
                    </button>
                    {c.status === 'ACTIVE' && (
                      <button type="button" onClick={() => setDeactivateTarget(c)} className="text-xs font-semibold text-rose-600 dark:text-rose-400 hover:underline">
                        Archive
                      </button>
                    )}
                  </>
                )}
              </div>
            ),
          },
        ]}
      />

      <Drawer
        open={Boolean(drawerCustomer)}
        title={drawerCustomer?.fullName || ''}
        subtitle={drawerCustomer ? `${drawerCustomer.customerCode} • ${drawerCustomer.email}` : ''}
        onClose={() => setDrawerCustomer(null)}
      >
        {drawerCustomer && (
          <div className="space-y-5">
            <div className="p-4 rounded-xl bg-slate-50 dark:bg-navy-950 border border-slate-200 dark:border-slate-800 space-y-1 text-xs">
              <div><span className="text-slate-500">Company:</span> <span className="font-semibold">{drawerCustomer.companyName || '—'}</span></div>
              <div><span className="text-slate-500">Phone:</span> <span className="font-semibold">{drawerCustomer.phone || '—'}</span></div>
              <div className="pt-1"><StatusBadge status={drawerCustomer.status} /></div>
            </div>

            <div>
              <h3 className="text-xs font-semibold uppercase tracking-wider text-slate-500 mb-3">Recent Order History</h3>
              {ordersLoading ? (
                <div className="text-xs text-slate-400">Loading order history...</div>
              ) : custOrders.length === 0 ? (
                <div className="p-4 text-xs text-slate-400 border border-dashed border-slate-200 dark:border-slate-700 rounded-lg">
                  No orders placed yet for this customer.
                </div>
              ) : (
                <div className="space-y-2">
                  {custOrders.map((o) => (
                    <Link
                      key={o.id}
                      to={`/orders/${o.id}`}
                      className="flex items-center justify-between p-3 rounded-lg bg-slate-50 dark:bg-navy-950 border border-slate-200 dark:border-slate-800 hover:border-brand-500 transition"
                    >
                      <div>
                        <div className="font-mono font-semibold text-xs">{o.orderNumber}</div>
                        <div className="text-[11px] text-slate-500">{new Date(o.createdAt).toLocaleDateString()}</div>
                      </div>
                      <div className="flex items-center gap-2">
                        <span className="text-xs font-semibold tabular-nums">{o.currency} {Number(o.totalAmount).toFixed(2)}</span>
                        <StatusBadge status={o.status} />
                      </div>
                    </Link>
                  ))}
                </div>
              )}
            </div>
          </div>
        )}
      </Drawer>

      <Modal open={modalOpen} title={editing ? `Edit Customer — ${editing.customerCode}` : 'Add Customer'} onClose={() => setModalOpen(false)}>
        <form onSubmit={handleSave} className="space-y-3 text-sm">
          {!editing && (
            <div>
              <label className="block text-xs font-semibold uppercase text-slate-500 mb-1">Customer Code</label>
              <input
                required
                value={form.customerCode}
                onChange={(e) => setForm({ ...form, customerCode: e.target.value })}
                placeholder="CUST-102"
                className="w-full px-3 py-2 rounded-lg border border-slate-200 dark:border-slate-700 bg-white dark:bg-navy-950"
              />
            </div>
          )}
          <div>
            <label className="block text-xs font-semibold uppercase text-slate-500 mb-1">Full Name</label>
            <input
              required
              value={form.fullName}
              onChange={(e) => setForm({ ...form, fullName: e.target.value })}
              className="w-full px-3 py-2 rounded-lg border border-slate-200 dark:border-slate-700 bg-white dark:bg-navy-950"
            />
          </div>
          <div>
            <label className="block text-xs font-semibold uppercase text-slate-500 mb-1">Email</label>
            <input
              type="email"
              required
              value={form.email}
              onChange={(e) => setForm({ ...form, email: e.target.value })}
              className="w-full px-3 py-2 rounded-lg border border-slate-200 dark:border-slate-700 bg-white dark:bg-navy-950"
            />
          </div>
          <div className="grid grid-cols-2 gap-3">
            <div>
              <label className="block text-xs font-semibold uppercase text-slate-500 mb-1">Company</label>
              <input
                value={form.companyName}
                onChange={(e) => setForm({ ...form, companyName: e.target.value })}
                className="w-full px-3 py-2 rounded-lg border border-slate-200 dark:border-slate-700 bg-white dark:bg-navy-950"
              />
            </div>
            <div>
              <label className="block text-xs font-semibold uppercase text-slate-500 mb-1">Phone</label>
              <input
                value={form.phone}
                onChange={(e) => setForm({ ...form, phone: e.target.value })}
                className="w-full px-3 py-2 rounded-lg border border-slate-200 dark:border-slate-700 bg-white dark:bg-navy-950"
              />
            </div>
          </div>
          <div className="flex justify-end gap-2 pt-2">
            <button type="button" onClick={() => setModalOpen(false)} className="px-4 py-2 rounded-lg border border-slate-200 dark:border-slate-700">Cancel</button>
            <button type="submit" disabled={saving} className="px-4 py-2 rounded-lg bg-brand-600 hover:bg-brand-700 text-white font-semibold">
              {saving ? 'Saving...' : 'Save Customer'}
            </button>
          </div>
        </form>
      </Modal>

      <ConfirmDialog
        open={Boolean(deactivateTarget)}
        title="Archive Customer"
        message={`Archive "${deactivateTarget?.fullName}"? Existing orders and invoices remain preserved.`}
        confirmLabel="Archive"
        tone="danger"
        busy={saving}
        onCancel={() => setDeactivateTarget(null)}
        onConfirm={handleDeactivate}
      />
    </div>
  );
}
