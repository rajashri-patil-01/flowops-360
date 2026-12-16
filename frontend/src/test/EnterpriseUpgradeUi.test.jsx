import React from 'react';
import { MemoryRouter, Route, Routes } from 'react-router-dom';
import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { ThemeProvider } from '../context/ThemeContext';
import { ToastProvider } from '../components/ui/ToastContext';
import { AuthProvider } from '../context/AuthContext';
import AppShell from '../layouts/AppShell';
import CustomersPage from '../pages/CustomersPage';
import ProcurementPage from '../pages/ProcurementPage';
import UserManagementPage from '../pages/UserManagementPage';
import AuditLogsPage from '../pages/AuditLogsPage';
import { opsApi } from '../api/opsApi';
import { inventoryApi } from '../api/inventoryApi';
import { catalogApi } from '../api/catalogApi';
import { workspaceApi } from '../api/workspaceApi';

vi.mock('../api/opsApi', () => ({
  opsApi: {
    listCustomers: vi.fn(),
    createCustomer: vi.fn(),
    getCustomerOrders: vi.fn(),
    listSuppliers: vi.fn(),
    listPurchaseOrders: vi.fn(),
    createPurchaseOrder: vi.fn(),
    receivePurchaseOrder: vi.fn(),
    listUsers: vi.fn(),
    createUser: vi.fn(),
    updateUserStatus: vi.fn(),
    listAuditLogs: vi.fn(),
  },
}));

vi.mock('../api/inventoryApi', () => ({
  inventoryApi: {
    listWarehouses: vi.fn().mockResolvedValue({ items: [{ id: 1, code: 'HUB-1', name: 'Main Hub' }] }),
  },
}));

vi.mock('../api/catalogApi', () => ({
  catalogApi: {
    listProducts: vi.fn().mockResolvedValue({ items: [{ id: 5, sku: 'SKU-5', name: 'Edge Node' }] }),
  },
}));

vi.mock('../api/workspaceApi', () => ({
  workspaceApi: {
    globalSearch: vi.fn().mockResolvedValue([]),
    listNotifications: vi.fn().mockResolvedValue([]),
  },
}));

