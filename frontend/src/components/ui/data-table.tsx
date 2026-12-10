"use client";

import { ArrowDown, ArrowUp, ChevronLeft, ChevronRight } from "lucide-react";
import type { ReactNode } from "react";
import { cn } from "@/lib/cn";
import { Button } from "./button";
import { ErrorState } from "./empty-state";
import { Skeleton } from "./skeleton";

export interface Column<T> {
  key: string;
  header: string;
  /** server-side sort key; omit for non-sortable columns */
  sortKey?: string;
  className?: string;
  render: (row: T) => ReactNode;
}

export interface SortState {
  key: string;
  dir: "asc" | "desc";
}

export interface PageState {
  page: number;
  size: number;
  totalItems: number;
  totalPages: number;
  onChange: (page: number) => void;
}

export function DataTable<T>({
  columns,
  rows,
  rowKey,
  loading,
  error,
  onRetry,
  sort,
  onSort,
  onRowClick,
  empty,
  pagination,
}: {
  columns: Column<T>[];
  rows: T[] | undefined;
  rowKey: (row: T) => string;
  loading: boolean;
  error?: Error | null;
  onRetry?: () => void;
  sort?: SortState;
  onSort?: (key: string) => void;
  onRowClick?: (row: T) => void;
  empty: ReactNode;
  pagination?: PageState;
}) {
  const showSkeleton = loading && !rows;
  const isEmpty = !loading && rows !== undefined && rows.length === 0;

  return (
    <div className="overflow-hidden rounded-lg border border-border bg-bg" aria-busy={loading || undefined}>
      {error && rows ? <ErrorState message={error.message} onRetry={onRetry} /> : null}
      {error && !rows ? (
        <ErrorState message={error.message} onRetry={onRetry} />
      ) : isEmpty ? (
        empty
      ) : (
        <div className="overflow-x-auto">
          <table className="w-full min-w-[640px] border-collapse text-left">
            <thead>
              <tr className="border-b border-border bg-surface">
                {columns.map((column) => {
                  const sortable = Boolean(column.sortKey && onSort);
                  const active = sortable && sort?.key === column.sortKey;
                  return (
                    <th
                      key={column.key}
                      scope="col"
                      aria-sort={active ? (sort?.dir === "asc" ? "ascending" : "descending") : undefined}
                      className={cn("h-9 px-4 text-xs font-medium whitespace-nowrap text-fg-subtle", column.className)}
                    >
                      {sortable ? (
                        <button
                          type="button"
                          onClick={() => onSort?.(column.sortKey as string)}
                          className={cn("inline-flex items-center gap-1 hover:text-fg", active && "text-fg")}
                        >
                          {column.header}
                          {active ? (
                            sort?.dir === "asc" ? (
                              <ArrowUp className="size-3" aria-hidden />
                            ) : (
                              <ArrowDown className="size-3" aria-hidden />
                            )
                          ) : null}
                        </button>
                      ) : (
                        column.header
                      )}
                    </th>
                  );
                })}
              </tr>
            </thead>
            <tbody>
              {showSkeleton
                ? Array.from({ length: 6 }, (_, index) => (
                    <tr key={index} aria-hidden="true" className="border-b border-border last:border-0">
                      {columns.map((column) => (
                        <td key={column.key} className="h-11 px-4">
                          <Skeleton className="h-3.5 w-3/4" />
                        </td>
                      ))}
                    </tr>
                  ))
                : rows?.map((row) => (
                    <tr
                      key={rowKey(row)}
                      tabIndex={onRowClick ? 0 : undefined}
                      onClick={onRowClick ? (event) => {
                        if (event.target instanceof Element && event.target.closest("button, a, input, select, textarea, [role='button']")) return;
                        onRowClick(row);
                      } : undefined}
                      onKeyDown={
                        onRowClick
                          ? (event) => {
                              if (event.target === event.currentTarget && (event.key === "Enter" || event.key === " ")) {
                                event.preventDefault();
                                onRowClick(row);
                              }
                            }
                          : undefined
                      }
                      className={cn(
                        "border-b border-border transition-colors last:border-0",
                        onRowClick && "cursor-pointer hover:bg-surface focus-visible:bg-surface",
                        loading && "opacity-60",
                      )}
                    >
                      {columns.map((column) => (
                        <td key={column.key} className={cn("h-11 px-4 align-middle", column.className)}>
                          {column.render(row)}
                        </td>
                      ))}
                    </tr>
                  ))}
            </tbody>
          </table>
        </div>
      )}
      {pagination && pagination.totalItems > 0 ? <Pagination {...pagination} /> : null}
    </div>
  );
}

function Pagination({ page, size, totalItems, totalPages, onChange }: PageState) {
  const from = page * size + 1;
  const to = Math.min((page + 1) * size, totalItems);
  const range = from > totalItems ? "0" : `${from}–${to}`;
  return (
    <div className="flex items-center justify-between gap-3 border-t border-border bg-surface px-4 py-2 text-xs text-fg-subtle">
      <span>
        {range} of {totalItems.toLocaleString("en-US")}
      </span>
      <div className="flex items-center gap-1">
        <Button size="sm" variant="ghost" disabled={page <= 0} onClick={() => onChange(Math.max(0, Math.min(page - 1, totalPages - 1)))} aria-label="Previous page">
          <ChevronLeft className="size-3.5" />
        </Button>
        <span className="min-w-14 text-center tabular-nums">
          {page + 1} / {Math.max(totalPages, 1)}
        </span>
        <Button
          size="sm"
          variant="ghost"
          disabled={page + 1 >= totalPages}
          onClick={() => onChange(page + 1)}
          aria-label="Next page"
        >
          <ChevronRight className="size-3.5" />
        </Button>
      </div>
    </div>
  );
}
