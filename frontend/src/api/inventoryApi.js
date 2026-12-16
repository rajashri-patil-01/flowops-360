import apiClient from './client';

export const inventoryApi = {
  searchInventory: (params) => apiClient.get('/inventory', { params }).then((r) => r.data.data),
  getStockDetails: (warehouseId, productId) =>
    apiClient.get(`/inventory/warehouses/${warehouseId}/products/${productId}`).then((r) => r.data.data),
  getLowStockAlerts: () => apiClient.get('/inventory/low-stock').then((r) => r.data.data),
  receiveInbound: (payload) => apiClient.post('/inventory/inbound', payload).then((r) => r.data.data),
  requestAdjustment: (payload) => apiClient.post('/inventory/adjustments', payload).then((r) => r.data.data),
  listAdjustments: (params) => apiClient.get('/inventory/adjustments', { params }).then((r) => r.data.data),
  approveAdjustment: (id) => apiClient.post(`/inventory/adjustments/${id}/approve`).then((r) => r.data.data),
  rejectAdjustment: (id, notes) =>
    apiClient.post(`/inventory/adjustments/${id}/reject`, { notes }).then((r) => r.data.data),
  transferStock: (payload) => apiClient.post('/inventory/transfer', payload).then((r) => r.data.data),

  listWarehouses: (params) => apiClient.get('/warehouses', { params }).then((r) => r.data.data),
  createWarehouse: (payload) => apiClient.post('/warehouses', payload).then((r) => r.data.data),
  updateWarehouse: (id, payload) => apiClient.put(`/warehouses/${id}`, payload).then((r) => r.data.data),

  searchMovements: (params) => apiClient.get('/stock-movements', { params }).then((r) => r.data.data),

  listProducts: (params) => apiClient.get('/products', { params }).then((r) => r.data.data),
  createProduct: (payload) => apiClient.post('/products', payload).then((r) => r.data.data),
};
