import apiClient from './client';

export const saasApi = {
  // Subscriptions & Billing
  listPlans: () => apiClient.get('/subscriptions/plans').then((r) => r.data.data),
  getCurrentSubscription: () => apiClient.get('/subscriptions/current').then((r) => r.data.data),
  switchPlan: (planCode, billingCycle) =>
    apiClient.post('/subscriptions/switch', { planCode, billingCycle }).then((r) => r.data.data),
  cancelSubscription: (reason) =>
    apiClient.post('/subscriptions/cancel', { reason }).then((r) => r.data.data),
  listBillingHistory: (params) =>
    apiClient.get('/billing/history', { params }).then((r) => r.data.data),

  // Organization & Platform Super-Admin
  getOrgOverview: () => apiClient.get('/organizations/current').then((r) => r.data.data),
  updateOrgProfile: (payload) =>
    apiClient.put('/organizations/current/profile', payload).then((r) => r.data.data),
  updateTenantConfig: (payload) =>
    apiClient.put('/organizations/current/configuration', payload).then((r) => r.data.data),
  listPlatformOrgs: (params) =>
    apiClient.get('/organizations/platform', { params }).then((r) => r.data.data),

  // BI Dashboard & AI Jobs
  getBiDashboard: (params) =>
    apiClient.get('/analytics/dashboard', { params }).then((r) => r.data.data),
  listAnalyticsJobs: (params) =>
    apiClient.get('/analytics/jobs', { params }).then((r) => r.data.data),

  // Forecasts, Inventory Intelligence & Anomalies
  generateForecast: (payload) =>
    apiClient.post('/forecasts/generate', payload).then((r) => r.data.data),
  listForecasts: () => apiClient.get('/forecasts').then((r) => r.data.data),

  generateInventoryIntel: (leadTimeDays = 7) =>
    apiClient.post('/recommendations/generate', { leadTimeDays }).then((r) => r.data.data),
  listRecommendations: (params) =>
    apiClient.get('/recommendations', { params }).then((r) => r.data.data),
  reviewRecommendation: (id, status, notes) =>
    apiClient.patch(`/recommendations/${id}/review`, { status, notes }).then((r) => r.data.data),

  scanAnomalies: () => apiClient.post('/anomalies/scan').then((r) => r.data.data),
  listAnomalies: (params) => apiClient.get('/anomalies', { params }).then((r) => r.data.data),
  reviewAnomaly: (id, status, notes) =>
    apiClient.patch(`/anomalies/${id}/review`, { status, notes }).then((r) => r.data.data),

  // Report Exports
  downloadReport: (params) =>
    apiClient.get('/reports/export', { params, responseType: 'blob' }).then((r) => r.data),
  listReportHistory: (params) =>
    apiClient.get('/reports/history', { params }).then((r) => r.data.data),
};
