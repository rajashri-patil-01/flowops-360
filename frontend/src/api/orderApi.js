import apiClient from './client';

export const orderApi = {
  listOrders: (params) => apiClient.get('/orders', { params }).then((r) => r.data.data),
  getOrder: (id) => apiClient.get(`/orders/${id}`).then((r) => r.data.data),
  getTimeline: (id) => apiClient.get(`/orders/${id}/timeline`).then((r) => r.data.data),
  createOrder: (payload, idempotencyKey) =>
    apiClient
      .post('/orders', payload, {
        headers: idempotencyKey ? { 'Idempotency-Key': idempotencyKey } : {},
      })
      .then((r) => r.data.data),
  addItem: (id, item) => apiClient.post(`/orders/${id}/items`, item).then((r) => r.data.data),
  removeItem: (id, itemId) => apiClient.delete(`/orders/${id}/items/${itemId}`).then((r) => r.data.data),
  confirmOrder: (id) => apiClient.post(`/orders/${id}/confirm`).then((r) => r.data.data),
  startProcessing: (id) => apiClient.post(`/orders/${id}/process`).then((r) => r.data.data),
  fulfillOrder: (id, payload) => apiClient.post(`/orders/${id}/fulfill`, payload).then((r) => r.data.data),
  deliverOrder: (id) => apiClient.post(`/orders/${id}/deliver`).then((r) => r.data.data),
  cancelOrder: (id, reason) => apiClient.post(`/orders/${id}/cancel`, { reason }).then((r) => r.data.data),
  returnOrder: (id, reason) => apiClient.post(`/orders/${id}/return`, { reason }).then((r) => r.data.data),

  listCustomers: (params) => apiClient.get('/customers', { params }).then((r) => r.data.data),
  createCustomer: (payload) => apiClient.post('/customers', payload).then((r) => r.data.data),
};
