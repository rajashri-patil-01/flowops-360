import React from 'react';
import { ArrowDown, ArrowUp, ArrowUpDown } from 'lucide-react';
import Pagination from '../Pagination';
import { EmptyState } from './EmptyState';
import { TableSkeleton } from './Skeleton';

function escapeCsvCell(val) {
  let s = val == null ? '' : String(val);
  if (s && ['=', '+', '-', '@'].includes(s[0])) s = `'${s}`;
  return `"${s.replace(/"/g, '""')}"`;
}

export function exportRowsToCsv(filename, headers, rows) {
  const csv = [headers.map(escapeCsvCell).join(','), ...rows.map((r) => r.map(escapeCsvCell).join(','))].join('\n');
  const blob = new Blob([csv], { type: 'text/csv;charset=utf-8;' });
  const url = window.URL.createObjectURL(blob);
  const a = document.createElement('a');
  a.href = url;
  a.download = filename;
  document.body.appendChild(a);
  a.click();
  a.remove();
  window.URL.revokeObjectURL(url);
}

export function exportRowsToExcel(filename, headers, rows) {
  const escapeXml = (v) =>
    String(v == null ? '' : v)
      .replace(/&/g, '&amp;')
      .replace(/</g, '&lt;')
      .replace(/>/g, '&gt;');
  const headerCells = headers.map((h) => `<th style="background:#0F172A;color:#FFFFFF;font-weight:bold;padding:6px;">${escapeXml(h)}</th>`).join('');
  const bodyRows = rows
    .map((r) => `<tr>${r.map((c) => `<td style="padding:5px;border:1px solid #CBD5E1;">${escapeXml(c)}</td>`).join('')}</tr>`)
    .join('');
  const html = `<html><head><meta charset="utf-8" /></head><body><table border="1"><thead><tr>${headerCells}</tr></thead><tbody>${bodyRows}</tbody></table></body></html>`;
  const blob = new Blob(['\ufeff', html], { type: 'application/vnd.ms-excel;charset=utf-8;' });
  const url = window.URL.createObjectURL(blob);
  const a = document.createElement('a');
  a.href = url;
  a.download = filename.endsWith('.xls') ? filename : `${filename}.xls`;
  document.body.appendChild(a);
  a.click();
  a.remove();
  window.URL.revokeObjectURL(url);
}

export default function DataTable({
  columns,
  rows = [],
  loading = false,
  emptyTitle = 'No records found',
  emptyDescription,
  sortBy,
  sortDir,
  onSort,
  selectable = false,
  selectedIds = [],
  onSelectionChange,
  bulkActions,
  page,
  totalPages,
  totalElements,
  onPageChange,
  onRowClick,
}) {
  const allRowIds = rows.map((r) => r.id);
  const allSelected = selectable && rows.length > 0 && allRowIds.every((id) => selectedIds.includes(id));

  const toggleAll = () => {
    if (!onSelectionChange) return;
    if (allSelected) {
      onSelectionChange(selectedIds.filter((id) => !allRowIds.includes(id)));
    } else {
      onSelectionChange(Array.from(new Set([...selectedIds, ...allRowIds])));
    }
  };

  const toggleRow = (id) => {
    if (!onSelectionChange) return;
    if (selectedIds.includes(id)) {
      onSelectionChange(selectedIds.filter((x) => x !== id));
    } else {
      onSelectionChange([...selectedIds, id]);
    }
  };

  return (
    <div className="bg-white dark:bg-navy-900 rounded-xl border border-slate-200 dark:border-slate-800 shadow-card overflow-hidden transition-colors">
      {selectable && selectedIds.length > 0 && bulkActions && (
        <div className="px-4 py-2.5 bg-brand-50 dark:bg-blue-950/40 border-b border-blue-200 dark:border-blue-900 flex flex-wrap items-center justify-between gap-2 text-xs">
          <span className="font-semibold text-navy-900 dark:text-blue-200">{selectedIds.length} selected</span>
          <div className="flex items-center gap-2">{bulkActions}</div>
        </div>
      )}

      {loading ? (
        <TableSkeleton rows={6} columns={columns.length + (selectable ? 1 : 0)} />
      ) : rows.length === 0 ? (
        <EmptyState title={emptyTitle} description={emptyDescription} />
      ) : (
        <div className="overflow-x-auto">
          <table className="w-full text-sm text-left">
            <thead className="bg-slate-50/90 dark:bg-navy-950/60 text-[11px] uppercase tracking-wider text-slate-500 dark:text-slate-400 border-b border-slate-200 dark:border-slate-800">
              <tr>
                {selectable && (
                  <th className="px-4 py-3 w-10">
                    <input
                      type="checkbox"
                      aria-label="Select all rows"
                      checked={allSelected}
                      onChange={toggleAll}
                      className="rounded border-slate-300 dark:border-slate-600"
                    />
                  </th>
                )}
                {columns.map((col) => {
                  const isSorted = sortBy && col.sortKey === sortBy;
                  return (
                    <th
                      key={col.key}
                      className={`px-4 py-3 font-semibold ${col.align === 'right' ? 'text-right' : ''}`}
                    >
                      {col.sortable && onSort ? (
                        <button
                          type="button"
                          onClick={() => onSort(col.sortKey || col.key)}
                          className="inline-flex items-center gap-1 uppercase font-semibold hover:text-navy-900 dark:hover:text-white transition"
                        >
                          <span>{col.label}</span>
                          {isSorted ? (
                            sortDir === 'desc' ? <ArrowDown className="w-3.5 h-3.5" /> : <ArrowUp className="w-3.5 h-3.5" />
                          ) : (
                            <ArrowUpDown className="w-3 h-3 opacity-50" />
                          )}
                        </button>
                      ) : (
                        col.label
                      )}
                    </th>
                  );
                })}
              </tr>
            </thead>
            <tbody className="divide-y divide-slate-100 dark:divide-slate-800/80 text-slate-700 dark:text-slate-200">
              {rows.map((row) => (
                <tr
                  key={row.id}
                  onClick={onRowClick ? () => onRowClick(row) : undefined}
                  className={`hover:bg-slate-50/90 dark:hover:bg-slate-800/50 transition-colors ${onRowClick ? 'cursor-pointer' : ''}`}
                >
                  {selectable && (
                    <td className="px-4 py-3" onClick={(e) => e.stopPropagation()}>
                      <input
                        type="checkbox"
                        aria-label={`Select row ${row.id}`}
                        checked={selectedIds.includes(row.id)}
                        onChange={() => toggleRow(row.id)}
                        className="rounded border-slate-300 dark:border-slate-600"
                      />
                    </td>
                  )}
                  {columns.map((col) => (
                    <td
                      key={col.key}
                      className={`px-4 py-3.5 ${col.align === 'right' ? 'text-right tabular-nums' : ''} ${col.className || ''}`}
                    >
                      {col.render ? col.render(row) : row[col.key]}
                    </td>
                  ))}
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}

      {onPageChange && (
        <Pagination
          page={page || 0}
          totalPages={totalPages || 0}
          totalElements={totalElements || 0}
          onPageChange={onPageChange}
        />
      )}
    </div>
  );
}
