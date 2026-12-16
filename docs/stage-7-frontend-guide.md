# FlowOps 360 – Stage 7: Enterprise React Frontend & UI/UX Guide

## 1. Frontend Architecture & Design System
- **Design Primitives (`frontend/src/components/ui/`):**
  - `ToastContext.jsx`: accessible live-region toast notifications (`success`, `error`, `warning`, `info`).
  - `Modal.jsx` & `ConfirmDialog.jsx`: Escape-key & backdrop-dismissible accessible modal dialogs (`role="dialog"`, `aria-modal="true"`).
  - `DataTable.jsx`: sortable columns, row checkbox selection + bulk actions toolbar, loading skeletons (`TableSkeleton`), empty/error fallbacks (`EmptyState`, `ErrorState`), server pagination, and CSV export (`exportRowsToCsv`).
  - `ErrorBoundary.jsx`: top-level React boundary preventing white-screen crashes.
  - `PermissionGate.jsx`: client-side UX visibility filtering matching backend Spring Security `@PreAuthorize` authorities.

## 2. Layout, Authentication & Role-Based Workspaces
- **Enterprise AppShell (`frontend/src/layouts/AppShell.jsx`):**
  - Responsive mobile slide-over drawer + collapsible desktop sidebar.
  - Permission-grouped navigation (`Overview`, `Catalog & Inventory`, `Orders & Fulfillment`, `Finance & Accounting`, `SaaS & Admin`).
  - Breadcrumbs, debounced global workspace search (`/api/v1/workspace/search`), live notification center (`/api/v1/workspace/notifications`), user profile dropdown, and `SUPER_ADMIN` organization switcher.
- **Auth & Refresh Flow (`frontend/src/api/client.js`, `AuthContext.jsx`, `LoginPage.jsx`):**
  - Supports Sign In, User Registration (`/api/v1/auth/register`), Organization Onboarding (`/api/v1/auth/register-organization`), Forgot/Reset Password (`/api/v1/auth/forgot-password`, `/reset-password`), single transient GET retry, and automatic rotating refresh-token renewal (`/api/v1/auth/refresh`) with session-expiry notice.
- **Role Dashboard (`RoleDashboardPage.jsx`):** Displays tailored KPI cards, quick actions, recent orders, and low-stock alerts aligned with `SUPER_ADMIN`, `ORGANIZATION_ADMIN`, `SALES_MANAGER`, `INVENTORY_MANAGER`, `FINANCE_MANAGER`, or `WAREHOUSE_STAFF`.

## 3. Code Splitting & Module Coverage
- `React.lazy` + `Suspense` route splitting in `App.jsx` ensures secondary dashboards (Recharts BI analytics, AI intelligence, CSV reconciliation, products/categories, fulfillment desk) load in separate chunks rather than bloating the initial entry bundle.
