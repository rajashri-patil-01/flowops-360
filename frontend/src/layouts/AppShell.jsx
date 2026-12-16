import React, { useEffect, useRef, useState } from 'react';
import { Link, NavLink, Outlet, useLocation, useNavigate } from 'react-router-dom';
import {
  Activity,
  BarChart3,
  Bell,
  Boxes,
  BrainCircuit,
  Building2,
  ChevronRight,
  ClipboardList,
  CreditCard,
  FileSpreadsheet,
  FileText,
  FolderTree,
  History,
  LayoutDashboard,
  Layers,
  LogOut,
  Menu,
  Moon,
  Package,
  PanelLeftClose,
  PanelLeftOpen,
  PlusCircle,
  RotateCcw,
  Scale,
  Search,
  Settings,
  ShoppingBag,
  Store,
  Sun,
  Truck,
  Users,
  UserCheck,
  Warehouse,
  X,
} from 'lucide-react';
import { useAuth } from '../context/AuthContext';
import { useTheme } from '../context/ThemeContext';
import { workspaceApi } from '../api/workspaceApi';
import { saasApi } from '../api/saasApi';
import { hasPermission } from '../components/ui/PermissionGate';
import { useDebounce } from '../hooks/useDebounce';

const NAV_GROUPS = [
  {
    heading: 'Workspace',
    items: [
      { to: '/dashboard', label: 'Dashboard', icon: LayoutDashboard, perms: [] },
      { to: '/bi-analytics', label: 'Analytics', icon: BarChart3, perms: ['ANALYTICS:READ'] },
      { to: '/ai-intelligence', label: 'Forecasting', icon: BrainCircuit, perms: ['ANALYTICS:READ'] },
      { to: '/reports', label: 'Reports', icon: FileSpreadsheet, perms: ['REPORT:EXPORT', 'ANALYTICS:READ'] },
    ],
  },
  {
    heading: 'Catalog & Stock',
    items: [
      { to: '/products', label: 'Products', icon: Package, perms: ['PRODUCT:READ'] },
      { to: '/categories', label: 'Categories', icon: FolderTree, perms: ['PRODUCT:READ'] },
      { to: '/inventory', label: 'Inventory Dashboard', icon: Boxes, perms: ['INVENTORY:READ'] },
      { to: '/warehouses', label: 'Warehouses', icon: Warehouse, perms: ['WAREHOUSE:READ'] },
      { to: '/stock-movements', label: 'Movements', icon: History, perms: ['INVENTORY:READ'] },
      { to: '/suppliers', label: 'Suppliers', icon: Building2, perms: ['INVENTORY:READ', 'WAREHOUSE:READ'] },
      { to: '/procurement', label: 'Procurement', icon: ShoppingBag, perms: ['INVENTORY:READ'] },
    ],
  },
  {
    heading: 'Sales',
    items: [
      { to: '/portal', label: 'Customer Portal', icon: Store, perms: ['ORDER:CREATE'] },
      { to: '/orders', label: 'Orders', icon: ClipboardList, perms: ['ORDER:READ'] },
      { to: '/orders/new', label: 'New Order', icon: PlusCircle, perms: ['ORDER:CREATE'] },
      { to: '/fulfillment', label: 'Fulfillment', icon: Truck, perms: ['SHIPMENT:READ', 'SHIPMENT:CREATE', 'ORDER:READ'] },
      { to: '/customers', label: 'Customers', icon: Users, perms: ['CUSTOMER:READ'] },
    ],
  },
  {
    heading: 'Finance',
    items: [
      { to: '/invoices', label: 'Invoices', icon: FileText, perms: ['INVOICE:READ'] },
      { to: '/payments', label: 'Payments', icon: CreditCard, perms: ['PAYMENT:READ'] },
      { to: '/refunds', label: 'Refunds', icon: RotateCcw, perms: ['PAYMENT:READ', 'REFUND:PROCESS'] },
      { to: '/reconciliation', label: 'Reconciliation', icon: Scale, perms: ['RECONCILIATION:IMPORT', 'PAYMENT:READ'] },
    ],
  },
  {
    heading: 'Admin',
    items: [
      { to: '/notifications', label: 'Notifications', icon: Bell, perms: [] },
      { to: '/users', label: 'User Management', icon: UserCheck, perms: ['USER:MANAGE'] },
      { to: '/audit-logs', label: 'Audit Logs', icon: Activity, perms: ['AUDIT_LOG:READ'] },
      { to: '/subscription', label: 'Subscription & Billing', icon: Layers, perms: ['ORG:READ_SELF', 'SUBSCRIPTION:MANAGE', 'BILLING:READ'] },
      { to: '/settings', label: 'Settings', icon: Settings, perms: ['ORG:READ_SELF', 'ORG:MANAGE_ALL'] },
    ],
  },
];