describe('Enterprise UI Transformation Modules', () => {
  beforeEach(() => {
    localStorage.clear();
    localStorage.setItem('flowops_token', 'tok-admin');
    localStorage.setItem(
      'flowops_user',
      JSON.stringify({
        userId: 1,
        organizationId: 1,
        email: 'owner@workspace.local',
        fullName: 'Workspace Owner',
        roles: ['ORGANIZATION_ADMIN'],
        permissions: [
          'PRODUCT:READ', 'PRODUCT:WRITE',
          'CUSTOMER:READ', 'CUSTOMER:CREATE', 'CUSTOMER:UPDATE',
          'WAREHOUSE:READ', 'WAREHOUSE:WRITE', 'INVENTORY:READ', 'INVENTORY:ADJUST',
          'USER:MANAGE', 'AUDIT_LOG:READ', 'ORDER:READ', 'ANALYTICS:READ',
        ],
      })
    );
    vi.clearAllMocks();
    workspaceApi.globalSearch.mockResolvedValue([]);
    workspaceApi.listNotifications.mockResolvedValue([]);
    inventoryApi.listWarehouses.mockResolvedValue({ items: [{ id: 1, code: 'HUB-1', name: 'Main Hub' }] });
    catalogApi.listProducts.mockResolvedValue({ items: [{ id: 5, sku: 'SKU-5', name: 'Edge Node' }] });
  });

  it('toggles Light/Dark theme cleanly inside AppShell and renders upgraded sidebar links', async () => {
    render(
      <ThemeProvider>
        <ToastProvider>
          <AuthProvider>
            <MemoryRouter initialEntries={['/customers']}>
              <Routes>
                <Route path="/" element={<AppShell />}>
                  <Route path="customers" element={<div>CUSTOMERS_OUTLET</div>} />
                </Route>
              </Routes>
            </MemoryRouter>
          </AuthProvider>
        </ToastProvider>
      </ThemeProvider>
    );

    expect(screen.getByText('CUSTOMERS_OUTLET')).toBeInTheDocument();
    expect(screen.getAllByText('Suppliers').length).toBeGreaterThan(0);
    expect(screen.getAllByText('Procurement').length).toBeGreaterThan(0);
    expect(screen.getAllByText('User Management').length).toBeGreaterThan(0);
    expect(screen.getAllByText('Audit Logs').length).toBeGreaterThan(0);

    const toggleBtn = screen.getByRole('button', { name: /Switch to dark mode/i });
    fireEvent.click(toggleBtn);
    await waitFor(() => expect(document.documentElement.classList.contains('dark')).toBe(true));
  });

  it('renders CustomersPage and loads customer order history drawer', async () => {
    opsApi.listCustomers.mockResolvedValue({
      items: [{ id: 2, customerCode: 'CUST-99', fullName: 'Aarav Mehta', companyName: 'Mehta Co', email: 'a@m.io', status: 'ACTIVE' }],
      page: 0,
      totalPages: 1,
      totalElements: 1,
    });
    opsApi.getCustomerOrders.mockResolvedValue({
      items: [{ id: 77, orderNumber: 'ORD-77', currency: 'USD', totalAmount: 240, status: 'PAID', createdAt: '2026-12-16T00:00:00Z' }],
    });

    render(
      <ToastProvider>
        <AuthProvider>
          <MemoryRouter>
            <CustomersPage />
          </MemoryRouter>
        </AuthProvider>
      </ToastProvider>
    );

    await waitFor(() => expect(screen.getByText('Aarav Mehta')).toBeInTheDocument());
    fireEvent.click(screen.getByRole('button', { name: /History/i }));
    await waitFor(() => expect(screen.getByText('ORD-77')).toBeInTheDocument());
  });

  it('renders ProcurementPage, triggers stock receipt confirmation, and loads governance pages', async () => {
    opsApi.listPurchaseOrders.mockResolvedValue({
      items: [{
        id: 9,
        poNumber: 'PO-9001',
        supplierName: 'Global Supply',
        warehouseName: 'Main Hub',
        productSku: 'SKU-5',
        productName: 'Edge Node',
        quantity: 20,
        totalCost: 1200,
        status: 'ORDERED',
      }],
      page: 0,
      totalPages: 1,
      totalElements: 1,
    });
    opsApi.listSuppliers.mockResolvedValue({ items: [{ id: 1, code: 'SUP-1', name: 'Global Supply', status: 'ACTIVE' }] });
    opsApi.receivePurchaseOrder.mockResolvedValue({ id: 9, status: 'RECEIVED' });

    render(
      <ToastProvider>
        <AuthProvider>
          <MemoryRouter>
            <ProcurementPage />
          </MemoryRouter>
        </AuthProvider>
      </ToastProvider>
    );

    await waitFor(() => expect(screen.getByText('PO-9001')).toBeInTheDocument());
    fireEvent.click(screen.getByRole('button', { name: /Receive Stock/i }));
    fireEvent.click(screen.getByRole('button', { name: /Receive & Add Stock/i }));
    await waitFor(() => expect(opsApi.receivePurchaseOrder).toHaveBeenCalledWith(9));

    opsApi.listUsers.mockResolvedValue({
      items: [{ id: 1, email: 'owner@workspace.local', fullName: 'Workspace Owner', roles: ['ORGANIZATION_ADMIN'], status: 'ACTIVE', locked: false }],
      page: 0,
      totalPages: 1,
      totalElements: 1,
    });
    opsApi.listAuditLogs.mockResolvedValue({
      items: [{ id: 3, action: 'PRODUCT_CREATED', entityType: 'PRODUCT', entityId: '5', createdAt: '2026-12-16T00:00:00Z' }],
      page: 0,
      totalPages: 1,
      totalElements: 1,
    });

    render(
      <ToastProvider>
        <AuthProvider>
          <MemoryRouter>
            <UserManagementPage />
            <AuditLogsPage />
          </MemoryRouter>
        </AuthProvider>
      </ToastProvider>
    );

    await waitFor(() => expect(screen.getByText('Workspace Owner')).toBeInTheDocument());
    await waitFor(() => expect(screen.getByText('PRODUCT_CREATED')).toBeInTheDocument());
  });
});
