import React, { useCallback, useEffect, useState } from 'react';
import { Link, useParams } from 'react-router-dom';
import { ArrowLeft, CheckCircle2, Clock } from 'lucide-react';
import { orderApi } from '../api/orderApi';
import { useOrgCurrency } from '../context/AuthContext';
import { formatCurrency } from '../utils/currency';
import StatusBadge from '../components/StatusBadge';

export default function OrderDetailsPage() {
  const { orderId } = useParams();
  const orgCurrency = useOrgCurrency();
  const [order, setOrder] = useState(null);
  const [timeline, setTimeline] = useState([]);
  const [shipQuantities, setShipQuantities] = useState({});
  const [cancelReason, setCancelReason] = useState('Customer requested cancellation');
  const [error, setError] = useState('');
  const [message, setMessage] = useState('');

  const load = useCallback(async () => {
    setError('');
    try {
      const [ord, hist] = await Promise.all([
        orderApi.getOrder(orderId),
        orderApi.getTimeline(orderId),
      ]);
      setOrder(ord);
      setTimeline(hist || []);
      const defaults = {};
      (ord.items || []).forEach((i) => {
        if (i.remainingToShip > 0) defaults[i.id] = i.remainingToShip;
      });
      setShipQuantities(defaults);
    } catch (err) {
      setError(err.message);
    }
  }, [orderId]);

  useEffect(() => {
    load();
  }, [load]);

  const runAction = async (fn, successMsg) => {
    setError('');
    setMessage('');
    try {
      await fn();
      setMessage(successMsg);
      await load();
    } catch (err) {
      setError(err.message);
    }
  };

  const handlePartialFulfill = () => {
    const lines = Object.entries(shipQuantities)
      .filter(([, qty]) => Number(qty) > 0)
      .map(([itemId, qty]) => ({ orderItemId: Number(itemId), quantityToShip: Number(qty) }));
    if (lines.length === 0) {
      setError('Specify at least one quantity to ship.');
      return;
    }
    runAction(() => orderApi.fulfillOrder(orderId, { lines, notes: 'Warehouse dispatch' }), 'Fulfillment recorded.');
  };

  if (!order && !error) {
    return <div className="p-8 text-center text-slate-500 dark:text-slate-400">Loading order details...</div>;
  }

  const pipelineSteps = [
    { key: 'DRAFT', label: 'Draft' },
    { key: 'CONFIRMED', label: 'Confirmed' },
    { key: 'PROCESSING', label: 'Processing' },
    { key: 'SHIPPED', label: 'Shipped' },
    { key: 'DELIVERED', label: 'Delivered' },
  ];
  const stepIndexMap = {
    DRAFT: 0,
    CONFIRMED: 1,
    PROCESSING: 2,
    PARTIALLY_SHIPPED: 2,
    SHIPPED: 3,
    DELIVERED: 4,
  };
  const currentStepIdx = order ? (stepIndexMap[order.status] ?? 0) : 0;
  const isTerminalIssue = order && (order.status === 'CANCELLED' || order.status === 'RETURNED');
  const progressPct = isTerminalIssue ? 100 : (currentStepIdx / (pipelineSteps.length - 1)) * 100;

  return (
    <div className="space-y-6 animate-enter">
      <div className="flex flex-wrap items-center justify-between gap-4">
        <div className="flex items-center gap-3">
          <Link to="/orders" className="p-2 rounded-lg border border-slate-200 dark:border-slate-700 bg-white dark:bg-[#10121A] text-slate-600 dark:text-slate-300 hover:bg-slate-50 dark:hover:bg-slate-800 transition-colors">
            <ArrowLeft className="w-4 h-4" />
          </Link>
          <div>
            <div className="flex items-center gap-3">
              <h1 className="text-2xl font-bold font-mono text-navy-900 dark:text-white">{order?.orderNumber}</h1>
              {order && <StatusBadge status={order.status} />}
            </div>
            <p className="text-sm text-slate-500 dark:text-slate-400">Customer: {order?.customerName}</p>
          </div>
        </div>

        {order && (
          <div className="flex flex-wrap gap-2">
            {order.status === 'DRAFT' && (
              <button
                type="button"
                onClick={() => runAction(() => orderApi.confirmOrder(orderId), 'Order confirmed and inventory reserved.')}
                className="erp-btn-primary text-sm"
              >
                Confirm &amp; Reserve Stock
              </button>
            )}
            {order.status === 'CONFIRMED' && (
              <button
                type="button"
                onClick={() => runAction(() => orderApi.startProcessing(orderId), 'Order moved to PROCESSING.')}
                className="px-4 py-2 rounded-lg bg-amber-600 hover:bg-amber-700 text-white text-sm font-semibold transition-colors shadow-sm"
              >
                Start Processing
              </button>
            )}
            {(order.status === 'PROCESSING' || order.status === 'PARTIALLY_SHIPPED') && (
              <button
                type="button"
                onClick={handlePartialFulfill}
                className="erp-btn-primary text-sm"
              >
                Ship Selected Quantities
              </button>
            )}
            {order.status === 'SHIPPED' && (
              <button
                type="button"
                onClick={() => runAction(() => orderApi.deliverOrder(orderId), 'Order marked as DELIVERED.')}
                className="px-4 py-2 rounded-lg bg-emerald-600 hover:bg-emerald-700 text-white text-sm font-semibold transition-colors shadow-sm"
              >
                Mark Delivered
              </button>
            )}
            {(order.status === 'DRAFT' || order.status === 'CONFIRMED' || order.status === 'PROCESSING') && (
              <button
                type="button"
                onClick={() => runAction(() => orderApi.cancelOrder(orderId, cancelReason), 'Order cancelled and stock released.')}
                className="px-4 py-2 rounded-lg bg-rose-600 hover:bg-rose-700 text-white text-sm font-semibold transition-colors"
              >
                Cancel Order
              </button>
            )}
            {order.status === 'DELIVERED' && (
              <button
                type="button"
                onClick={() => runAction(() => orderApi.returnOrder(orderId, 'Approved RMA return'), 'Order marked as RETURNED.')}
                className="px-4 py-2 rounded-lg border border-purple-300 dark:border-purple-700/60 bg-purple-50 dark:bg-purple-950/40 text-purple-800 dark:text-purple-300 text-sm font-semibold hover:bg-purple-100 dark:hover:bg-purple-900/40 transition-colors"
              >
                Process Return
              </button>
            )}
          </div>
        )}
      </div>

      {error && <div className="p-3 rounded-lg bg-rose-50 dark:bg-rose-950/40 border border-rose-200 dark:border-rose-800/60 text-rose-700 dark:text-rose-300 text-sm">{error}</div>}
      {message && <div className="p-3 rounded-lg bg-emerald-50 dark:bg-emerald-950/40 border border-emerald-200 dark:border-emerald-800/60 text-emerald-700 dark:text-emerald-300 text-sm">{message}</div>}

      {order && (
        <div className="erp-card p-5 animate-enter stagger-1">
          <div className="flex items-center justify-between mb-3">
            <span className="text-xs font-semibold uppercase tracking-wider text-slate-500 dark:text-slate-400">
              Fulfillment Progress
            </span>
            <span className="text-xs font-mono font-medium text-slate-500 dark:text-slate-400">
              {isTerminalIssue ? order.status : `${currentStepIdx + 1} of ${pipelineSteps.length} stages`}
            </span>
          </div>
          <div className="relative">
            <div className="h-1.5 w-full rounded-full bg-slate-100 dark:bg-slate-800 overflow-hidden">
              <div
                className={`h-full rounded-full transition-all duration-500 ease-out ${
                  isTerminalIssue ? 'bg-rose-500' : 'bg-brand-600'
                }`}
                style={{ width: `${progressPct}%` }}
              />
            </div>
            <div className="mt-3 grid grid-cols-5 gap-2">
              {pipelineSteps.map((st, idx) => {
                const done = !isTerminalIssue && idx < currentStepIdx;
                const active = !isTerminalIssue && idx === currentStepIdx;
                return (
                  <div key={st.key} className="flex flex-col items-center text-center">
                    <div
                      className={`w-2.5 h-2.5 rounded-full transition-colors ${
                        active
                          ? 'bg-brand-600 ring-4 ring-brand-500/20'
                          : done
                          ? 'bg-emerald-500'
                          : 'bg-slate-300 dark:bg-slate-700'
                      }`}
                    />
                    <span
                      className={`mt-1.5 text-[11px] font-medium ${
                        active
                          ? 'text-brand-600 dark:text-brand-400 font-semibold'
                          : done
                          ? 'text-slate-700 dark:text-slate-300'
                          : 'text-slate-400 dark:text-slate-500'
                      }`}
                    >
                      {st.label}
                    </span>
                  </div>
                );
              })}
            </div>
          </div>
        </div>
      )}

      {order && (
        <div className="grid grid-cols-1 lg:grid-cols-3 gap-6">
          <div className="lg:col-span-2 space-y-6">
            <div className="erp-card overflow-hidden">
              <div className="px-5 py-3.5 border-b border-slate-200 dark:border-slate-800 font-semibold text-slate-900 dark:text-white text-sm">
                Order Items &amp; Fulfillment Progress
              </div>
              <div className="overflow-x-auto">
                <table className="w-full text-sm text-left">
                  <thead className="bg-slate-50/80 dark:bg-slate-900/50 text-slate-500 dark:text-slate-400 text-[11px] uppercase tracking-wider">
                    <tr>
                      <th className="px-4 py-3">SKU</th>
                      <th className="px-4 py-3">Product</th>
                      <th className="px-4 py-3 text-right">Qty</th>
                      <th className="px-4 py-3 text-right">Allocated</th>
                      <th className="px-4 py-3 text-right">Shipped</th>
                      <th className="px-4 py-3 text-right">Line Total</th>
                      {(order.status === 'PROCESSING' || order.status === 'PARTIALLY_SHIPPED') && (
                        <th className="px-4 py-3 text-right">Ship Now</th>
                      )}
                    </tr>
                  </thead>
                  <tbody className="divide-y divide-slate-100 dark:divide-slate-800">
                    {order.items.map((item) => (
                      <tr key={item.id} className="hover:bg-slate-50/60 dark:hover:bg-slate-800/40 transition-colors">
                        <td className="px-4 py-3 font-mono font-semibold text-slate-900 dark:text-white">{item.sku}</td>
                        <td className="px-4 py-3 text-slate-700 dark:text-slate-300">{item.productName}</td>
                        <td className="px-4 py-3 text-right tabular-nums text-slate-700 dark:text-slate-300">{item.quantity}</td>
                        <td className="px-4 py-3 text-right tabular-nums text-blue-600 dark:text-blue-400 font-medium">{item.allocatedQuantity}</td>
                        <td className="px-4 py-3 text-right tabular-nums text-emerald-600 dark:text-emerald-400 font-medium">{item.shippedQuantity}</td>
                        <td className="px-4 py-3 text-right tabular-nums font-semibold text-slate-900 dark:text-white">{formatCurrency(item.lineTotal, order.currency || orgCurrency)}</td>
                        {(order.status === 'PROCESSING' || order.status === 'PARTIALLY_SHIPPED') && (
                          <td className="px-4 py-3 text-right">
                            {item.remainingToShip > 0 ? (
                              <input
                                type="number"
                                min={0}
                                max={item.remainingToShip}
                                value={shipQuantities[item.id] ?? 0}
                                onChange={(e) => setShipQuantities({ ...shipQuantities, [item.id]: e.target.value })}
                                className="erp-input w-20 px-2 py-1 text-right"
                              />
                            ) : (
                              <span className="text-xs text-emerald-600 dark:text-emerald-400 font-medium">Complete</span>
                            )}
                          </td>
                        )}
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
              <div className="px-5 py-4 bg-slate-50/80 dark:bg-slate-900/40 border-t border-slate-200 dark:border-slate-800 flex flex-wrap justify-end gap-6 text-sm tabular-nums text-slate-600 dark:text-slate-300">
                <span>Subtotal: <strong className="text-slate-900 dark:text-white">{formatCurrency(order.subtotalAmount, order.currency || orgCurrency)}</strong></span>
                <span>Discount: <strong className="text-slate-900 dark:text-white">-{formatCurrency(order.discountAmount, order.currency || orgCurrency)}</strong></span>
                <span>Tax: <strong className="text-slate-900 dark:text-white">{formatCurrency(order.taxAmount, order.currency || orgCurrency)}</strong></span>
                <span className="text-slate-900 dark:text-white text-base">Total: <strong>{order.currency || orgCurrency} {Number(order.totalAmount).toFixed(2)}</strong></span>
              </div>
            </div>

            {(order.status === 'DRAFT' || order.status === 'CONFIRMED' || order.status === 'PROCESSING') && (
              <div className="erp-card p-4">
                <label className="block text-xs font-semibold text-slate-600 dark:text-slate-300 mb-1.5">Cancellation Reason</label>
                <input
                  value={cancelReason}
                  onChange={(e) => setCancelReason(e.target.value)}
                  className="erp-input"
                />
              </div>
            )}
          </div>

          {/* Order Status Timeline */}
          <div className="erp-card p-5 h-fit">
            <h2 className="text-sm font-semibold text-slate-900 dark:text-white mb-4 flex items-center gap-2">
              <Clock className="w-4 h-4 text-blue-600 dark:text-blue-400" /> Order Status Timeline
            </h2>
            <ol className="relative border-l border-slate-200 dark:border-slate-800 ml-2 space-y-5">
              {timeline.map((entry) => (
                <li key={entry.id} className="ml-5">
                  <span className="absolute -left-2.5 flex h-5 w-5 items-center justify-center rounded-full bg-blue-50 dark:bg-blue-950/60 ring-4 ring-white dark:ring-[#111726]">
                    <CheckCircle2 className="w-3.5 h-3.5 text-blue-600 dark:text-blue-400" />
                  </span>
                  <div className="flex items-center gap-2">
                    <StatusBadge status={entry.toStatus} />
                  </div>
                  <p className="mt-1 text-xs text-slate-700 dark:text-slate-300">{entry.reason}</p>
                  <time className="block mt-0.5 text-[11px] text-slate-400 dark:text-slate-500">
                    {new Date(entry.createdAt).toLocaleString()}
                  </time>
                </li>
              ))}
            </ol>
          </div>
        </div>
      )}
    </div>
  );
}
