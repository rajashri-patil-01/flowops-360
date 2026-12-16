import apiClient from './client';

export const catalogApi = {
  listProducts: (params) => apiClient.get('/products', { params }).then((r) => r.data.data),
  getProduct: (id) => apiClient.get(`/products/${id}`).then((r) => r.data.data),
  createProduct: (payload) => apiClient.post('/products', payload).then((r) => r.data.data),
  updateProduct: (id, payload) => apiClient.put(`/products/${id}`, payload).then((r) => r.data.data),
  deactivateProduct: (id) => apiClient.delete(`/products/${id}`).then((r) => r.data.data),
  bulkImportProducts: (items) => apiClient.post('/products/bulk-import', { items }).then((r) => r.data.data),
  getPriceHistory: (id) => apiClient.get(`/products/${id}/price-history`).then((r) => r.data.data),

  listCategories: () => apiClient.get('/categories').then((r) => r.data.data),
  createCategory: (payload) => apiClient.post('/categories', payload).then((r) => r.data.data),
  updateCategory: (id, payload) => apiClient.put(`/categories/${id}`, payload).then((r) => r.data.data),
  deactivateCategory: (id) => apiClient.delete(`/categories/${id}`).then((r) => r.data.data),
};
