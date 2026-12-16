import React, { Suspense, lazy } from 'react';
import { BrowserRouter, Navigate, Route, Routes } from 'react-router-dom';
import { AuthProvider, useAuth } from './context/AuthContext';
import { ToastProvider } from './components/ui/ToastContext';
import { hasPermission } from './components/ui/PermissionGate';
import { CardSkeleton } from './components/ui/Skeleton';
import AppShell from './layouts/AppShell';
import LoginPage from './pages/LoginPage';

const RoleDashboardPage = lazy(() => import('./pages/RoleDashboardPage'));
const ProductsCatalogPage = lazy(() => import('./pages/ProductsCatalogPage'));
const ProductDetailsPage = lazy(() => import('./pages/ProductDetailsPage'));
const CategoriesPage = lazy(() => import('./pages/CategoriesPage'));
const InventoryDashboardPage = lazy(() => import('./pages/InventoryDashboardPage'));
const WarehouseListPage = lazy(() => import('./pages/WarehouseListPage'));
const StockDetailsPage = lazy(() => import('./pages/StockDetailsPage'));
const StockMovementHistoryPage = lazy(() => import('./pages/StockMovementHistoryPage'));
const OrderListPage = lazy(() => import('./pages/OrderListPage'));
const CreateOrderPage = lazy(() => import('./pages/CreateOrderPage'));
const OrderDetailsPage = lazy(() => import('./pages/OrderDetailsPage'));
const CustomerPortalPage = lazy(() => import('./pages/CustomerPortalPage'));
const FulfillmentReturnsPage = lazy(() => import('./pages/FulfillmentReturnsPage'));
const CustomersPage = lazy(() => import('./pages/CustomersPage'));
const SuppliersPage = lazy(() => import('./pages/SuppliersPage'));
const ProcurementPage = lazy(() => import('./pages/ProcurementPage'));
const PaymentsDashboardPage = lazy(() => import('./pages/PaymentsDashboardPage'));
const PaymentDetailsPage = lazy(() => import('./pages/PaymentDetailsPage'));
const RefundManagementPage = lazy(() => import('./pages/RefundManagementPage'));
const InvoiceListPage = lazy(() => import('./pages/InvoiceListPage'));
const InvoiceDetailsPage = lazy(() => import('./pages/InvoiceDetailsPage'));
const ReconciliationDashboardPage = lazy(() => import('./pages/ReconciliationDashboardPage'));
const BiAnalyticsDashboardPage = lazy(() => import('./pages/BiAnalyticsDashboardPage'));
const AiIntelligencePage = lazy(() => import('./pages/AiIntelligencePage'));
const ReportsExportPage = lazy(() => import('./pages/ReportsExportPage'));
const NotificationsPage = lazy(() => import('./pages/NotificationsPage'));
const UserManagementPage = lazy(() => import('./pages/UserManagementPage'));
const AuditLogsPage = lazy(() => import('./pages/AuditLogsPage'));
const SubscriptionBillingPage = lazy(() => import('./pages/SubscriptionBillingPage'));
const OrganizationSettingsPage = lazy(() => import('./pages/OrganizationSettingsPage'));

function ProtectedRoute({ children }) {
  const { isAuthenticated } = useAuth();
  return isAuthenticated ? children : <Navigate to="/login" replace />;
}

function PermissionRoute({ anyOf, children }) {
  const { user } = useAuth();
  if (!hasPermission(user, anyOf)) {
    return (
      <div className="p-6 bg-white dark:bg-navy-900 rounded-xl border border-rose-200 dark:border-rose-900 text-rose-800 dark:text-rose-200 text-sm">
        Access Restricted: your assigned role lacks permission for this view.
      </div>
    );
  }
  return children;
}

function PageLoader() {
  return <CardSkeleton count={4} />;
}

