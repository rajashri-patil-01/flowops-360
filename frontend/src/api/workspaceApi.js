import apiClient from './client';

export const workspaceApi = {
  globalSearch: (q) => apiClient.get('/workspace/search', { params: { q } }).then((r) => r.data.data),
  listNotifications: () => apiClient.get('/workspace/notifications').then((r) => r.data.data),
  getPortalBootstrap: () => apiClient.get('/portal/bootstrap').then((r) => r.data.data),
  requestOrderReturn: (orderId, reason) =>
    apiClient.post(`/portal/orders/${orderId}/request-return`, { reason }).then((r) => r.data.data),
};
