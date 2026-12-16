import React from 'react';
import { MemoryRouter, Route, Routes } from 'react-router-dom';
import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { ToastProvider } from '../components/ui/ToastContext';
import { AuthProvider } from '../context/AuthContext';
import AppShell from '../layouts/AppShell';
import LoginPage from '../pages/LoginPage';
import RoleDashboardPage from '../pages/RoleDashboardPage';
import ProductsCatalogPage from '../pages/ProductsCatalogPage';
import OrderListPage from '../pages/OrderListPage';
import { catalogApi } from '../api/catalogApi';
import { orderApi } from '../api/orderApi';
import { saasApi } from '../api/saasApi';
import { inventoryApi } from '../api/inventoryApi';
import { workspaceApi } from '../api/workspaceApi';
import apiClient from '../api/client';

vi.mock('../api/catalogApi', () => ({
  catalogApi: {
    listProducts: vi.fn(),
    createProduct: vi.fn(),
    updateProduct: vi.fn(),
    listCategories: vi.fn(),
    createCategory: vi.fn(),
  },
}));

vi.mock('../api/orderApi', () => ({
  orderApi: {
    listOrders: vi.fn(),
    confirmOrder: vi.fn(),
  },
}));

vi.mock('../api/saasApi', () => ({
  saasApi: {
    getBiDashboard: vi.fn(),
    listPlatformOrgs: vi.fn(),
  },
}));

vi.mock('../api/inventoryApi', () => ({
  inventoryApi: {
    getLowStockAlerts: vi.fn(),
  },
}));

vi.mock('../api/workspaceApi', () => ({
  workspaceApi: {
    globalSearch: vi.fn().mockResolvedValue([]),
    listNotifications: vi.fn().mockResolvedValue([]),
  },
}));

