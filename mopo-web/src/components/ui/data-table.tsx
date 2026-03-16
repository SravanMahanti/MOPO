"use client";

import * as React from "react";
import { cn } from "@/lib/utils";

interface Column<T> {
  key: string;
  header: string;
  render?: (item: T) => React.ReactNode;
  className?: string;
}

interface DataTableProps<T> {
  columns: Column<T>[];
  data: T[];
  className?: string;
  onRowClick?: (item: T) => void;
}

export function DataTable<T extends Record<string, unknown>>({ columns, data, className, onRowClick }: DataTableProps<T>) {
  return (
    <div className={cn("overflow-auto rounded-[var(--radius-lg)] border border-[var(--mopo-border)]", className)}>
      <table className="w-full">
        <thead>
          <tr className="border-b border-[var(--mopo-border)] bg-[var(--mopo-input-bg)]">
            {columns.map((col) => (
              <th key={col.key} className={cn("px-4 py-3 text-left text-xs font-bold uppercase tracking-wider text-[var(--mopo-muted)]", col.className)}>
                {col.header}
              </th>
            ))}
          </tr>
        </thead>
        <tbody>
          {data.map((item, i) => (
            <tr
              key={i}
              onClick={() => onRowClick?.(item)}
              className={cn(
                "border-b border-[var(--mopo-border)]/50 transition-colors hover:bg-[var(--mopo-input-bg)]",
                onRowClick && "cursor-pointer"
              )}
            >
              {columns.map((col) => (
                <td key={col.key} className={cn("px-4 py-3 text-sm text-[var(--mopo-text-primary)]", col.className)}>
                  {col.render ? col.render(item) : String(item[col.key] ?? "")}
                </td>
              ))}
            </tr>
          ))}
        </tbody>
      </table>
    </div>
  );
}
