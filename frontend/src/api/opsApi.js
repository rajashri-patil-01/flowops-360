import apiClient from './client';

export const opsApi = {
  // Customers
  listCustomers: (params) => apiClient.get('/customers', { params }).then((r) => r.data.data),
  getCustomer: (id) => apiClient.get(`/customers/${id}`).then((r) => r.data.data),
  createCustomer: (payload) => apiClient.post('/customers', payload).then((r) => r.data.data),
  updateCustomer: (id, payload) => apiClient.put(`/customers/${id}`, payload).then((r) => r.data.data),
  deactivateCustomer: (id) => apiClient.delete(`/customers/${id}`).then((r) => r.data.data),
  getCustomerOrders: (id, params) => apiClient.get(`/customers/${id}/orders`, { params }).then((r) => r.data.data),

  // Suppliers & Procurement
  listSuppliers: (params) => apiClient.get('/suppliers', { params }).then((r) => r.data.data),
  createSupplier: (payload) => apiClient.post('/suppliers', payload).then((r) => r.data.data),
  updateSupplier: (id, payload) => apiClient.put(`/suppliers/${id}`, payload).then((r) => r.data.data),
  deactivateSupplier: (id) => apiClient.delete(`/suppliers/${id}`).then((r) => r.data.data),

  listPurchaseOrders: (params) => apiClient.get('/procurement/orders', { params }).then((r) => r.data.data),
  createPurchaseOrder: (payload) => apiClient.post('/procurement/orders', payload).then((r) => r.data.data),
  receivePurchaseOrder: (id) => apiClient.post(`/procurement/orders/${id}/receive`).then((r) => r.data.data),
  cancelPurchaseOrder: (id) => apiClient.post(`/procurement/orders/${id}/cancel`).then((r) => r.data.data),

  // Governance: User Management & Audit Logs
  listUsers: (params) => apiClient.get('/users', { params }).then((r) => r.data.data),
  createUser: (payload) => apiClient.post('/users', payload).then((r) => r.data.data),
  updateUserStatus: (id, payload) => apiClient.patch(`/users/${id}/status`, payload).then((r) => r.data.data),
  listAuditLogs: (params) => apiClient.get('/audit-logs', { params }).then((r) => r.data.data),
};
