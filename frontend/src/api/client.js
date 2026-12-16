import axios from 'axios';

const API_BASE_URL = import.meta.env.VITE_API_BASE_URL || '/api/v1';

const apiClient = axios.create({
  baseURL: API_BASE_URL,
  headers: {
    'Content-Type': 'application/json',
  },
  timeout: 15000,
});

let refreshPromise = null;

apiClient.interceptors.request.use((config) => {
  const token = localStorage.getItem('flowops_token');
  if (token) {
    config.headers.Authorization = `Bearer ${token}`;
  }
  return config;
});

function isTransientGetFailure(error, config) {
  if (!config || config.method?.toUpperCase() !== 'GET') return false;
  if (config.__retryCount >= 1) return false;
  const status = error.response?.status;
  return !status || status >= 502;
}

apiClient.interceptors.response.use(
  (response) => response,
  async (error) => {
    const config = error.config;

    // 1. Safe single retry on transient GET network/gateway errors
    if (isTransientGetFailure(error, config)) {
      config.__retryCount = (config.__retryCount || 0) + 1;
      await new Promise((r) => setTimeout(r, 250));
      return apiClient(config);
    }

    // 2. Refresh token rotation on expired access token (excluding auth endpoints themselves)
    const isAuthCall = config?.url?.includes('/auth/');
    if (error.response?.status === 401 && !isAuthCall && !config?._retriedRefresh) {
      const refreshToken = localStorage.getItem('flowops_refresh_token');
      if (refreshToken) {
        try {
          config._retriedRefresh = true;
          if (!refreshPromise) {
            refreshPromise = axios
              .post(`${API_BASE_URL}/auth/refresh`, { refreshToken })
              .finally(() => {
                refreshPromise = null;
              });
          }
          const refreshRes = await refreshPromise;
          const authData = refreshRes.data?.data;
          if (authData?.accessToken) {
            localStorage.setItem('flowops_token', authData.accessToken);
            if (authData.refreshToken) {
              localStorage.setItem('flowops_refresh_token', authData.refreshToken);
            }
            config.headers.Authorization = `Bearer ${authData.accessToken}`;
            return apiClient(config);
          }
        } catch {
          // Fall through to clean session invalidation
        }
      }

      localStorage.removeItem('flowops_token');
      localStorage.removeItem('flowops_refresh_token');
      localStorage.removeItem('flowops_user');
      window.dispatchEvent(new CustomEvent('flowops:session-expired'));
    }

    const message =
      error.response?.data?.error?.detail ||
      error.response?.data?.message ||
      error.message ||
      'Request failed';
    return Promise.reject(new Error(message));
  }
);

export default apiClient;
