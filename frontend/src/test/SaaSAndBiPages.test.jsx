import React from 'react';
import { MemoryRouter } from 'react-router-dom';
import { render, screen, waitFor } from '@testing-library/react';
import { describe, expect, it, vi } from 'vitest';
import BiAnalyticsDashboardPage from '../pages/BiAnalyticsDashboardPage';
import AiIntelligencePage from '../pages/AiIntelligencePage';
import SubscriptionBillingPage from '../pages/SubscriptionBillingPage';
import { saasApi } from '../api/saasApi';
import { inventoryApi } from '../api/inventoryApi';

vi.mock('../api/saasApi', () => ({
  saasApi: {
    getBiDashboard: vi.fn(),
    listForecasts: vi.fn(),
    listRecommendations: vi.fn(),
    listAnomalies: vi.fn(),
    listPlans: vi.fn(),
    getCurrentSubscription: vi.fn(),
    listBillingHistory: vi.fn(),
  },
}));

vi.mock('../api/inventoryApi', () => ({
  inventoryApi: {
    listWarehouses: vi.fn(),
    listProducts: vi.fn(),
  },
}));

describe('Stage 6 SaaS, BI & AI Pages', () => {
  it('renders BiAnalyticsDashboardPage with revenue, valuation, and warehouse metrics', async () => {
    saasApi.getBiDashboard.mockResolvedValue({
      totalRevenue: 4500,
      totalRefunded: 150,
      netSales: 4350,
      pendingOrders: 3,
      completedOrders: 12,
      totalOrders: 15,
      inventoryValuation: 12000,
      lowStockProducts: 2,
      paymentSuccessRatePct: 95.0,
      totalPayments: 20,
      completedRefundCount: 1,
      topSellingProducts: [
        { productId: 1, sku: 'SKU-BI-1', productName: 'Gateway Pro', unitsSold: 30, grossRevenue: 4500 },
      ],
      warehousePerformance: [
        { warehouseId: 1, warehouseCode: 'WH-MAIN', warehouseName: 'Main Hub', availableUnits: 140, lowStockSkus: 2, inventoryCostValuation: 12000 },
      ],
      monthlyRevenueTrends: [
        { monthYm: '2026-12', orderCount: 15, revenueAmount: 4500 },
      ],
    });
    inventoryApi.listWarehouses.mockResolvedValue({ items: [] });

    render(
      <MemoryRouter>
        <BiAnalyticsDashboardPage />
      </MemoryRouter>
    );

    await waitFor(() => {
      expect(screen.getAllByText('₹4500.00').length).toBeGreaterThan(0);
      expect(screen.getByText('SKU-BI-1')).toBeInTheDocument();
      expect(screen.getByText('95.0%')).toBeInTheDocument();
    });
  });

  it('renders AiIntelligencePage with model metrics, recommendations, and anomalies', async () => {
    inventoryApi.listProducts.mockResolvedValue({ items: [{ id: 1, sku: 'SKU-AI-1', name: 'Smart Switch' }] });
    saasApi.listForecasts.mockResolvedValue([
      {
        modelVersionId: 10,
        productId: 1,
        sku: 'SKU-AI-1',
        modelName: 'RIDGE_SEASONAL_AUTOREGRESSIVE',
        modelVersion: 'v1.0-sklearn-ridge',
        trainObservations: 28,
        testObservations: 7,
        baselineMae: 2.4,
        selectedMae: 1.7,
        wape: 0.14,
        sufficientData: true,
        confidenceLevel: 'HIGH',
        notes: 'Selected Ridge regression.',
        predictions: [
          { periodStart: '2026-12-16', periodEnd: '2026-12-22', predictedQuantity: 24, lowerBound: 19, upperBound: 29 },
        ],
      },
    ]);
    saasApi.listRecommendations.mockResolvedValue({
      items: [
        {
          id: 5,
          warehouseCode: 'WH-EAST',
          sku: 'SKU-AI-1',
          recommendationType: 'REORDER_RECOMMENDED',
          estimatedDaysToDepletion: 4.5,
          estimatedDepletionDate: '2026-12-20',
          recommendedReorderQty: 45,
          suggestedReorderPoint: 20,
          reason: 'Below safety threshold',
          status: 'OPEN',
        },
      ],
    });
    saasApi.listAnomalies.mockResolvedValue({
      items: [
        {
          id: 8,
          sourceType: 'PAYMENT',
          sourceId: 99,
          anomalyType: 'UNUSUAL_AMOUNT',
          severity: 'HIGH',
          score: 0.92,
          reason: 'Modified Z-score 6.4 above tenant median',
          status: 'PENDING_REVIEW',
        },
      ],
    });

    render(
      <MemoryRouter>
        <AiIntelligencePage />
      </MemoryRouter>
    );

    await waitFor(() => {
      expect(screen.getByText('REORDER_RECOMMENDED')).toBeInTheDocument();
      expect(screen.getByText('UNUSUAL_AMOUNT')).toBeInTheDocument();
      expect(screen.getByText(/24 units/i)).toBeInTheDocument();
    });
  });

  it('renders SubscriptionBillingPage with usage meters and plan tiers', async () => {
    saasApi.listPlans.mockResolvedValue([
      { id: 1, code: 'STARTER', name: 'Starter', description: 'Core', monthlyPrice: 49, annualPrice: 490, maxUsers: 15, maxWarehouses: 2, maxMonthlyOrders: 2000, enabledFeatures: [] },
      { id: 2, code: 'ENTERPRISE', name: 'Enterprise', description: 'AI + BI', monthlyPrice: 499, annualPrice: 4990, maxUsers: 500, maxWarehouses: 100, maxMonthlyOrders: 500000, enabledFeatures: ['ANALYTICS_AI'] },
    ]);
    saasApi.getCurrentSubscription.mockResolvedValue({
      id: 3,
      status: 'ACTIVE',
      billingCycle: 'MONTHLY',
      effective: true,
      plan: { id: 2, code: 'ENTERPRISE', name: 'Enterprise', description: 'AI + BI', enabledFeatures: ['ANALYTICS_AI'] },
      usage: { periodYm: '2026-12', activeUsersCount: 5, maxUsers: 500, warehousesCount: 2, maxWarehouses: 100, ordersCount: 120, maxMonthlyOrders: 500000, aiCallsCount: 4 },
    });
    saasApi.listBillingHistory.mockResolvedValue({ items: [], page: 0, totalPages: 0, totalElements: 0 });

    render(
      <MemoryRouter>
        <SubscriptionBillingPage />
      </MemoryRouter>
    );

    await waitFor(() => {
      expect(screen.getAllByText('Current Plan').length).toBeGreaterThan(0);
      expect(screen.getByText(/Active Warehouses/i)).toBeInTheDocument();
      expect(screen.getByText(/5 \/ 500/i)).toBeInTheDocument();
    });
  });
});
