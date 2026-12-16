import React from 'react';
import { MemoryRouter, Route, Routes } from 'react-router-dom';
import { render, screen, waitFor } from '@testing-library/react';
import { describe, expect, it, vi } from 'vitest';
import PaymentsDashboardPage from '../pages/PaymentsDashboardPage';
import InvoiceDetailsPage from '../pages/InvoiceDetailsPage';
import ReconciliationDashboardPage from '../pages/ReconciliationDashboardPage';
import { financeApi } from '../api/financeApi';
import { orderApi } from '../api/orderApi';

vi.mock('../api/financeApi', () => ({
  financeApi: {
    listPayments: vi.fn(),
    getPayment: vi.fn(),
    initiatePayment: vi.fn(),
    retryPayment: vi.fn(),
    cancelPayment: vi.fn(),
    listRefunds: vi.fn(),
    createRefund: vi.fn(),
    approveRefund: vi.fn(),
    rejectRefund: vi.fn(),
    listInvoices: vi.fn(),
    getInvoice: vi.fn(),
    downloadInvoicePdf: vi.fn(),
    cancelInvoice: vi.fn(),
    importStatementCsv: vi.fn(),
    listBatches: vi.fn(),
    getBatchReport: vi.fn(),
    searchReconciliationRecords: vi.fn(),
    resolveReconciliationRecord: vi.fn(),
  },
}));

vi.mock('../api/orderApi', () => ({
  orderApi: {
    listOrders: vi.fn(),
  },
}));

describe('Stage 4 Financial Pages', () => {
  it('renders PaymentsDashboardPage with KPIs and payment rows', async () => {
    financeApi.listPayments.mockResolvedValue({
      items: [
        {
          id: 101,
          orderId: 55,
          gatewayTxnId: 'SBX-TXN-101',
          paymentMethodType: 'CARD',
          paymentTokenMasked: '****4242',
          currency: 'USD',
          requestedAmount: 220,
          capturedAmount: 220,
          refundedAmount: 0,
          status: 'SUCCESS',
        },
      ],
      page: 0,
      totalPages: 1,
      totalElements: 1,
    });
    orderApi.listOrders.mockResolvedValue({ items: [] });

    render(
      <MemoryRouter>
        <PaymentsDashboardPage />
      </MemoryRouter>
    );

    await waitFor(() => {
      expect(screen.getByText('PAY-101')).toBeInTheDocument();
      expect(screen.getByText('SBX-TXN-101')).toBeInTheDocument();
      expect(screen.getByText('$220.00')).toBeInTheDocument();
    });
  });

  it('renders InvoiceDetailsPage with line items and PDF download action', async () => {
    financeApi.getInvoice.mockResolvedValue({
      id: 9,
      orderId: 55,
      paymentId: 101,
      invoiceNumber: 'INV-2026-000001',
      currency: 'USD',
      subtotalAmount: 200,
      discountAmount: 0,
      taxAmount: 20,
      totalAmount: 220,
      status: 'ISSUED',
      billingSnapshot: JSON.stringify({
        customerName: 'Acme Corp',
        customerEmail: 'billing@acme.io',
        orderNumber: 'ORD-55',
      }),
      items: [
        {
          id: 1,
          sku: 'SKU-ROUTER-1',
          description: 'Enterprise Switch',
          quantity: 2,
          unitPrice: 100,
          taxAmount: 20,
          lineTotal: 220,
        },
      ],
      creditNotes: [],
    });

    render(
      <MemoryRouter initialEntries={['/invoices/9']}>
        <Routes>
          <Route path="/invoices/:invoiceId" element={<InvoiceDetailsPage />} />
        </Routes>
      </MemoryRouter>
    );

    await waitFor(() => {
      expect(screen.getByText('INV-2026-000001')).toBeInTheDocument();
      expect(screen.getByText('Enterprise Switch')).toBeInTheDocument();
      expect(screen.getByRole('button', { name: /Download PDF/i })).toBeInTheDocument();
    });
  });

  it('renders ReconciliationDashboardPage with batch metrics and mismatch exception', async () => {
    financeApi.listBatches.mockResolvedValue({
      items: [
        {
          id: 7,
          batchReference: 'REC-AB12CD34',
          sourceFilename: 'bank-march.csv',
          totalRecords: 2,
          matchedCount: 1,
          discrepancyCount: 1,
        },
      ],
    });
    financeApi.getBatchReport.mockResolvedValue({
      batch: { id: 7, batchReference: 'REC-AB12CD34' },
      matchedCount: 1,
      duplicateCount: 0,
      amountMismatchCount: 1,
      unmatchedExternalCount: 0,
      unmatchedInternalCount: 0,
      resolvedCount: 0,
      totalExternalAmount: 320,
      totalMatchedInternalAmount: 220,
    });
    financeApi.searchReconciliationRecords.mockResolvedValue({
      items: [
        {
          id: 31,
          externalTxnId: 'SBX-BAD-9',
          externalOrderRef: 'ORD-56',
          externalAmount: 100,
          internalAmount: 110,
          currency: 'USD',
          externalCurrency: 'USD',
          matchStatus: 'AMOUNT_MISMATCH',
          discrepancyType: 'AMOUNT_MISMATCH',
        },
      ],
      page: 0,
      totalPages: 1,
      totalElements: 1,
    });

    render(
      <MemoryRouter>
        <ReconciliationDashboardPage />
      </MemoryRouter>
    );

    await waitFor(() => {
      expect(screen.getByText('SBX-BAD-9')).toBeInTheDocument();
      expect(screen.getByRole('button', { name: /Resolve/i })).toBeInTheDocument();
    });
  });
});
