import React, { useCallback, useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { CheckCircle2, PackageCheck, RotateCcw, Truck } from 'lucide-react';
import { orderApi } from '../api/orderApi';
import { useToast } from '../components/ui/ToastContext';
import { ErrorState } from '../components/ui/EmptyState';
import StatusBadge from '../components/StatusBadge';

const WORKFLOW_TABS = [
  { id: 'PROCESSING', label: 'Picking & Packing (Processing)' },
  { id: 'PARTIALLY_SHIPPED', label: 'Partial Shipments' },
  { id: 'SHIPPED', label: 'In Transit / Delivery' },
  { id: 'DELIVERED', label: 'Delivered & Returns' },
];

export default function FulfillmentReturnsPage() {
  const toast = useToast();
  const [statusTab, setStatusTab] = useState('PROCESSING');
  const [orders, setOrders] = useState([]);
  const [loading, setLoading] = useState(true);
  const [busyId, setBusyId] = useState(null);
  const [error, setError] = useState('');

  const load = useCallback(async () => {
    setLoading(true);
    setError('');
    try {
      const res = await orderApi.listOrders({ status: statusTab, page: 0, size: 25 });
      setOrders(res.items || []);
    } catch (err) {
      setError(err.message);
    } finally {
      setLoading(false);
    }
  }, [statusTab]);

  useEffect(() => {
    load();
  }, [load]);

  const handleDispatchFull = async (orderSummary) => {
    setBusyId(orderSummary.id);
    try {
      const detail = await orderApi.getOrder(orderSummary.id);
      const lines = (detail.items || [])
        .filter((i) => i.remainingToShip > 0)
        .map((i) => ({ orderItemId: i.id, quantityToShip: i.remainingToShip }));
      if (lines.length === 0) {
        toast.info('No remaining items to ship');
        return;
      }
      await orderApi.fulfillOrder(orderSummary.id, { lines, notes: 'Warehouse pack & dispatch' });
      toast.success(`Dispatched shipment for ${orderSummary.orderNumber}`);
      await load();
    } catch (err) {
      toast.error(err.message);
    } finally {
      setBusyId(null);
    }
  };

  const handleDeliver = async (order) => {
    setBusyId(order.id);
    try {
      await orderApi.deliverOrder(order.id);
      toast.success(`Marked ${order.orderNumber} as DELIVERED`);
      await load();
    } catch (err) {
      toast.error(err.message);
    } finally {
      setBusyId(null);
    }
  };

  const handleReturn = async (order) => {
    setBusyId(order.id);
    try {
      await orderApi.returnOrder(order.id, 'Customer return request via fulfillment desk');
      toast.success(`Recorded return for ${order.orderNumber}`);
      await load();
    } catch (err) {
      toast.error(err.message);
    } finally {
      setBusyId(null);
    }
  };

  return (
    <div className="space-y-6">
      <div>
        <h1 className="text-2xl font-bold tracking-tight text-slate-900 dark:text-white">Fulfillment &amp; Returns Desk</h1>
        <p className="text-sm text-slate-500 dark:text-slate-400 mt-0.5">
          Pick/pack dispatch workflow, partial &amp; full shipments, delivery confirmation &amp; returns
        </p>
      </div>

      <div className="flex flex-wrap gap-2">
        {WORKFLOW_TABS.map((t) => (
          <button
            key={t.id}
            type="button"
            onClick={() => setStatusTab(t.id)}
            className={`px-3.5 py-2 rounded-lg text-xs font-semibold border transition-colors ${
              statusTab === t.id
                ? 'bg-blue-600 text-white border-blue-600 shadow-sm'
                : 'bg-white dark:bg-[#111726] text-slate-700 dark:text-slate-300 border-slate-200 dark:border-slate-700 hover:bg-slate-50 dark:hover:bg-slate-800'
            }`}
          >
            {t.label}
          </button>
        ))}
      </div>

      {error && <ErrorState message={error} onRetry={load} />}

      <div className="erp-card overflow-hidden">
        <div className="overflow-x-auto">
          <table className="w-full text-sm text-left">
            <thead className="bg-slate-50/80 dark:bg-slate-900/50 text-[11px] uppercase tracking-wider text-slate-500 dark:text-slate-400 border-b border-slate-200 dark:border-slate-800">
              <tr>
                <th className="px-4 py-3">Order</th>
                <th className="px-4 py-3">Customer</th>
                <th className="px-4 py-3">Payment</th>
                <th className="px-4 py-3 text-right">Order Total</th>
                <th className="px-4 py-3">Status</th>
                <th className="px-4 py-3 text-right">Fulfillment Action</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-slate-100 dark:divide-slate-800">
              {loading ? (
                <tr><td colSpan={6} className="px-4 py-8 text-center text-slate-400 dark:text-slate-500">Loading queue...</td></tr>
              ) : orders.length === 0 ? (
                <tr><td colSpan={6} className="px-4 py-8 text-center text-slate-400 dark:text-slate-500">No orders currently in {statusTab.replace(/_/g, ' ')} stage.</td></tr>
              ) : (
                orders.map((o) => (
                  <tr key={o.id} className="hover:bg-slate-50/70 dark:hover:bg-slate-800/40 transition-colors">
                    <td className="px-4 py-3">
                      <Link to={`/orders/${o.id}`} className="font-mono font-semibold text-blue-600 dark:text-blue-400 hover:underline">
                        {o.orderNumber}
                      </Link>
                    </td>
                    <td className="px-4 py-3 text-slate-800 dark:text-slate-200">{o.customerName}</td>
                    <td className="px-4 py-3"><StatusBadge status={o.paymentStatus || 'UNPAID'} /></td>
                    <td className="px-4 py-3 text-right tabular-nums font-semibold text-slate-900 dark:text-white">
                      {o.currency} {Number(o.totalAmount).toFixed(2)}
                    </td>
                    <td className="px-4 py-3"><StatusBadge status={o.status} /></td>
                    <td className="px-4 py-3 text-right">
                      <div className="inline-flex items-center gap-2">
                        {(o.status === 'PROCESSING' || o.status === 'PARTIALLY_SHIPPED') && (
                          <button
                            type="button"
                            disabled={busyId === o.id}
                            onClick={() => handleDispatchFull(o)}
                            className="erp-btn-primary inline-flex items-center gap-1 px-2.5 py-1.5 text-xs"
                          >
                            <PackageCheck className="w-3.5 h-3.5" /> Pack &amp; Ship Remaining
                          </button>
                        )}
                        {o.status === 'SHIPPED' && (
                          <button
                            type="button"
                            disabled={busyId === o.id}
                            onClick={() => handleDeliver(o)}
                            className="inline-flex items-center gap-1 px-2.5 py-1.5 rounded-lg bg-emerald-600 hover:bg-emerald-700 text-white text-xs font-semibold transition-colors"
                          >
                            <CheckCircle2 className="w-3.5 h-3.5" /> Confirm Delivery
                          </button>
                        )}
                        {o.status === 'DELIVERED' && (
                          <button
                            type="button"
                            disabled={busyId === o.id}
                            onClick={() => handleReturn(o)}
                            className="inline-flex items-center gap-1 px-2.5 py-1.5 rounded-lg border border-rose-300 dark:border-rose-700/60 text-rose-700 dark:text-rose-300 hover:bg-rose-50 dark:hover:bg-rose-950/40 text-xs font-semibold transition-colors"
                          >
                            <RotateCcw className="w-3.5 h-3.5" /> Process Return
                          </button>
                        )}
                        <Link to={`/orders/${o.id}`} className="erp-btn-secondary inline-flex items-center gap-1 px-2.5 py-1.5 text-xs">
                          <Truck className="w-3.5 h-3.5" /> Timeline
                        </Link>
                      </div>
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