function buildBreadcrumbs(pathname) {
  const parts = pathname.split('/').filter(Boolean);
  if (parts.length === 0) return [{ label: 'Dashboard', to: '/dashboard' }];
  let acc = '';
  return parts.map((seg) => {
    acc += `/${seg}`;
    const label = seg.replace(/-/g, ' ').replace(/\b\w/g, (c) => c.toUpperCase());
    return { label, to: acc };
  });
}

function getInitials(name, email) {
  const src = (name || email || 'U').trim();
  const parts = src.split(/\s+/);
  if (parts.length >= 2) return (parts[0][0] + parts[1][0]).toUpperCase();
  return src.slice(0, 2).toUpperCase();
}

export default function AppShell() {
  const { user, logout, switchOrganization } = useAuth();
  const { isDark, toggleTheme } = useTheme();
  const navigate = useNavigate();
  const location = useLocation();
  const searchRef = useRef(null);
  const mainRef = useRef(null);

  const [mobileOpen, setMobileOpen] = useState(false);
  const [collapsed, setCollapsed] = useState(false);
  const [searchQuery, setSearchQuery] = useState('');
  const debouncedSearch = useDebounce(searchQuery, 260);
  const [searchHits, setSearchHits] = useState([]);
  const [searchOpen, setSearchOpen] = useState(false);
  const [notifications, setNotifications] = useState([]);
  const [notifOpen, setNotifOpen] = useState(false);
  const [profileOpen, setProfileOpen] = useState(false);
  const [platformOrgs, setPlatformOrgs] = useState([]);

  const isSuperAdmin = (user?.roles || []).includes('SUPER_ADMIN');
  const breadcrumbs = buildBreadcrumbs(location.pathname);
  const initials = getInitials(user?.fullName, user?.email);

  useEffect(() => {
    setMobileOpen(false);
    setSearchOpen(false);
    setNotifOpen(false);
    setProfileOpen(false);
    if (typeof window !== 'undefined' && typeof window.scrollTo === 'function') {
      try {
        window.scrollTo({ top: 0, left: 0, behavior: 'auto' });
      } catch {
        // JSDOM fallback
      }
    }
    mainRef.current?.scrollTo?.({ top: 0, left: 0, behavior: 'auto' });
  }, [location.pathname]);

  useEffect(() => {
    const onKeyDown = (e) => {
      if ((e.ctrlKey || e.metaKey) && e.key.toLowerCase() === 'k') {
        e.preventDefault();
        searchRef.current?.focus();
      }
    };
    window.addEventListener('keydown', onKeyDown);
    return () => window.removeEventListener('keydown', onKeyDown);
  }, []);

  useEffect(() => {
    if (!debouncedSearch || debouncedSearch.trim().length < 2) {
      setSearchHits([]);
      return;
    }
    workspaceApi.globalSearch(debouncedSearch.trim())
      .then((res) => {
        setSearchHits(res || []);
        setSearchOpen(true);
      })
      .catch(() => setSearchHits([]));
  }, [debouncedSearch]);

  useEffect(() => {
    workspaceApi.listNotifications()
      .then((res) => setNotifications(res || []))
      .catch(() => setNotifications([]));
    if (isSuperAdmin) {
      saasApi.listPlatformOrgs({ page: 0, size: 50 })
        .then((res) => setPlatformOrgs(res.items || []))
        .catch(() => setPlatformOrgs([]));
    }
  }, [isSuperAdmin]);

  const handleLogout = async () => {
    await logout();
    navigate('/login');
  };

  const renderNavContent = (isCompact) => (
    <>
      <div className="px-4 h-14 border-b border-slate-800/70 flex items-center justify-between gap-2 shrink-0">
        <Link to="/dashboard" className="flex items-center gap-2.5 min-w-0">
          <div className="w-7 h-7 rounded-lg bg-brand-600 flex items-center justify-center text-white shrink-0">
            <svg viewBox="0 0 24 24" className="w-4 h-4" fill="none" stroke="currentColor" strokeWidth="2.4" strokeLinecap="round">
              <path d="M4 7h16M4 12h11M4 17h7" />
            </svg>
          </div>
          {!isCompact && (
            <div className="truncate flex items-center gap-1.5">
              <span className="font-semibold text-[14px] text-white tracking-tight">FlowOps 360</span>
            </div>
          )}
        </Link>
        <button
          type="button"
          aria-label="Close navigation menu"
          onClick={() => setMobileOpen(false)}
          className="lg:hidden p-1.5 rounded-md text-slate-400 hover:text-white"
        >
          <X className="w-5 h-5" />
        </button>
      </div>

      <nav aria-label="Primary Sidebar Navigation" className="flex-1 px-2.5 py-3 space-y-4 overflow-y-auto">
        {NAV_GROUPS.map((group) => {
          const visibleItems = group.items.filter((item) => hasPermission(user, item.perms));
          if (visibleItems.length === 0) return null;
          return (
            <div key={group.heading}>
              {!isCompact && (
                <div className="px-2.5 mb-1 text-[10px] font-semibold uppercase tracking-wider text-slate-500">
                  {group.heading}
                </div>
              )}
              <div className="space-y-0.5">
                {visibleItems.map(({ to, label, icon: Icon }) => (
                  <NavLink
                    key={to}
                    to={to}
                    end={to === '/orders'}
                    title={isCompact ? label : undefined}
                    className={({ isActive }) =>
                      `flex items-center gap-2.5 px-2.5 py-1.5 rounded-lg text-[13px] font-medium transition-all duration-150 ${
                        isActive
                          ? 'bg-brand-500/15 text-white shadow-[inset_2px_0_0_0_#635BFF]'
                          : 'text-slate-400 hover:bg-white/[0.04] hover:text-slate-100'
                      }`
                    }
                  >
                    <Icon className="w-4 h-4 shrink-0" />
                    {!isCompact && <span className="truncate">{label}</span>}
                  </NavLink>
                ))}
              </div>
            </div>
          );
        })}
      </nav>

      <div className="p-3 border-t border-slate-800/70 text-xs text-slate-400 shrink-0">
        {!isCompact && (
          <div className="mb-2 px-1.5 py-1.5 rounded-lg bg-white/[0.03] border border-slate-800/70">
            <div className="text-[11px] font-medium text-slate-200 truncate">
              {user?.fullName || 'Workspace User'}
            </div>
            <div className="text-[10px] text-slate-500 truncate">{user?.email}</div>
          </div>
        )}
        <button
          type="button"
          onClick={handleLogout}
          className="w-full inline-flex items-center justify-center gap-2 px-3 py-1.5 rounded-lg hover:bg-white/5 text-slate-400 hover:text-white text-xs font-medium transition"
        >
          <LogOut className="w-3.5 h-3.5 shrink-0" />
          {!isCompact && <span>Sign Out</span>}
        </button>
      </div>
    </>
  );

  return (
    <div className="min-h-screen flex bg-[#F7F8FA] dark:bg-[#090A0F] text-slate-900 dark:text-slate-100">
      {mobileOpen && (
        <div
          className="fixed inset-0 z-40 bg-navy-950/60 backdrop-blur-[1px] lg:hidden"
          onClick={() => setMobileOpen(false)}
        />
      )}

      <aside
        aria-label="Mobile navigation"
        className={`fixed inset-y-0 left-0 z-50 w-60 bg-[#090A0F] border-r border-slate-800/80 text-slate-100 flex flex-col transform transition-transform duration-200 lg:hidden ${
          mobileOpen ? 'translate-x-0' : '-translate-x-full'
        }`}
      >
        {renderNavContent(false)}
      </aside>

      <aside
        className={`hidden lg:flex flex-col bg-[#090A0F] border-r border-slate-800/80 text-slate-100 shrink-0 transition-all duration-200 ${
          collapsed ? 'w-[62px]' : 'w-60'
        }`}
      >
        {renderNavContent(collapsed)}
      </aside>

      <div className="flex-1 flex flex-col min-w-0">
        <header className="sticky top-0 z-30 h-14 bg-white/85 dark:bg-[#090A0F]/85 backdrop-blur-md border-b border-slate-200/80 dark:border-slate-800/80 px-4 lg:px-6 flex items-center justify-between gap-4">
          <div className="flex items-center gap-2.5 min-w-0">
            <button
              type="button"
              aria-label="Open navigation menu"
              onClick={() => setMobileOpen(true)}
              className="lg:hidden p-2 rounded-lg text-slate-600 dark:text-slate-300 hover:bg-slate-100 dark:hover:bg-slate-800"
            >
              <Menu className="w-5 h-5" />
            </button>
            <button
              type="button"
              aria-label={collapsed ? 'Expand sidebar' : 'Collapse sidebar'}
              onClick={() => setCollapsed((c) => !c)}
              className="hidden lg:inline-flex p-1.5 rounded-lg text-slate-400 hover:text-slate-700 dark:hover:text-slate-200 hover:bg-slate-100 dark:hover:bg-slate-800 transition"
            >
              {collapsed ? <PanelLeftOpen className="w-4 h-4" /> : <PanelLeftClose className="w-4 h-4" />}
            </button>

            <nav aria-label="Breadcrumb" className="hidden sm:flex items-center gap-1.5 text-xs text-slate-500 dark:text-slate-400 truncate">
              <Link to="/dashboard" className="hover:text-navy-900 dark:hover:text-white font-medium">FlowOps</Link>
              {breadcrumbs.map((b, idx) => (
                <React.Fragment key={b.to}>
                  <ChevronRight className="w-3.5 h-3.5 text-slate-400 shrink-0" />
                  <Link
                    to={b.to}
                    className={`truncate transition ${
                      idx === breadcrumbs.length - 1
                        ? 'text-navy-900 dark:text-white font-semibold'
                        : 'hover:text-navy-900 dark:hover:text-white font-medium'
                    }`}
                  >
                    {b.label}
                  </Link>
                </React.Fragment>
              ))}
            </nav>
          </div>

          <div className="flex items-center gap-2">
            <div className="relative hidden md:block w-64">
              <Search className="w-3.5 h-3.5 text-slate-400 absolute left-3 top-2.5" />
              <input
                ref={searchRef}
                type="search"
                aria-label="Global workspace search"
                placeholder="Search SKU, order, invoice..."
                value={searchQuery}
                onFocus={() => searchHits.length > 0 && setSearchOpen(true)}
                onChange={(e) => setSearchQuery(e.target.value)}
                className="w-full pl-8 pr-11 py-1.5 rounded-lg border border-slate-200 dark:border-slate-700/80 bg-slate-50 dark:bg-[#0B0F1A] text-xs text-slate-900 dark:text-slate-100 placeholder:text-slate-400 focus:ring-2 focus:ring-brand-500/30 focus:bg-white dark:focus:bg-[#111726] outline-none transition"
              />
              <kbd className="pointer-events-none absolute right-2 top-1.5 px-1.5 py-0.5 text-[10px] font-medium text-slate-400 bg-white dark:bg-slate-800 border border-slate-200 dark:border-slate-700 rounded">
                Ctrl K
              </kbd>
              {searchOpen && (
                <div className="absolute right-0 mt-1.5 w-80 bg-white dark:bg-[#111726] rounded-xl border border-slate-200 dark:border-slate-700 shadow-elevated z-40 overflow-hidden">
                  {searchHits.length === 0 ? (
                    <div className="p-3 text-xs text-slate-400">No matching results.</div>
                  ) : (
                    <ul className="divide-y divide-slate-100 dark:divide-slate-800 max-h-72 overflow-y-auto">
                      {searchHits.map((hit, idx) => (
                        <li key={idx}>
                          <button
                            type="button"
                            onClick={() => {
                              setSearchOpen(false);
                              setSearchQuery('');
                              navigate(hit.route);
                            }}
                            className="w-full text-left px-3.5 py-2.5 hover:bg-slate-50 dark:hover:bg-slate-800/70 transition"
                          >
                            <div className="text-[10px] font-semibold uppercase text-brand-600 dark:text-blue-400">{hit.type}</div>
                            <div className="text-xs font-semibold text-navy-900 dark:text-white">{hit.title}</div>
                            <div className="text-[11px] text-slate-500 dark:text-slate-400">{hit.subtitle}</div>
                          </button>
                        </li>
                      ))}
                    </ul>
                  )}
                </div>
              )}
            </div>

            {isSuperAdmin && platformOrgs.length > 0 && (
              <select
                aria-label="Switch organization context"
                value={user?.organizationId || ''}
                onChange={(e) => switchOrganization(e.target.value)}
                className="px-2.5 py-1.5 rounded-lg border border-slate-200 dark:border-slate-700 text-xs bg-white dark:bg-[#111726] text-navy-900 dark:text-slate-100"
              >
                <option value="">Platform View</option>
                {platformOrgs.map((o) => (
                  <option key={o.organizationId} value={o.organizationId}>
                    {o.code} — {o.name}
                  </option>
                ))}
              </select>
            )}

            <button
              type="button"
              aria-label={isDark ? 'Switch to light mode' : 'Switch to dark mode'}
              onClick={toggleTheme}
              className="p-2 rounded-lg text-slate-500 dark:text-slate-300 hover:bg-slate-100 dark:hover:bg-slate-800 transition"
            >
              {isDark ? <Sun className="w-4 h-4 text-amber-400" /> : <Moon className="w-4 h-4" />}
            </button>

            <div className="relative">
              <button
                type="button"
                aria-label="Notifications"
                onClick={() => setNotifOpen((o) => !o)}
                className="relative p-2 rounded-lg text-slate-500 dark:text-slate-300 hover:bg-slate-100 dark:hover:bg-slate-800 transition"
              >
                <Bell className="w-4 h-4" />
                {notifications.length > 0 && (
                  <span className="absolute -top-0.5 -right-0.5 min-w-[16px] h-4 px-1 rounded-full bg-rose-600 text-white text-[10px] font-bold flex items-center justify-center">
                    {notifications.length > 9 ? '9+' : notifications.length}
                  </span>
                )}
              </button>
              {notifOpen && (
                <div className="absolute right-0 mt-1.5 w-80 bg-white dark:bg-[#111726] rounded-xl border border-slate-200 dark:border-slate-700 shadow-elevated z-40 overflow-hidden">
                  <div className="px-4 py-2.5 border-b border-slate-200 dark:border-slate-800 text-xs font-semibold text-navy-900 dark:text-white flex justify-between items-center">
                    <span>Notifications</span>
                    <Link
                      to="/notifications"
                      onClick={() => setNotifOpen(false)}
                      className="text-brand-600 dark:text-blue-400 hover:underline font-medium"
                    >
                      View all ({notifications.length})
                    </Link>
                  </div>
                  <div className="max-h-72 overflow-y-auto divide-y divide-slate-100 dark:divide-slate-800">
                    {notifications.length === 0 ? (
                      <div className="p-4 text-xs text-slate-400 text-center">No unread notifications.</div>
                    ) : (
                      notifications.slice(0, 6).map((n) => (
                        <button
                          key={n.id}
                          type="button"
                          onClick={() => {
                            setNotifOpen(false);
                            navigate(n.route || '/dashboard');
                          }}
                          className="w-full text-left px-4 py-2.5 hover:bg-slate-50 dark:hover:bg-slate-800/60 transition"
                        >
                          <div className="text-xs font-semibold text-navy-900 dark:text-white">{n.title}</div>
                          <div className="text-[11px] text-slate-500 dark:text-slate-400 line-clamp-2">{n.detail}</div>
                        </button>
                      ))
                    )}
                  </div>
                </div>
              )}
            </div>

            <div className="relative">
              <button
                type="button"
                aria-label="User profile menu"
                onClick={() => setProfileOpen((o) => !o)}
                className="inline-flex items-center gap-2 pl-1.5 pr-2.5 py-1 rounded-lg border border-slate-200 dark:border-slate-700 bg-white dark:bg-[#111726] hover:bg-slate-50 dark:hover:bg-slate-800 text-xs transition"
              >
                <span className="w-6 h-6 rounded-md bg-brand-600 text-white text-[10px] font-bold flex items-center justify-center">
                  {initials}
                </span>
                <span className="hidden sm:inline font-medium text-navy-900 dark:text-slate-100 max-w-[120px] truncate">
                  {user?.fullName || user?.email}
                </span>
              </button>
              {profileOpen && (
                <div className="absolute right-0 mt-1.5 w-56 bg-white dark:bg-[#111726] rounded-xl border border-slate-200 dark:border-slate-700 shadow-elevated z-40 p-3 space-y-2 text-xs">
                  <div>
                    <div className="font-semibold text-navy-900 dark:text-white">{user?.fullName}</div>
                    <div className="text-slate-500 dark:text-slate-400 truncate">{user?.email}</div>
                    <div className="mt-1.5 flex flex-wrap gap-1">
                      {(user?.roles || []).map((r) => (
                        <span key={r} className="px-1.5 py-0.5 rounded bg-slate-100 dark:bg-slate-800 text-slate-700 dark:text-slate-300 font-medium text-[10px]">
                          {r.replace(/_/g, ' ')}
                        </span>
                      ))}
                    </div>
                  </div>
                  <hr className="border-slate-100 dark:border-slate-800" />
                  <Link
                    to="/settings"
                    className="block w-full text-left px-2 py-1.5 rounded hover:bg-slate-100 dark:hover:bg-slate-800 text-slate-700 dark:text-slate-200"
                  >
                    Settings
                  </Link>
                  <button
                    type="button"
                    onClick={handleLogout}
                    className="w-full text-left px-2 py-1.5 rounded hover:bg-rose-50 dark:hover:bg-rose-950/50 text-rose-700 dark:text-rose-300 font-medium"
                  >
                    Sign Out
                  </button>
                </div>
              )}
            </div>
          </div>
        </header>

        <main ref={mainRef} key={location.pathname} className="flex-1 p-4 sm:p-6 lg:p-8 max-w-[1400px] w-full mx-auto animate-enter flex flex-col">
          <div className="flex-1">
            <Outlet />
          </div>
          <footer className="mt-10 pt-4 border-t border-slate-200/70 dark:border-slate-800/70 flex flex-wrap items-center justify-between gap-2 text-[11px] text-slate-400 dark:text-slate-500">
            <span>FlowOps 360 • Indian Order-to-Cash &amp; Inventory Platform</span>
            <span>Owned by <span className="font-medium text-slate-600 dark:text-slate-300">Rajashri Patil</span></span>
          </footer>
        </main>
      </div>
    </div>
  );
}