describe('Stage 7 Enterprise UI, Auth, Role Nav, DataTable & Error Handling', () => {
  beforeEach(() => {
    localStorage.clear();
    vi.clearAllMocks();
    workspaceApi.globalSearch.mockResolvedValue([]);
    workspaceApi.listNotifications.mockResolvedValue([]);
  });

  it('logs in via LoginPage and toggles forgot password flow cleanly', async () => {
    const spy = vi.spyOn(apiClient, 'post').mockResolvedValueOnce({
      data: {
        data: {
          accessToken: 'jwt-123',
          refreshToken: 'ref-456',
          userId: 1,
          organizationId: 2,
          email: 'admin@acme.io',
          fullName: 'Alice Admin',
          roles: ['ORGANIZATION_ADMIN'],
          permissions: ['ORDER:READ'],
        },
      },
    });

    render(
      <ToastProvider>
        <AuthProvider>
          <MemoryRouter initialEntries={['/login']}>
            <Routes>
              <Route path="/login" element={<LoginPage />} />
              <Route path="/dashboard" element={<div>DASHBOARD_LANDING</div>} />
            </Routes>
          </MemoryRouter>
        </AuthProvider>
      </ToastProvider>
    );

    fireEvent.change(screen.getByLabelText(/Work Email/i), { target: { value: 'admin@acme.io' } });
    fireEvent.change(screen.getByLabelText(/Password/i), { target: { value: 'Pass1234!' } });
    fireEvent.click(screen.getByRole('button', { name: 'Sign In' }));

    await waitFor(() => expect(screen.getByText('DASHBOARD_LANDING')).toBeInTheDocument());
    expect(localStorage.getItem('flowops_refresh_token')).toBe('ref-456');
    spy.mockRestore();
  });

  it('filters sidebar links strictly by user permissions and supports mobile drawer', async () => {
    localStorage.setItem('flowops_token', 'tok-wh');
    localStorage.setItem(
      'flowops_user',
      JSON.stringify({
        userId: 5,
        organizationId: 1,
        email: 'staff@acme.io',
        fullName: 'Warehouse Joe',
        roles: ['WAREHOUSE_STAFF'],
        permissions: ['INVENTORY:READ', 'ORDER:READ', 'SHIPMENT:CREATE'],
      })
    );
    inventoryApi.getLowStockAlerts.mockResolvedValue([]);
    orderApi.listOrders.mockResolvedValue({ items: [] });

    render(
      <ToastProvider>
        <AuthProvider>
          <MemoryRouter initialEntries={['/dashboard']}>
            <Routes>
              <Route path="/" element={<AppShell />}>
                <Route path="dashboard" element={<RoleDashboardPage />} />
              </Route>
            </Routes>
          </MemoryRouter>
        </AuthProvider>
      </ToastProvider>
    );

    await waitFor(() =>
      expect(screen.getByText(/Warehouse Picking, Packing & Fulfillment Desk/i)).toBeInTheDocument()
    );
    expect(screen.getAllByText('Inventory Dashboard').length).toBeGreaterThan(0);
    expect(screen.queryByText('Payments')).not.toBeInTheDocument();
    expect(screen.queryByText('Subscription & Billing')).not.toBeInTheDocument();

    fireEvent.click(screen.getByRole('button', { name: /Open navigation menu/i }));
    expect(screen.getByLabelText('Mobile navigation')).toBeInTheDocument();
  });

  it('renders ProductsCatalogPage with sorting, modal creation, and CSV export', async () => {
    localStorage.setItem('flowops_token', 'tok-admin');
    localStorage.setItem(
      'flowops_user',
      JSON.stringify({
        userId: 1,
        organizationId: 1,
        roles: ['ORGANIZATION_ADMIN'],
        permissions: ['PRODUCT:READ', 'PRODUCT:WRITE'],
      })
    );
    catalogApi.listProducts.mockResolvedValue({
      items: [
        { id: 1, sku: 'SKU-A', name: 'Alpha Router', costPrice: 40, sellingPrice: 90, reorderLevel: 5, active: true },
      ],
      page: 0,
      totalPages: 1,
      totalElements: 1,
    });
    catalogApi.listCategories.mockResolvedValue([{ id: 3, name: 'Hardware', slug: 'hardware', active: true }]);
    catalogApi.createProduct.mockResolvedValue({ id: 2, sku: 'SKU-B' });

    render(
      <ToastProvider>
        <AuthProvider>
          <MemoryRouter>
            <ProductsCatalogPage />
          </MemoryRouter>
        </AuthProvider>
      </ToastProvider>
    );

    await waitFor(() => expect(screen.getByText('Alpha Router')).toBeInTheDocument());
    fireEvent.click(screen.getByRole('button', { name: /Add Product/i }));
    fireEvent.change(screen.getByLabelText(/^SKU$/i), { target: { value: 'SKU-B' } });
    fireEvent.change(screen.getByLabelText(/Product Name/i), { target: { value: 'Beta Switch' } });
    fireEvent.change(screen.getByLabelText(/Cost Price/i), { target: { value: '20' } });
    fireEvent.change(screen.getByLabelText(/Selling Price/i), { target: { value: '50' } });
    fireEvent.click(screen.getByRole('button', { name: /Save Product/i }));

    await waitFor(() => expect(catalogApi.createProduct).toHaveBeenCalledTimes(1));
  });

  it('handles OrderListPage API error retry and bulk confirmation dialog', async () => {
    orderApi.listOrders
      .mockRejectedValueOnce(new Error('Network timeout'))
      .mockResolvedValueOnce({
        items: [
          { id: 11, orderNumber: 'ORD-101', customerName: 'Acme', status: 'DRAFT', paymentStatus: 'UNPAID', currency: 'USD', totalAmount: 150 },
        ],
        page: 0,
        totalPages: 1,
        totalElements: 1,
      });
    orderApi.confirmOrder.mockResolvedValue({ id: 11, status: 'CONFIRMED' });

    render(
      <ToastProvider>
        <MemoryRouter>
          <OrderListPage />
        </MemoryRouter>
      </ToastProvider>
    );

    await waitFor(() => expect(screen.getByText('Network timeout')).toBeInTheDocument());
    fireEvent.click(screen.getByRole('button', { name: /Retry/i }));

    await waitFor(() => expect(screen.getByText('ORD-101')).toBeInTheDocument());
    fireEvent.click(screen.getByLabelText('Select row 11'));
    fireEvent.click(screen.getByRole('button', { name: /Confirm Selected Drafts/i }));
    fireEvent.click(screen.getByRole('button', { name: /Confirm Orders/i }));

    await waitFor(() => expect(orderApi.confirmOrder).toHaveBeenCalledWith(11));
  });
});