export default function App() {
  return (
    <ToastProvider>
      <AuthProvider>
        <BrowserRouter>
          <Suspense fallback={<PageLoader />}>
            <Routes>
              <Route path="/login" element={<LoginPage />} />
              <Route
                path="/"
                element={
                  <ProtectedRoute>
                    <AppShell />
                  </ProtectedRoute>
                }
              >
                <Route index element={<Navigate to="/dashboard" replace />} />
                <Route path="dashboard" element={<RoleDashboardPage />} />
                <Route path="products" element={<PermissionRoute anyOf={['PRODUCT:READ']}><ProductsCatalogPage /></PermissionRoute>} />
                <Route path="products/:productId" element={<PermissionRoute anyOf={['PRODUCT:READ']}><ProductDetailsPage /></PermissionRoute>} />
                <Route path="categories" element={<PermissionRoute anyOf={['PRODUCT:READ']}><CategoriesPage /></PermissionRoute>} />
                <Route path="inventory" element={<PermissionRoute anyOf={['INVENTORY:READ']}><InventoryDashboardPage /></PermissionRoute>} />
                <Route path="inventory/:warehouseId/:productId" element={<PermissionRoute anyOf={['INVENTORY:READ']}><StockDetailsPage /></PermissionRoute>} />
                <Route path="warehouses" element={<PermissionRoute anyOf={['WAREHOUSE:READ']}><WarehouseListPage /></PermissionRoute>} />
                <Route path="stock-movements" element={<PermissionRoute anyOf={['INVENTORY:READ']}><StockMovementHistoryPage /></PermissionRoute>} />
                <Route path="suppliers" element={<PermissionRoute anyOf={['INVENTORY:READ', 'WAREHOUSE:READ']}><SuppliersPage /></PermissionRoute>} />
                <Route path="procurement" element={<PermissionRoute anyOf={['INVENTORY:READ']}><ProcurementPage /></PermissionRoute>} />
                <Route path="orders" element={<PermissionRoute anyOf={['ORDER:READ']}><OrderListPage /></PermissionRoute>} />
                <Route path="orders/new" element={<PermissionRoute anyOf={['ORDER:CREATE']}><CreateOrderPage /></PermissionRoute>} />
                <Route path="portal" element={<PermissionRoute anyOf={['ORDER:CREATE', 'PRODUCT:READ']}><CustomerPortalPage /></PermissionRoute>} />
                <Route path="orders/:orderId" element={<PermissionRoute anyOf={['ORDER:READ']}><OrderDetailsPage /></PermissionRoute>} />
                <Route path="fulfillment" element={<PermissionRoute anyOf={['SHIPMENT:READ', 'SHIPMENT:CREATE', 'ORDER:READ']}><FulfillmentReturnsPage /></PermissionRoute>} />
                <Route path="customers" element={<PermissionRoute anyOf={['CUSTOMER:READ']}><CustomersPage /></PermissionRoute>} />
                <Route path="payments" element={<PermissionRoute anyOf={['PAYMENT:READ']}><PaymentsDashboardPage /></PermissionRoute>} />
                <Route path="payments/:paymentId" element={<PermissionRoute anyOf={['PAYMENT:READ']}><PaymentDetailsPage /></PermissionRoute>} />
                <Route path="refunds" element={<PermissionRoute anyOf={['PAYMENT:READ', 'REFUND:PROCESS']}><RefundManagementPage /></PermissionRoute>} />
                <Route path="invoices" element={<PermissionRoute anyOf={['INVOICE:READ']}><InvoiceListPage /></PermissionRoute>} />
                <Route path="invoices/:invoiceId" element={<PermissionRoute anyOf={['INVOICE:READ']}><InvoiceDetailsPage /></PermissionRoute>} />
                <Route path="reconciliation" element={<PermissionRoute anyOf={['RECONCILIATION:IMPORT', 'PAYMENT:READ']}><ReconciliationDashboardPage /></PermissionRoute>} />
                <Route path="bi-analytics" element={<PermissionRoute anyOf={['ANALYTICS:READ']}><BiAnalyticsDashboardPage /></PermissionRoute>} />
                <Route path="ai-intelligence" element={<PermissionRoute anyOf={['ANALYTICS:READ']}><AiIntelligencePage /></PermissionRoute>} />
                <Route path="reports" element={<PermissionRoute anyOf={['REPORT:EXPORT', 'ANALYTICS:READ']}><ReportsExportPage /></PermissionRoute>} />
                <Route path="notifications" element={<NotificationsPage />} />
                <Route path="users" element={<PermissionRoute anyOf={['USER:MANAGE']}><UserManagementPage /></PermissionRoute>} />
                <Route path="audit-logs" element={<PermissionRoute anyOf={['AUDIT_LOG:READ']}><AuditLogsPage /></PermissionRoute>} />
                <Route path="subscription" element={<PermissionRoute anyOf={['ORG:READ_SELF', 'SUBSCRIPTION:MANAGE', 'BILLING:READ']}><SubscriptionBillingPage /></PermissionRoute>} />
                <Route path="settings" element={<PermissionRoute anyOf={['ORG:READ_SELF', 'ORG:MANAGE_ALL']}><OrganizationSettingsPage /></PermissionRoute>} />
              </Route>
              <Route path="*" element={<Navigate to="/dashboard" replace />} />
            </Routes>
          </Suspense>
        </BrowserRouter>
      </AuthProvider>
    </ToastProvider>
  );
}
