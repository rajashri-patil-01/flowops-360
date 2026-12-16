import React, { useCallback, useEffect, useState } from 'react';
import {
  Archive,
  Download,
  Eye,
  FileSpreadsheet,
  FolderPlus,
  History,
  Package,
  Plus,
  Tags,
  Upload,
} from 'lucide-react';
import { catalogApi } from '../api/catalogApi';
import { useAuth, useOrgCurrency } from '../context/AuthContext';
import { formatCurrency } from '../utils/currency';
import { useDebounce } from '../hooks/useDebounce';
import { useToast } from '../components/ui/ToastContext';
import DataTable, { exportRowsToCsv, exportRowsToExcel } from '../components/ui/DataTable';
import Modal from '../components/ui/Modal';
import Drawer from '../components/ui/Drawer';
import ConfirmDialog from '../components/ui/ConfirmDialog';
import { ErrorState } from '../components/ui/EmptyState';
import { hasPermission } from '../components/ui/PermissionGate';
import StatusBadge from '../components/StatusBadge';
import KpiCard from '../components/KpiCard';

function computeStockBadge(row) {
  const avail = Number(row.availableQuantity ?? row.onHandQuantity ?? 0);
  const reorder = Number(row.reorderLevel ?? 0);
  if (avail <= 0) return 'OUT_OF_STOCK';
  if (avail <= reorder) return 'LOW_STOCK';
  return 'IN_STOCK';
}

