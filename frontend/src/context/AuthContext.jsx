import React, { createContext, useCallback, useContext, useEffect, useMemo, useState } from 'react';
import apiClient from '../api/client';

const AuthContext = createContext(null);

export function AuthProvider({ children }) {
  const [user, setUser] = useState(() => {
    try {
      const raw = localStorage.getItem('flowops_user');
      return raw ? JSON.parse(raw) : null;
    } catch {
      localStorage.removeItem('flowops_user');
      localStorage.removeItem('flowops_token');
      localStorage.removeItem('flowops_refresh_token');
      return null;
    }
  });
  const [sessionExpired, setSessionExpired] = useState(false);

  const saveSession = useCallback((authData) => {
    localStorage.setItem('flowops_token', authData.accessToken);
    if (authData.refreshToken) {
      localStorage.setItem('flowops_refresh_token', authData.refreshToken);
    }
    const userInfo = {
      userId: authData.userId,
      organizationId: authData.organizationId,
      email: authData.email,
      fullName: authData.fullName,
      roles: authData.roles || [],
      permissions: authData.permissions || [],
    };
    localStorage.setItem('flowops_user', JSON.stringify(userInfo));
    setSessionExpired(false);
    setUser(userInfo);
    return userInfo;
  }, []);

  const login = useCallback(async (email, password) => {
    const res = await apiClient.post('/auth/login', { email, password });
    return saveSession(res.data.data);
  }, [saveSession]);

  const registerOrganization = useCallback(async (payload) => {
    const res = await apiClient.post('/auth/register-organization', payload);
    return saveSession(res.data.data);
  }, [saveSession]);

  const registerUser = useCallback(async (payload) => {
    const res = await apiClient.post('/auth/register', payload);
    return saveSession(res.data.data);
  }, [saveSession]);

  const forgotPassword = useCallback(async (email) => {
    const res = await apiClient.post('/auth/forgot-password', { email });
    return res.data.data;
  }, []);

  const resetPassword = useCallback(async (token, newPassword) => {
    const res = await apiClient.post('/auth/reset-password', { token, newPassword });
    return res.data;
  }, []);

  const logout = useCallback(async () => {
    const refreshToken = localStorage.getItem('flowops_refresh_token');
    if (refreshToken) {
      await apiClient.post('/auth/logout', { refreshToken }).catch(() => {});
    }
    localStorage.removeItem('flowops_token');
    localStorage.removeItem('flowops_refresh_token');
    localStorage.removeItem('flowops_user');
    setUser(null);
  }, []);

  const switchOrganization = useCallback((organizationId) => {
    setUser((prev) => {
      if (!prev) return prev;
      const updated = { ...prev, organizationId: organizationId ? Number(organizationId) : null };
      localStorage.setItem('flowops_user', JSON.stringify(updated));
      return updated;
    });
  }, []);

  useEffect(() => {
    const onExpired = () => {
      setUser(null);
      setSessionExpired(true);
    };
    window.addEventListener('flowops:session-expired', onExpired);
    return () => window.removeEventListener('flowops:session-expired', onExpired);
  }, []);

  const updateOrgMeta = useCallback(({ baseCurrency, organizationName }) => {
    setUser((prev) => {
      if (!prev) return prev;
      const updated = {
        ...prev,
        ...(baseCurrency ? { baseCurrency: String(baseCurrency).toUpperCase() } : {}),
        ...(organizationName ? { organizationName } : {}),
      };
      localStorage.setItem('flowops_user', JSON.stringify(updated));
      return updated;
    });
  }, []);

  useEffect(() => {
    if (import.meta.env?.MODE === 'test') return;
    if (!user?.organizationId || !localStorage.getItem('flowops_token') || user?.baseCurrency) return;
    let active = true;
    apiClient
      .get('/portal/bootstrap')
      .then((res) => {
        if (!active) return;
        const org = res.data?.data?.organization;
        if (org?.baseCurrency || org?.name) {
          updateOrgMeta({ baseCurrency: org.baseCurrency, organizationName: org.name });
        }
      })
      .catch(() => {});
    return () => {
      active = false;
    };
  }, [user?.organizationId, user?.baseCurrency, updateOrgMeta]);

  const value = useMemo(
    () => ({
      user,
      orgCurrency: user?.baseCurrency || 'INR',
      orgName: user?.organizationName || '',
      sessionExpired,
      isAuthenticated: Boolean(user && localStorage.getItem('flowops_token')),
      login,
      registerOrganization,
      registerUser,
      forgotPassword,
      resetPassword,
      logout,
      switchOrganization,
      updateOrgMeta,
    }),
    [user, sessionExpired, login, registerOrganization, registerUser, forgotPassword, resetPassword, logout, switchOrganization, updateOrgMeta]
  );

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>;
}

export function useAuth() {
  const ctx = useContext(AuthContext);
  if (!ctx) {
    throw new Error('useAuth must be used inside AuthProvider');
  }
  return ctx;
}

export function useOrgCurrency(fallback = 'INR') {
  const ctx = useContext(AuthContext);
  return ctx?.user?.baseCurrency || fallback;
}
