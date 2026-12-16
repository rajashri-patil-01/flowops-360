import React from 'react';
import { render, screen, waitFor } from '@testing-library/react';
import { MemoryRouter, Route, Routes } from 'react-router-dom';
import { vi } from 'vitest';
import InventoryDashboardPage from '../pages/InventoryDashboardPage';
import OrderDetailsPage from '../pages/OrderDetailsPage';
import { inventoryApi } from '../api/inventoryApi';
import { orderApi } from '../api/orderApi';

vi.mock('../api/inventoryApi', () => ({
  inventoryApi: {
    searchInventory: vi.fn(),
    listWarehouses: vi.fn(),
    listProducts: vi.fn(),
    getLowStockAlerts: vi.fn(),
  },
}));

vi.mock('../api/orderApi', () => ({
  orderApi: {
    getOrder: vi.fn(),
    getTimeline: vi.fn(),
  },
}));

describe('FlowOps 360 Stage 3 Screens', () => {
  it('renders Inventory Dashboard KPIs, low-stock alerts, and stock table', async () => {
    inventoryApi.searchInventory.mockResolvedValue({
      items: [
        {
          id: 1,
          warehouseId: 10,
          warehouseCode: 'WH-EAST',
          warehouseName: 'East Hub',
          productId: 20,
          sku: 'SKU-ROUTER-1',
          productName: 'Enterprise Router',
          totalStock: 10,
          reservedStock: 4,
          availableStock: 6,
          damagedStock: 1,
          effectiveReorderLevel: 8,
          lowStock: true,
        },
      ],
      page: 0,
      totalPages: 1,
      totalElements: 1,
    });
    inventoryApi.listWarehouses.mockResolvedValue({ items: [{ id: 10, code: 'WH-EAST', name: 'East Hub' }] });
    inventoryApi.listProducts.mockResolvedValue({ items: [{ id: 20, sku: 'SKU-ROUTER-1', name: 'Enterprise Router' }] });
    inventoryApi.getLowStockAlerts.mockResolvedValue([
      { inventoryId: 1, warehouseId: 10, warehouseCode: 'WH-EAST', productId: 20, sku: 'SKU-ROUTER-1', availableStock: 6, reorderLevel: 8 },
    ]);

    render(
      <MemoryRouter>
        <InventoryDashboardPage />
      </MemoryRouter>
    );

    await waitFor(() => expect(screen.getAllByText('SKU-ROUTER-1').length).toBeGreaterThan(0));
    expect(screen.getByText('Enterprise Router')).toBeInTheDocument();
    expect(screen.getByText(/Low-Stock Replenishment Alerts/i)).toBeInTheDocument();
  });

  it('renders Order Details and Order Status Timeline', async () => {
    orderApi.getOrder.mockResolvedValue({
      id: 99,
      orderNumber: 'ORD-ABC12345',
      customerName: 'Acme Corp',
      status: 'CONFIRMED',
      currency: 'USD',
      subtotalAmount: 200,
      discountAmount: 0,
      taxAmount: 20,
      totalAmount: 220,
      items: [
        {
          id: 1,
          sku: 'SKU-ROUTER-1',
          productName: 'Enterprise Router',
          quantity: 2,
          allocatedQuantity: 2,
          shippedQuantity: 0,
          remainingToShip: 2,
          lineTotal: 220,
        },
      ],
    });
    orderApi.getTimeline.mockResolvedValue([
      { id: 1, toStatus: 'DRAFT', reason: 'Order created', createdAt: '2026-12-14T10:00:00Z' },
      { id: 2, toStatus: 'CONFIRMED', reason: 'Order confirmed and inventory reserved', createdAt: '2026-12-14T10:05:00Z' },
    ]);

    render(
      <MemoryRouter initialEntries={['/orders/99']}>
        <Routes>
          <Route path="/orders/:orderId" element={<OrderDetailsPage />} />
        </Routes>
      </MemoryRouter>
    );

    await waitFor(() => expect(screen.getByText('ORD-ABC12345')).toBeInTheDocument());
    expect(screen.getByText('Order Status Timeline')).toBeInTheDocument();
    expect(screen.getByText('Order confirmed and inventory reserved')).toBeInTheDocument();
  });
});