export default function ProductsCatalogPage() {
  const { user } = useAuth();
  const orgCurrency = useOrgCurrency();
  const toast = useToast();
  const canWrite = hasPermission(user, ['PRODUCT:WRITE']);

  const [tab, setTab] = useState('products'); // 'products' | 'categories'
  const [data, setData] = useState({ items: [], page: 0, totalPages: 0, totalElements: 0 });
  const [categories, setCategories] = useState([]);
  const [filters, setFilters] = useState({
    search: '',
    sku: '',
    categoryId: '',
    stockStatus: 'ALL',
    statusFilter: 'ALL',
    sortBy: 'name',
    sortDir: 'asc',
    page: 0,
  });
  const debouncedSearch = useDebounce(filters.search, 300);
  const debouncedSku = useDebounce(filters.sku, 300);

  const [selectedIds, setSelectedIds] = useState([]);
  const [bulkConfirmOpen, setBulkConfirmOpen] = useState(false);

  const [productModalOpen, setProductModalOpen] = useState(false);
  const [editingProduct, setEditingProduct] = useState(null);
  const [prodForm, setProdForm] = useState({
    sku: '',
    name: '',
    categoryId: '',
    description: '',
    costPrice: '',
    sellingPrice: '',
    taxRate: '0.10',
    unitOfMeasure: 'UNIT',
    reorderLevel: '10',
    imageUrl: '',
    active: true,
  });

  const [drawerProduct, setDrawerProduct] = useState(null);
  const [priceHistory, setPriceHistory] = useState([]);
  const [historyLoading, setHistoryLoading] = useState(false);

  const [importModalOpen, setImportModalOpen] = useState(false);
  const [importCsvText, setImportCsvText] = useState(
    'sku,name,costPrice,sellingPrice,taxRate,reorderLevel\nSKU-DEMO-901,Rackmount UPS 1500VA,180.00,329.00,0.10,5'
  );
  const [deleteTarget, setDeleteTarget] = useState(null);

  const [catModalOpen, setCatModalOpen] = useState(false);
  const [catForm, setCatForm] = useState({ name: '', description: '' });

  const [loading, setLoading] = useState(true);
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState('');

  const load = useCallback(async () => {
    setLoading(true);
    setError('');
    try {
      const [prodRes, catRes] = await Promise.all([
        catalogApi.listProducts({
          search: debouncedSearch || undefined,
          sku: debouncedSku || undefined,
          categoryId: filters.categoryId ? Number(filters.categoryId) : undefined,
          stockStatus: filters.stockStatus !== 'ALL' ? filters.stockStatus : undefined,
          statusFilter: filters.statusFilter !== 'ALL' ? filters.statusFilter : 'ALL',
          sortBy: filters.sortBy,
          sortDir: filters.sortDir,
          page: filters.page,
          size: 15,
        }),
        catalogApi.listCategories().catch(() => []),
      ]);
      setData(prodRes || { items: [], page: 0, totalPages: 0, totalElements: 0 });
      setCategories(catRes || []);
    } catch (err) {
      setError(err.message);
    } finally {
      setLoading(false);
    }
  }, [
    debouncedSearch,
    debouncedSku,
    filters.categoryId,
    filters.stockStatus,
    filters.statusFilter,
    filters.sortBy,
    filters.sortDir,
    filters.page,
  ]);

  useEffect(() => {
    load();
  }, [load]);

  const handleSort = (colKey) => {
    setFilters((prev) => ({
      ...prev,
      sortBy: colKey,
      sortDir: prev.sortBy === colKey && prev.sortDir === 'asc' ? 'desc' : 'asc',
      page: 0,
    }));
  };

  const openProductDrawer = async (product) => {
    setDrawerProduct(product);
    setPriceHistory([]);
    if (typeof catalogApi.getPriceHistory === 'function') {
      setHistoryLoading(true);
      try {
        const hist = await catalogApi.getPriceHistory(product.id);
        setPriceHistory(hist || []);
      } catch {
        setPriceHistory([]);
      } finally {
        setHistoryLoading(false);
      }
    }
  };

  const openCreateModal = () => {
    setEditingProduct(null);
    setProdForm({
      sku: '',
      name: '',
      categoryId: '',
      description: '',
      costPrice: '',
      sellingPrice: '',
      taxRate: '0.10',
      unitOfMeasure: 'UNIT',
      reorderLevel: '10',
      imageUrl: '',
      active: true,
    });
    setProductModalOpen(true);
  };

  const openEditModal = (p) => {
    setEditingProduct(p);
    setProdForm({
      sku: p.sku,
      name: p.name,
      categoryId: p.categoryId ? String(p.categoryId) : '',
      description: p.description || '',
      costPrice: String(p.costPrice),
      sellingPrice: String(p.sellingPrice),
      taxRate: String(p.taxRate ?? 0),
      unitOfMeasure: p.unitOfMeasure || 'UNIT',
      reorderLevel: String(p.reorderLevel ?? 10),
      imageUrl: p.imageUrl || '',
      active: Boolean(p.active),
    });
    setProductModalOpen(true);
  };

  const handleSaveProduct = async (e) => {
    e.preventDefault();
    if (Number(prodForm.sellingPrice) < Number(prodForm.costPrice)) {
      toast.warning('Note: selling price is lower than cost price.');
    }
    setSaving(true);
    try {
      const payload = {
        sku: prodForm.sku.trim().toUpperCase(),
        name: prodForm.name.trim(),
        categoryId: prodForm.categoryId ? Number(prodForm.categoryId) : null,
        description: prodForm.description.trim() || null,
        costPrice: Number(prodForm.costPrice),
        sellingPrice: Number(prodForm.sellingPrice),
        taxRate: Number(prodForm.taxRate || 0),
        unitOfMeasure: prodForm.unitOfMeasure.trim() || 'UNIT',
        reorderLevel: Number(prodForm.reorderLevel || 0),
        imageUrl: prodForm.imageUrl.trim() || null,
      };
      if (editingProduct) {
        await catalogApi.updateProduct(editingProduct.id, { ...payload, active: prodForm.active });
        toast.success(`Updated SKU ${editingProduct.sku}`);
      } else {
        await catalogApi.createProduct(payload);
        toast.success(`Created SKU ${payload.sku}`);
      }
      setProductModalOpen(false);
      await load();
    } catch (err) {
      toast.error(err.message);
    } finally {
      setSaving(false);
    }
  };

  const handleDeactivateSingle = async () => {
    if (!deleteTarget) return;
    setSaving(true);
    try {
      if (typeof catalogApi.deactivateProduct === 'function') {
        await catalogApi.deactivateProduct(deleteTarget.id);
      } else {
        await catalogApi.updateProduct(deleteTarget.id, { ...deleteTarget, active: false });
      }
      toast.success(`Deactivated SKU ${deleteTarget.sku}`);
      setDeleteTarget(null);
      if (drawerProduct?.id === deleteTarget.id) setDrawerProduct(null);
      await load();
    } catch (err) {
      toast.error(err.message);
    } finally {
      setSaving(false);
    }
  };

  const handleCreateCategory = async (e) => {
    e.preventDefault();
    setSaving(true);
    try {
      await catalogApi.createCategory({
        name: catForm.name.trim(),
        description: catForm.description.trim() || null,
        active: true,
      });
      toast.success(`Category "${catForm.name}" created`);
      setCatForm({ name: '', description: '' });
      setCatModalOpen(false);
      await load();
    } catch (err) {
      toast.error(err.message);
    } finally {
      setSaving(false);
    }
  };

  const handleBulkDeactivate = async () => {
    setSaving(true);
    try {
      const selectedRows = (data.items || []).filter((p) => selectedIds.includes(p.id));
      for (const p of selectedRows) {
        await catalogApi.updateProduct(p.id, {
          name: p.name,
          categoryId: p.categoryId,
          description: p.description,
          costPrice: p.costPrice,
          sellingPrice: p.sellingPrice,
          taxRate: p.taxRate,
          unitOfMeasure: p.unitOfMeasure,
          reorderLevel: p.reorderLevel,
          active: false,
          imageUrl: p.imageUrl || null,
        });
      }
      toast.success(`Deactivated ${selectedRows.length} product(s)`);
      setSelectedIds([]);
      setBulkConfirmOpen(false);
      await load();
    } catch (err) {
      toast.error(err.message);
    } finally {
      setSaving(false);
    }
  };

  const handleBulkImportSubmit = async (e) => {
    e.preventDefault();
    const lines = importCsvText
      .split(/\r?\n/)
      .map((l) => l.trim())
      .filter(Boolean);
    if (lines.length === 0) {
      toast.error('Provide at least one CSV row to import.');
      return;
    }
    const startIdx = lines[0].toLowerCase().startsWith('sku,') ? 1 : 0;
    const parsed = [];
    for (let i = startIdx; i < lines.length; i++) {
      const cols = lines[i].split(',').map((c) => c.trim());
      if (cols.length < 4 || !cols[0] || !cols[1]) continue;
      parsed.push({
        sku: cols[0].toUpperCase(),
        name: cols[1],
        costPrice: Number(cols[2] || 0),
        sellingPrice: Number(cols[3] || 0),
        taxRate: Number(cols[4] || 0.1),
        reorderLevel: Number(cols[5] || 10),
        unitOfMeasure: 'UNIT',
      });
    }
    if (parsed.length === 0) {
      toast.error('No valid CSV rows matched format: sku,name,costPrice,sellingPrice,taxRate,reorderLevel');
      return;
    }
    setSaving(true);
    try {
      const res = await catalogApi.bulkImportProducts(parsed);
      toast.success(`Imported ${res.createdCount} SKU(s) (${res.skippedCount} duplicate skipped)`);
      setImportModalOpen(false);
      await load();
    } catch (err) {
      toast.error(err.message);
    } finally {
      setSaving(false);
    }
  };

  const handleImportFile = (e) => {
    const file = e.target.files?.[0];
    if (!file) return;
    const reader = new FileReader();
    reader.onload = () => setImportCsvText(String(reader.result || ''));
    reader.readAsText(file);
  };

  const buildExportMatrix = () => {
    const headers = ['SKU', 'Name', 'Category', 'Cost', 'Selling Price', 'Tax Rate', 'Reorder Level', 'Available Stock', 'Status'];
    const rows = (data.items || []).map((p) => [
      p.sku,
      p.name,
      categoryMap[p.categoryId] || 'Uncategorized',
      p.costPrice,
      p.sellingPrice,
      p.taxRate,
      p.reorderLevel,
      p.availableQuantity ?? 0,
      p.active ? 'ACTIVE' : 'INACTIVE',
    ]);
    return { headers, rows };
  };

  const handleExportCsv = () => {
    const { headers, rows } = buildExportMatrix();
    exportRowsToCsv('flowops360-products.csv', headers, rows);
    toast.success('Exported product catalog CSV');
  };

  const handleExportExcel = () => {
    const { headers, rows } = buildExportMatrix();
    exportRowsToExcel('flowops360-products.xls', headers, rows);
    toast.success('Exported Excel spreadsheet');
  };

  const categoryMap = Object.fromEntries(categories.map((c) => [c.id, c.name]));
  const visibleItems = data.items || [];
  const lowOrOutCount = visibleItems.filter((p) => computeStockBadge(p) !== 'IN_STOCK').length;
  const avgMarginPct = visibleItems.length
    ? (
        visibleItems.reduce((acc, p) => {
          const sell = Number(p.sellingPrice || 0);
          const cost = Number(p.costPrice || 0);
          return acc + (sell > 0 ? ((sell - cost) / sell) * 100 : 0);
        }, 0) / visibleItems.length
      ).toFixed(1)
    : '0.0';

  return (
    <div className="space-y-5 animate-enter">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <h1 className="text-2xl font-bold text-navy-900 dark:text-white tracking-tight">
            Product Catalog
          </h1>
          <p className="text-sm text-slate-500 dark:text-slate-400">
            SKUs, unit pricing, stock thresholds &amp; bulk CSV import
          </p>
        </div>

        <div className="flex flex-wrap gap-2">
          <button
            type="button"
            onClick={handleExportCsv}
            className="erp-btn-secondary text-xs py-2"
          >
            <Download className="w-3.5 h-3.5" /> CSV
          </button>
          <button
            type="button"
            onClick={handleExportExcel}
            className="erp-btn-secondary text-xs py-2"
          >
            <FileSpreadsheet className="w-3.5 h-3.5 text-emerald-600" /> Excel
          </button>
          {canWrite && (
            <>
              <button
                type="button"
                onClick={() => setImportModalOpen(true)}
                className="erp-btn-secondary text-xs py-2"
              >
                <Upload className="w-3.5 h-3.5" /> Bulk Import
              </button>
              <button
                type="button"
                onClick={() => setCatModalOpen(true)}
                className="erp-btn-secondary text-xs py-2"
              >
                <FolderPlus className="w-3.5 h-3.5" /> New Category
              </button>
              <button
                type="button"
                onClick={openCreateModal}
                className="erp-btn-primary text-xs py-2"
              >
                <Plus className="w-4 h-4" /> Add Product
              </button>
            </>
          )}
        </div>
      </div>

      {/* Catalog Executive Summary Strip */}
      <div className="grid grid-cols-2 lg:grid-cols-4 gap-4">
        <KpiCard title="Catalog SKUs" value={data.totalElements || visibleItems.length} subtitle="Matching current filters" icon={Package} accent="blue" />
        <KpiCard title="Categories" value={categories.length} subtitle="Active product lines" icon={Tags} accent="indigo" />
        <KpiCard title="Avg Gross Margin" value={`${avgMarginPct}%`} subtitle="Across visible page SKUs" icon={FileSpreadsheet} accent="emerald" />
        <KpiCard title="Reorder Attention" value={lowOrOutCount} subtitle="SKUs low or out of stock" icon={Archive} accent={lowOrOutCount > 0 ? 'rose' : 'emerald'} />
      </div>

      {/* Tabs */}
      <div className="flex gap-2 border-b border-slate-200 dark:border-slate-800">
        <button
          type="button"
          onClick={() => setTab('products')}
          className={`px-4 py-2 text-xs font-semibold border-b-2 transition ${
            tab === 'products'
              ? 'border-brand-600 text-brand-600 dark:text-blue-400'
              : 'border-transparent text-slate-500 hover:text-navy-900 dark:hover:text-white'
          }`}
        >
          Products ({data.totalElements || 0})
        </button>
        <button
          type="button"
          onClick={() => setTab('categories')}
          className={`px-4 py-2 text-xs font-semibold border-b-2 inline-flex items-center gap-1.5 transition ${
            tab === 'categories'
              ? 'border-brand-600 text-brand-600 dark:text-blue-400'
              : 'border-transparent text-slate-500 hover:text-navy-900 dark:hover:text-white'
          }`}
        >
          <Tags className="w-3.5 h-3.5" /> Categories ({categories.length})
        </button>
      </div>

      {error && <ErrorState message={error} onRetry={load} />}

      {tab === 'products' ? (
        <>
          <div className="bg-white dark:bg-navy-900 rounded-xl border border-slate-200 dark:border-slate-800 p-4 shadow-card grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-5 gap-3">
            <input
              type="search"
              aria-label="Search products"
              placeholder="Search name or keyword..."
              value={filters.search}
              onChange={(e) => setFilters({ ...filters, search: e.target.value, page: 0 })}
              className="px-3 py-2 rounded-lg border border-slate-200 dark:border-slate-700 bg-slate-50 dark:bg-navy-950 text-sm text-slate-900 dark:text-slate-100 outline-none focus:ring-2 focus:ring-brand-500"
            />
            <input
              type="search"
              aria-label="Filter by SKU"
              placeholder="Filter exact/partial SKU..."
              value={filters.sku}
              onChange={(e) => setFilters({ ...filters, sku: e.target.value, page: 0 })}
              className="px-3 py-2 rounded-lg border border-slate-200 dark:border-slate-700 bg-slate-50 dark:bg-navy-950 text-sm text-slate-900 dark:text-slate-100 outline-none focus:ring-2 focus:ring-brand-500"
            />
            <select
              aria-label="Filter by category"
              value={filters.categoryId}
              onChange={(e) => setFilters({ ...filters, categoryId: e.target.value, page: 0 })}
              className="px-3 py-2 rounded-lg border border-slate-200 dark:border-slate-700 bg-white dark:bg-navy-950 text-sm text-slate-900 dark:text-slate-100"
            >
              <option value="">All Categories</option>
              {categories.map((c) => (
                <option key={c.id} value={c.id}>{c.name}</option>
              ))}
            </select>
            <select
              aria-label="Filter by stock status"
              value={filters.stockStatus}
              onChange={(e) => setFilters({ ...filters, stockStatus: e.target.value, page: 0 })}
              className="px-3 py-2 rounded-lg border border-slate-200 dark:border-slate-700 bg-white dark:bg-navy-950 text-sm text-slate-900 dark:text-slate-100"
            >
              <option value="ALL">All Stock Health</option>
              <option value="IN_STOCK">In Stock (Healthy)</option>
              <option value="LOW_STOCK">Low Stock (&le; Reorder)</option>
              <option value="OUT_OF_STOCK">Out of Stock (0)</option>
            </select>
            <select
              aria-label="Filter by status"
              value={filters.statusFilter}
              onChange={(e) => setFilters({ ...filters, statusFilter: e.target.value, page: 0 })}
              className="px-3 py-2 rounded-lg border border-slate-200 dark:border-slate-700 bg-white dark:bg-navy-950 text-sm text-slate-900 dark:text-slate-100"
            >
              <option value="ALL">All Statuses</option>
              <option value="ACTIVE">Active Only</option>
              <option value="INACTIVE">Inactive / Archived</option>
            </select>
          </div>

          <DataTable
            loading={loading}
            rows={data.items || []}
            sortBy={filters.sortBy}
            sortDir={filters.sortDir}
            onSort={handleSort}
            selectable={canWrite}
            selectedIds={selectedIds}
            onSelectionChange={setSelectedIds}
            bulkActions={
              <button
                type="button"
                onClick={() => setBulkConfirmOpen(true)}
                className="px-3 py-1 rounded bg-rose-600 hover:bg-rose-700 text-white font-semibold"
              >
                Deactivate Selected
              </button>
            }
            page={data.page}
            totalPages={data.totalPages}
            totalElements={data.totalElements}
            onPageChange={(page) => setFilters((prev) => ({ ...prev, page }))}
            emptyTitle="No products match filters"
            emptyDescription="Adjust SKU/category/stock filters or add your first product SKU."
            columns={[
              {
                key: 'name',
                label: 'Product & SKU',
                sortable: true,
                sortKey: 'name',
                render: (r) => (
                  <div className="flex items-center gap-3">
                    {r.imageUrl ? (
                      <img
                        src={r.imageUrl}
                        alt={r.name}
                        className="w-9 h-9 rounded-lg object-cover border border-slate-200 dark:border-slate-700 shrink-0"
                      />
                    ) : (
                      <div className="w-9 h-9 rounded-lg bg-slate-100 dark:bg-slate-800 text-slate-400 flex items-center justify-center shrink-0">
                        <Package className="w-4 h-4" />
                      </div>
                    )}
                    <div className="min-w-0">
                      <button
                        type="button"
                        onClick={() => openProductDrawer(r)}
                        className="font-semibold text-navy-900 dark:text-white hover:text-brand-600 dark:hover:text-blue-400 text-left truncate block"
                      >
                        {r.name}
                      </button>
                      <div className="text-[11px] font-mono text-slate-500 dark:text-slate-400">{r.sku}</div>
                    </div>
                  </div>
                ),
              },
              {
                key: 'category',
                label: 'Category',
                render: (r) => (
                  <span className="text-xs px-2 py-0.5 rounded bg-slate-100 dark:bg-slate-800 text-slate-700 dark:text-slate-300">
                    {categoryMap[r.categoryId] || 'Uncategorized'}
                  </span>
                ),
              },
              {
                key: 'sellingPrice',
                label: 'Pricing & Margin',
                sortable: true,
                sortKey: 'sellingPrice',
                align: 'right',
                render: (r) => {
                  const cost = Number(r.costPrice || 0);
                  const sell = Number(r.sellingPrice || 0);
                  const margin = sell > 0 ? (((sell - cost) / sell) * 100).toFixed(0) : 0;
                  return (
                    <div>
                      <div className="font-semibold text-navy-900 dark:text-white">{formatCurrency(sell, orgCurrency)}</div>
                      <div className="text-[11px] text-slate-500 dark:text-slate-400">
                        Cost {formatCurrency(cost, orgCurrency)} ({margin}% margin)
                      </div>
                    </div>
                  );
                },
              },
              {
                key: 'stock',
                label: 'Stock / Reorder',
                sortable: true,
                sortKey: 'reorderLevel',
                render: (r) => {
                  const avail = Number(r.availableQuantity ?? 0);
                  const stockBadge = computeStockBadge(r);
                  return (
                    <div className="flex items-center gap-2">
                      <span className="text-xs font-semibold tabular-nums">
                        {avail} / {r.reorderLevel}
                      </span>
                      <StatusBadge status={stockBadge} />
                    </div>
                  );
                },
              },
              {
                key: 'active',
                label: 'Status',
                render: (r) => <StatusBadge status={r.active ? 'ACTIVE' : 'INACTIVE'} />,
              },
              {
                key: 'actions',
                label: 'Actions',
                align: 'right',
                render: (r) => (
                  <div className="inline-flex items-center gap-2">
                    <button
                      type="button"
                      onClick={() => openProductDrawer(r)}
                      title="Quick preview & price history"
                      className="text-xs font-semibold text-slate-600 dark:text-slate-300 hover:text-brand-600 inline-flex items-center gap-1"
                    >
                      <Eye className="w-3.5 h-3.5" /> Inspect
                    </button>
                    {canWrite && (
                      <>
                        <button
                          type="button"
                          onClick={() => openEditModal(r)}
                          className="text-xs font-semibold text-brand-600 dark:text-blue-400 hover:underline"
                        >
                          Edit
                        </button>
                        {r.active && (
                          <button
                            type="button"
                            onClick={() => setDeleteTarget(r)}
                            className="text-xs font-semibold text-rose-600 dark:text-rose-400 hover:underline"
                          >
                            Archive
                          </button>
                        )}
                      </>
                    )}
                  </div>
                ),
              },
            ]}
          />
        </>
      ) : (
        <DataTable
          loading={loading}
          rows={categories}
          emptyTitle="No categories configured"
          columns={[
            { key: 'name', label: 'Name', render: (c) => <span className="font-semibold text-navy-900 dark:text-white">{c.name}</span> },
            { key: 'slug', label: 'Slug', className: 'font-mono text-xs text-slate-500' },
            { key: 'description', label: 'Description', render: (c) => c.description || '—' },
            { key: 'active', label: 'Status', render: (c) => <StatusBadge status={c.active ? 'ACTIVE' : 'INACTIVE'} /> },
          ]}
        />
      )}

      {/* Product Details Drawer */}
      <Drawer
        open={Boolean(drawerProduct)}
        title={drawerProduct?.name || ''}
        subtitle={drawerProduct ? `SKU: ${drawerProduct.sku} • UOM: ${drawerProduct.unitOfMeasure}` : ''}
        onClose={() => setDrawerProduct(null)}
      >
        {drawerProduct && (
          <div className="space-y-6">
            {drawerProduct.imageUrl && (
              <img
                src={drawerProduct.imageUrl}
                alt={drawerProduct.name}
                className="w-full h-44 object-cover rounded-xl border border-slate-200 dark:border-slate-700"
              />
            )}

            <div className="grid grid-cols-2 gap-3">
              <div className="p-3.5 rounded-lg bg-slate-50 dark:bg-navy-950 border border-slate-200 dark:border-slate-800">
                <div className="text-[11px] uppercase text-slate-500 font-semibold">Selling Price</div>
                <div className="text-lg font-bold text-navy-900 dark:text-white tabular-nums mt-0.5">
                  {formatCurrency(drawerProduct.sellingPrice || 0, orgCurrency)}
                </div>
              </div>
              <div className="p-3.5 rounded-lg bg-slate-50 dark:bg-navy-950 border border-slate-200 dark:border-slate-800">
                <div className="text-[11px] uppercase text-slate-500 font-semibold">Available / On Hand</div>
                <div className="text-lg font-bold text-navy-900 dark:text-white tabular-nums mt-0.5">
                  {drawerProduct.availableQuantity ?? 0} / {drawerProduct.onHandQuantity ?? 0}
                </div>
              </div>
            </div>

            {drawerProduct.description && (
              <div>
                <h3 className="text-xs font-semibold uppercase text-slate-500 mb-1">Description</h3>
                <p className="text-sm text-slate-700 dark:text-slate-300">{drawerProduct.description}</p>
              </div>
            )}

            <div className="flex flex-wrap gap-2">
              <Link
                to={`/products/${drawerProduct.id}`}
                className="px-3.5 py-2 rounded-lg bg-brand-600 hover:bg-brand-700 text-white text-xs font-semibold"
              >
                Open Full SKU Page
              </Link>
              {canWrite && (
                <button
                  type="button"
                  onClick={() => {
                    const p = drawerProduct;
                    setDrawerProduct(null);
                    openEditModal(p);
                  }}
                  className="px-3.5 py-2 rounded-lg border border-slate-200 dark:border-slate-700 text-xs font-semibold"
                >
                  Edit SKU
                </button>
              )}
              {canWrite && drawerProduct.active && (
                <button
                  type="button"
                  onClick={() => setDeleteTarget(drawerProduct)}
                  className="px-3.5 py-2 rounded-lg border border-rose-200 dark:border-rose-800 text-rose-600 dark:text-rose-400 text-xs font-semibold inline-flex items-center gap-1"
                >
                  <Archive className="w-3.5 h-3.5" /> Archive
                </button>
              )}
            </div>

            <div>
              <div className="flex items-center gap-2 mb-3">
                <History className="w-4 h-4 text-brand-600" />
                <h3 className="text-xs font-semibold uppercase tracking-wider text-slate-600 dark:text-slate-300">
                  Pricing Revision History
                </h3>
              </div>
              {historyLoading ? (
                <div className="text-xs text-slate-400">Loading revision history...</div>
              ) : priceHistory.length === 0 ? (
                <div className="text-xs text-slate-400 p-3 rounded-lg border border-dashed border-slate-200 dark:border-slate-700">
                  No price revisions recorded yet. Future cost or selling price updates appear here automatically.
                </div>
              ) : (
                <div className="space-y-2">
                  {priceHistory.map((h) => (
                    <div key={h.id} className="p-3 rounded-lg bg-slate-50 dark:bg-navy-950 border border-slate-200 dark:border-slate-800 text-xs">
                      <div className="flex justify-between font-semibold text-navy-900 dark:text-white">
                        <span>Sell: {h.oldSellingPrice != null ? `${formatCurrency(h.oldSellingPrice, orgCurrency)} -> ` : ''}{formatCurrency(h.newSellingPrice, orgCurrency)}</span>
                        <span className="text-slate-400">{new Date(h.createdAt).toLocaleDateString()}</span>
                      </div>
                      <div className="text-slate-500 dark:text-slate-400 mt-0.5">
                        Cost: {h.oldCostPrice != null ? `${formatCurrency(h.oldCostPrice, orgCurrency)} -> ` : ''}{formatCurrency(h.newCostPrice, orgCurrency)} • {h.reason || 'Update'}
                      </div>
                    </div>
                  ))}
                </div>
              )}
            </div>
          </div>
        )}
      </Drawer>

      {/* Add / Edit Product Modal */}
      <Modal
        open={productModalOpen}
        title={editingProduct ? `Edit Product — ${editingProduct.sku}` : 'Add Product'}
        onClose={() => setProductModalOpen(false)}
      >
        <form onSubmit={handleSaveProduct} className="space-y-3 text-sm">
          <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
            <div>
              <label htmlFor="prod-sku" className="block text-xs font-semibold uppercase text-slate-600 dark:text-slate-300 mb-1">
                SKU
              </label>
              <input
                id="prod-sku"
                required
                disabled={Boolean(editingProduct)}
                value={prodForm.sku}
                onChange={(e) => setProdForm({ ...prodForm, sku: e.target.value })}
                className="w-full px-3 py-2 rounded-lg border border-slate-200 dark:border-slate-700 bg-white dark:bg-navy-950 disabled:bg-slate-100 dark:disabled:bg-slate-800"
              />
            </div>
            <div>
              <label htmlFor="prod-cat" className="block text-xs font-semibold uppercase text-slate-600 dark:text-slate-300 mb-1">
                Category
              </label>
              <select
                id="prod-cat"
                value={prodForm.categoryId}
                onChange={(e) => setProdForm({ ...prodForm, categoryId: e.target.value })}
                className="w-full px-3 py-2 rounded-lg border border-slate-200 dark:border-slate-700 bg-white dark:bg-navy-950"
              >
                <option value="">Uncategorized</option>
                {categories.map((c) => (
                  <option key={c.id} value={c.id}>{c.name}</option>
                ))}
              </select>
            </div>
          </div>

          <div>
            <label htmlFor="prod-name" className="block text-xs font-semibold uppercase text-slate-600 dark:text-slate-300 mb-1">
              Product Name
            </label>
            <input
              id="prod-name"
              required
              value={prodForm.name}
              onChange={(e) => setProdForm({ ...prodForm, name: e.target.value })}
              className="w-full px-3 py-2 rounded-lg border border-slate-200 dark:border-slate-700 bg-white dark:bg-navy-950"
            />
          </div>

          <div className="grid grid-cols-2 gap-3">
            <div>
              <label htmlFor="prod-cost" className="block text-xs font-semibold uppercase text-slate-600 dark:text-slate-300 mb-1">
                Cost Price
              </label>
              <input
                id="prod-cost"
                type="number"
                step="0.01"
                min="0"
                required
                value={prodForm.costPrice}
                onChange={(e) => setProdForm({ ...prodForm, costPrice: e.target.value })}
                className="w-full px-3 py-2 rounded-lg border border-slate-200 dark:border-slate-700 bg-white dark:bg-navy-950"
              />
            </div>
            <div>
              <label htmlFor="prod-sell" className="block text-xs font-semibold uppercase text-slate-600 dark:text-slate-300 mb-1">
                Selling Price
              </label>
              <input
                id="prod-sell"
                type="number"
                step="0.01"
                min="0"
                required
                value={prodForm.sellingPrice}
                onChange={(e) => setProdForm({ ...prodForm, sellingPrice: e.target.value })}
                className="w-full px-3 py-2 rounded-lg border border-slate-200 dark:border-slate-700 bg-white dark:bg-navy-950"
              />
            </div>
          </div>

          <div className="grid grid-cols-3 gap-3">
            <div>
              <label htmlFor="prod-tax" className="block text-xs font-semibold uppercase text-slate-600 dark:text-slate-300 mb-1">
                Tax Rate
              </label>
              <input
                id="prod-tax"
                type="number"
                step="0.01"
                min="0"
                value={prodForm.taxRate}
                onChange={(e) => setProdForm({ ...prodForm, taxRate: e.target.value })}
                className="w-full px-3 py-2 rounded-lg border border-slate-200 dark:border-slate-700 bg-white dark:bg-navy-950"
              />
            </div>
            <div>
              <label htmlFor="prod-uom" className="block text-xs font-semibold uppercase text-slate-600 dark:text-slate-300 mb-1">
                Unit
              </label>
              <input
                id="prod-uom"
                value={prodForm.unitOfMeasure}
                onChange={(e) => setProdForm({ ...prodForm, unitOfMeasure: e.target.value })}
                className="w-full px-3 py-2 rounded-lg border border-slate-200 dark:border-slate-700 bg-white dark:bg-navy-950"
              />
            </div>
            <div>
              <label htmlFor="prod-reorder" className="block text-xs font-semibold uppercase text-slate-600 dark:text-slate-300 mb-1">
                Reorder Level
              </label>
              <input
                id="prod-reorder"
                type="number"
                min="0"
                value={prodForm.reorderLevel}
                onChange={(e) => setProdForm({ ...prodForm, reorderLevel: e.target.value })}
                className="w-full px-3 py-2 rounded-lg border border-slate-200 dark:border-slate-700 bg-white dark:bg-navy-950"
              />
            </div>
          </div>

          <div>
            <label htmlFor="prod-image" className="block text-xs font-semibold uppercase text-slate-600 dark:text-slate-300 mb-1">
              Product Image URL (optional HTTPS URL)
            </label>
            <input
              id="prod-image"
              type="url"
              placeholder="https://..."
              value={prodForm.imageUrl}
              onChange={(e) => setProdForm({ ...prodForm, imageUrl: e.target.value })}
              className="w-full px-3 py-2 rounded-lg border border-slate-200 dark:border-slate-700 bg-white dark:bg-navy-950"
            />
          </div>

          <div>
            <label htmlFor="prod-desc" className="block text-xs font-semibold uppercase text-slate-600 dark:text-slate-300 mb-1">
              Description
            </label>
            <textarea
              id="prod-desc"
              rows={2}
              value={prodForm.description}
              onChange={(e) => setProdForm({ ...prodForm, description: e.target.value })}
              className="w-full px-3 py-2 rounded-lg border border-slate-200 dark:border-slate-700 bg-white dark:bg-navy-950"
            />
          </div>

          {editingProduct && (
            <label className="flex items-center gap-2 text-xs font-medium text-slate-700 dark:text-slate-300">
              <input
                type="checkbox"
                checked={prodForm.active}
                onChange={(e) => setProdForm({ ...prodForm, active: e.target.checked })}
              />
              SKU Active in Catalog
            </label>
          )}

          <div className="flex justify-end gap-2 pt-2">
            <button type="button" onClick={() => setProductModalOpen(false)} className="px-4 py-2 rounded-lg border border-slate-200 dark:border-slate-700">
              Cancel
            </button>
            <button type="submit" disabled={saving} className="px-4 py-2 rounded-lg bg-brand-600 hover:bg-brand-700 text-white font-semibold">
              {saving ? 'Saving...' : 'Save Product'}
            </button>
          </div>
        </form>
      </Modal>

      {/* Bulk CSV Import Modal */}
      <Modal open={importModalOpen} title="Bulk Import Products (CSV)" onClose={() => setImportModalOpen(false)} maxWidth="max-w-2xl">
        <form onSubmit={handleBulkImportSubmit} className="space-y-4 text-sm">
          <p className="text-xs text-slate-500 dark:text-slate-400">
            Upload a `.csv` file or paste CSV rows (`sku,name,costPrice,sellingPrice,taxRate,reorderLevel`). Duplicate SKUs are automatically skipped.
          </p>
          <input type="file" accept=".csv,text/csv" onChange={handleImportFile} className="text-xs" />
          <textarea
            rows={7}
            value={importCsvText}
            onChange={(e) => setImportCsvText(e.target.value)}
            className="w-full px-3 py-2 rounded-lg border border-slate-200 dark:border-slate-700 bg-slate-50 dark:bg-navy-950 font-mono text-xs"
          />
          <div className="flex justify-end gap-2">
            <button type="button" onClick={() => setImportModalOpen(false)} className="px-4 py-2 rounded-lg border border-slate-200 dark:border-slate-700 text-xs font-medium">
              Cancel
            </button>
            <button type="submit" disabled={saving} className="px-4 py-2 rounded-lg bg-brand-600 hover:bg-brand-700 text-white text-xs font-semibold">
              {saving ? 'Importing...' : 'Import Products'}
            </button>
          </div>
        </form>
      </Modal>

      {/* Create Category Modal */}
      <Modal open={catModalOpen} title="New Category" onClose={() => setCatModalOpen(false)}>
        <form onSubmit={handleCreateCategory} className="space-y-3 text-sm">
          <div>
            <label htmlFor="cat-name" className="block text-xs font-semibold uppercase text-slate-600 dark:text-slate-300 mb-1">
              Category Name
            </label>
            <input
              id="cat-name"
              required
              value={catForm.name}
              onChange={(e) => setCatForm({ ...catForm, name: e.target.value })}
              className="w-full px-3 py-2 rounded-lg border border-slate-200 dark:border-slate-700 bg-white dark:bg-navy-950"
            />
          </div>
          <div>
            <label htmlFor="cat-desc" className="block text-xs font-semibold uppercase text-slate-600 dark:text-slate-300 mb-1">
              Description
            </label>
            <input
              id="cat-desc"
              value={catForm.description}
              onChange={(e) => setCatForm({ ...catForm, description: e.target.value })}
              className="w-full px-3 py-2 rounded-lg border border-slate-200 dark:border-slate-700 bg-white dark:bg-navy-950"
            />
          </div>
          <div className="flex justify-end gap-2 pt-2">
            <button type="button" onClick={() => setCatModalOpen(false)} className="px-4 py-2 rounded-lg border border-slate-200 dark:border-slate-700">
              Cancel
            </button>
            <button type="submit" disabled={saving} className="px-4 py-2 rounded-lg bg-brand-600 hover:bg-brand-700 text-white font-semibold">
              {saving ? 'Saving...' : 'Create Category'}
            </button>
          </div>
        </form>
      </Modal>

      <ConfirmDialog
        open={Boolean(deleteTarget)}
        title="Archive Product SKU"
        message={`Archive SKU "${deleteTarget?.sku} (${deleteTarget?.name})"? Historical order lines remain intact.`}
        confirmLabel="Archive SKU"
        tone="danger"
        busy={saving}
        onCancel={() => setDeleteTarget(null)}
        onConfirm={handleDeactivateSingle}
      />

      <ConfirmDialog
        open={bulkConfirmOpen}
        title="Deactivate Selected Products"
        message={`Deactivate ${selectedIds.length} selected product SKU(s)? Historical order references remain intact.`}
        confirmLabel="Deactivate SKUs"
        tone="danger"
        busy={saving}
        onCancel={() => setBulkConfirmOpen(false)}
        onConfirm={handleBulkDeactivate}
      />
    </div>
  );
}
