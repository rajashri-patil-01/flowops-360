import apiClient from './client';

export const financeApi = {
  // Payments
  listPayments: (params) => apiClient.get('/payments', { params }).then((r) => r.data.data),
  getPayment: (id) => apiClient.get(`/payments/${id}`).then((r) => r.data.data),
  initiatePayment: (payload, idempotencyKey) =>
    apiClient
      .post('/payments', payload, {
        headers: idempotencyKey ? { 'Idempotency-Key': idempotencyKey } : {},
      })
      .then((r) => r.data.data),
  retryPayment: (id, paymentToken) =>
    apiClient.post(`/payments/${id}/retry`, { paymentToken }).then((r) => r.data.data),
  cancelPayment: (id, reason) =>
    apiClient.post(`/payments/${id}/cancel`, null, { params: { reason } }).then((r) => r.data.data),

  // Refunds
  listRefunds: (params) => apiClient.get('/refunds', { params }).then((r) => r.data.data),
  createRefund: (payload, idempotencyKey) =>
    apiClient
      .post('/refunds', payload, {
        headers: idempotencyKey ? { 'Idempotency-Key': idempotencyKey } : {},
      })
      .then((r) => r.data.data),
  approveRefund: (id) => apiClient.post(`/refunds/${id}/approve`).then((r) => r.data.data),
  rejectRefund: (id, reason) => apiClient.post(`/refunds/${id}/reject`, { reason }).then((r) => r.data.data),

  // Invoices
  listInvoices: (params) => apiClient.get('/invoices', { params }).then((r) => r.data.data),
  getInvoice: (id) => apiClient.get(`/invoices/${id}`).then((r) => r.data.data),
  downloadInvoicePdf: (id) =>
    apiClient.get(`/invoices/${id}/pdf`, { responseType: 'blob' }).then((r) => r.data),
  cancelInvoice: (id, reason) =>
    apiClient.post(`/invoices/${id}/cancel`, { reason }).then((r) => r.data.data),

  // Reconciliation
  importStatementCsv: (file) => {
    const formData = new FormData();
    formData.append('file', file);
    return apiClient
      .post('/reconciliation/import', formData, {
        headers: { 'Content-Type': 'multipart/form-data' },
      })
      .then((r) => r.data.data);
  },
  listBatches: (params) => apiClient.get('/reconciliation/batches', { params }).then((r) => r.data.data),
  getBatchReport: (batchId) =>
    apiClient.get(`/reconciliation/batches/${batchId}/report`).then((r) => r.data.data),
  searchReconciliationRecords: (params) =>
    apiClient.get('/reconciliation/records', { params }).then((r) => r.data.data),
  resolveReconciliationRecord: (recordId, resolutionNotes) =>
    apiClient
      .patch(`/reconciliation/records/${recordId}/resolve`, { resolutionNotes })
      .then((r) => r.data.data),
};
