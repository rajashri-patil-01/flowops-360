import React from 'react';
import { MemoryRouter } from 'react-router-dom';
import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { ToastProvider } from '../components/ui/ToastContext';
import { AuthProvider } from '../context/AuthContext';
import RoleDashboardPage from '../pages/RoleDashboardPage';
import { workspaceApi } from '../api/workspaceApi';
import { catalogApi } from '../api/catalogApi';
import { orderApi } from '../api/orderApi';
import { financeApi } from '../api/financeApi';

vi.mock('../api/workspaceApi', () => ({
  workspaceApi: {
    globalSearch: vi.fn().mockResolvedValue([]),
    listNotifications: vi.fn().mockResolvedValue([]),
    getPortalBootstrap: vi.fn(),
    requestOrderReturn: vi.fn(),
  },
}));

vi.mock('../api/catalogApi', () => ({
  catalogApi: {
    listCategories: vi.fn(),
    listProducts: vi.fn(),
  },
}));

vi.mock('../api/orderApi', () => ({
  orderApi: {
    listOrders: vi.fn(),
    createOrder: vi.fn(),
    confirmOrder: vi.fn(),
    cancelOrder: vi.fn(),
  },
}));

vi.mock('../api/financeApi', () => ({
  financeApi: {
    listInvoices: vi.fn(),
    listPayments: vi.fn(),
    initiatePayment: vi.fn(),
    downloadInvoicePdf: vi.fn(),
  },
}));

describe('Customer Self-Service Portal & Unified Module Hub', () => {
  beforeEach(() => {
    localStorage.clear();
    vi.clearAllMocks();
  });

  it('renders Customer Self-Service Workspace automatically for CUSTOMER role and supports cart checkout', async () => {
    localStorage.setItem('flowops_token', 'tok-cust');
    localStorage.setItem(
      'flowops_user',
      JSON.stringify({
        userId: 9,
        organizationId: 1,
        email: 'buyer@patilexports.in',
        fullName: 'Rohan Patil',
        roles: ['CUSTOMER'],
        permissions: ['PRODUCT:READ', 'ORDER:CREATE', 'ORDER:READ', 'ORDER:CANCEL', 'INVOICE:READ', 'RETURN:REQUEST'],
      })
    );

    workspaceApi.getPortalBootstrap.mockResolvedValue({
      organization: { id: 1, code: 'DEMO01', name: 'Patil Logistics Pvt. Ltd.', baseCurrency: 'INR', timezone: 'Asia/Kolkata' },
      selfCustomer: { id: 44, customerCode: 'CUST-U9', fullName: 'Rohan Patil', email: 'buyer@patilexports.in' },
      warehouses: [{ id: 10, code: 'MUM-HUB-01', name: 'Mumbai Central Hub' }],
      products: [
        {
          id: 101,
          sku: 'SKU-IOT-1',
          name: 'Industrial Edge Gateway',
          categoryId: 1,
          description: 'Telemetry controller',
          sellingPrice: 1200,
          taxRate: 0.18,
          unitOfMeasure: 'UNIT',
          totalAvailable: 25,
          warehouseStock: [{ warehouseId: 10, warehouseCode: 'MUM-HUB-01', warehouseName: 'Mumbai Central Hub', availableQuantity: 25 }],
        },
      ],
    });
    catalogApi.listCategories.mockResolvedValue([{ id: 1, name: 'Hardware' }]);
    orderApi.listOrders.mockResolvedValue({ items: [] });
    financeApi.listInvoices.mockResolvedValue({ items: [] });
    orderApi.createOrder.mockResolvedValue({ id: 500, orderNumber: 'ORD-INR-500', status: 'DRAFT' });

    render(
      <ToastProvider>
        <AuthProvider>
          <MemoryRouter>
            <RoleDashboardPage />
          </MemoryRouter>
        </AuthProvider>
      </ToastProvider>
    );

    await waitFor(() => expect(screen.getByText('Self-Service Customer Workspace')).toBeInTheDocument());
    expect(screen.getByText('Industrial Edge Gateway')).toBeInTheDocument();

    fireEvent.click(screen.getByRole('button', { name: '+ Add' }));
    await waitFor(() => expect(screen.getByRole('button', { name: 'Place Order' })).toBeInTheDocument());
    fireEvent.click(screen.getByRole('button', { name: 'Place Order' }));

    await waitFor(() =>
      expect(orderApi.createOrder).toHaveBeenCalledWith(
        expect.objectContaining({
          customerId: 44,
          currency: 'INR',
          items: [expect.objectContaining({ productId: 101, warehouseId: 10, quantity: 1 })],
        }),
        expect.any(String)
      )
    );
  });
});
